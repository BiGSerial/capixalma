package br.com.capixalma.engine.piper

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

sealed interface InstallResult {
    data class Installed(val voice: VoiceSpec) : InstallResult

    data class Rejected(val reason: Reason, val detail: String = "") : InstallResult

    enum class Reason { NOT_A_PACKAGE, UNKNOWN_VOICE, UNSAFE_PATH, TOO_LARGE, MISSING_FILE, UNEXPECTED_FILE, CHECKSUM_MISMATCH, STORAGE_ERROR }
}

/**
 * Instala pacotes de voz (ZIP) importados pelo usuário via SAF.
 *
 * Segurança: o manifesto do pacote só indica qual voz do catálogo ele afirma ser.
 * Todo arquivo é conferido contra os hashes compilados ([VoiceCatalog]); qualquer
 * arquivo extra, ausente ou divergente rejeita o pacote inteiro. Nenhum conteúdo é
 * executado: são dados (modelo ONNX, tokens, dicionários do espeak-ng).
 */
class VoicePackageInstaller(private val store: VoiceStore, private val catalog: (String) -> VoiceSpec? = VoiceCatalog::find) {

    fun install(input: InputStream): InstallResult {
        val staging = File(store.stagingRoot, "staging-${UUID.randomUUID()}")
        if (!staging.mkdirs()) return InstallResult.Rejected(InstallResult.Reason.STORAGE_ERROR)
        try {
            val hashes = HashMap<String, String>()
            var manifest: String? = null
            var total = 0L
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry: ZipEntry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (!isSafe(name)) return InstallResult.Rejected(InstallResult.Reason.UNSAFE_PATH, name)
                    if (hashes.size >= MAX_ENTRIES) return InstallResult.Rejected(InstallResult.Reason.TOO_LARGE, "entries")
                    if (name == MANIFEST) {
                        manifest = zip.readLimited(MAX_MANIFEST_BYTES)?.decodeToString()
                            ?: return InstallResult.Rejected(InstallResult.Reason.TOO_LARGE, name)
                        continue
                    }
                    val target = File(staging, name)
                    target.parentFile?.mkdirs()
                    val digest = MessageDigest.getInstance("SHA-256")
                    target.outputStream().use { out ->
                        val buffer = ByteArray(BUFFER)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_TOTAL_BYTES) return InstallResult.Rejected(InstallResult.Reason.TOO_LARGE)
                            digest.update(buffer, 0, read)
                            out.write(buffer, 0, read)
                        }
                    }
                    hashes[name] = digest.digest().toHex()
                }
            }
            val voiceId = manifest?.let { ID_REGEX.find(it)?.groupValues?.get(1) }
                ?: return InstallResult.Rejected(InstallResult.Reason.NOT_A_PACKAGE)
            val spec = catalog(voiceId) ?: return InstallResult.Rejected(InstallResult.Reason.UNKNOWN_VOICE, voiceId)
            verify(spec, hashes)?.let { return it }
            store.commit(spec, staging)
            return InstallResult.Installed(spec)
        } catch (_: ZipException) {
            return InstallResult.Rejected(InstallResult.Reason.NOT_A_PACKAGE)
        } catch (e: java.io.IOException) {
            return InstallResult.Rejected(InstallResult.Reason.STORAGE_ERROR, e.javaClass.simpleName)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun verify(spec: VoiceSpec, hashes: Map<String, String>): InstallResult.Rejected? {
        val espeak = hashes.filterKeys { it.startsWith(ESPEAK_PREFIX) }
        val others = hashes.filterKeys { !it.startsWith(ESPEAK_PREFIX) }
        (others.keys - spec.files.keys).firstOrNull()?.let { return InstallResult.Rejected(InstallResult.Reason.UNEXPECTED_FILE, it) }
        (spec.files.keys - others.keys).firstOrNull()?.let { return InstallResult.Rejected(InstallResult.Reason.MISSING_FILE, it) }
        spec.files.entries.firstOrNull { (path, sha) -> others[path] != sha }?.let {
            return InstallResult.Rejected(InstallResult.Reason.CHECKSUM_MISMATCH, it.key)
        }
        if (espeak.size != spec.espeakFileCount || treeHash(espeak) != spec.espeakTreeSha256) {
            return InstallResult.Rejected(InstallResult.Reason.CHECKSUM_MISMATCH, ESPEAK_PREFIX)
        }
        return null
    }

    companion object {
        const val MANIFEST = "capixalma-voice.json"
        const val ESPEAK_PREFIX = "espeak-ng-data/"
        private const val MAX_ENTRIES = 1_000
        private const val MAX_TOTAL_BYTES = 250L * 1024 * 1024
        private const val MAX_MANIFEST_BYTES = 4 * 1024
        private const val BUFFER = 64 * 1024
        private val ID_REGEX = Regex("\"id\"\\s*:\\s*\"([A-Za-z0-9_\\-]{1,64})\"")

        /**
         * Caminho relativo seguro: sem "/" inicial, sem "..", sem "\\" ou ":", sem caracteres de
         * controle e sem espaços nas pontas. Os dados do espeak-ng usam nomes como "voices/!v/Mr serious".
         */
        internal fun isSafe(name: String): Boolean =
            name.isNotEmpty() && name.length <= 200 && !name.startsWith("/") &&
                name.none { it == '\\' || it == ':' || it.code < 0x20 || it.code == 0x7f } &&
                name.split('/').all { it.isNotEmpty() && it != "." && it != ".." && it == it.trim() }

        /** Mesmo algoritmo de scripts/voice_packages.py (tree_hash). */
        internal fun treeHash(espeak: Map<String, String>): String {
            val lines = espeak.toSortedMap().entries.joinToString("") { (path, sha) -> "${path.removePrefix(ESPEAK_PREFIX)}\t$sha\n" }
            return MessageDigest.getInstance("SHA-256").digest(lines.toByteArray()).toHex()
        }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        /** Lê no máximo [limit] bytes (readNBytes exige API 33; o app suporta API 31). */
        private fun ZipInputStream.readLimited(limit: Int): ByteArray? {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            while (true) {
                val read = read(buffer)
                if (read < 0) return out.toByteArray()
                out.write(buffer, 0, read)
                if (out.size() > limit) return null
            }
        }
    }
}
