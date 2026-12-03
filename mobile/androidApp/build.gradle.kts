plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.odyssey.fitnessapp.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.odyssey.fitnessapp"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // The Android emulator reaches the host machine at 10.0.2.2; on the Windows laptop an
            // SSH tunnel (ssh -L 8081:localhost:8081 <server>) forwards that to the backend.
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8081\"")
        }
        release {
            // Set once the API is served over HTTPS through Caddy (spec, section 8).
            buildConfigField("String", "API_BASE_URL", "\"https://api.invalid\"")
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
}
