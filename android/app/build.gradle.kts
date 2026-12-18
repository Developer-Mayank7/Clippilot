plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.clippilot"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.clippilot"
        minSdk = 29          // Android 10, what the Galaxy M12 shipped with
        targetSdk = 34
        versionCode = 4
        versionName = "4.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.webkit:webkit:1.11.0")
}
