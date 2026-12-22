import groovy.json.JsonOutput
import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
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
        dir.resolve("ar.json").writeText(JsonOutput.toJson(arabic))
        ios.dir("Fonts").get().asFile.listFiles()!!.forEach { it.copyTo(dir.resolve("fonts/${it.name}"), overwrite = true) }
    }
}
val sharedAssets = tasks.register<SharedAssets>("sharedAssets") { ios.set(layout.projectDirectory.dir("../../Wateen/Resources")) }
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(sharedAssets, SharedAssets::out) }

dependencies {
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
