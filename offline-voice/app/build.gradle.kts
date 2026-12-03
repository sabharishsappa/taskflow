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
    versionCode = 3
    versionName = "3.0"
    // 64-bit ARM phones only (the AI model needs a 64-bit phone anyway).
    ndk { abiFilters += listOf("arm64-v8a") }
    externalNativeBuild {
      cmake {
        arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_shared")
      }
    }
  }

  externalNativeBuild {
    cmake { path = file("src/main/cpp/CMakeLists.txt") }
  }

  packaging {
    // llama.cpp picks the fastest CPU code for the phone at runtime by loading it from
    // the app's native library folder, so the libraries must be unpacked on install.
    jniLibs.useLegacyPackaging = true
    // sherpa-onnx ships its own libc++_shared.so too.
    jniLibs.pickFirsts += "**/libc++_shared.so"
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  kotlinOptions { jvmTarget = "17" }

  androidResources {
    // onnxruntime memory-maps the models straight from the APK; keep them uncompressed.
    noCompress += listOf("ort", "onnx", "gguf")
  }
}

dependencies {
  // sherpa-onnx prebuilt AAR (speech recognition + voice activity detection), downloaded by CI.
  implementation(files("libs/sherpa-onnx.aar"))
}
