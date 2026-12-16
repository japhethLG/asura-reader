import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

// versionCode = the commit count (-PversionCode=N: a test build of another version, e.g. an older
// one to test an OTA update with).
val commits = providers.gradleProperty("versionCode").map { it.toInt() }.orNull ?: runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(1).coerceAtLeast(1)

val keystoreProps = Properties().apply {
    rootProject.file("signing/keystore.properties")
        .takeIf { it.exists() }
        ?.inputStream()
        ?.use { load(it) }
}

android {
    namespace = "app.asura.reader"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.asura.reader"
        minSdk = 28
        targetSdk = 36
        versionCode = commits
        versionName = "0.$commits"

        // Single-APK GitHub/OTA distribution: omit x86/x86_64 so bundled ML Kit stays lean.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        create("release") {
            val file = keystoreProps.getProperty("storeFile")?.let { rootProject.file(it) }
            if (file != null && file.exists()) {
                storeFile = file
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            val releaseKey = signingConfigs.getByName("release").storeFile
            signingConfig = if (releaseKey != null && releaseKey.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
        // Compress native .so and .dex inside the standalone OTA APK (extracted on install).
        jniLibs {
            useLegacyPackaging = true
        }
        dex {
            useLegacyPackaging = true
        }
    }

    androidResources {
        // MediaPipe FaceLandmarker memory-maps .task assets via AssetFileDescriptor.
        noCompress += "task"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")

    implementation("androidx.compose.ui:ui:1.11.2")
    implementation("androidx.compose.ui:ui-graphics:1.11.2")
    implementation("androidx.compose.foundation:foundation:1.11.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mediapipe:tasks-vision:1.4.0")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")

    testImplementation("junit:junit:4.13.2")
}

tasks.register("copyApk") {
    val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val out = rootDir.resolve("AsuraReader.apk")
    doLast {
        apk.get().asFile.copyTo(out, overwrite = true)
    }
}

afterEvaluate {
    tasks.named("assembleRelease") {
        finalizedBy("copyApk")
    }
}
