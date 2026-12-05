package br.com.capixalma.speech

import android.content.ContentResolver
import android.net.Uri
import br.com.capixalma.engine.piper.InstallResult
import br.com.capixalma.engine.piper.VoiceCatalog
import br.com.capixalma.engine.piper.VoicePackageInstaller
import br.com.capixalma.engine.piper.VoiceSpec
import br.com.capixalma.engine.piper.VoiceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceItem(val spec: VoiceSpec, val installed: Boolean)

sealed interface InstallState {
    data object Idle : InstallState
    data object Working : InstallState
    data class Done(val result: InstallResult) : InstallState
}

/**
 * Vozes Piper oficiais (catálogo embutido) e as instaladas. A instalação lê o arquivo que o
 * usuário escolheu no seletor do sistema (SAF): sem permissão de armazenamento e sem rede.
 */
class VoiceLibrary(
    private val store: VoiceStore,
    private val installer: VoicePackageInstaller,
    private val resolver: ContentResolver,
    private val scope: CoroutineScope,
    private val onRemoved: (VoiceSpec) -> Unit = {},
) {
    private val _voices = MutableStateFlow<List<VoiceItem>>(emptyList())
    val voices: StateFlow<List<VoiceItem>> = _voices.asStateFlow()

    private val _install = MutableStateFlow<InstallState>(InstallState.Idle)
    val install: StateFlow<InstallState> = _install.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch(Dispatchers.IO) {
            val installed = store.installed().map { it.spec.id }.toSet()
            _voices.value = VoiceCatalog.voices.map { VoiceItem(it, it.id in installed) }
        }
    }

    fun installFrom(uri: Uri) {
        _install.value = InstallState.Working
        scope.launch(Dispatchers.IO) {
            val result = try {
                resolver.openInputStream(uri)?.use(installer::install)
                    ?: InstallResult.Rejected(InstallResult.Reason.STORAGE_ERROR)
            } catch (_: SecurityException) {
                InstallResult.Rejected(InstallResult.Reason.STORAGE_ERROR)
            } catch (_: java.io.IOException) {
                InstallResult.Rejected(InstallResult.Reason.STORAGE_ERROR)
            }
            _install.value = InstallState.Done(result)
            refresh()
        }
    }

    fun remove(spec: VoiceSpec) {
        scope.launch(Dispatchers.IO) {
            onRemoved(spec)
            store.remove(spec)
            refresh()
        }
    }

    fun dismissResult() = _install.update { if (it is InstallState.Done) InstallState.Idle else it }
}
