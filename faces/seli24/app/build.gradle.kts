import java.util.Properties

/** Version publiée, commune à l'appli et au cadran (à changer dans les deux build.gradle.kts). */
val SELI_VERSION = "1.2.0"

plugins {
    id("com.android.application")
}

// Signature de publication : clé d'envoi propre à Seli, hors du dépôt (docs/publication.md, section 6). Le fichier
// ~/.seli/signing.properties (storeFile, storePassword, keyAlias, keyPassword) est créé par
// tools/publication/creer_cle.sh ; sans lui, les bundles sortent non signés. SELI_SIGNING : autre fichier (essais).
val signingFile = file(System.getenv("SELI_SIGNING") ?: "${System.getProperty("user.home")}/.seli/signing.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

// Cadran Watch Face Format v1 : aucune ligne de code (hasCode="false"). Identifiant définitif une fois publié.
android {
    namespace = "tech.bagaly.watchface.seli24"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "tech.bagaly.watchface.seli24"
        minSdk = 33
        targetSdk = 35
        // Version (règle du 01/12/2026, docs/publication.md) : MAJEUR.MINEUR.CORRECTIF, la même pour l'appli et le
        // cadran ; versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF (1.0.0 → 10000, 1.1.0 → 10100).
        versionName = SELI_VERSION
        versionCode = SELI_VERSION.split(".").map(String::toInt).let { (a, b, c) -> a * 10_000 + b * 100 + c }
    }

    androidResources {
        // Identifiants de polices inhabituels : le moteur de cadrans de Wear OS garde les polices des
        // complications par identifiant de ressource, tous paquets confondus (essayé au J3 : la police
        // 0x7f020001 de Bogolan remplaçait celle de Seli). Voir stable-ids.txt.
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
