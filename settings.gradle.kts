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
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "kalupi"

includeBuild("build-logic")

include(
    ":core:common",
    ":core:model",
    ":core:domain",
    ":core:data",
    ":core:database",
    ":core:designsystem",
    ":core:security",
    ":app",
    ":feature:dashboard",
    ":feature:debts",
    ":feature:goals",
    ":feature:transactions",
    ":feature:budgets",
    ":feature:settings",
    ":feature:insights",
)
