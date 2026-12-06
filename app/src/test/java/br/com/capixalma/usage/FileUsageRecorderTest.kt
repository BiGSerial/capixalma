package br.com.capixalma.usage

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileUsageRecorderTest {
    @Test
    fun recordsTapsWithoutAnyText() {
        var now = 1_000_000L
        val written = mutableMapOf<String, String>()
        val r = FileUsageRecorder(File("uso"), clock = { now }, write = { f, t -> written[f.name] = t })
        r.onTap(TapKind.WORD, slot = 0, words = 1)
        now += 1_240
        r.onTap(TapKind.PHRASE, slot = 5, words = 3, phrasesVisible = 4)
        now += 600
        r.onTap(TapKind.UNDO)
        r.onTap(TapKind.PUNCTUATION)
        r.onSpoken(chars = 24, words = 5)
        r.onClear() // limpar o que já foi falado não conta
        r.onTap(TapKind.KEY); r.onTap(TapKind.KEY); r.onClear()
        r.onQuickSpeak()
        val json = written.values.single()
        assertTrue("\"mensagens_faladas\":1,\"toques\":4,\"caracteres\":24,\"economia_vs_teclado\":0.833" in json, json)
        assertTrue("[\"L\",0,1,0,0],[\"N\",5,3,4,12],[\"D\",-1,0,0,6],[\"P\",-1,0,0,0]" in json, json)
        assertTrue("\"decimos\":18" in json && "\"mensagens_apagadas\":1,\"toques_perdidos\":2" in json && "\"falas_rapidas\":1" in json, json)
        // Só números, códigos de toque e nomes de campo: nenhum texto do usuário.
        assertEquals(json, json.replace(Regex("[^\\x20-\\x7e]"), ""))
    }
}
