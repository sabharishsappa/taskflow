plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.sappa.sable.testfixture"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.sappa.sable.testfixture"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1"
    }
}
