package com.tmplayer.doghi

import com.tmplayer.online.SubtitleTarget
import com.tmplayer.player.DubText
import com.tmplayer.player.ExternalSubtitle
import com.tmplayer.player.OpenSubtitleSource
import com.tmplayer.player.SecondSubtitle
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

    @Test
    fun `Persian and German subtitles are found by name and can be read`() = runBlocking {
        val folder = Files.createTempDirectory("subs").toFile()
        val open = OpenSubtitleSource({ folder })
        val name = "Inception.2010.1080p.BluRay.x264.mkv"
        val all = checkNotNull(open.search(SubtitleTarget(name, 1))) { "the service did not answer" }
        println("open subtitles: ${all.size} listed, languages ${all.map { it.language }.distinct()}")
        for (language in listOf("fa", "de")) {
            val ranked = OpenSubtitleSource.ranked(all, language, name)
            println("$language: ${ranked.size}, first ${ranked.take(5).map { it.name }}")
            val read = ranked.take(5).firstNotNullOfOrNull { entry ->
                open.fetch(entry)?.let { SecondSubtitle.read(language, it.readBytes(), ExternalSubtitle.MIME_SUBRIP) }?.takeIf { OpenSubtitleSource.covers(it.endMs, 8_880_000) }
            }
            checkNotNull(read) { "no $language subtitle could be read" }
            println("$language: ${read.lines.size} lines, the last ends at ${read.endMs / 60_000} min")
            assertEquals(language == "fa", DubText.isPersian(read))
        }
        folder.deleteRecursively()
        Unit
    }

    @Test
    fun `the voice is fetched, checked and unpacked`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        assertFalse(PersianVoice.ready(context))
        var last = 0
        assertTrue(PersianVoice.fetch(context) { last = it })
        assertEquals(100, last)
        assertTrue(PersianVoice.ready(context))
        val home = File(context.filesDir, "voices/ganji_adabi-1")
        assertTrue(File(home, "espeak-ng-data/phontab").isFile)
        assertTrue(File(home, "espeak-ng-data/lang/ira/fa").isFile)
        assertFalse(File(home, "espeak-ng-data/ru_dict").exists())
        assertEquals(listOf("ganji_adabi-1"), home.parentFile?.list()?.toList())
        home.deleteRecursively()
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
