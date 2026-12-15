pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

@Suppress("UnstableApiUsage") dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "LargeDraweeView"

include(":app")
include(":largeimage-core")
include(":largeimage-fresco")
include(":largeimage-coil")
include(":largeimage-compose")
include(":subscaleview")
