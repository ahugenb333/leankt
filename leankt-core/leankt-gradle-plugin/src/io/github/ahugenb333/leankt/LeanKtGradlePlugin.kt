package io.github.ahugenb333.leankt

import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Exec
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption
import java.io.File

abstract class LeanKtExtension {
    abstract val leanDirectory: DirectoryProperty
    abstract val modulePrefix: Property<String>
}

@Suppress("unused") // Instantiated by Gradle from the plugin id.
class LeanKtGradlePlugin : KotlinCompilerPluginSupportPlugin {
    override fun apply(target: Project) {
        val extension = target.extensions.create("leankt", LeanKtExtension::class.java)
        extension.leanDirectory.convention(target.layout.projectDirectory.dir("lean"))
        extension.modulePrefix.convention("Generated")

        target.plugins.withId("org.jetbrains.kotlin.jvm") {
            val leanCheck = target.tasks.register("leanCheck", Exec::class.java) { task ->
                task.group = "verification"
                task.description = "Runs lake build on the Lean proofs for this project."
                task.workingDir(extension.leanDirectory)
                val elanBin = File(System.getProperty("user.home"), ".elan/bin")
                val lake = listOf("lake.exe", "lake")
                    .map { File(elanBin, it) }
                    .firstOrNull { it.isFile }
                if (elanBin.isDirectory) {
                    val path = System.getenv("Path") ?: System.getenv("PATH").orEmpty()
                    task.environment("Path", elanBin.absolutePath + File.pathSeparator + path)
                }
                task.commandLine(lake?.absolutePath ?: "lake", "build")
                task.onlyIf {
                    val dir = extension.leanDirectory.get().asFile
                    dir.resolve("lakefile.lean").exists() || dir.resolve("lakefile.toml").exists()
                }
            }
            leanCheck.configure { it.dependsOn(target.tasks.named("compileKotlin")) }
            target.tasks.matching { it.name == "check" }.configureEach { it.dependsOn(leanCheck) }
        }
    }

    override fun isApplicable(kotlinCompilation: KotlinCompilation<*>): Boolean = true

    override fun getCompilerPluginId(): String = BuildConfig.KOTLIN_PLUGIN_ID

    override fun getPluginArtifact(): SubpluginArtifact = SubpluginArtifact(
        groupId = BuildConfig.KOTLIN_PLUGIN_GROUP,
        artifactId = BuildConfig.KOTLIN_PLUGIN_NAME,
        version = BuildConfig.KOTLIN_PLUGIN_VERSION,
    )

    override fun applyToCompilation(
        kotlinCompilation: KotlinCompilation<*>,
    ): Provider<List<SubpluginOption>> {
        val project = kotlinCompilation.target.project
        val extension = project.extensions.getByType(LeanKtExtension::class.java)
        kotlinCompilation.defaultSourceSet.dependencies {
            implementation(BuildConfig.ANNOTATIONS_LIBRARY_COORDINATES)
        }
        val generated = extension.leanDirectory.dir(extension.modulePrefix)
        return project.provider {
            listOf(
                SubpluginOption("outputDir", generated.get().asFile.absolutePath),
                SubpluginOption("modulePrefix", extension.modulePrefix.get()),
            )
        }
    }
}
