pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        // JetBrains Compose plugin repo
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        // JetBrains Compose libs repo
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    }
}

rootProject.name = "MexcDeskBot"
