plugins {
    id("com.android.application") version "8.9.2"
}

android {
    namespace = "com.jancoo.hebrewlearning.embedded"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jancoo.hebrewlearning.embedded"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.7e"
        ndk.abiFilters.add("arm64-v8a")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    if (!providers.gradleProperty("hebCompressModels").isPresent) {
        androidResources.noCompress.addAll(listOf("bin", "onnx"))
    }
    sourceSets.named("main") { java.srcDir("../../speech/src/main/java") }
    providers.gradleProperty("hebModelBundle").orNull?.let { bundle ->
        sourceSets.named("main") {
            assets.srcDir(file(bundle).resolve("assets"))
            jniLibs.srcDir(file(bundle).resolve("jni"))
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
