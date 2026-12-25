package com.doghiplayer.player

import com.doghiplayer.online.HttpResponse
import com.doghiplayer.online.HttpTransport
import com.doghiplayer.online.SubtitleTarget
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Subtitles from the open add-on: what is read of its answers, and which file is taken first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenSubtitleSourceTest {
    private val folder: File = Files.createTempDirectory("open-subtitles").toFile()
    private val asked = mutableListOf<String>()

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun source(answers: Map<String, String>) = OpenSubtitleSource(
        { folder },
        HttpTransport { request ->
            asked += request.url
            answers.entries.firstOrNull { it.key in request.url }?.let { HttpResponse(200, body = it.value.toByteArray()) } ?: HttpResponse(404)
        },
    )

    private fun entry(id: String, lang: String, name: String, group: String = "", url: String = "https://subs5.strem.io/file/$id") =
        """{"id":"$id","url":"$url","lang":"$lang","g":"$group","subtitleFileName":"$name","fpsMilli":23976}"""

    private fun list(vararg entries: String) = """{"subtitles":[${entries.joinToString(",")}]}"""

    @Test
    fun `an answer keeps only files of the service itself`() {
        val found = checkNotNull(
            OpenSubtitleSource.parseList(
                list(
                    entry("1", "per", "A"), entry("2", "ger", "B", url = "https://evil.example/x"), entry("3", "ger", "C", url = "http://subs5.strem.io/x"),
                    entry("4", "ger", "D", url = "https://strem.io.evil.example/x"), entry("5", "ger", "E", url = "https://a@strem.io/x"), "{}", "7", "null",
                ),
            ),
        )
        assertEquals(listOf("1"), found.map { it.id })
    }

    @Test
    fun `garbage is no list and no id`() {
        for (text in listOf("", "null", "[]", "{", "<html>", "{\"subtitles\":7}", "{\"metas\":{}}", "\u0000")) {
            assertNull(text, OpenSubtitleSource.parseList(text))
            assertNull(text, OpenSubtitleSource.idIn(text, "Some Video", 2020))
        }
    }

    @Test
    fun `the title of the right year is taken`() {
        val metas = """{"metas":[{"id":"tt0000009","name":"Some Video Again","releaseInfo":"2020"},{"id":"tt0000001","name":"Some Video","releaseInfo":"1980"},
            {"id":"tt0000002","name":"Some: Video","releaseInfo":"2019-"},{"id":"nm5","name":"Some Video","releaseInfo":"2020"}]}"""
        assertEquals("tt0000002", OpenSubtitleSource.idIn(metas, "Some Video", 2020))
        assertNull(OpenSubtitleSource.idIn(metas, "Some Video", 2000))
        assertNull(OpenSubtitleSource.idIn(metas, "", 2020))
    }

    @Test
    fun `the same kind of source goes first, a cinema recording last, half a film never`() {
        val entries = checkNotNull(
            OpenSubtitleSource.parseList(
                list(
                    entry("cam", "per", "Some.Video.2020.HDCAM"), entry("half", "per", "Some.Video.2020.BluRay.CD1"), entry("web", "fas", "Some.Video.2020.WEB-DL"),
                    entry("disc", "per", "Some.Video.2020.1080p.BluRay.x264-GRP"), entry("teaser", "per", "Some Video Official Teaser"), entry("de", "deu", "Some.Video.2020.BluRay"),
                ),
            ),
        )
        val video = "Some.Video.2020.720p.BluRay.x264-GRP.mkv"
        assertEquals(listOf("disc", "web", "cam"), OpenSubtitleSource.ranked(entries, "fa", video).map { it.id })
        assertEquals(listOf("de"), OpenSubtitleSource.ranked(entries, "de", video).map { it.id })
        assertTrue(OpenSubtitleSource.ranked(entries, "en", video).isEmpty())
    }

    @Test
    fun `a nameless file of the same cut goes before one of another`() {
        val entries = checkNotNull(
            OpenSubtitleSource.parseList(
                list(entry("other", "per", "video", "9"), entry("same", "per", "video", "1"), entry("english", "eng", "Some.Video.2020.BluRay.x264-GRP", "1")),
            ),
        )
        assertEquals("same", OpenSubtitleSource.ranked(entries, "fa", "Some.Video.2020.BluRay.x264-GRP.mkv").first().id)
    }

    @Test
    fun `a subtitle of half the video or of a longer one is told apart`() {
        assertTrue(OpenSubtitleSource.covers(5_800_000, 6_000_000))
        assertFalse(OpenSubtitleSource.covers(3_000_000, 6_000_000))
        assertFalse(OpenSubtitleSource.covers(7_000_000, 6_000_000))
        assertTrue(OpenSubtitleSource.covers(3_000_000, null))
    }

    @Test
    fun `without an id the catalog is asked by name, and a file is fetched once`() = runBlocking {
        val open = source(
            mapOf(
                "/catalog/movie/" to """{"metas":[{"id":"tt0000001","name":"Some Video","releaseInfo":"2020"}]}""",
                "/subtitles/movie/tt0000001.json" to list(entry("11", "per", "Some.Video.2020")),
                "/file/11" to "1\n00:00:01,000 --> 00:00:02,000\nسلام\n",
            ),
        )
        val found = checkNotNull(open.search(SubtitleTarget("Some.Video.2020.1080p.mkv", 1)))
        val file = checkNotNull(open.fetch(found.single()))
        assertTrue("سلام" in file.readText())
        open.fetch(found.single())
        assertEquals(3, asked.size)
    }

    @Test
    fun `a service that does not answer is not a video without subtitles`() = runBlocking {
        assertNull(source(emptyMap()).search(SubtitleTarget("Some.Video.2020.mkv", 1, imdb = "tt0000001")))
        assertEquals(emptyList<Any>(), source(mapOf("tt0000001" to list())).search(SubtitleTarget("Some.Video.2020.mkv", 1, imdb = "tt0000001")))
    }
}
