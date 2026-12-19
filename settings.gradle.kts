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
        // Some Readium PDF (Pdfium) native bindings are published on JitPack.
        maven("https://jitpack.io")
    }
}

rootProject.name = "LumenReader"
include(":app")
