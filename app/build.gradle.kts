import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.HexFormat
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
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.jancoo.hebrewlearning"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk.abiFilters.add("arm64-v8a")
    }

    sourceSets.named("main") { java.srcDir("../speech/src/main/java") }

    androidResources.noCompress.add("onnx")

    buildFeatures {
        compose = true
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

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
    abstract val difficulty: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val palette: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rootAssets: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun packageCatalog() {
        files.sync {
            from(vocabulary, palette, difficulty, rootAssets)
            into(outputDirectory)
        }
    }
}

// Only original, uncaptioned WebPs from saved records enter the offline app.
// Related words may point to the same file. Name it after the first stable ID.
abstract class PackageWordArt : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inventory: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val originals: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepareArt() {
        val root = originals.get().asFile.canonicalFile
        val target = outputDirectory.dir("drawable-nodpi").get().asFile
        target.deleteRecursively()
        check(target.mkdirs())
        val records = JsonSlurper().parse(inventory.get().asFile) as Map<*, *>
        // Existing owner artwork, approved reference images and text numerals take priority.
        val localOverrides = setOf(82, 96, 131, 148, 150, 163, 196, 215, 223, 241, 242, 243, 244, 245, 246, 247, 248, 249, 250, 251, 253, 290, 291, 295, 342, 343, 344, 345, 413, 414, 416, 422, 555, 630)
        val copied = mutableSetOf<File>()
        for (row in (records["words"] as List<*>).filterIsInstance<Map<*, *>>().sortedBy { it["id"].toString() }) {
            val id = row["id"].toString().removePrefix("he-")
            if (id.toInt() in localOverrides) continue
            val production = row["production"] as Map<*, *>
            if (production["status"] != "saved") continue
            val record = (production["assets"] as List<*>).single() as Map<*, *>
            val path = record["asset"].toString()
            if (!path.endsWith(".webp")) continue
            val file = root.resolve(path.removePrefix("design/illustrations/production/assets/")).canonicalFile
            check(file.startsWith(root) && file.isFile && file.length() > 12) { "Missing artwork: $path" }
            if (copied.add(file)) file.copyTo(target.resolve("heb_ready_$id.webp"))
        }
        logger.lifecycle("Packaged ${copied.size} distinct word illustrations")
    }
}

abstract class PackageSpeech @Inject constructor(
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val bundle: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val dependencyLock: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val notices: DirectoryProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @get:OutputDirectory
    abstract val libraries: DirectoryProperty

    @TaskAction
    fun packageSpeech() {
        val input = bundle.get()
        val lock = JsonSlurper().parse(dependencyLock.get().asFile) as Map<*, *>
        val zipformer = lock["zipformer"] as Map<*, *>
        val pinned = zipformer["files"] as Map<*, *>
        val weights = pinned.entries.associate { (filename, details) ->
            val metadata = details as Map<*, *>
            val path = "zipformer/$filename"
            val model = input.file("assets/models/$path").asFile
            val size = (metadata["size"] as Number).toLong()
            val hash = metadata["sha256"] as String
            val checksum = MessageDigest.getInstance("SHA-256")
            model.inputStream().buffered().use { stream ->
                val buffer = ByteArray(256 * 1024)
                var read = stream.read(buffer)
                while (read != -1) {
                    checksum.update(buffer, 0, read)
                    read = stream.read(buffer)
                }
            }
            check(model.length() == size && HexFormat.of().formatHex(checksum.digest()) == hash) {
                "Zipformer bundle file differs from the dependency lock: $path"
            }
            path to "$size,$hash"
        }
        val requiredLibraries = listOf("libheb_zipformer.so", "libsherpa-onnx-c-api.so", "libonnxruntime.so")
            .map { "arm64-v8a/$it" }
        requiredLibraries.forEach { name ->
            check(input.file("jni/$name").asFile.length() > 0) { "Missing native library: $name" }
        }
        files.sync {
            from(input.dir("jni")) { include(requiredLibraries) }
            into(libraries)
        }
        files.sync {
            from(input.dir("assets")) { include(weights.keys.map { "models/$it" }) }
            from(notices) {
                include("apache-2.0.txt", "cc-by-4.0.txt", "onnxruntime-license.txt",
                    "onnxruntime-notices.txt", "sherpa-onnx-Apache-2.0.txt")
                into("notices")
            }
            into(assets)
        }
        val output = assets.get()
        output.file("models/manifest.properties").asFile.writeText(buildString {
            appendLine("zipformer.configuration=ivrit.ai Zipformer2 66M INT8")
            appendLine("zipformer.bytes=${weights.values.sumOf { it.substringBefore(',').toLong() }}")
            weights.forEach { (name, spec) -> appendLine("$name=$spec") }
        })
        val attribution = notices.file("ATTRIBUTION.txt").get().asFile.readText()
        output.file("notices/ATTRIBUTION.txt").asFile.writeText(attribution.substring(attribution.indexOf("Zipformer2 66M")))
    }
}

