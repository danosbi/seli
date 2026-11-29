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

    androidResources {
        // Identifiants de polices inhabituels : le moteur de cadrans de Wear OS garde les polices des
        // complications par identifiant de ressource, tous paquets confondus (essayé au J3 : la police
        // 0x7f020001 de Bogolan remplaçait celle de Seli). Voir stable-ids.txt.
        additionalParameters += listOf("--stable-ids", file("stable-ids.txt").absolutePath)
    }

    buildTypes {
        release {
            // Pas de code : R8 retire les classes R → aucun .dex (exigé par Play pour un cadran WFF).
            isMinifyEnabled = true
            isShrinkResources = false
        }
    }
}
