import javax.inject.Inject
import com.android.build.api.variant.HostTestBuilder
import org.gradle.api.file.FileSystemOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jancoo.hebrewlearning"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jancoo.hebrewlearning"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

abstract class PackageCatalog @Inject constructor(
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val vocabulary: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val palette: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun packageCatalog() {
        files.sync {
            from(vocabulary, palette)
            into(outputDirectory)
        }
    }
}

androidComponents {
    onVariants { variant ->
        val assets = tasks.register<PackageCatalog>(
            "package${variant.name.replaceFirstChar(Char::uppercaseChar)}Catalog",
        ) {
            vocabulary.set(rootProject.layout.projectDirectory.file("data/hebrew-core-300.json"))
            palette.set(rootProject.layout.projectDirectory.file("design/card-style.json"))
            outputDirectory.set(layout.buildDirectory.dir("generated/catalog/${variant.name}"))
        }

        variant.sources.assets?.addGeneratedSourceDirectory(assets, PackageCatalog::outputDirectory)

        variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.configureTestTask { test ->
            val catalogDirectory = assets.flatMap(PackageCatalog::outputDirectory)
            test.inputs.dir(catalogDirectory)
            test.systemProperty("catalogAssetsDir", catalogDirectory.get().asFile.absolutePath)
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    testImplementation("junit:junit:4.13.2")
}
