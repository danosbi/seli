import java.util.Properties

/** Version publiée, commune à l'appli et au cadran (à changer dans les deux build.gradle.kts). */
val SELI_VERSION = "1.2.0"

// Journal de la boussole (20/12) : true pour le test interne, FALSE AVANT LA PRODUCTION (docs/publication.md, section 6).
val COMPASS_JOURNAL = false

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Signature de publication : clé d'envoi propre à Seli, hors du dépôt (docs/publication.md, section 6). Le fichier
// ~/.seli/signing.properties (storeFile, storePassword, keyAlias, keyPassword) est créé par
// tools/publication/creer_cle.sh ; sans lui, les bundles sortent non signés. SELI_SIGNING : autre fichier (essais).
val signingFile = file(System.getenv("SELI_SIGNING") ?: "${System.getProperty("user.home")}/.seli/signing.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "tech.bagaly.seli"
    // Les bibliothèques Wear Compose 1.7 exigent de compiler avec l'API 37.1 ;
    // l'appli reste installable dès Wear OS 4 (minSdk 33) et cible l'API 35.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Identifiant définitif une fois publié : ne pas changer.
        applicationId = "tech.bagaly.seli"
        minSdk = 33
        targetSdk = 35
        // Version (règles du 01/12 et du 12/12/2026, docs/publication.md) : MAJEUR.MINEUR.CORRECTIF, le même pour
        // l'appli, le cadran et l'appli du téléphone. L'appli de la montre et celle du téléphone partagent la fiche
        // Play : chacune son versionCode, (MAJEUR × 10000 + MINEUR × 100 + CORRECTIF) × 10, puis + 1 pour la montre,
        // + 0 pour le téléphone (1.1.0 → 101001 et 101000).
        versionName = SELI_VERSION
        buildConfigField("boolean", "COMPASS_JOURNAL", "$COMPASS_JOURNAL")
        versionCode = SELI_VERSION.split(".").map(String::toInt).let { (a, b, c) -> (a * 10_000 + b * 100 + c) * 10 + 1 }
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
        debug {
            // Pseudo-langue en-XA pour vérifier les longueurs (cahier 10.1).
            isPseudoLocalesEnabled = true
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Comme la version de production (R8, non débogable), signée avec la clé de débogage : pour juger la fluidité
        // sur une vraie montre sans la clé d'envoi (la version de débogage est bien plus lente, 14/12). Jamais sur Play.
        create("mesure") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    sourceSets {
        // Liste des villes (GeoNames), partagée avec l'appli du téléphone.
        getByName("main").assets.srcDir("src/main/assets-shared")
        // Aperçus de nos cadrans, partagés aussi (tools/seli/apercus_des_cadrans.py).
        getByName("main").res.srcDir("src/main/res-shared")
    }

    androidResources {
        // Français (défaut, dossier values/) et anglais ; liste des langues pour le réglage système.
        localeFilters += listOf("fr", "en", "ar", "tr", "ur")
        generateLocaleConfig = true
    }

    bundle {
        // Langue choisie dans l'appli (Réglages › Langue) : les deux langues doivent être dans l'APK de chaque
        // montre, même si la montre est réglée sur l'autre. Deux langues seulement : coût négligeable.
        language { enableSplit = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
        // Robolectric (test de l'année hégirienne) : ressources Android dans les tests unitaires.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.compose.navigation)
    implementation(libs.androidx.wear.tooling.preview)
    implementation(libs.androidx.wear.input)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.wear.complications.data.source.ktx)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.expression)
    implementation(libs.androidx.wear.protolayout.material3)
    implementation(libs.androidx.concurrent.futures.ktx)
    // Appli compagnon (12/12) : réglages et calendrier de la mosquée reçus du téléphone, par Bluetooth.
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    // Fiche Play de l'appli du téléphone ouverte depuis la montre (13/12).
    implementation(libs.androidx.wear.remote.interactions)
    implementation(libs.androidx.wear.phone.interactions)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.wear.compose.ui.tooling)

    testImplementation(kotlin("test"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.androidx.datastore.preferences.core)
    testRuntimeOnly(libs.junit.platform.launcher)
    // Test de l'année hégirienne : complications et tuile construites par Robolectric (JUnit 4 via vintage).
    testImplementation(libs.robolectric)
    testImplementation(libs.junit4)
    // Contrat des cadrans : calcule la valeur dynamique de « Prochaine prière » comme le fait la montre.
    testImplementation(libs.androidx.wear.protolayout.expression.pipeline)
    // Test de l'écran Aujourd'hui (BC33) : Compose sous Robolectric ; le manifeste de test n'entre que dans la
    // version de mise au point, jamais dans la version publiée.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testRuntimeOnly(libs.junit.vintage.engine)
}
