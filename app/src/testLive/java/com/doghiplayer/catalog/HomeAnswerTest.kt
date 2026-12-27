package com.doghiplayer.catalog

import com.doghiplayer.online.HttpResponse
import com.doghiplayer.online.HttpTransport
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Home's answer in both its forms, and how its pictures are fetched and kept. */
class HomeAnswerTest {

    private val folder: File = Files.createTempDirectory("somi").toFile()

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private val short = """{"lang":"en","cards":[
        {"id":"tmdb:1","title":"One","year":2026,"rating":7.4,"rating_source":"imdb","poster":"p1","backdrop":"b1","versions_summary":{"max_quality":"1080p","has_fa_dub":true}},
        {"id":"tmdb:2","title":"Two","year":2025},{"title":"no id"},7,null],
        "hero":["tmdb:1"],"recently_added":["tmdb:2","tmdb:1","tmdb:2","tmdb:404",null],"top_rated":["tmdb:1"],
        "year_rows":[{"year":2026,"ids":["tmdb:1"]},{"year":2025,"ids":["tmdb:2"]},{"year":"x","ids":["tmdb:2"]},{"year":2024,"ids":[]},5],
        "genre_rows":[{"id":27,"name":"Horror","count":2,"ids":["tmdb:2","tmdb:1"]}]}"""

    @Test
    fun `the short answer gives every row from one list of films`() {
        val home = SomiJson.home(short)
        assertEquals(listOf("One"), home.hero.map { it.title })
        assertEquals(listOf("tmdb:2", "tmdb:1"), home.recent.map { it.id })
        assertEquals(setOf(2026, 2025), home.years.keys)
        assertEquals(listOf("Two", "One"), home.genres.getValue(27).map { it.title })
        val film = home.top.single()
        assertEquals(7.4, film.rating, 0.001)
        assertEquals("IMDb", ratingName(film.ratingFrom))
        assertTrue(film.dub)
        assertEquals("", ratingName(home.recent.first().ratingFrom))
    }

    @Test
    fun `the long answer still reads`() {
        val home = SomiJson.home("""{"hero":[{"id":"a","title":"A","rating":null}],"recently_added":[{"id":"b","title":"B","rating":5}],"top_rated":[]}""")
        assertEquals("A", home.hero.single().title)
        assertEquals(0.0, home.hero.single().rating, 0.0)
        assertTrue(home.years.isEmpty() && home.genres.isEmpty())
    }

    @Test
    fun `the box office keeps each film's place, and garbage is no list`() {
        val said = """{"year":2026,"items":[{"id":"b","title":"B","rank":4},{"id":"a","title":"A","rank":1},{"id":"c","title":"C"},{"title":"no id","rank":2},5,null]}"""
        val list = SomiJson.boxOffice(said)
        assertEquals(2026, list.year)
        assertEquals(listOf(1 to "A", 4 to "B"), list.films.map { it.rank to it.title })
        for (json in listOf("{}", """{"items":5}""", """{"year":"x","items":[[],{"id":"a","rank":"one"}]}""")) assertTrue(json, SomiJson.boxOffice(json).films.isEmpty())
        for (json in listOf("", "[]", "<html>")) assertNotNull(json, runCatching { SomiJson.boxOffice(json) }.exceptionOrNull())
    }

    @Test
    fun `the newest releases are by their day, and garbage is no list`() {
        val said = """{"items":[{"id":"a","title":"A","released":"2026-11-02"},{"id":"b","title":"B","released":"2026-12-15"},{"id":"c","title":"C"},{"id":"d","title":"D","released":"soon"},5,null]}"""
        assertEquals(listOf("B", "A"), SomiJson.newest(said).map { it.title })
        for (json in listOf("{}", """{"items":5}""", """{"items":[[]]}""")) assertTrue(json, SomiJson.newest(json).isEmpty())
        assertEquals("15 Dec 2026", CatalogWords.of("en").day("2026-12-15"))
        assertEquals("2026-19-99", CatalogWords.of("en").day("2026-19-99"))
    }

    @Test
    fun `a film found deleted is left out for a week, and then looked for again`() {
        val films = listOf(Movie("a", "A"), Movie("b", "B"))
        val now = 1_800_000_000_000
        assertEquals(listOf("B"), stillHere(films, mapOf("a" to now - 1_000, "z" to now), now).map { it.title })
        assertEquals(2, stillHere(films, mapOf("a" to now - 8 * 86_400_000L), now).size)
        assertEquals("a clock set back", 2, stillHere(films, mapOf("a" to now + 86_400_000L), now).size)
        assertEquals(2, stillHere(films, emptyMap(), now).size)
    }

