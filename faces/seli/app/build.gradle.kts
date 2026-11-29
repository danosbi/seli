plugins {
    id("com.android.application")
}

// Cadran Watch Face Format v1 : aucune ligne de code (hasCode="false"). Identifiant définitif une fois publié.
android {
    namespace = "tech.bagaly.watchface.seli"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "tech.bagaly.watchface.seli"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            // Pas de code : R8 retire les classes R → aucun .dex (exigé par Play pour un cadran WFF).
            isMinifyEnabled = true
            isShrinkResources = false
        }
    }
}
