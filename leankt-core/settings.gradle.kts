pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "leankt"

include("leankt-compiler-plugin")
include("leankt-gradle-plugin")
include("leankt-annotations")
