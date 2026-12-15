plugins {
    id("com.android.application") version "8.9.2"
}

android {
    namespace = "com.jancoo.hebrewlearning.speechdiagnostic"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jancoo.hebrewlearning.speechdiagnostic"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
