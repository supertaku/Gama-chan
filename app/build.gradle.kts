import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.supertaku.gamachan"
    compileSdk = 37

    defaultConfig {
        // Changing this after real use makes Android treat it as a new app with no data.
        applicationId = "com.supertaku.gamachan"
        minSdk = 29
        targetSdk = 36
        versionCode = 10
        versionName = "0.8.0"

        // The text reader brings native code. Only the phones and the emulator of this project need it,
        // and leaving out the other kinds keeps the app small.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    // The key that signs the app stays on the owner's computer. Without it, a release is built unsigned.
    val keyFile = rootProject.file("keystore.properties")
    if (keyFile.exists()) {
        val key = Properties().apply { keyFile.inputStream().use(::load) }
        val owner = signingConfigs.create("owner") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = owner
    }

    buildTypes {
        release {
            // Leaves out all code and pictures that nothing uses, most of it from the libraries, and makes the
            // rest quicker.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
        }
    }

    androidResources {
        // The app is in English. The libraries bring some eighty more languages.
        localeFilters += "en"
        // The drawings of the sound library, which the app has its own for.
        ignoreAssetsPatterns += "!<dir>icons"
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        getByName("main") {
            // Gama-chan's clips, straight from where the scripts in art/mascot put them.
            assets.directories.add("../art/mascot/export")
            // The pictures of the bank cards and of his ID, in the same way from art/cards.
            res.directories.add("../art/cards/export")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

/** Gama-chan's clips for the widget and the reminders, which Android can only take from the resources. */
abstract class MascotResources : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val clips: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        val folder = output.get().asFile
        folder.deleteRecursively()
        clips.forEach { it.copyTo(folder.resolve("drawable-nodpi/${it.name}")) }
    }
}

val mascotResources = tasks.register<MascotResources>("mascotResources") {
    listOf("idle", "bill_due", "payday").forEach { clip ->
        clips.from("../art/mascot/export/gama_${clip}_normal.webp", "../art/mascot/export/gama_${clip}_normal_still.webp")
    }
    // Beside what is missing in the typing bar.
    clips.from("../art/mascot/export/gama_careful_normal_still.webp")
}

androidComponents {
    onVariants { it.sources.res?.addGeneratedSourceDirectory(mascotResources, MascotResources::output) }
}

// No phone uses the emulator's native code, so a release leaves it out.
androidComponents {
    onVariants(selector().withBuildType("release")) { it.packaging.jniLibs.excludes.add("lib/x86_64/**") }
}

// The database layout of every version is kept in the repo, so a later change can be migrated and tested.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":engine"))
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    // Reads receipts on the phone. AndroidManifest.xml takes out its internet permission and usage reports.
    implementation(libs.mlkit.text.recognition)
    // For its sounds alone, so nothing that it needs to draw its icons comes with it.
    implementation(libs.jiggicons) { isTransitive = false }

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
