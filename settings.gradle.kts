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

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "onsite-android"

include(":domain")
include(":adapter:persistence")
include(":adapter:location")
include(":adapter:widget")
include(":adapter:notification")
include(":adapter:plan")
include(":app")
include(":architecture-test")
