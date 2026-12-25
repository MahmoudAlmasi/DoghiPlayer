package com.doghiplayer.catalog

import com.doghiplayer.online.HttpRequest
import com.doghiplayer.online.SubtitleTarget
import com.doghiplayer.online.UrlConnectionTransport
import com.doghiplayer.player.DubText
import com.doghiplayer.player.ExternalSubtitle
import com.doghiplayer.player.OpenSubtitleSource
import com.doghiplayer.player.SecondSubtitle
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The two open sources as they are today: the subtitle add-on and the voice's archive. Run by the APK's workflow only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenSourcesLiveTest {

    /** Printed by the workflow's "Print the pages' layout" step. */
    private fun tell(line: String) = File("../build/device-test/review").apply { mkdirs() }.resolve("doghi-sources.txt").appendText(line + "\n")

    @Test
    fun `Persian and German subtitles are found by name and can be read`() = runBlocking {
        val folder = Files.createTempDirectory("subs").toFile()
        val open = OpenSubtitleSource({ folder })
        for ((language, name, length) in listOf(Triple("fa", "Inception.2010.1080p.BluRay.x264.mkv", 8_880_000L), Triple("de", "Oppenheimer.2023.1080p.BluRay.x264.mkv", 10_800_000L))) {
            val all = checkNotNull(open.search(SubtitleTarget(name, 1))) { "the service did not answer" }
            val ranked = OpenSubtitleSource.ranked(all, language, name)
            val read = ranked.take(5).firstNotNullOfOrNull { entry ->
                open.fetch(entry)?.let { SecondSubtitle.read(language, it.readBytes(), ExternalSubtitle.MIME_SUBRIP) }?.takeIf { OpenSubtitleSource.covers(it.endMs, length) }
            }
            checkNotNull(read) { "no $language subtitle could be read" }
            tell("$language of $name: ${ranked.size} listed, ${read.lines.size} lines, the last ends at ${read.endMs / 60_000} min")
            assertEquals(language == "fa", DubText.isPersian(read))
        }
        folder.deleteRecursively()
        Unit
    }

    /** Not a check: how many of the catalog's own videos have each language, for the log. */
    @Test
    fun `how much of the catalog has subtitles`() = runBlocking {
        val open = OpenSubtitleSource({ File("unused") })
        val json = UrlConnectionTransport.send(HttpRequest("GET", SomiJson.browseUrl(MovieFilter(), "en", 1, 40))).text
        var persian = 0
        var german = 0
        val movies = SomiJson.page(json).items.take(40)
        for (movie in movies) {
            val name = "${movie.title} ${movie.year}.mkv"
            val all = open.search(SubtitleTarget(name, 1))
            val counts = listOf("fa", "de").map { language -> all?.let { OpenSubtitleSource.ranked(it, language, name).size } }
            if ((counts[0] ?: 0) > 0) persian++
            if ((counts[1] ?: 0) > 0) german++
            tell("$name: listed ${all?.size}, fa ${counts[0]}, de ${counts[1]}")
        }
        tell("of ${movies.size}: Persian $persian, German $german")
    }

    @Test
    fun `the voice is fetched, checked and unpacked`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        for (pack in listOf(PersianVoice.MAN, PersianVoice.WOMAN)) {
        assertFalse(PersianVoice.has(context, pack))
        var last = 0L
        assertTrue(PersianVoice.fetch(context, pack) { last = it })
        assertEquals(pack.bytes, last)
        assertTrue(PersianVoice.has(context, pack))
        val home = PersianVoice.folder(context, pack)
        assertTrue(File(home, "espeak-ng-data/phontab").isFile)
        assertTrue(File(home, "espeak-ng-data/lang/ira/fa").isFile)
        assertFalse(File(home, "espeak-ng-data/ru_dict").exists())
        assertEquals(listOf(pack.folder), home.parentFile?.list()?.toList())
        home.deleteRecursively()
        }
        Unit
    }

    @Test
    fun `an archive that is not one, or reaches outside, is refused`() {
        val into = Files.createTempDirectory("tar").toFile()
        assertThrows(IOException::class.java) { Tar.unpack(ByteArrayInputStream(ByteArray(2_048) { 7 }), into, { true }, {}) }
        val header = ByteArray(1_024)
        "voice/../../out.txt".toByteArray().copyInto(header)
        "00000000004".toByteArray().copyInto(header, 124)
        header[156] = '0'.code.toByte()
        assertThrows(IOException::class.java) { Tar.unpack(ByteArrayInputStream(header), into, { true }, {}) }
        assertFalse(File(into.parentFile, "out.txt").exists())
        Tar.unpack(ByteArrayInputStream(ByteArray(0)), into, { true }, {})
        into.deleteRecursively()
    }
}
