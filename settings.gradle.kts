pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "ChristmasDreamLauncher"
include(":app")

include(":santa-flight")
project(":santa-flight").projectDir = file("santa-flight")
