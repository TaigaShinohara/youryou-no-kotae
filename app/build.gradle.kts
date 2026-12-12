import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Persistent signing key in the project's .local/ (never the default debug
// keystore, which is regenerated when the build machine is replaced).
val signingPropsFile = rootProject.file(".local/signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}
val hasPersistentSigning = signingPropsFile.exists() &&
    rootProject.file(".local/youryounokotae.keystore").exists()

// Fail fast when the persistent key is missing (same rule as tenki-no-kotae):
// quietly falling back to the default debug key signs with a key that is
// regenerated per machine, breaking updates and wiping data on reinstall.
if (!hasPersistentSigning) {
    throw GradleException(
        "Refusing to build: .local/signing.properties and/or " +
            ".local/youryounokotae.keystore not found. Building without the " +
            "project's persistent signing key is forbidden."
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
        versionCode = 18
        versionName = "0.18.0"
    }

    signingConfigs {
        create("persistent") {
            storeFile = rootProject.file(".local/youryounokotae.keystore")
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("persistent") }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("persistent")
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
    // (Navigation Bar, Bottom Sheet, chips, Material buttons/cards)
    // and DynamicColors for Material You on API 31+.
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
