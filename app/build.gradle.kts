import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Persistent signing key in the project's .local/ (never committed).
// When both the keystore and signing.properties are present, debug and
// release keep using that key, so updates stay on the same signature.
// When either file is absent (tests, CI, a fresh checkout), fall back
// to Android's default debug keystore. Do not create a keystore here.
val signingPropsFile = rootProject.file(".local/signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}
val hasPersistentSigning = signingPropsFile.exists() &&
    rootProject.file(".local/youryounokotae.keystore").exists()

if (!hasPersistentSigning) {
    logger.warn(
        "Project keystore not found (.local/signing.properties and " +
            ".local/youryounokotae.keystore). Using the default debug " +
            "signing key so tests and CI can build. Place the project " +
            "keystore back to keep the usual signature."
    )
}

android {
    namespace = "com.taigashinohara.youryounokotae"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.taigashinohara.youryounokotae"
        minSdk = 30
        targetSdk = 35
        versionCode = 27
        versionName = "0.24.0"
    }

    signingConfigs {
        if (hasPersistentSigning) {
            create("persistent") {
                storeFile = rootProject.file(".local/youryounokotae.keystore")
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasPersistentSigning) {
                signingConfigs.getByName("persistent")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    // Material Components for Android (Views): real M3 components
    // (Navigation Bar, Bottom Sheet, Material buttons).
    implementation("com.google.android.material:material:1.12.0")
    // Already pulled in by Material; named here because the first-run
    // pages use it directly.
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
