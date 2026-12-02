package io.github.ahugenb333.leankt

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.AbstractCliOption
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.CommandLineProcessor
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrarAdapter
import io.github.ahugenb333.leankt.fir.LeanKtFirRegistrar
import io.github.ahugenb333.leankt.ir.LeanKtIrGenerationExtension

object LeanKtConfigurationKeys {
    val OUTPUT_DIR: CompilerConfigurationKey<String> = CompilerConfigurationKey("output directory for generated Lean")
    val MODULE_PREFIX: CompilerConfigurationKey<String> = CompilerConfigurationKey("Lean module prefix for generated files")
}

@Suppress("unused") // Loaded through META-INF/services.
class LeanKtCommandLineProcessor : CommandLineProcessor {
    override val pluginId: String
        get() = BuildConfig.KOTLIN_PLUGIN_ID

    override val pluginOptions: Collection<CliOption> = listOf(OUTPUT_DIR_OPTION, MODULE_PREFIX_OPTION)

    override fun processOption(option: AbstractCliOption, value: String, configuration: CompilerConfiguration) {
        when (option.optionName) {
            OUTPUT_DIR_OPTION.optionName -> configuration.put(LeanKtConfigurationKeys.OUTPUT_DIR, value)
            MODULE_PREFIX_OPTION.optionName -> configuration.put(LeanKtConfigurationKeys.MODULE_PREFIX, value)
            else -> error("Unexpected LeanKt option: '${option.optionName}'")
        }
    }

    private companion object {
        val OUTPUT_DIR_OPTION = CliOption(
            "outputDir",
            "<path>",
            "Directory where generated Lean files are written",
            required = false,
            allowMultipleOccurrences = false,
        )
        val MODULE_PREFIX_OPTION = CliOption(
            "modulePrefix",
            "<name>",
            "Lean import prefix for generated files. Defaults to Generated.",
            required = false,
            allowMultipleOccurrences = false,
        )
    }
}

@Suppress("unused") // Loaded through META-INF/services.
class LeanKtComponentRegistrar : CompilerPluginRegistrar() {
    override val pluginId: String
        get() = BuildConfig.KOTLIN_PLUGIN_ID

    override val supportsK2: Boolean
        get() = true

    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        FirExtensionRegistrarAdapter.registerExtension(LeanKtFirRegistrar())
        IrGenerationExtension.registerExtension(
            LeanKtIrGenerationExtension(
                outputDir = configuration.get(LeanKtConfigurationKeys.OUTPUT_DIR)
                    ?: System.getProperty("leankt.outputDir"),
                modulePrefix = configuration.get(LeanKtConfigurationKeys.MODULE_PREFIX)
                    ?: System.getProperty("leankt.modulePrefix")
                    ?: "Generated",
            ),
        )
    }
}
