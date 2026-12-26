import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// A v1.4.0 tag builds version 1.4.0. Every other build is a test build called "build <run number>", the name it
// has on the Releases page, so it never looks older than a release.
val releaseTag = System.getenv("GITHUB_REF_NAME")
    ?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" && it.startsWith("v") }

// -PshrunkTests builds the on-device tests against the shrunk release build instead of the debug one.
val shrunkTests = providers.gradleProperty("shrunkTests").isPresent

android {
    namespace = "com.thangkieu.purrlook"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.thangkieu.purrlook"
        minSdk = 28
        targetSdk = 35
        // The run number of the Build workflow, so it goes up with every build, tagged or not.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = releaseTag?.removePrefix("v") ?: "build $versionCode"
        testInstrumentationRunner = "com.thangkieu.purrlook.OfflineTestRunner"
    }

    // Both builds get this computer's debug key. GitHub Actions signs the ones it publishes with the
    // Purrlook key afterwards (scripts/sign-apk.sh), because Gradle can't sign with a changed key.
    buildTypes {
        release {
            // Leaves out the library code and resources the app never uses. That is most of the APK.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (shrunkTests) {
                proguardFile("proguard-shrunk-app.pro")
                testProguardFile("proguard-shrunk-tests.pro")
            }
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    if (shrunkTests) testBuildType = "release"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.glance.appwidget)
    implementation(libs.datastore)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    // Google sign-in for the Drive backup. The Drive calls themselves are plain HTTPS.
    implementation(libs.play.services.auth)
    // Turns a picked cover video into a small silent copy. Playing it uses Android's own player.
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)

    testImplementation(libs.junit)
    testImplementation(libs.icu4j)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose UI tests on the emulator (the bottom sheet swipe test). The test screen comes with debug builds only.
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
