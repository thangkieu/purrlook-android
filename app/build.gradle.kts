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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Both builds get this computer's debug key. GitHub Actions signs the ones it publishes with the
    // Purrlook key afterwards (scripts/sign-apk.sh), because Gradle can't sign with a changed key.
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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

/**
 * Lists the pet pictures, pet_<species>_<age>_<picture>.webp, as Kotlin code for PetArt. An age counts as drawn once
 * its files are there. The build stops if one lacks a picture that another age has.
 */
@CacheableTask
abstract class PetPicturesTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val pictures: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val out: DirectoryProperty

    @TaskAction
    fun write() {
        val name = Regex("pet_([a-z]+_(?:baby|young|adult))_([a-z0-9_]+)\\.webp")
        val ages = pictures.files.mapNotNull { name.matchEntire(it.name)?.destructured }
            .groupBy({ (age) -> age }, { (_, picture) -> picture }).toSortedMap()
        val whole = ages.values.flatten().toSortedSet()
        val missing = ages.flatMap { (age, has) -> (whole - has.toSet()).map { "pet_${age}_$it.webp" } }
        if (missing.isNotEmpty()) throw GradleException("Pet pictures missing from drawable-nodpi: ${missing.joinToString()}")
        val code = buildString {
            appendLine("package com.thangkieu.purrlook.widgets\n\nimport com.thangkieu.purrlook.R\n")
            appendLine("/** Every pet picture, by species and age, then by name. Made by the build from the files. */")
            appendLine("internal object PetPictures {\n    val all: Map<String, Map<String, Int>> = mapOf(")
            ages.keys.forEach { appendLine("        \"$it\" to $it(),") }
            appendLine("    )")
            // A function for each age, since Java limits how long one can be.
            ages.forEach { (age, has) ->
                appendLine("\n    private fun $age() = mapOf(")
                has.sorted().forEach { appendLine("        \"$it\" to R.drawable.pet_${age}_$it,") }
                appendLine("    )")
            }
            appendLine("}")
        }
        out.file("com/thangkieu/purrlook/widgets/PetPictures.kt").get().asFile.apply { parentFile.mkdirs() }.writeText(code)
    }
}

val petPictures = tasks.register<PetPicturesTask>("petPictures") {
    pictures.from(fileTree("src/main/res/drawable-nodpi") { include("pet_*.webp") })
}

androidComponents {
    onVariants { it.sources.java?.addGeneratedSourceDirectory(petPictures, PetPicturesTask::out) }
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

    testImplementation(libs.junit)
    testImplementation(libs.icu4j)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose UI tests on the emulator (the bottom sheet swipe test). The test screen comes with debug builds only.
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
