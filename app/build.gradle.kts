import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// A v1.4.0 tag builds version 1.4.0. Every other build is a test build called 0.1.<run number>.
val releaseTag = System.getenv("GITHUB_REF_NAME")
    ?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" && it.startsWith("v") }

// The signing key lives in GitHub Actions secrets. Without it, builds use this computer's own debug key.
val purrlookKeystore = System.getenv("PURRLOOK_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.thangkieu.purrlook"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.thangkieu.purrlook"
        minSdk = 28
        targetSdk = 35
        // The run number of the Build workflow, so it goes up with every build, tagged or not.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = releaseTag?.removePrefix("v") ?: ("0.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0"))
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // One key for test and release builds, so each new build installs over the last one.
    signingConfigs {
        if (purrlookKeystore != null) {
            create("purrlook") {
                storeFile = file(purrlookKeystore)
                storePassword = System.getenv("PURRLOOK_KEYSTORE_PASSWORD")
                keyAlias = "purrlook"
                keyPassword = System.getenv("PURRLOOK_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        val signing = signingConfigs.findByName("purrlook") ?: signingConfigs.getByName("debug")
        debug {
            signingConfig = signing
        }
        release {
            isMinifyEnabled = false
            signingConfig = signing
        }
    }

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

    testImplementation(libs.junit)
    testImplementation(libs.icu4j)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose UI tests on the emulator (the bottom sheet swipe test). The test screen comes with debug builds only.
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
