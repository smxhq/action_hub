pluginManagement {
    // Resolve the implementation directly when a runner cannot fetch the KSP marker POM.
    resolutionStrategy.eachPlugin {
        if (requested.id.id == "com.google.devtools.ksp" && requested.version != null) {
            useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:${requested.version}")
        }
    }

    repositories {
        google {
            content {
                includeGroupByRegex("androidx[.].*")
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("com[.]google([.].*)?")
                excludeGroup("com.google.devtools.ksp")
            }
        }
        if (providers.gradleProperty("ciCentralMirror").orNull == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx[.].*")
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("com[.]google([.].*)?")
                excludeGroup("com.google.devtools.ksp")
            }
        }
        if (providers.gradleProperty("ciCentralMirror").orNull == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
    }
}
rootProject.name = "ActionHub"
include(":app", ":engine")