val diagnosticSpeech = rootProject.layout.projectDirectory.dir("diagnostics/embedded-speech")
val speechBundle = layout.dir(providers.gradleProperty("hebModelBundle").map { rootProject.file(it) })
    .orElse(rootProject.layout.buildDirectory.dir("heb-speech/zipformer"))

androidComponents {
    onVariants { variant ->
        val assets = tasks.register<PackageCatalog>(
            "package${variant.name.replaceFirstChar(Char::uppercaseChar)}Catalog",
        ) {
            vocabulary.set(rootProject.layout.projectDirectory.file("data/hebrew-core-500.json"))
            difficulty.set(rootProject.layout.projectDirectory.file("data/hebrew-word-difficulty-500.json"))
            palette.set(rootProject.layout.projectDirectory.file("design/card-style.json"))
            rootAssets.from(
                rootProject.layout.projectDirectory.file("data/linguistic-draft/hebrew-core-root-expanded.json"),
                rootProject.layout.projectDirectory.file("data/linguistic-draft/hebrew-root-difficulty-676.json"),
                rootProject.layout.projectDirectory.file("data/linguistic-draft/hebrew-root-cards.json"),
                rootProject.layout.projectDirectory.file("data/hebrew-recognition-bank-680.json"),
            )
            outputDirectory.set(layout.buildDirectory.dir("generated/catalog/${variant.name}"))
        }

        variant.sources.assets?.addGeneratedSourceDirectory(assets, PackageCatalog::outputDirectory)

        val wordArt = tasks.register<PackageWordArt>("package${variant.name.replaceFirstChar(Char::uppercaseChar)}WordArt") {
            inventory.set(rootProject.layout.projectDirectory.file("design/illustrations/inventory.json"))
            originals.set(rootProject.layout.projectDirectory.dir("design/illustrations/production/assets"))
            outputDirectory.set(layout.buildDirectory.dir("generated/wordArt/${variant.name}"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(wordArt, PackageWordArt::outputDirectory)

        val speech = tasks.register<PackageSpeech>(
            "package${variant.name.replaceFirstChar(Char::uppercaseChar)}Speech",
        ) {
            bundle.set(speechBundle)
            dependencyLock.set(diagnosticSpeech.file("tools/dependencies.json"))
            notices.set(diagnosticSpeech.dir("src/main/assets/notices"))
            this.assets.set(layout.buildDirectory.dir("generated/speech/${variant.name}/assets"))
            libraries.set(layout.buildDirectory.dir("generated/speech/${variant.name}/jni"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(speech, PackageSpeech::assets)
        variant.sources.jniLibs?.addGeneratedSourceDirectory(speech, PackageSpeech::libraries)

        variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.configureTestTask { test ->
            val catalogDirectory = assets.flatMap(PackageCatalog::outputDirectory)
            val speechFixtures = diagnosticSpeech.dir("src/main/assets/self-test")
            test.inputs.dir(catalogDirectory)
            test.inputs.dir(speechFixtures)
            test.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
            test.systemProperty("speechFixturesDir", speechFixtures.asFile.absolutePath)
            test.systemProperty("catalogAssetsDir", catalogDirectory.get().asFile.absolutePath)
            val expandedVocabulary = rootProject.layout.projectDirectory.file("data/hebrew-core-500.json")
            test.inputs.file(expandedVocabulary)
            test.systemProperty("expandedVocabularyFile", expandedVocabulary.asFile.absolutePath)
            val legacyVocabulary = rootProject.layout.projectDirectory.file("data/hebrew-core-300.json")
            test.inputs.file(legacyVocabulary)
            test.systemProperty("legacyVocabularyFile", legacyVocabulary.asFile.absolutePath)
            val rootBankFixtureDir = rootProject.layout.projectDirectory.dir("data")
            test.inputs.files(
                rootBankFixtureDir.file("hebrew-recognition-bank-680.json").asFile,
                rootBankFixtureDir.file("hebrew-recognition-bank-500.json").asFile,
                rootBankFixtureDir.file("linguistic-draft/hebrew-core-root-expanded.json").asFile,
                rootBankFixtureDir.file("linguistic-draft/hebrew-root-difficulty-676.json").asFile,
            )
            test.systemProperty("rootBankFixtureDir", rootBankFixtureDir.asFile.absolutePath)
            test.testLogging {
                events("failed", "skipped")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                showCauses = true
                showStackTraces = true
            }
            test.systemProperty("referenceScreensDir", layout.buildDirectory.dir("reports/reference-screens").get().asFile.absolutePath)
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
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
