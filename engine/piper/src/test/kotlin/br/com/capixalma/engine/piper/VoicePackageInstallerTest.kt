package br.com.capixalma.engine.piper

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoicePackageInstallerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val model = "modelo-fake".toByteArray()
    private val tokens = "a 1\n".toByteArray()
    private val espeak = mapOf("espeak-ng-data/phontab" to "p".toByteArray(), "espeak-ng-data/pt_dict" to "d".toByteArray())

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private val spec = VoiceSpec(
        id = "pt_BR-teste-medium",
        displayName = "Teste",
        quality = "medium",
        precision = Precision.INT8,
        sampleRate = 22_050,
        license = "CC0-1.0",
        attribution = "",
        modelFile = "voz.onnx",
        files = mapOf("voz.onnx" to sha(model), "tokens.txt" to sha(tokens)),
        espeakTreeSha256 = VoicePackageInstaller.treeHash(espeak.mapValues { sha(it.value) }),
        espeakFileCount = 2,
        installedBytes = 0,
        packageSha256 = "x",
    )

    private fun zip(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, data) ->
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
    }.toByteArray()

    private fun validEntries(id: String = spec.id) = mapOf(
        VoicePackageInstaller.MANIFEST to "{\"format\":1,\"id\":\"$id\"}".toByteArray(),
        "voz.onnx" to model,
        "tokens.txt" to tokens,
    ) + espeak

    private var stores = 0

    private fun newStore(): VoiceStore {
        stores++
        return VoiceStore(tmp.newFolder("root$stores"), tmp.newFolder("cache$stores"))
    }

    private fun install(store: VoiceStore, entries: Map<String, ByteArray>) =
        VoicePackageInstaller(store) { id -> spec.takeIf { it.id == id } }.install(zip(entries).inputStream())

    @Test
    fun `instala pacote íntegro e encontra os arquivos`() {
        val store = newStore()

        val result = install(store, validEntries())

        assertEquals(InstallResult.Installed(spec), result)
        val voice = assertNotNull(store.installed(spec))
        assertTrue(voice.model.readBytes().contentEquals(model))
        assertTrue(voice.espeakDataDir.resolve("pt_dict").isFile)
    }

    @Test
    fun `rejeita modelo alterado`() {
        val result = install(newStore(), validEntries() + ("voz.onnx" to "adulterado".toByteArray()))

        assertEquals(InstallResult.Reason.CHECKSUM_MISMATCH, assertIs<InstallResult.Rejected>(result).reason)
    }

    @Test
    fun `rejeita dados do espeak alterados ou incompletos`() {
        val changed = install(newStore(), validEntries() + ("espeak-ng-data/pt_dict" to "x".toByteArray()))
        val missing = install(newStore(), validEntries() - "espeak-ng-data/phontab")

        assertEquals(InstallResult.Reason.CHECKSUM_MISMATCH, assertIs<InstallResult.Rejected>(changed).reason)
        assertEquals(InstallResult.Reason.CHECKSUM_MISMATCH, assertIs<InstallResult.Rejected>(missing).reason)
    }

    @Test
    fun `rejeita arquivo extra e arquivo ausente`() {
        val extra = install(newStore(), validEntries() + ("script.sh" to "rm -rf".toByteArray()))
        val missing = install(newStore(), validEntries() - "tokens.txt")

        assertEquals(InstallResult.Rejected(InstallResult.Reason.UNEXPECTED_FILE, "script.sh"), extra)
        assertEquals(InstallResult.Rejected(InstallResult.Reason.MISSING_FILE, "tokens.txt"), missing)
    }

    @Test
    fun `rejeita caminhos perigosos (zip slip)`() {
        val store = newStore()

        val result = install(store, validEntries() + ("../../fora.txt" to "x".toByteArray()))

        assertEquals(InstallResult.Reason.UNSAFE_PATH, assertIs<InstallResult.Rejected>(result).reason)
        assertFalse(tmp.root.resolve("fora.txt").exists())
        assertFalse(VoicePackageInstaller.isSafe("/abs"))
        assertFalse(VoicePackageInstaller.isSafe("a\\b"))
        assertFalse(VoicePackageInstaller.isSafe("a/./b"))
        assertTrue(VoicePackageInstaller.isSafe("espeak-ng-data/lang/roa/pt-BR"))
        assertTrue(VoicePackageInstaller.isSafe("espeak-ng-data/voices/!v/Alex"))
        assertTrue(VoicePackageInstaller.isSafe("espeak-ng-data/voices/!v/Mr serious"))
        assertFalse(VoicePackageInstaller.isSafe("a/ b"))
        assertFalse(VoicePackageInstaller.isSafe("C:x"))
        assertFalse(VoicePackageInstaller.isSafe("a/\u0000b"))
    }

    @Test
    fun `rejeita voz desconhecida, manifesto ausente e arquivo que não é zip`() {
        assertEquals(InstallResult.Reason.UNKNOWN_VOICE, assertIs<InstallResult.Rejected>(install(newStore(), validEntries("pt_BR-outra"))).reason)
        assertEquals(InstallResult.Reason.NOT_A_PACKAGE, assertIs<InstallResult.Rejected>(install(newStore(), validEntries() - VoicePackageInstaller.MANIFEST)).reason)
        val notZip = VoicePackageInstaller(newStore()) { spec }.install("texto qualquer".byteInputStream())
        assertEquals(InstallResult.Reason.NOT_A_PACKAGE, assertIs<InstallResult.Rejected>(notZip).reason)
    }

    @Test
    fun `falha não deixa instalação parcial nem lixo temporário`() {
        val store = newStore()

        install(store, validEntries() + ("voz.onnx" to "adulterado".toByteArray()))

        assertNull(store.installed(spec))
        assertTrue(store.stagingRoot.listFiles().isNullOrEmpty())
    }

    @Test
    fun `remover apaga a voz e os dados do espeak órfãos`() {
        val store = newStore()
        install(store, validEntries())

        store.remove(spec)

        assertNull(store.installed(spec))
        assertTrue(tmp.root.resolve("root$stores/espeak").listFiles().isNullOrEmpty())
    }

    @Test
    fun `catálogo oficial tem só vozes com licença compatível e hashes completos`() {
        val ids = VoiceCatalog.voices.map { it.id }

        assertTrue(ids.none { "edresson" in it })
        assertTrue(VoiceCatalog.voices.all { v -> v.files.values.all { it.length == 64 } && v.modelFile in v.files })
        assertTrue(VoiceCatalog.voices.all { it.license.startsWith("CC0") || "CC-BY-4.0" in it.license })
    }
}
