plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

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
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            // Pseudo-langue en-XA pour vérifier les longueurs (cahier 10.1).
            isPseudoLocalesEnabled = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    androidResources {
        // Français (défaut, dossier values/) et anglais ; liste des langues pour le réglage système.
        localeFilters += listOf("fr", "en")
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
    // Widget Wear OS 7 (cahier 9 et 18.6) : bibliothèques minSdk 28–29, l'appli reste installable dès Wear OS 4.
    implementation(libs.androidx.glance.wear)
    implementation(libs.androidx.glance.wear.core)
    implementation(libs.androidx.compose.remote.creation.compose)
    implementation(libs.androidx.compose.remote.core)
    implementation(libs.androidx.wear.compose.remote.material3)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.expression)
    implementation(libs.androidx.wear.protolayout.material3)
    implementation(libs.androidx.concurrent.futures.ktx)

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
    testRuntimeOnly(libs.junit.vintage.engine)
}
