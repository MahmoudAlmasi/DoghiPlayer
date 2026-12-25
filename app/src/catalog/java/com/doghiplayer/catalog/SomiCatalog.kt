package com.doghiplayer.catalog

import com.doghiplayer.json.JSONArray
import com.doghiplayer.json.JSONObject
import com.doghiplayer.online.HttpRequest
import com.doghiplayer.online.HttpTransport
import com.doghiplayer.online.UrlConnectionTransport
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** One genre, by TMDB's id, named in the language asked for. */
data class Genre(val id: Int, val name: String, val count: Int = 0)

/** A film as the catalog's lists carry it. */
data class Movie(
    val id: String,
    val title: String,
    val originalTitle: String = "",
    val overview: String = "",
    val year: Int = 0,
    val runtimeMin: Int = 0,
    val rating: Double = 0.0,
    /** Whose score [rating] is ("imdb", "tmdb"), or blank. */
    val ratingFrom: String = "",
    val certification: String = "",
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val genres: List<Genre> = emptyList(),
    val quality: String = "",
    /** A version with Persian sound, and one with Persian subtitles. */
    val dub: Boolean = false,
    val sub: Boolean = false,
    /** Its place in the list it came with ([BoxOffice]), or 0. */
    val rank: Int = 0,
    /** The day it first came out anywhere, "2026-12-15", where the list is about that; else blank. */
    val released: String = "",
) {
    /** A file nothing was found for, named by its hash: there is no title to show. */
    val nameless: Boolean get() = title.isBlank() || HASH.matches(title)

    private companion object {
        val HASH = Regex("[0-9a-f]{32,64}|[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)
    }
}

/** One video of a film in the channel. */
data class Version(
    val chatId: Long,
    val channel: String,
    val messageId: Long,
    val sizeBytes: Long,
    val durationSec: Int,
    val quality: String,
    val audio: String,
    val source: String,
)

data class Person(val name: String, val character: String, val photo: String?)

/** A film's own page. */
data class MovieDetail(
    val movie: Movie,
    val director: String,
    val countries: List<String>,
    val trailerKey: String?,
    val cast: List<Person>,
    val versions: List<Version>,
    val similar: List<Movie>,
)

/** Home's films. [years] and [genres] are its rows when they came with it; else each is asked for as it is shown. */
data class CatalogHome(
    val hero: List<Movie>,
    val recent: List<Movie>,
    val top: List<Movie>,
    val years: Map<Int, List<Movie>> = emptyMap(),
    val genres: Map<Int, List<Movie>> = emptyMap(),
)

/** The films of the catalog among the ten that earned most in [year], each with its place in that list. */
data class BoxOffice(val year: Int, val films: List<Movie>)

/** What the catalog can be filtered by: only values at least one film has. */
data class Facets(
    val genres: List<Genre> = emptyList(),
    val years: List<Int> = emptyList(),
    val decades: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val qualities: List<String> = emptyList(),
    val audio: List<String> = emptyList(),
)

data class MoviePage(val items: List<Movie>, val total: Int, val hasMore: Boolean)

enum class MovieSort(val key: String) { Newest(""), Rating("rating"), Year("year"), Title("title") }

/** The search words and filters of the browse page. */
data class MovieFilter(
    val query: String = "",
    val genre: Genre? = null,
    val year: Int? = null,
    val decade: String? = null,
    val country: String? = null,
    val quality: String? = null,
    val audio: String? = null,
    val sort: MovieSort = MovieSort.Newest,
) {
    val narrowed: Boolean
        get() = query.isNotBlank() || genre != null || year != null || decade != null || country != null || quality != null || audio != null
}

/** The catalog's addresses and how its answers read. Pure, so it can be checked without a device. */
object SomiJson {
    const val BASE = "https://somi-catalog.somitv.workers.dev"

    /** The box office row of Home, from DoghiPlayer's own Worker (message/top.js). */
    fun boxOfficeUrl(lang: String): String = "https://doghi-message.somitv.workers.dev/top?lang=$lang"

    /** The films that came out last, by their first day anywhere in the world (message/new.js). */
    fun newestUrl(lang: String): String = "https://doghi-message.somitv.workers.dev/new?lang=$lang"

    /** "view=app" is Home with every row in one short answer; a catalog that does not know it sends the long one. */
    fun homeUrl(lang: String): String = "$BASE/catalog/home?lang=$lang&view=app"

    fun facetsUrl(lang: String): String = "$BASE/catalog/facets?lang=$lang"

    /** The id keeps its colons ("tmdb:594"), as the catalog writes it. */
    fun movieUrl(id: String, lang: String): String = "$BASE/catalog/movie/${encode(id).replace("%3A", ":")}?lang=$lang"

    fun browseUrl(filter: MovieFilter, lang: String, page: Int, limit: Int): String {
        val query = listOfNotNull(
            "lang" to lang,
            "page" to "$page",
            "limit" to "$limit",
            filter.query.trim().takeIf { it.isNotEmpty() }?.let { "q" to it },
            filter.genre?.let { "genre" to "${it.id}" },
            filter.year?.let { "year" to "$it" },
            filter.decade?.let { "decade" to it },
            filter.country?.let { "country" to it },
            filter.quality?.let { "quality" to it },
            filter.audio?.let { "audio" to it },
            filter.sort.key.takeIf { it.isNotEmpty() }?.let { "sort" to it },
        )
        return "$BASE/catalog/browse?" + query.joinToString("&") { (key, value) -> "$key=${encode(value)}" }
    }

    fun home(json: String): CatalogHome {
        val root = JSONObject(json)
        val cards = root.optJSONArray("cards")
            ?: return CatalogHome(movies(root.optJSONArray("hero")), movies(root.optJSONArray("recently_added")), movies(root.optJSONArray("top_rated")))
        // Every film once, and the rows as lists of their ids.
        val films = movies(cards).associateBy { it.id }
        fun row(ids: JSONArray?) = ids.texts().mapNotNull(films::get).distinct()
        fun rows(name: String, key: String) = root.optJSONArray(name).objects().associate { it.optInt(key) to row(it.optJSONArray("ids")) }.filter { it.key > 0 && it.value.isNotEmpty() }
        return CatalogHome(row(root.optJSONArray("hero")), row(root.optJSONArray("recently_added")), row(root.optJSONArray("top_rated")), rows("year_rows", "year"), rows("genre_rows", "id"))
    }

    fun newest(json: String): List<Movie> = movies(JSONObject(json).optJSONArray("items")).filter { it.released.isNotEmpty() }.sortedByDescending { it.released }

    fun boxOffice(json: String): BoxOffice {
        val root = JSONObject(json)
        return BoxOffice(root.optInt("year"), movies(root.optJSONArray("items")).filter { it.rank > 0 }.sortedBy { it.rank })
    }

    /** A film as the app keeps one of its own (My list, a video's film), read back by [kept]. */
    fun keep(movie: Movie): JSONObject {
        val json = JSONObject()
            .put("id", movie.id).put("title", movie.title).put("year", movie.year).put("runtime_min", movie.runtimeMin)
            .put("rating", movie.rating).put("rating_source", movie.ratingFrom).put("certification", movie.certification)
            .put("versions_summary", JSONObject().put("max_quality", movie.quality).put("has_fa_dub", movie.dub).put("has_fa_sub", movie.sub))
        movie.poster?.let { json.put("poster", it) }
        movie.backdrop?.let { json.put("backdrop", it) }
        return json
    }

    fun kept(json: String): Movie? = runCatching { movie(JSONObject(json)) }.getOrNull()

    fun keptList(json: String): List<Movie> = runCatching { movies(JSONArray(json)) }.getOrDefault(emptyList())

    fun page(json: String): MoviePage {
        val root = JSONObject(json)
        return MoviePage(movies(root.optJSONArray("items")), root.optInt("total"), root.optBoolean("has_more"))
    }

    fun facets(json: String): Facets {
        val root = JSONObject(json)
        return Facets(
            genres = genres(root.optJSONArray("genres")),
            years = root.optJSONArray("years").texts().mapNotNull { it.toIntOrNull() }.filter { it > 0 }.distinct(),
            decades = root.optJSONArray("decades").texts(),
            countries = root.optJSONArray("countries").texts(),
            qualities = root.optJSONArray("qualities").texts(),
            audio = root.optJSONArray("audio_types").texts(),
        )
    }

    fun detail(json: String): MovieDetail {
        val root = JSONObject(json)
        return MovieDetail(
            movie = movie(root) ?: throw IOException("no film in the answer"),
            director = root.optString("director"),
            countries = root.optJSONArray("countries").texts(),
            trailerKey = root.optString("trailer_youtube_key").ifBlank { null },
            cast = root.optJSONArray("cast").objects().mapNotNull { person ->
                val name = person.optString("name")
                if (name.isBlank()) null else Person(name, person.optString("character"), person.optString("profile_url").ifBlank { null })
            },
            versions = root.optJSONArray("versions").objects().mapNotNull(::version),
            similar = movies(root.optJSONArray("similar")),
        )
    }

    private fun version(json: JSONObject): Version? {
        val message = json.optLong("message_id")
        if (message <= 0L) return null
        return Version(
            chatId = json.optLong("chat_id"),
            channel = json.optString("channel_username").removePrefix("@"),
            messageId = message,
            sizeBytes = json.optLong("size_bytes"),
            durationSec = json.optInt("duration_sec"),
            quality = json.optString("quality"),
            audio = json.optString("audio_type"),
            source = json.optString("source_tag"),
        )
    }

    private fun movies(list: JSONArray?): List<Movie> = list.objects().mapNotNull(::movie).distinctBy { it.id }

    private fun movie(json: JSONObject): Movie? {
        val id = json.optString("id")
        if (id.isBlank()) return null
        val summary = json.optJSONObject("versions_summary")
        return Movie(
            id = id,
            title = json.optString("title"),
            originalTitle = json.optString("original_title"),
            overview = json.optString("overview"),
            year = json.optInt("year"),
            runtimeMin = json.optInt("runtime_min"),
            rating = json.optDouble("rating", 0.0).takeIf { it > 0.0 && it <= 10.0 } ?: 0.0,
            ratingFrom = json.optString("rating_source"),
            certification = json.optString("certification"),
            poster = json.optString("poster").ifBlank { null },
            backdrop = json.optString("backdrop").ifBlank { null },
            logo = json.optString("logo").ifBlank { null },
            genres = genres(json.optJSONArray("genres")),
            quality = summary?.optString("max_quality").orEmpty(),
            dub = summary?.optBoolean("has_fa_dub") ?: false,
            sub = summary?.optBoolean("has_fa_sub") ?: false,
            rank = json.optInt("rank").coerceIn(0, 99),
            released = json.optString("released").takeIf(DAY::matches).orEmpty(),
        )
    }

    private fun genres(list: JSONArray?): List<Genre> = list.objects().mapNotNull { genre ->
        val name = genre.optString("name")
        if (name.isBlank()) null else Genre(genre.optInt("id"), name, genre.optInt("count"))
    }

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { list -> (0 until list.length()).mapNotNull { list.opt(it) as? JSONObject } }.orEmpty()

    private fun JSONArray?.texts(): List<String> = this?.let { list -> (0 until list.length()).map { list.optString(it) }.filter { it.isNotBlank() } }.orEmpty()

    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")
}

/**
 * Asks the catalog, keeping each answer on the disk so the last one can be shown at once and while
 * there is no network. Pictures are kept the same way.
 */
class SomiApi(cacheDir: File, private val web: HttpTransport = UrlConnectionTransport) {
    private val answers = File(cacheDir, "somi/json")
    private val pictures = File(cacheDir, "somi/art")

    /**
     * How many pictures the screen fetches at once. A row used to ask for all of its own together, each on a
     * connection of its own with a handshake of its own; a few at a time reuse the connections and the first
     * pictures are whole sooner.
     */
    private val onScreen = Semaphore(AT_ONCE)

    /** One turn for each picture being fetched: the screen and [ahead] may want the same one. */
    private val underWay = ConcurrentHashMap<String, Mutex>()

    /** The last answer from [url] as [read] makes of it, or null when there is none that reads. */
    suspend fun <T> kept(url: String, read: (String) -> T): T? = withContext(Dispatchers.IO) {
        runCatching { fileFor(answers, url).takeIf { it.isFile }?.readText()?.let(read) }.getOrNull()
    }

    /** A fresh answer from [url]. An answer that does not read is a failure and is not kept. */
    suspend fun <T> fresh(url: String, read: (String) -> T): T = withContext(Dispatchers.IO) {
        val text = get(url, "application/json").decodeToString()
        val value = try {
            read(text)
        } catch (e: RuntimeException) {
            throw IOException("the catalog's answer does not read", e)
        }
        runCatching { write(fileFor(answers, url), text.toByteArray()) }
        value
    }

    /** The picture at [url] on the disk, fetched when it is not there yet. */
    suspend fun picture(url: String): File? = withContext(Dispatchers.IO) {
        val file = fileFor(pictures, url)
        if (here(file)) file else onScreen.withPermit { fetch(url, file) }
    }

    /**
     * Puts [urls] on the disk before a card asks for them, a few at a time beside what the screen wants. One
     * that cannot be had is left: its card asks again when it is shown.
     */
    suspend fun ahead(urls: List<String>) = withContext(Dispatchers.IO) {
        val next = AtomicInteger()
        coroutineScope {
            repeat(AHEAD_AT_ONCE) {
                launch {
                    while (true) {
                        val url = urls.getOrNull(next.getAndIncrement()) ?: break
                        val file = fileFor(pictures, url)
                        if (here(file)) continue
                        try {
                            fetch(url, file)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            continue
                        }
                    }
                }
            }
        }
    }

    /** Lets the oldest pictures and answers go once they take more than [pictureBytes] and a share of it. */
    suspend fun trim(pictureBytes: Long) = withContext(Dispatchers.IO) {
        trim(pictures, pictureBytes)
        trim(answers, pictureBytes / 8)
    }

    private fun trim(folder: File, most: Long) {
        val files = folder.listFiles().orEmpty().filter { it.isFile }.sortedByDescending { it.lastModified() }
        var kept = 0L
        for (file in files) {
            kept += file.length()
            // A half written one left by a run that ended goes too.
            if (kept > most || file.name.endsWith(PART) && System.currentTimeMillis() - file.lastModified() > DAY_MS) file.delete()
        }
    }

    private fun here(file: File): Boolean = file.isFile && file.length() > 0L

    private suspend fun fetch(url: String, file: File): File {
        val turn = underWay.getOrPut(url) { Mutex() }
        try {
            return turn.withLock {
                // Begun, it is finished and kept even when the card that wanted it has scrolled away.
                if (!here(file)) withContext(NonCancellable) { write(file, getPicture(url)) }
                file
            }
        } finally {
            underWay.remove(url)
        }
    }

    /** A picture, asked for once more when the connection and not the server failed it. */
    private suspend fun getPicture(url: String): ByteArray = try {
        get(url, "image/*")
    } catch (e: Refused) {
        throw e
    } catch (_: IOException) {
        delay(AGAIN_MS)
        get(url, "image/*")
    }

    private class Refused(code: Int) : IOException("the catalog answered $code")

    private suspend fun get(url: String, accept: String): ByteArray {
        val answer = web.send(HttpRequest("GET", url, mapOf("Accept" to accept, "User-Agent" to "DoghiPlayer")))
        if (answer.code !in 200..299) throw Refused(answer.code)
        return answer.body
    }

    /** Written beside and moved in, so a reader never meets half a file. */
    private fun write(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val part = File(file.path + "." + System.nanoTime() + PART)
        part.writeBytes(bytes)
        if (!part.renameTo(file)) part.delete()
    }

    private fun fileFor(folder: File, url: String): File =
        File(folder, MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(40))

    private companion object {
        const val PART = ".part"
        const val AT_ONCE = 6
        const val AHEAD_AT_ONCE = 2
        const val AGAIN_MS = 600L
        const val DAY_MS = 86_400_000L
    }
}
