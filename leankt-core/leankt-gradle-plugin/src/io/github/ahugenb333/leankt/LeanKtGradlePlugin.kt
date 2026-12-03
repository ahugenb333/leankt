package io.github.ahugenb333.leankt

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

abstract class LeanKtExtension {
    abstract val leanDirectory: DirectoryProperty
    abstract val modulePrefix: Property<String>
}

abstract class LeanCheckTask @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:Internal
    abstract val leanDirectory: DirectoryProperty

    @TaskAction
    fun runLake() {
        val directory = leanDirectory.get().asFile
        val output = ByteArrayOutputStream()
        val elanBin = File(System.getProperty("user.home"), ".elan/bin")
        val result = execOperations.exec {
            it.workingDir(directory)
            it.commandLine(lakeExecutable(), "build")
            it.standardOutput = output
            it.errorOutput = output
            it.isIgnoreExitValue = true
            if (elanBin.isDirectory) {
                val path = System.getenv("Path") ?: System.getenv("PATH").orEmpty()
                it.environment("Path", elanBin.absolutePath + File.pathSeparator + path)
            }
        }
        val text = output.toString(Charsets.UTF_8)
        if (result.exitValue != 0) {
            throw GradleException(LeanFailureFormatter.explain(text) { file, line -> sourceLine(directory, file, line) })
        }
        if (text.isNotBlank()) logger.lifecycle(text.trim())
    }
}

private fun sourceLine(leanDirectory: File, file: String, oneBasedLine: Int): String? {
    val candidate = File(file).let { if (it.isAbsolute) it else File(leanDirectory, file) }
    if (!candidate.isFile) return null
    return candidate.useLines { lines -> lines.drop(oneBasedLine - 1).firstOrNull() }
}

@Suppress("unused") // Instantiated by Gradle from the plugin id.
class LeanKtGradlePlugin : KotlinCompilerPluginSupportPlugin {
    override fun apply(target: Project) {
        val extension = target.extensions.create("leankt", LeanKtExtension::class.java)
        extension.leanDirectory.convention(target.layout.projectDirectory.dir("lean"))
        extension.modulePrefix.convention("Generated")

        target.plugins.withId("org.jetbrains.kotlin.jvm") {
            val leanDefinitions = target.tasks.register("leanDefinitions", Exec::class.java) { task ->
                task.group = "verification"
                task.description = "Typechecks the generated Lean definitions. Does not check hand-written proofs."
                task.workingDir(extension.leanDirectory)
                task.commandLine(lakeExecutable(), "build")
                val elanBin = File(System.getProperty("user.home"), ".elan/bin")
                if (elanBin.isDirectory) {
                    val path = System.getenv("Path") ?: System.getenv("PATH").orEmpty()
                    task.environment("Path", elanBin.absolutePath + File.pathSeparator + path)
                }
                task.onlyIf {
                    val dir = extension.leanDirectory.get().asFile
                    lakeFileExists(dir) &&
                        GeneratedModules.leanFiles(dir, extension.modulePrefix.get()).isNotEmpty()
                }
                task.doFirst {
                    val dir = extension.leanDirectory.get().asFile
                    val modules = GeneratedModules.moduleArguments(dir, extension.modulePrefix.get())
                    task.commandLine(listOf(lakeExecutable()) + "build" + modules)
                }
            }
            val leanCheck = target.tasks.register("leanCheck", LeanCheckTask::class.java) { task ->
                task.group = "verification"
                task.description = "Runs lake build on the Lean proofs for this project."
                task.leanDirectory.set(extension.leanDirectory)
                task.onlyIf {
                    val dir = extension.leanDirectory.get().asFile
                    lakeFileExists(dir)
                }
            }
            leanDefinitions.configure { it.dependsOn(target.tasks.named("compileKotlin")) }
            leanCheck.configure { it.dependsOn(leanDefinitions) }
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

private fun lakeExecutable(): String {
    val elanBin = File(System.getProperty("user.home"), ".elan/bin")
    return listOf("lake.exe", "lake")
        .map { File(elanBin, it) }
        .firstOrNull { it.isFile }
        ?.absolutePath
        ?: "lake"
}

private fun lakeFileExists(dir: File): Boolean =
    dir.resolve("lakefile.lean").exists() || dir.resolve("lakefile.toml").exists()
