pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") { content { includeGroup("com.github.Lewewe.HyperLiquidGlass") } }
    }
}
rootProject.name = "HyperMusicCover"
include(":app")

include(":hyper-canvas")
