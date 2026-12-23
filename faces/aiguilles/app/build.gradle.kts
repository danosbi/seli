import java.util.Properties

// Numéro de version : +1 à chaque envoi, commun aux trois paliers.
val baseVersionCode = 1

plugins {
    id("com.android.application")
}

// Clé d'envoi hors du dépôt : ~/.seli/signing-aiguilles.properties (storeFile, storePassword, keyAlias, keyPassword). Sans ce
// fichier, les bundles sortent non signés.
val signingFile = file("${System.getProperty("user.home")}/.seli/signing-aiguilles.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "tech.bagaly.watchface.aiguilles"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "tech.bagaly.watchface.aiguilles"
        minSdk = 33
        targetSdk = 35
        versionCode = baseVersionCode
        versionName = "1.0"
    }

    flavorDimensions += "wff"
    productFlavors {
        create("format1") {
            dimension = "wff"
            minSdk = 33
            versionCode = 10000 + baseVersionCode
            versionNameSuffix = "-wff1"
            manifestPlaceholders["wffVersion"] = "1"
        }
        create("format2") {
            dimension = "wff"
            minSdk = 34
            versionCode = 20000 + baseVersionCode
            versionNameSuffix = "-wff2"
            manifestPlaceholders["wffVersion"] = "2"
        }
        create("format4") {
            dimension = "wff"
            minSdk = 36
            targetSdk = 36
            versionCode = 40000 + baseVersionCode
            versionNameSuffix = "-wff4"
            manifestPlaceholders["wffVersion"] = "4"
        }
    }

    androidResources {
        // Identifiants de polices fixes et propres à ce cadran (voir faces/seli/app/build.gradle.kts).
        additionalParameters += listOf("--stable-ids", file("stable-ids.txt").absolutePath)
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // Pas de code : R8 retire les classes R → aucun .dex (exigé par Play pour un cadran WFF).
            isMinifyEnabled = true
            isShrinkResources = false
        }
    }
}
