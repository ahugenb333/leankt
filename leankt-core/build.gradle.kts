plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.buildconfig) apply false
}

allprojects {
    group = "io.github.ahugenb333.leankt"
    version = "0.1.0-SNAPSHOT"
}
