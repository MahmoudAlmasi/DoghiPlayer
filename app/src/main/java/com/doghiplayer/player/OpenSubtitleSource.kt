package com.doghiplayer.player

import com.doghiplayer.data.MediaName
import com.doghiplayer.online.HttpRequest
import com.doghiplayer.online.HttpTransport
import com.doghiplayer.online.SubtitleTarget
import com.doghiplayer.online.SubtitleText
import com.doghiplayer.online.UrlConnectionTransport
import com.doghiplayer.platform.Logger
import java.io.File
import java.net.URI
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Subtitles without a key or an account, over the open add-on protocol of Stremio
 * (github.com/Stremio/stremio-addon-sdk): its public OpenSubtitles add-on lists the subtitles of an
 * IMDb id and gives each one as UTF-8. Where the video's IMDb id is not known, the project's own
 * title catalog, Cinemeta, is asked for it by name and year.
 *
 * Everything in an answer is outside input: read as optional, bounded, and fetched only from the
 * add-on's own domain over https.
 */
class OpenSubtitleSource(
    private val folder: () -> File,
    private val http: HttpTransport = UrlConnectionTransport,
) {
    /** One subtitle listed. [group] is shared by files the service matched to the same cut. */
    data class Entry(val id: String, val url: String, val language: String, val name: String, val group: String = "", val fps: Int = 0)

    private var kept: Pair<String, List<Entry>>? = null

    /** The subtitles listed for [target]; empty when it has none, null when the service did not answer. */
    suspend fun search(target: SubtitleTarget): List<Entry>? {
        val parsed = MediaName.parse(target.fileName, target.caption)
        val series = parsed.episode != null
        val imdb = target.imdb?.trim()?.lowercase()?.takeIf(IMDB::matches)
            ?: when (val found = imdbOf(parsed.title, parsed.year, series)) {
                null -> return null
                "" -> return emptyList()
                else -> found
            }
        val path = if (series) "series/$imdb:${parsed.season ?: 1}:${parsed.episode}" else "movie/$imdb"
        kept?.takeIf { it.first == path }?.let { return it.second }
        val body = get("$ADDON/subtitles/$path.json", MAX_LIST) ?: return null
        val entries = parseList(body.decodeToString()) ?: return null
        kept = path to entries
        return entries
    }

    /** [entry] as a UTF-8 file, or null when it could not be had or holds nothing that can be shown. */
    suspend fun fetch(entry: Entry): File? = withContext(Dispatchers.IO) {
        val name = "os-" + entry.id.filter { it.isLetterOrDigit() }.take(40) + ".srt"
        val file = File(folder(), name)
        if (file.length() > 0) return@withContext file
        val body = get(entry.url, SubtitleText.MAX_BYTES) ?: return@withContext null
        val text = SubtitleText.from(body, "subtitle.srt", language = entry.language) ?: return@withContext null
        runCatching {
            file.parentFile?.mkdirs()
            val part = File(file.path + ".part")
            part.writeText(text.text)
            check(part.renameTo(file))
            file
        }.getOrNull()
    }

    /** The IMDb id of a title: empty when the catalog knows none by that name, null when it did not answer. */
    private suspend fun imdbOf(title: String, year: Int?, series: Boolean): String? {
        if (title.isBlank()) return ""
        val query = URLEncoder.encode(title.take(120), "UTF-8").replace("+", "%20")
        val body = get("$CATALOG/catalog/${if (series) "series" else "movie"}/top/search=$query.json", MAX_LIST) ?: return null
        return idIn(body.decodeToString(), title, year).orEmpty()
    }

    private suspend fun get(url: String, most: Int): ByteArray? = try {
        val answer = http.send(HttpRequest("GET", url, mapOf("User-Agent" to "DoghiPlayer", "Accept" to "application/json, text/plain, */*")))
        when {
            answer.code !in 200..299 -> null.also { Logger.w(TAG, "open subtitles: HTTP ${answer.code}") }
            answer.body.size > most -> null.also { Logger.w(TAG, "open subtitles: an answer over $most bytes") }
            else -> answer.body
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.w(TAG, "open subtitles: ${e.javaClass.simpleName}")
        null
    }

    companion object {
        private const val TAG = "DoghiPlayer"
        private const val ADDON = "https://opensubtitles-v3.strem.io"
        private const val CATALOG = "https://v3-cinemeta.strem.io"
        private const val MAX_LIST = 4 * 1024 * 1024
        private const val MAX_ENTRIES = 2_000
        private val IMDB = Regex("""tt\d{5,10}""")

        /** Two parts of a film cut in two, and what is not the film at all. */
        private val PIECE = Regex("""(?<![a-z0-9])(?:cd|disc|disk|part)[ ._-]?\d(?!\d)|trailer|teaser""", RegexOption.IGNORE_CASE)
        private val CINEMA = Regex("""(?<![a-z0-9])(?:hd)?(?:cam|ts|telesync|tc|hdts|hdcam|camrip)(?![a-z0-9])""", RegexOption.IGNORE_CASE)
        private val DISC = Regex("""blu-?ray|bdrip|brrip|bdremux|remux""", RegexOption.IGNORE_CASE)
        private val WEB = Regex("""web-?(?:dl|rip)|(?<![a-z])web(?![a-z])|amzn|(?<![a-z])nf(?![a-z])|dsnp|hmax|atvp""", RegexOption.IGNORE_CASE)
        private val DVD = Regex("""dvd""", RegexOption.IGNORE_CASE)
        private val WORD = Regex("""[a-z0-9]{2,}""")
        private val COMMON = setOf("mkv", "mp4", "avi", "srt", "x264", "x265", "h264", "h265", "hevc", "aac", "ac3", "dts", "1080p", "720p", "480p", "2160p", "10bit")

        /** Only the add-on's own servers, over https: an answer cannot send the device elsewhere. */
        fun allowed(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) && uri.rawUserInfo == null && (host == "strem.io" || host.endsWith(".strem.io"))
        }

        fun parseList(text: String): List<Entry>? {
            val array: JSONArray = runCatching { JSONObject(text) }.getOrNull()?.optJSONArray("subtitles") ?: return null
            return (0 until minOf(array.length(), MAX_ENTRIES)).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                val url = (o.opt("url") as? String)?.takeIf { it.length <= 2_000 && allowed(it) } ?: return@mapNotNull null
                val id = o.opt("id")?.toString()?.takeIf { it.isNotBlank() && it.length <= 60 } ?: return@mapNotNull null
                val language = (o.opt("lang") as? String)?.takeIf { it.length in 2..12 } ?: return@mapNotNull null
                val name = listOf("movieReleaseName", "subtitleFileName").mapNotNull { o.opt(it) as? String }.joinToString(" ").take(400)
                Entry(id, url, language, name, (o.opt("g") as? String).orEmpty().take(20), o.optInt("fpsMilli", 0))
            }.distinctBy { it.id }
        }

        /** The id of the title that is [title] of [year] in the catalog's answer, a year either side allowed. */
        fun idIn(text: String, title: String, year: Int?): String? {
            val array = runCatching { JSONObject(text) }.getOrNull()?.optJSONArray("metas") ?: return null
            fun plain(value: String) = value.lowercase().filter { it.isLetterOrDigit() }
            val wanted = plain(title)
            if (wanted.isEmpty()) return null
            return (0 until minOf(array.length(), 50)).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                val id = (o.opt("id") as? String)?.takeIf(IMDB::matches) ?: return@mapNotNull null
                val made = (o.opt("releaseInfo") as? String)?.take(4)?.toIntOrNull()
                if (plain((o.opt("name") as? String).orEmpty()) != wanted) return@mapNotNull null
                if (year != null && (made == null || made - year !in -1..1)) return@mapNotNull null
                id to if (year != null && made != null) kotlin.math.abs(made - year) else 0
            }.minByOrNull { it.second }?.first
        }

        private fun source(name: String): Int = when {
            CINEMA.containsMatchIn(name) -> 1
            DISC.containsMatchIn(name) -> 2
            WEB.containsMatchIn(name) -> 3
            DVD.containsMatchIn(name) -> 4
            else -> 0
        }

        /**
         * The subtitles in [language], the one most likely in time with [video] first: made for the
         * same kind of source, sharing its release's words, or matched by the service to the cut that
         * the best release of any language is of. Halves of a film and trailers are left out.
         */
        fun ranked(entries: List<Entry>, language: String, video: String): List<Entry> {
            val mine = source(video)
            val words = WORD.findAll(video.lowercase()).map { it.value }.toSet() - COMMON
            fun fit(entry: Entry): Int {
                val theirs = source(entry.name)
                val shared = WORD.findAll(entry.name.lowercase()).map { it.value }.toSet().intersect(words).size
                val kind = when {
                    theirs == 1 && mine != 1 -> -40
                    theirs != 0 && theirs == mine -> 12
                    theirs != 0 && mine != 0 -> -6
                    else -> 0
                }
                return kind + minOf(shared, 6) * 2 + if (entry.fps in 23_900..24_100) 2 else 0
            }
            val whole = entries.filter { !PIECE.containsMatchIn(it.name) }
            val cut = whole.filter { it.group.isNotEmpty() }.maxByOrNull(::fit)?.takeIf { fit(it) >= 12 }?.group
            return whole.filter { TrackLanguages.same(it.language, language) }
                .sortedByDescending { fit(it) + if (cut != null && it.group == cut) 10 else 0 }
        }

        /** Whether a subtitle whose last line ends at [endMs] can be of a video [videoMs] long: half a film's is not. */
        fun covers(endMs: Long, videoMs: Long?): Boolean = videoMs == null || videoMs <= 0 || (endMs >= videoMs * 3 / 4 && endMs <= videoMs + 90_000)
    }
}
