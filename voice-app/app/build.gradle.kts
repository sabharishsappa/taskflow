plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.plugin.compose")
}

android {
  namespace = "com.sappa.plume"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.sappa.plume.voice"
    minSdk = 26
    targetSdk = 35
    versionCode = 1
    versionName = "1.0.0"
    externalNativeBuild {
      cmake { arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_shared") }
    }
  }
  // On-phone AI correction engine (llama.cpp, downloaded by CI into app/llama.cpp).
  externalNativeBuild {
    cmake { path = file("src/main/cpp/CMakeLists.txt") }
  }

  // One APK per CPU type: arm64-v8a for phones, x86_64 for the emulator test.
  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "x86_64")
      isUniversalApk = false
    }
  }

  signingConfigs {
    create("shared") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("shared")
    }
    debug {
      signingConfig = signingConfigs.getByName("shared")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  androidResources { noCompress += listOf("txt", "onnx") }
  buildFeatures { compose = true }
  lint { abortOnError = false; checkReleaseBuilds = false }
  packaging {
    jniLibs {
      // Only the JNI library and ONNX Runtime are needed; the C/C++ API libraries are not loaded.
      excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
      // Stored compressed and unpacked on install; llama.cpp also loads its CPU variants from there.
      useLegacyPackaging = true
      pickFirsts += "**/libc++_shared.so"
    }
  }
  dependenciesInfo { includeInApk = false; includeInBundle = false }
}

dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.core:core-ktx:1.18.0")
  implementation("androidx.activity:activity-compose:1.10.1")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.ui:ui-graphics")
  implementation("androidx.compose.foundation:foundation")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
  // Offline speech recognition (sherpa-onnx prebuilt AAR, downloaded by CI into app/libs).
  implementation(files("libs/sherpa-onnx.aar"))
  // Unpacks downloaded speech models (.tar.bz2).
  implementation("org.apache.commons:commons-compress:1.27.1")
  implementation("androidx.documentfile:documentfile:1.1.0")
  testImplementation("junit:junit:4.13.2")
}
