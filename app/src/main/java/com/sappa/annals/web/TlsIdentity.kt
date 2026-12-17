package com.sappa.annals.web

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocketFactory

/**
 * Per-device self-signed TLS certificate for web access. Created on first use and kept in a
 * PKCS#12 file protected by a password derived from the Keystore-wrapped file key.
 * Browsers show a one-time warning; the SHA-256 fingerprint shown in the app lets the user
 * confirm they reached their own phone.
 */
class TlsIdentity private constructor(val serverSocketFactory: SSLServerSocketFactory, val fingerprint: String) {
    companion object {
        private const val ALIAS = "annals-web"

        fun load(context: Context, fileKey: ByteArray): TlsIdentity {
            val dir = File(context.filesDir, "web").apply { mkdirs() }
            val file = File(dir, "identity.p12")
            val pass = Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(fileKey, "HmacSHA256"))
                doFinal("annals-web-tls".toByteArray()).joinToString("") { "%02x".format(it) }.toCharArray()
            }
            val ks = KeyStore.getInstance("PKCS12")
            val ok = file.exists() && runCatching { file.inputStream().use { ks.load(it, pass) }; ks.containsAlias(ALIAS) }.getOrDefault(false)
            if (!ok) {
                ks.load(null, null)
                val kpg = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }
                val kp = kpg.generateKeyPair()
                val name = X500Name("CN=Annals on this phone, O=Annals")
                val now = System.currentTimeMillis()
                val serial = BigInteger(64, SecureRandom()).abs()
                val bc = BouncyCastleProvider()
                val holder = JcaX509v3CertificateBuilder(name, serial, Date(now - 86_400_000L), Date(now + 3650L * 86_400_000L), name, kp.public)
                    .build(JcaContentSignerBuilder("SHA256withECDSA").setProvider(bc).build(kp.private))
                val cert: X509Certificate = JcaX509CertificateConverter().setProvider(bc).getCertificate(holder)
                ks.setKeyEntry(ALIAS, kp.private, pass, arrayOf(cert))
                val tmp = File(dir, "identity.p12.part")
                tmp.outputStream().use { ks.store(it, pass) }
                tmp.renameTo(file)
            }
            val cert = ks.getCertificate(ALIAS)
            val fp = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }
            val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, pass) }
            val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, SecureRandom()) }
            return TlsIdentity(ctx.serverSocketFactory, fp)
        }
    }
}
