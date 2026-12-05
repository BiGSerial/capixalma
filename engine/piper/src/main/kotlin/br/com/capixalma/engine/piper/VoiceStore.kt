package br.com.capixalma.engine.piper

import java.io.File
import java.io.IOException

/** Arquivos de uma voz instalada, prontos para carregar no runtime. */
data class InstalledVoice(val spec: VoiceSpec, val model: File, val tokens: File, val espeakDataDir: File)

/**
 * Armazenamento privado das vozes (fora do backup): `voices/<id>/` com os arquivos do
 * modelo e `espeak/<hash>/espeak-ng-data/` compartilhado entre vozes com os mesmos dados.
 */
class VoiceStore(root: File, val stagingRoot: File) {
    private val voicesDir = File(root, "voices")
    private val espeakDir = File(root, "espeak")

    @Synchronized
    fun installed(): List<InstalledVoice> = VoiceCatalog.voices.mapNotNull(::installed)

    @Synchronized
    fun installed(spec: VoiceSpec): InstalledVoice? {
        val dir = File(voicesDir, spec.id)
        if (!File(dir, MARKER).isFile) return null
        val voice = InstalledVoice(
            spec = spec,
            model = File(dir, spec.modelFile),
            tokens = File(dir, "tokens.txt"),
            espeakDataDir = File(File(espeakDir, spec.espeakTreeSha256), "espeak-ng-data"),
        )
        return voice.takeIf { it.model.isFile && it.tokens.isFile && it.espeakDataDir.isDirectory }
    }

    /** Move uma instalação verificada da área temporária para o destino final. */
    @Synchronized
    internal fun commit(spec: VoiceSpec, staging: File) {
        voicesDir.mkdirs()
        espeakDir.mkdirs()
        val stagedEspeak = File(staging, "espeak-ng-data")
        val espeakTarget = File(espeakDir, spec.espeakTreeSha256)
        if (!File(espeakTarget, MARKER).isFile) {
            espeakTarget.deleteRecursively()
            espeakTarget.mkdirs()
            if (!stagedEspeak.renameTo(File(espeakTarget, "espeak-ng-data"))) throw IOException("espeak move failed")
            File(espeakTarget, MARKER).writeText(spec.espeakTreeSha256)
        } else {
            stagedEspeak.deleteRecursively()
        }
        val target = File(voicesDir, spec.id)
        target.deleteRecursively()
        target.mkdirs()
        spec.files.keys.forEach { path ->
            if (!File(staging, path).renameTo(File(target, path))) throw IOException("move failed")
        }
        File(target, MARKER).writeText(spec.packageSha256)
    }

    /** Remove a voz e os dados do espeak que nenhuma outra voz instalada usa. */
    @Synchronized
    fun remove(spec: VoiceSpec) {
        File(voicesDir, spec.id).deleteRecursively()
        val inUse = installed().map { it.spec.espeakTreeSha256 }.toSet()
        espeakDir.listFiles()?.filter { it.name !in inUse }?.forEach { it.deleteRecursively() }
    }

    private companion object {
        const val MARKER = ".verified"
    }
}
