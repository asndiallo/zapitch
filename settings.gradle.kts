pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "zapitch"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":domain", ":data", ":presentation", ":core", ":pairing", ":tv")
