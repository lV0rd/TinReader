import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Release signing. The key never goes in the repository: it comes from environment variables
// (GitHub Actions secrets) or from a keystore.properties file on your own computer (git-ignored).
val keyProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(env: String, prop: String): String? = System.getenv(env) ?: keyProps.getProperty(prop)
val releaseStore: String? = secret("TINREADER_KEYSTORE", "storeFile")

android {
    namespace = "io.github.lv0rd.tinreader"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.lv0rd.tinreader"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "1.1.0"
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    // Release signing. The key never goes in the repository: it comes from environment variables
    // (GitHub Actions secrets) or from a keystore.properties file on your own computer (git-ignored).

    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = secret("TINREADER_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = secret("TINREADER_KEY_ALIAS", "keyAlias") ?: "tinreader"
                keyPassword = secret("TINREADER_KEY_PASSWORD", "keyPassword") ?: storePassword
            }
        }
    }

    // Lists English and French so Android offers a per-app language (Settings → Apps → TinReader → Language).
    androidResources {
        generateLocaleConfig = true
    }

    buildTypes {
        debug {
            // Test builds install next to the real app instead of replacing it.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=org.readium.r2.shared.ExperimentalReadiumApi")
    }

    buildFeatures {
        compose = true
    }

    lint {
        // This lifecycle check crashes lint with Kotlin 2.0 (a known lint bug); TinReader doesn't use LiveData.
        disable += "NullSafeMutableLiveData"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    // Readium: the open-source reading engine (EPUB, PDF, highlights, TTS, ...)
    val readium = "3.1.2"
    implementation("org.readium.kotlin-toolkit:readium-shared:$readium")
    implementation("org.readium.kotlin-toolkit:readium-streamer:$readium")
    implementation("org.readium.kotlin-toolkit:readium-navigator:$readium")
    implementation("org.readium.kotlin-toolkit:readium-adapter-pdfium-document:$readium")
    implementation("org.readium.kotlin-toolkit:readium-adapter-pdfium-navigator:$readium")
    // The PDF view Readium already ships, needed directly to draw highlights on it.
    implementation("com.github.marain87:AndroidPdfViewer:3.2.8")
    implementation("com.github.marain87:PdfiumAndroid:1.9.8")
    implementation("org.readium.kotlin-toolkit:readium-navigator-media-tts:$readium")
    // Read-aloud controls on the lock screen and in notifications
    implementation("androidx.media3:media3-session:1.7.1")

    // Comics in RAR archives (.cbr), and the network for sync and catalogs
    implementation("com.github.junrar:junrar:7.5.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // UI
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("sh.calvin.reorderable:reorderable:2.4.3")

    // Storage
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}
