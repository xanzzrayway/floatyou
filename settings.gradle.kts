pluginManagement {
    repositories {
        google()
        // Cermin Maven Central dari Google: menghindari galat 429 (Too Many Requests) dari repo.maven.apache.org
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "BubbleYou"
include(":app")
