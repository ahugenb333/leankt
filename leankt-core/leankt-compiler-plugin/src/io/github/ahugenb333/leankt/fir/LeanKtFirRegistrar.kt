package io.github.ahugenb333.leankt.fir

import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar

internal class LeanKtFirRegistrar : FirExtensionRegistrar() {
    override fun ExtensionRegistrarContext.configurePlugin() {
        registerDiagnosticContainers(LeanKtDiagnostics)
        +::LeanKtCheckersExtension
    }
}
