pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.android.application") version "7.4.2"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            name = "OmniHand"
            url = uri("maven")
            content { includeGroup("com.agilink") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "OmniHandSample"
