plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = System.getenv("BUILD_NUMBER")?.toInt() ?: 1
val repo = System.getenv("GITHUB_REPOSITORY") ?: "ahmedrafed99/pocketune"
val keystore = System.getenv("KEYSTORE_FILE")

android {
    namespace = "app.pocketune"
    compileSdk = 35

    defaultConfig {
        applicationId = namespace
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.$buildNumber"
        buildConfigField("String", "REPO", "\"$repo\"")
        manifestPlaceholders["appName"] = "Pocketune"
        // Phones are arm64; the emulator test passes -Pabi=x86_64.
        ndk { abiFilters += (project.findProperty("abi") as String?) ?: "arm64-v8a" }
    }

    // The same key must sign every version, or Android refuses to update in place.
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storeType = "pkcs12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "pocketune"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        // For development (tools/dev.py): installs beside the real app, leaving its songs alone.
        debug {
            applicationIdSuffix = ".dev"
            manifestPlaceholders["appName"] = "Pocketune Dev"
        }
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs["debug"]
            isMinifyEnabled = true // drops unused code, which makes the app smaller
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { buildConfig = true }
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // Android's is a stub in unit tests
}
