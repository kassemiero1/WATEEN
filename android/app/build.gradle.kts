import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The iPhone app's string catalog and food library go into the APK as they
// are, so both apps show the same text and foods.
val sharedAssets = layout.buildDirectory.dir("generated/wateen-assets")
val copySharedAssets = tasks.register<Copy>("copySharedAssets") {
    from(rootProject.file("../Wateen/Resources/Localizable.xcstrings"))
    from(rootProject.file("../Packages/WateenCore/Sources/WateenCore/Nutrition/FoodLibraryData.swift")) {
        rename { "FoodLibraryData.txt" }
    }
    into(sharedAssets)
}
tasks.named("preBuild") { dependsOn(copySharedAssets) }

// CI passes the run number so every build installs over the last one.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.wateen.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wateen.app"
        minSdk = 33 // Android 13+; the Galaxy S23/S24/S25 all run 14 or newer
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }

    signingConfigs {
        // One fixed test key, so new builds update the installed app instead
        // of asking to uninstall it. Personal test builds only.
        create("wateen") {
            storeFile = rootProject.file("signing/wateen-test.jks")
            storePassword = "wateen-test"
            keyAlias = "wateen"
            keyPassword = "wateen-test"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("wateen")
        }
        debug {
            signingConfig = signingConfigs.getByName("wateen")
        }
    }

    sourceSets["main"].assets.srcDir(sharedAssets)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Screenshot tests render the real resources (strings, font, colors).
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Screenshots go to app/build/screens (see ScreensTest).
tasks.withType<Test>().configureEach {
    systemProperty("roborazzi.test.record", "true")
    maxHeapSize = "4g"
    forkEvery = 1
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.04.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")
    // Barcode scanner in the Add food sheet (on-device, no Google account).
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.health.connect:connect-client:1.1.0-rc01")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
