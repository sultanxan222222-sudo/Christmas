plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.christmasdream.launcher"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.sultanxan.christmasdream"
        minSdk = 23
        targetSdk = 28
        versionCode = 17
        versionName = "1.6.1"
    }
    flavorDimensions += "device"
    productFlavors {
        create("phone") {
            dimension = "device"
        }
        create("tv") {
            dimension = "device"
            applicationIdSuffix = ".tv"
            versionCode = (System.getenv("TV_VERSION_CODE")?.toIntOrNull() ?: 100020)
            versionName = "1.6.3"
            versionNameSuffix = "-tv"
            minSdk = 26
        }
    }
    signingConfigs {
        create("stableUpdate") {
            storeFile = file(System.getenv("TV_RELEASE_KEYSTORE_PATH") ?: "missing-tv-release-key.jks")
            storePassword = System.getenv("TV_RELEASE_STORE_PASSWORD") ?: ""
            keyAlias = System.getenv("TV_RELEASE_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("TV_RELEASE_KEY_PASSWORD") ?: ""
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("stableUpdate") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
}
