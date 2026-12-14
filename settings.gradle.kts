pluginManagement {
    // Resolve the implementation directly when a runner cannot fetch a plugin marker POM.
    resolutionStrategy.eachPlugin {
        val version = requested.version ?: return@eachPlugin
        when (requested.id.id) {
            "com.google.devtools.ksp" -> useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:$version")
            "org.jetbrains.kotlin.android", "org.jetbrains.kotlin.jvm" -> useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:$version")
            "org.jetbrains.kotlin.plugin.compose" -> useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$version")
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
