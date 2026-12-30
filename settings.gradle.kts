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
        // Polar's own kit for the chest strap is published only here.
        maven("https://jitpack.io") { content { includeGroup("com.github.polarofficial") } }
    }
}

rootProject.name = "PulseHRV"
include(":app")
include(":wear")
include(":watchface")
