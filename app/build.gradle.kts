plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.christmasdream.launcher"
 compileSdk = 35
 defaultConfig { applicationId = "com.christmasdream.launcher.fresh"; minSdk = 28; targetSdk = 28; versionCode = 1; versionName = "1.0.0" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies {
 implementation("androidx.media3:media3-exoplayer:1.5.1")
 implementation("androidx.media3:media3-ui:1.5.1")
}
