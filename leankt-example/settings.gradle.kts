pluginManagement {
    includeBuild("../leankt-core")
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

includeBuild("../leankt-core")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "leankt-example"
