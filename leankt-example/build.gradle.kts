plugins {
    kotlin("jvm") version "2.5.0"
    id("io.github.ahugenb333.leankt")
}

dependencies {
    testImplementation(kotlin("test-junit5"))
}

kotlin {
    jvmToolchain(17)
}

tasks.test {
    useJUnitPlatform()
}
