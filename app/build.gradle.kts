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
        versionCode = 1
        versionName = "0.1.0"

        // The text reader brings native code. Only the phones and the emulator of this project need it,
        // and leaving out the other kinds keeps the app small.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        getByName("main") {
            // Gama-chan's clips, straight from where the scripts in art/mascot put them.
            assets.directories.add("../art/mascot/export")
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

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
