import java.util.Properties

/**
 * Version publiée, commune à l'appli de la montre, au cadran et à l'appli du téléphone (à changer dans les trois
 * build.gradle.kts ; VersionRuleTest le vérifie).
 */
val SELI_VERSION = "1.1.2"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Même clé d'envoi que l'appli de la montre (docs/publication.md, section 6) : Google exige la même clé pour que la
// montre et le téléphone se parlent. Sans le fichier, les bundles sortent non signés.
val signingFile = file(System.getenv("SELI_SIGNING") ?: "${System.getProperty("user.home")}/.seli/signing.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "tech.bagaly.seli.phone"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Même identifiant que l'appli de la montre : une seule fiche Play, et la Wearable Data Layer ne relie que
        // deux applis du même paquet signées avec la même clé (décision du 12/12).
        applicationId = "tech.bagaly.seli"
        minSdk = 26
        // Appli de téléphone : Play exige l'API 36 pour les nouvelles applis et les mises à jour depuis le 31/08/2026
        // (l'appli de la montre, Wear OS, reste à l'API 35, seuil des montres). Revue du 12/12.
        targetSdk = 36
        versionName = SELI_VERSION
        // Règle du 12/12 (docs/publication.md) : × 10, puis 0 pour le téléphone, 1 pour la montre et le cadran.
        versionCode = SELI_VERSION.split(".").map(String::toInt).let { (a, b, c) -> (a * 10_000 + b * 100 + c) * 10 }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
            isPseudoLocalesEnabled = true
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Symboles de débogage du code natif, demandés par la Play Console. Aucun aujourd'hui : les seules
            // bibliothèques natives (ML Kit, AndroidX) arrivent déjà sans symboles (docs/mep-1.0.md, section 3).
            ndk { debugSymbolLevel = "FULL" }
        }
        // Comme la version de production (R8, non débogable), signée avec la clé de débogage : pour juger la fluidité
        // sur un vrai téléphone sans la clé d'envoi (14/12). Jamais sur Play.
        create("mesure") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    sourceSets {
        // La liste des villes de la montre (GeoNames), sans la recopier.
        getByName("main").assets.srcDir("../app/src/main/assets-shared")
        // Les aperçus de nos cadrans.
        getByName("main").res.srcDir("../app/src/main/res-shared")
    }

    androidResources {
        localeFilters += listOf("fr", "en", "ar", "tr", "ur")
        generateLocaleConfig = true
    }

    bundle {
        language { enableSplit = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.wear.remote.interactions)
    implementation(libs.androidx.concurrent.futures.ktx)
    // Lecture du texte d'une photo ou d'un PDF, sur le téléphone (modèle embarqué dans l'appli, sans Internet).
    implementation(libs.mlkit.text.recognition)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(kotlin("test"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit4)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testRuntimeOnly(libs.junit.vintage.engine)

    // Essais sur appareil (émulateur de téléphone) : la vraie lecture ML Kit.
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.junit4)
}
