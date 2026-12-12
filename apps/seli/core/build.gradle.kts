// Module « core » : Kotlin pur, sans aucune API Android (seulement java.time).
// Calcul des horaires (Adhan), date hégirienne, Ramadan, jours spéciaux, pastille, villes.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// Bytecode Java 17, comme l'appli Android (aucune toolchain imposée : le JDK de Gradle suffit).
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.adhan)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(kotlin("test"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    // Liste de villes livrée avec l'appli, vérifiée par CityIndexTest.
    val citiesAsset = rootProject.file("app/src/main/assets-shared/cities.tsv.gz")
    inputs.file(citiesAsset)
    systemProperty("seli.citiesAsset", citiesAsset.absolutePath)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
