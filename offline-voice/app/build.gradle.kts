plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

android {
  namespace = "com.sappa.autovoice"
  compileSdk = 35

  defaultConfig {
    applicationId = "com.sappa.autovoice"
    minSdk = 26
    targetSdk = 35
    versionCode = 2
    versionName = "2.0"
    // Phones only; drops the emulator (x86) libraries to keep the APK smaller.
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  kotlinOptions { jvmTarget = "17" }

  androidResources {
    // onnxruntime memory-maps the models straight from the APK; keep them uncompressed.
    noCompress += listOf("ort", "onnx")
  }
}

dependencies {
  // sherpa-onnx prebuilt AAR (speech recognition + voice activity detection), downloaded by CI.
  implementation(files("libs/sherpa-onnx.aar"))
}
