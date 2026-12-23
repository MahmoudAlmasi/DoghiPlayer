package com.tmplayer.doghi

import android.app.Application
import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tmplayer.data.ChatRepository
import com.tmplayer.data.MediaItem
import com.tmplayer.data.PostOpen
import com.tmplayer.data.Td
import com.tmplayer.data.TgLink
import com.tmplayer.json.JSONObject
import com.tmplayer.platform.Logger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Something asked of the catalog: on its way, here, or not to be had. */
sealed interface Load<out T> {
    data object Waiting : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

sealed interface CatalogPage {
    data object Home : CatalogPage
    data object Browse : CatalogPage
    data class Film(val id: String) : CatalogPage
}

/** The catalog's pages and what they show, kept over a rotation and while Settings is open. */
class CatalogModel(app: Application) : AndroidViewModel(app) {
    val api = SomiApi(app.cacheDir)
    private val known = app.getSharedPreferences("somi_films", Context.MODE_PRIVATE)

    val pages = mutableStateListOf<CatalogPage>(CatalogPage.Home)
    val page: CatalogPage get() = pages.last()

    /** The card the remote goes back to when a page closes ("recent:tmdb:594"). */
    var returnTo: String? = null
    private val leftFrom = ArrayDeque<String?>()

    var lang by mutableStateOf("")
        private set
    var home by mutableStateOf<Load<CatalogHome>>(Load.Waiting)
        private set
    var facets by mutableStateOf(Facets())
        private set

    /** Each genre's row on Home, read when the row is first shown. */
    val genreRows = mutableStateMapOf<Int, List<Movie>>()
    private val genreAsked = HashSet<Int>()

    val films = mutableStateMapOf<String, Load<MovieDetail>>()

    var filter by mutableStateOf(MovieFilter())
        private set
    var results by mutableStateOf<Load<MoviePage>>(Load.Waiting)
        private set
    private var resultPage = 1
    private var searching: Job? = null
    private var loadingMore = false

    /** A film's video being looked up in the channel. */
    var opening by mutableStateOf(false)
        private set

    val homeScroll = LazyListState()
    val gridScroll = LazyGridState()
    private val rowScrolls = HashMap<String, LazyListState>()

    fun rowScroll(key: String): LazyListState = rowScrolls.getOrPut(key) { LazyListState() }

    /** Follows the app's language: another one is another set of titles. */
    fun speak(language: String) {
        if (lang == language) return
        lang = language
        genreRows.clear()
        genreAsked.clear()
        films.clear()
        loadHome()
        if (CatalogPage.Browse in pages) search(filter, wait = false)
        pages.filterIsInstance<CatalogPage.Film>().forEach { loadFilm(it.id) }
    }

    /** The kept answer first, then a fresh one over it. */
    fun loadHome() {
        val asked = lang
        viewModelScope.launch {
            api.kept(SomiJson.facetsUrl(asked), SomiJson::facets)?.let { if (asked == lang) facets = it }
            ask(SomiJson.facetsUrl(asked), SomiJson::facets)?.let { if (asked == lang) facets = it }
        }
        viewModelScope.launch {
            if (home !is Load.Ready) home = Load.Waiting
            api.kept(SomiJson.homeUrl(asked), SomiJson::home)?.let { if (asked == lang) home = Load.Ready(it) }
            val fresh = ask(SomiJson.homeUrl(asked), SomiJson::home)
            if (asked != lang) return@launch
            if (fresh != null) home = Load.Ready(fresh) else if (home !is Load.Ready) home = Load.Failed
        }
    }

    fun wantGenre(genre: Genre) {
        if (!genreAsked.add(genre.id)) return
        val asked = lang
        val url = SomiJson.browseUrl(MovieFilter(genre = genre, sort = MovieSort.Rating), asked, 1, ROW_SIZE)
        viewModelScope.launch {
            api.kept(url, SomiJson::page)?.let { if (asked == lang) genreRows[genre.id] = it.items }
            val fresh = ask(url, SomiJson::page)
            if (asked != lang) return@launch
            // Asked again the next time the row is shown when it could not be read.
            if (fresh != null) genreRows[genre.id] = fresh.items else genreAsked.remove(genre.id)
        }
    }

    fun loadFilm(id: String) {
        val asked = lang
        val url = SomiJson.movieUrl(id, asked)
        if (films[id] !is Load.Ready) films[id] = Load.Waiting
        viewModelScope.launch {
            api.kept(url, SomiJson::detail)?.let { if (asked == lang) films[id] = Load.Ready(it) }
            val fresh = ask(url, SomiJson::detail)
            if (asked != lang) return@launch
            if (fresh != null) films[id] = Load.Ready(fresh) else if (films[id] !is Load.Ready) films[id] = Load.Failed
        }
    }

