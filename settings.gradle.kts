pluginManagement {
    plugins { id("com.android.test") version "9.0.1" }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NiPEK Glass Open"
include(":app")
include(":nipekglassopen")

include(":compatibility-fixture")

if (providers.gradleProperty("glassBenchmarks").isPresent) include(":benchmark")
