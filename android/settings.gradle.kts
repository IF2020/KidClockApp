pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central first: Maven Central often rate-limits (HTTP 429) GitHub's build machines.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central first: Maven Central often rate-limits (HTTP 429) GitHub's build machines.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "MoonRise"
include(":app")
