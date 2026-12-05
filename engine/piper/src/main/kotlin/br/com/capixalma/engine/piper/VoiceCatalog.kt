package br.com.capixalma.engine.piper

enum class Precision { FP32, INT8 }

/**
 * Voz oficial conhecida pelo app. Os hashes estão compilados no APK: um pacote só é
 * aceito se cada arquivo for idêntico ao publicado na origem (autenticação por fixação).
 */
data class VoiceSpec(
    val id: String,
    val displayName: String,
    val quality: String,
    val precision: Precision,
    val sampleRate: Int,
    val license: String,
    val attribution: String,
    val modelFile: String,
    /** Arquivos fora de espeak-ng-data, caminho relativo → SHA-256. */
    val files: Map<String, String>,
    /** SHA-256 da lista ordenada "caminho\tsha256\n" de espeak-ng-data. */
    val espeakTreeSha256: String,
    val espeakFileCount: Int,
    val installedBytes: Long,
    /** SHA-256 do ZIP gerado por scripts/voice_packages.py (informativo; o app verifica o conteúdo). */
    val packageSha256: String,
)

object VoiceCatalog {
    val voices: List<VoiceSpec> get() = OFFICIAL_VOICES

    fun find(id: String): VoiceSpec? = OFFICIAL_VOICES.firstOrNull { it.id == id }
}
