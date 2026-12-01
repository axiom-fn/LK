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
        // Modern LSPosed api (libxposed) if you prefer it; classic api jar is vendored in app/libs
        maven("https://jitpack.io")
    }
}

rootProject.name = "LK-MccMnc"
include(":app")
