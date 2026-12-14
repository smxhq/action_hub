pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx[.].*")
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("com[.]google([.].*)?")
                excludeGroup("com.google.devtools.ksp")
            }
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
        mavenCentral()
    }
}
rootProject.name = "ActionHub"
include(":app", ":engine")
