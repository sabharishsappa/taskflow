plugins {
  id("com.android.application")
}

android {
  namespace = "com.sappa.offlinevoice"
  compileSdk = 35

  defaultConfig {
    applicationId = "com.sappa.offlinevoice"
    minSdk = 26
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  androidResources {
    // The speech model is already compressed on disk; keep it as-is in the APK.
    noCompress += listOf("mdl", "fst", "int", "conf", "txt", "mat", "uuid")
  }
}

dependencies {
  implementation("com.alphacephei:vosk-android:0.3.75")
  implementation("net.java.dev.jna:jna:5.18.1@aar")
}
