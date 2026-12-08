import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}
val hasReleaseKeystore = keystorePropertiesFile.exists()

android {
    namespace = "com.example.hellocompose"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.hellocompose"
        minSdk = 24
        targetSdk = 35
        versionCode = 37
        versionName = "3.25-drug"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Встроенный Python (Chaquopy): только 64-битные ABI.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Свой keystore, если рядом с проектом есть keystore.properties.
            // Файл и пароли не коммитятся. Без него — debug-подпись для локальных сборок.
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/AL2.0",
            "META-INF/LGPL2.1",
            "META-INF/DEPENDENCIES",
            "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        )
    }
}

chaquopy {
    defaultConfig {
        // buildPython должен совпадать по major.minor (на машине сборки Python 3.14).
        version = "3.14"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Settings storage
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // SAF access to user files
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Background agent runs by schedule
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Home-screen widget (Compose for AppWidgets)
    implementation("androidx.glance:glance-appwidget:1.1.1")

    // HTTP client for the AI API
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Text extraction for fetch_url
    implementation("org.jsoup:jsoup:1.18.3")
    // PDF text extraction for attached documents
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Markdown rendering in chat bubbles
    implementation("io.noties.markwon:core:4.6.2")
    implementation("io.noties.markwon:ext-tables:4.6.2")
    implementation("io.noties.markwon:ext-strikethrough:4.6.2")

    // Offline speech recognition / wake word
    implementation("com.alphacephei:vosk-android:0.3.47")
    // 7z support for the full Russian model
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.10")

    // SSH servers: pure-Java client with modern algorithms.
    // BouncyCastle (already used by PDFBox) enables curve25519 kex and ed25519 keys.
    implementation("com.github.mwiede:jsch:0.2.26")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.72")

    // Logging
    implementation("com.jakewharton.timber:timber:5.0.1")

    // Debug-only tooling
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // JVM unit tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // Real org.json for JVM tests (the android.jar stub returns null)
    testImplementation("org.json:json:20240303")
    // In-process SSH server for SshClient integration tests
    testImplementation("org.apache.sshd:sshd-core:2.20.1")
    testImplementation("org.apache.sshd:sshd-sftp:2.20.1")
    testImplementation("org.slf4j:slf4j-nop:2.0.13")

    // Instrumented (on-device) tests
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
