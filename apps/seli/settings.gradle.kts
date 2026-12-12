pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "seli"

include(":core")
include(":app")
// Appli compagnon du téléphone (décision du 12/12) : même paquet que la montre, fiche Play commune.
include(":phone")
