import groovy.json.JsonOutput
import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.wateen.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.wateen.app"
        minSdk = 29
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1"
    }
    // The key is never in the repository: CI and local builds get its place and password from outside.
    val keyFile = System.getenv("WATEEN_KEY_FILE")
    signingConfigs {
        if (keyFile != null) create("wateen") { storeFile = file(keyFile); storePassword = System.getenv("WATEEN_KEY_PASSWORD"); keyAlias = "wateen"; keyPassword = storePassword }
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("wateen") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "2g"
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            System.getenv("ROBOLECTRIC_REPO")?.let { url -> it.systemProperty("robolectric.dependency.repo.url", url) }
        }
    }
}

/** Words and fonts come from the iPhone app's own files, so the two can't drift apart. */
abstract class SharedAssets : DefaultTask() {
    @get:InputDirectory abstract val ios: DirectoryProperty
    @get:InputFile abstract val ownWords: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        val dir = out.get().asFile.apply { mkdirs() }
        val arabic = sortedMapOf<String, String>()
        for (name in listOf("Extra", "Localizable")) {
            val strings = (JsonSlurper().parse(ios.file("$name.xcstrings").get().asFile) as Map<*, *>)["strings"] as Map<*, *>
            for ((key, entry) in strings) {
                val ar = ((entry as Map<*, *>)["localizations"] as? Map<*, *>)?.get("ar") as? Map<*, *>
                ((ar?.get("stringUnit") as? Map<*, *>)?.get("value") as? String)?.let { arabic[key as String] = it }
            }
        }
        // Sentences only Android needs.
        for ((key, value) in JsonSlurper().parse(ownWords.get().asFile) as Map<*, *>) check(arabic.put(key as String, value as String) == null) { "The iPhone already has: $key" }
        dir.resolve("ar.json").writeText(JsonOutput.toJson(arabic))
        ios.dir("Fonts").get().asFile.listFiles()!!.forEach { it.copyTo(dir.resolve("fonts/${it.name}"), overwrite = true) }
        ios.dir("Assets.xcassets/BandRender.imageset").get().asFile.listFiles { f -> f.extension == "png" }!!.single().copyTo(dir.resolve("band.png"), overwrite = true)
        ios.dir("Pairing").get().asFile.listFiles()!!.forEach { it.copyTo(dir.resolve("pairing/${it.name}"), overwrite = true) }
    }
}
val sharedAssets = tasks.register<SharedAssets>("sharedAssets") {
    ios.set(layout.projectDirectory.dir("../../Wateen/Resources")); ownWords.set(layout.projectDirectory.file("src/main/words-ar.json"))
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(sharedAssets, SharedAssets::out) }

dependencies {
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
