package com.sappa.plume.data

import android.content.Context
import android.content.res.Configuration

/** Colour set for the keyboard. Every value is an ARGB int. */
data class KbTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val bg: Int,
    val key: Int,
    val keyFn: Int,
    val keyPressed: Int,
    val text: Int,
    val textFn: Int,
    val hint: Int,
    val accent: Int,
    val onAccent: Int,
    val strip: Int,
    val stripText: Int,
    val shadow: Int,
    val preview: Int,
) {
    companion object {
        val PEARL = KbTheme(
            "light", "Pearl", false,
            bg = 0xFFE9ECF2.toInt(), key = 0xFFFFFFFF.toInt(), keyFn = 0xFFD3D9E4.toInt(),
            keyPressed = 0xFFC2C9D6.toInt(), text = 0xFF1A1C22.toInt(), textFn = 0xFF3A3F4B.toInt(),
            hint = 0xFF8A90A0.toInt(), accent = 0xFF4F5BD5.toInt(), onAccent = 0xFFFFFFFF.toInt(),
            strip = 0xFFE9ECF2.toInt(), stripText = 0xFF2A2E38.toInt(), shadow = 0x22000000,
            preview = 0xFFFFFFFF.toInt(),
        )
        val GRAPHITE = KbTheme(
            "dark", "Graphite", true,
            bg = 0xFF1B1C21.toInt(), key = 0xFF35373F.toInt(), keyFn = 0xFF26282E.toInt(),
            keyPressed = 0xFF4A4D57.toInt(), text = 0xFFF0F2F7.toInt(), textFn = 0xFFC9CDD6.toInt(),
            hint = 0xFF8D93A1.toInt(), accent = 0xFF9AA4FF.toInt(), onAccent = 0xFF12142A.toInt(),
            strip = 0xFF1B1C21.toInt(), stripText = 0xFFE3E6EE.toInt(), shadow = 0x55000000,
            preview = 0xFF464953.toInt(),
        )
        val MIDNIGHT = KbTheme(
            "midnight", "Midnight", true,
            bg = 0xFF000000.toInt(), key = 0xFF1A1B20.toInt(), keyFn = 0xFF101114.toInt(),
            keyPressed = 0xFF2C2E35.toInt(), text = 0xFFF5F6FA.toInt(), textFn = 0xFFB8BCC8.toInt(),
            hint = 0xFF767C8A.toInt(), accent = 0xFF7D8BFF.toInt(), onAccent = 0xFF000000.toInt(),
            strip = 0xFF000000.toInt(), stripText = 0xFFE6E8EF.toInt(), shadow = 0x00000000,
            preview = 0xFF2A2C33.toInt(),
        )
        val OCEAN = KbTheme(
            "ocean", "Ocean", true,
            bg = 0xFF0E2433.toInt(), key = 0xFF1A3A50.toInt(), keyFn = 0xFF142F42.toInt(),
            keyPressed = 0xFF285170.toInt(), text = 0xFFEAF6FF.toInt(), textFn = 0xFFB9D7EA.toInt(),
            hint = 0xFF7FA3BA.toInt(), accent = 0xFF3FD8C7.toInt(), onAccent = 0xFF04201D.toInt(),
            strip = 0xFF0E2433.toInt(), stripText = 0xFFD9EEFA.toInt(), shadow = 0x44000000,
            preview = 0xFF24506E.toInt(),
        )
        val ROSE = KbTheme(
            "rose", "Rose", false,
            bg = 0xFFF8EAEF.toInt(), key = 0xFFFFFFFF.toInt(), keyFn = 0xFFF0D3DD.toInt(),
            keyPressed = 0xFFE6BECC.toInt(), text = 0xFF3A1E29.toInt(), textFn = 0xFF6A3D4E.toInt(),
            hint = 0xFFAB8090.toInt(), accent = 0xFFD5487C.toInt(), onAccent = 0xFFFFFFFF.toInt(),
            strip = 0xFFF8EAEF.toInt(), stripText = 0xFF4A2735.toInt(), shadow = 0x1F5A0F2E,
            preview = 0xFFFFFFFF.toInt(),
        )
        val FOREST = KbTheme(
            "forest", "Forest", true,
            bg = 0xFF15231C.toInt(), key = 0xFF243A2F.toInt(), keyFn = 0xFF1C2E25.toInt(),
            keyPressed = 0xFF335241.toInt(), text = 0xFFEAF5EE.toInt(), textFn = 0xFFBFD6C8.toInt(),
            hint = 0xFF83A08F.toInt(), accent = 0xFF7DD69A.toInt(), onAccent = 0xFF0B2414.toInt(),
            strip = 0xFF15231C.toInt(), stripText = 0xFFDCEDE2.toInt(), shadow = 0x44000000,
            preview = 0xFF2F4B3C.toInt(),
        )
        val SAND = KbTheme(
            "sand", "Sand", false,
            bg = 0xFFF1EBE1.toInt(), key = 0xFFFFFCF7.toInt(), keyFn = 0xFFE2D8C8.toInt(),
            keyPressed = 0xFFD4C7B2.toInt(), text = 0xFF2E2619.toInt(), textFn = 0xFF574B38.toInt(),
            hint = 0xFF9C8E77.toInt(), accent = 0xFFC9822E.toInt(), onAccent = 0xFFFFFFFF.toInt(),
            strip = 0xFFF1EBE1.toInt(), stripText = 0xFF3B3122.toInt(), shadow = 0x1F3D2B0F,
            preview = 0xFFFFFCF7.toInt(),
        )

        val ALL = listOf(PEARL, GRAPHITE, MIDNIGHT, OCEAN, ROSE, FOREST, SAND)

        fun resolve(context: Context, id: String): KbTheme {
            if (id == "system") {
                val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                return if (night) GRAPHITE else PEARL
            }
            return ALL.firstOrNull { it.id == id } ?: PEARL
        }
    }
}
