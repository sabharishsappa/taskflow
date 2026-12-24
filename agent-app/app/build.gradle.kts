plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.plugin.compose")
}

android {
  namespace = "com.sappa.plume.agent"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.sappa.plume.agent"
    minSdk = 26
    targetSdk = 35
    versionCode = 5
    versionName = "1.4.0"
    // Only for the emulator test: takes speech from a file instead of the microphone.
    buildConfigField("boolean", "TEST_AUDIO", (findProperty("testAudio") == "true").toString())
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
    debug { signingConfig = signingConfigs.getByName("shared") }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  // Stored as they are, so the recogniser opens without unpacking first.
  androidResources { noCompress += listOf("onnx") }
  buildFeatures { compose = true; buildConfig = true }
  lint { abortOnError = false; checkReleaseBuilds = false }
  packaging {
    jniLibs {
      // Only the JNI library and ONNX Runtime are needed; the C/C++ API libraries are not loaded.
      excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
      useLegacyPackaging = true
    }
  }
  dependenciesInfo { includeInApk = false; includeInBundle = false }
}

dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.core:core-ktx:1.18.0")
  implementation("androidx.activity:activity-compose:1.10.1")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.foundation:foundation")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
  // Offline speech recognition and wake phrase detection (fetched by ci/fetch_models.sh).
  implementation(files("libs/sherpa-onnx.aar"))
  // Runs the language model of smart mode on the phone. The model itself is not in the app.
  implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
  testImplementation("junit:junit:4.13.2")
}