    /** Shows the films of [next]; [wait] lets a word being typed settle first. */
    fun search(next: MovieFilter, wait: Boolean) {
        filter = next
        searching?.cancel()
        searching = viewModelScope.launch {
            if (wait) delay(TYPING_MS)
            loadingMore = false
            resultPage = 1
            results = Load.Waiting
            val answer = ask(SomiJson.browseUrl(next, lang, 1, PAGE_SIZE), SomiJson::page)
            gridScroll.requestScrollToItem(0)
            results = if (answer != null) Load.Ready(answer) else Load.Failed
        }
    }

    fun more() {
        val shown = (results as? Load.Ready)?.value ?: return
        if (!shown.hasMore || loadingMore) return
        loadingMore = true
        val wanted = filter
        val before = searching
        viewModelScope.launch {
            val next = ask(SomiJson.browseUrl(wanted, lang, resultPage + 1, PAGE_SIZE), SomiJson::page)
            // Another search has begun: these films belong to the old one.
            if (searching !== before) return@launch
            if (next != null) {
                resultPage++
                results = Load.Ready(MoviePage((shown.items + next.items).distinctBy { it.id }, next.total, next.hasMore && next.items.isNotEmpty()))
            }
            loadingMore = false
        }
    }

    fun openFilm(movie: Movie, from: String?) {
        leftFrom.addLast(from)
        pages.add(CatalogPage.Film(movie.id))
        loadFilm(movie.id)
    }

    fun openBrowse(next: MovieFilter, from: String?) {
        // One browse page at a time: a genre pressed on a film's page starts it over.
        while (CatalogPage.Browse in pages) {
            pages.removeAt(pages.lastIndex)
            leftFrom.removeLastOrNull()
        }
        leftFrom.addLast(from)
        pages.add(CatalogPage.Browse)
        search(next, wait = false)
    }

    fun back() {
        if (pages.size <= 1) return
        pages.removeAt(pages.lastIndex)
        returnTo = leftFrom.removeLastOrNull()
    }

    fun goHome() {
        while (pages.size > 1) pages.removeAt(pages.lastIndex)
        leftFrom.clear()
        returnTo = null
    }

    /** Looks [version] up in the channel and hands its video over, or says why it cannot. */
    fun open(detail: MovieDetail, version: Version, onPlay: (MediaItem, String) -> Unit, onMessage: (String) -> Unit) {
        if (opening) return
        opening = true
        viewModelScope.launch {
            try {
                val actions = ChatRepository(Td.awaitAuthorizedSession().client)
                var answer: PostOpen? = null
                for (link in links(version)) {
                    answer = actions.openPost(link)
                    if (answer is PostOpen.Play) break
                }
                when (val found = answer) {
                    is PostOpen.Play -> {
                        remember(found.item, detail.movie)
                        onPlay(found.item, found.chat?.title.orEmpty())
                    }
                    is PostOpen.Refused -> onMessage(found.reason)
                    is PostOpen.OpenChat, null -> onMessage(CatalogWords.of(lang).noVideo)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "a film's video could not be opened", e)
                onMessage(CatalogWords.of(lang).failed)
            } finally {
                opening = false
            }
        }
    }

    /** The post by the channel's name, then by its id for an account that is in a private one. */
    private fun links(version: Version): List<TgLink.Post> {
        // The catalog keeps the post's own number; TDLib's is that times 2^20.
        val post = if (version.messageId >= TD_STEP && version.messageId % TD_STEP == 0L) version.messageId / TD_STEP else version.messageId
        val channel = -version.chatId - CHANNEL_OFFSET
        return listOfNotNull(
            version.channel.ifBlank { null }?.let { TgLink.Post(username = it, channelId = null, messageId = post) },
            channel.takeIf { it > 0L }?.let { TgLink.Post(username = null, channelId = it, messageId = post) },
        )
    }

    /** Which film a video is, for its card under Continue watching. */
    private fun remember(item: MediaItem, movie: Movie) {
        val json = JSONObject().put("id", movie.id).put("title", movie.title).put("year", movie.year)
        movie.poster?.let { json.put("poster", it) }
        movie.backdrop?.let { json.put("backdrop", it) }
        known.edit().putString("${item.chatId}:${item.messageId}", json.toString()).apply()
    }

    fun filmOf(chatId: Long, messageId: Long): Movie? = known.getString("$chatId:$messageId", null)?.let { text ->
        runCatching {
            val json = JSONObject(text)
            Movie(
                id = json.optString("id"),
                title = json.optString("title"),
                year = json.optInt("year"),
                poster = json.optString("poster").ifBlank { null },
                backdrop = json.optString("backdrop").ifBlank { null },
            )
        }.getOrNull()
    }

    private suspend fun <T> ask(url: String, read: (String) -> T): T? = try {
        api.fresh(url, read)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.w(TAG, "the catalog did not answer", e)
        null
    }

    private companion object {
        const val TAG = "SomiCatalog"
        const val ROW_SIZE = 20
        const val PAGE_SIZE = 40
        const val TYPING_MS = 400L
        const val TD_STEP = 1L shl 20
        const val CHANNEL_OFFSET = 1_000_000_000_000L
    }
}
