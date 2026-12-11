import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Release signing lives outside the repository (the key must never be committed). Default location
// on the build server; another path can be given in ODYSSEY_SIGNING_PROPERTIES. Without the file the
// release APK is built unsigned (Android refuses to install it).
val signingPropertiesFile = providers.environmentVariable("ODYSSEY_SIGNING_PROPERTIES")
    .map { file(it) }
    .orElse(provider { file("${System.getProperty("user.home")}/.config/fitness-release/signing.properties") })
    .get()
val releaseSigning: Properties? = signingPropertiesFile.takeIf { it.isFile }?.let { f ->
    Properties().apply { f.inputStream().use(::load) }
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

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // The Android emulator reaches the host machine at 10.0.2.2; on the Windows laptop an
            // SSH tunnel (ssh -L 8081:localhost:8081 <server>) forwards that to the backend.
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8081\"")
        }
        release {
            // The public API through Tailscale Funnel (ops/README.md), the same one the iOS build uses.
            buildConfigField("String", "API_BASE_URL", "\"https://fitness.tail622837.ts.net\"")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
}
