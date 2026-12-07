// Maven Central answers 429 Too Many Requests to busy CI networks such as GitHub's runners.
// Google's mirror of Maven Central serves the same artifacts and comes first; Maven Central and
// the Gradle Plugin Portal stay as fallbacks.
pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "word-stats"
