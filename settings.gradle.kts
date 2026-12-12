pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "LiquidOS"
include(":glass")          // Liquid Glass engine + UI kit + spring physics (library)
include(":controlcenter")  // Control Center, Quick Settings tile, Android 10 system wrappers (library)
include(":app")            // Liquid OS launcher
include(":ccapp")          // standalone "Liquid Control Center" app (works with any launcher)