    @Test
    fun `Home has a row for 2026 and 2027, and later for the newest two`() {
        assertEquals(listOf(2026), homeYears(listOf(2024, 2026, 2025, 1999)))
        assertEquals(listOf(2027, 2026), homeYears(listOf(2026, 2027, 2025)))
        assertEquals(listOf(2028, 2027), homeYears(listOf(2026, 2028, 2027)))
        assertTrue(homeYears(emptyList()).isEmpty())
        val films = List(5) { Movie("$it", "$it") }
        assertEquals(5, fullYear(films).size)
        assertEquals("a year cut short with Home is asked for by itself", setOf(2026), wholeRows(mapOf(2026 to List(20) { Movie("$it", "$it") }, 2025 to films)).keys)
        assertTrue("four films are no row", fullYear(films.drop(1)).isEmpty())
    }

    @Test
    fun `garbage is an empty Home or a failure, never something odd`() {
        for (json in listOf("{}", """{"cards":[]}""", """{"cards":{}}""", """{"cards":[1,2],"hero":{},"year_rows":"x","genre_rows":[[]]}""")) {
            val home = SomiJson.home(json)
            assertTrue(json, home.hero.isEmpty() && home.recent.isEmpty() && home.years.isEmpty() && home.genres.isEmpty())
        }
        for (json in listOf("", "[]", "<html>")) assertNotNull(json, runCatching { SomiJson.home(json) }.exceptionOrNull())
        assertEquals(0.0, SomiJson.kept("""{"id":"a","rating":99}""")!!.rating, 0.0)
        assertEquals(0.0, SomiJson.kept("""{"id":"a","rating":"NaN"}""")!!.rating, 0.0)
    }

    @Test
    fun `a film kept in My list keeps whose score it shows`() {
        val film = SomiJson.home(short).top.single()
        assertEquals("imdb", SomiJson.kept(SomiJson.keep(film).toString())!!.ratingFrom)
    }

    /** A server that counts what it is asked and how many at once. */
    private class Pictures(private val answer: (String, Int) -> HttpResponse) : HttpTransport {
        val asked = ConcurrentHashMap<String, AtomicInteger>()
        private val now = AtomicInteger()
        val most = AtomicInteger()

        override suspend fun send(request: com.doghiplayer.online.HttpRequest): HttpResponse {
            val time = asked.getOrPut(request.url) { AtomicInteger() }.incrementAndGet()
            most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
            try {
                delay(15)
                return answer(request.url, time)
            } finally {
                now.decrementAndGet()
            }
        }
    }

    private fun whole(url: String) = HttpResponse(200, emptyMap(), url.toByteArray())

    @Test
    fun `one picture is fetched once however many want it, and few at a time`() = runBlocking {
        val server = Pictures { url, _ -> whole(url) }
        val api = SomiApi(folder, server)
        val urls = (1..30).map { "https://pictures/$it" }
        val seen = urls.map { async { api.picture(it) } } + urls.map { async { api.picture(it) } }
        api.ahead(urls)
        assertEquals(urls + urls, seen.awaitAll().map { it!!.readText() })
        assertTrue(server.asked.toString(), server.asked.values.all { it.get() == 1 })
        assertTrue("at once: ${server.most.get()}", server.most.get() <= 8)
        // From the disk from now on.
        api.picture(urls.first())
        assertEquals(1, server.asked.getValue(urls.first()).get())
    }

    @Test
    fun `a lost connection is tried again, a refusal is not`() = runBlocking {
        val server = Pictures { url, time ->
            when {
                url.endsWith("gone") -> HttpResponse(404, emptyMap(), ByteArray(0))
                time == 1 -> throw IOException("reset")
                else -> whole(url)
            }
        }
        val api = SomiApi(folder, server)
        assertEquals("https://p/shaky", api.picture("https://p/shaky")!!.readText())
        try {
            api.picture("https://p/gone")
            fail("a picture that is not there")
        } catch (_: IOException) {
            assertEquals(1, server.asked.getValue("https://p/gone").get())
        }
        // Looking ahead leaves what cannot be had and goes on.
        api.ahead(listOf("https://p/gone", "https://p/next"))
        assertTrue(File(folder, "somi/art").listFiles().orEmpty().any { it.readText() == "https://p/next" })
    }

    @Test
    fun `the oldest pictures go first when there are too many`() = runBlocking {
        val api = SomiApi(folder, Pictures { _, _ -> HttpResponse(200, emptyMap(), ByteArray(1_000)) })
        val files = (1..10).map { n -> api.picture("https://p/$n")!!.also { it.setLastModified(1_700_000_000_000L + n * 60_000L) } }
        api.trim(4_500)
        assertEquals(listOf(false, false, false, false, false, false, true, true, true, true), files.map { it.isFile })
        api.trim(Long.MAX_VALUE)
        assertTrue(files.last().isFile)
        assertFalse(files.first().isFile)
    }
}
