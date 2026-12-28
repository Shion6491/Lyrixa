package com.shub39.rush.shared.logic

import com.shub39.rush.shared.logic.network.BetterLyricsApi
import com.shub39.rush.shared.logic.network.BetterLyricsPortatoApi
import com.shub39.rush.shared.logic.network.LyricsFormat
import com.shub39.rush.shared.logic.network.PetitLyricsApi
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsProvidersTest {

    @Test
    fun matchesRejectsWrongArtist() {
        assertTrue(LyricsFormat.matches("言って。", "ヨルシカ", "言って。", "ヨルシカ"))
        assertFalse(LyricsFormat.matches("Say It", "Yorushika", "Say It. (Album Ver.)", "rachie"))
        assertFalse(LyricsFormat.matches("言って。", "ヨルシカ", null, "ヨルシカ"))
    }

    @Test
    fun qrcToLrcConvertsWordTimings() {
        val qrc = """
            [ti:言って。]
            [1000,2000]言(1000,500)って(1500,500)。(2000,500)
            [3500,2000]hello(3500,1000) world(4500,1000)
        """.trimIndent()
        val lrc = LyricsFormat.qrcToLrc(qrc)
        assertEquals("[00:01.00]言って。\n[00:03.50]hello world", lrc)
        assertEquals("言って。\nhello world", LyricsFormat.lrcToPlain(lrc!!))
    }

    @Test
    fun ttmlToPlainExtractsLines() {
        val ttml =
            """<tt xmlns="http://www.w3.org/ns/ttml"><body><div>""" +
                """<p begin="0:01.000" end="0:03.000"><span begin="0:01.000" end="0:02.000">言って</span><span begin="0:02.000" end="0:03.000">。</span></p>""" +
                """<p begin="0:03.000" end="0:05.000">次の行 &amp; more</p>""" +
                """</div></body></tt>"""
        assertTrue(LyricsFormat.isTtml(ttml))
        assertEquals("言って。\n次の行 & more", LyricsFormat.ttmlToPlain(ttml))
        assertEquals(ttml, BetterLyricsApi.extractTtml("""{"ttml":${'"'}${ttml.replace("\"", "\\\"")}${'"'}}"""))
    }

    @Test
    fun portatoExtractsJsonLyrics() {
        assertEquals("[1000,500]hi(1000,500)", BetterLyricsPortatoApi.extractLyricsText("""{"lyrics":"[1000,500]hi(1000,500)"}"""))
        assertNull(BetterLyricsPortatoApi.extractLyricsText("""{"error":"API key required"}"""))
    }

    @Test
    fun wsyToLrcConvertsCentiseconds() {
        val wsy = """
            <wsy><line><word><starttime>100</starttime><endtime>150</endtime><text>言っ</text></word><word><starttime>150</starttime><endtime>200</endtime><text>て。</text></word></line>
            <line><word><starttime>350</starttime><endtime>400</endtime><text>次</text></word></line></wsy>
        """.trimIndent()
        assertEquals("[00:01.00]言って。\n[00:03.50]次", LyricsFormat.wsyToLrc(wsy))
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun petitLyricsExtractsBase64Wsy() {
        val wsy = "<wsy><line><word><starttime>100</starttime><endtime>200</endtime><text>hi</text></word></line></wsy>"
        val encoded = Base64.Default.encode(wsy.encodeToByteArray())
        val xml = "<response><song><lyricsType>3</lyricsType><lyricsData>$encoded</lyricsData></song></response>"
        assertEquals(wsy, PetitLyricsApi.extractWsy(xml))
        assertNull(PetitLyricsApi.extractWsy("<response/>"))
    }

    @Test
    fun youtubeJson3ToLrc() {
        val json = """{"events":[{"tStartMs":1000,"segs":[{"utf8":"言って。"}]},{"tStartMs":3500,"segs":[{"utf8":"hello "},{"utf8":"world"}]},{"tStartMs":5000,"segs":[{"utf8":"\n"}]}]}"""
        assertEquals("[00:01.00]言って。\n[00:03.50]hello world", LyricsFormat.youtubeJson3ToLrc(json))
        assertNull(LyricsFormat.youtubeJson3ToLrc("{}"))
    }
}
