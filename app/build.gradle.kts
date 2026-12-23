import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localKeystorePropsFile = rootProject.file(".local-keystore/keystore.properties")
val localKeystoreProps = Properties().apply {
    if (localKeystorePropsFile.exists()) {
        localKeystorePropsFile.inputStream().use { load(it) }
    }
}

val signingStoreFilePath: String? =
    System.getenv("SIGNING_STORE_FILE")?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val signingStorePassword: String? =
    System.getenv("SIGNING_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val signingKeyAlias: String? =
    System.getenv("SIGNING_KEY_ALIAS")?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val signingKeyPassword: String? =
    System.getenv("SIGNING_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: localKeystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }

val resolvedKeystoreFile = signingStoreFilePath?.let { path ->
    val raw = File(path)
    if (raw.isAbsolute) raw else rootProject.file(path)
}
val hasReleaseSigning = resolvedKeystoreFile != null &&
    resolvedKeystoreFile.exists() &&
    !signingStorePassword.isNullOrBlank() &&
    !signingKeyAlias.isNullOrBlank() &&
    !signingKeyPassword.isNullOrBlank()

android {
    namespace = "dev.lexix.multigridplay"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.lexix.multigridplay"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedKeystoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            vcsInfo {
                include = false
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.window:window:1.3.0")

    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-transformer:$media3Version")
    implementation("androidx.media3:media3-effect:$media3Version")

    testImplementation("junit:junit:4.13.2")
}
