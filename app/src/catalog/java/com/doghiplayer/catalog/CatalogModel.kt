package com.doghiplayer.catalog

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
import com.doghiplayer.data.ChatRepository
import com.doghiplayer.data.CopyHandoff
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.NetworkMonitor
import com.doghiplayer.data.PostOpen
import com.doghiplayer.data.ResumeRecord
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.Td
import com.doghiplayer.data.TgLink
import com.doghiplayer.data.WatchedRecord
import com.doghiplayer.json.JSONArray
import com.doghiplayer.platform.Logger
import com.doghiplayer.ui.theme.Motion
import com.doghiplayer.player.OtherVoices
import com.doghiplayer.player.VoiceCommand
import com.doghiplayer.player.VoiceCommands
import com.doghiplayer.player.VoiceWords
import com.doghiplayer.ui.browse.queueDownloads
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Something asked of the catalog: on its way, here, or not to be had. */
sealed interface Load<out T> {
    data object Waiting : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

sealed interface CatalogPage {
    data object Home : CatalogPage
    data object Browse : CatalogPage
    data object MyList : CatalogPage
    data class Film(val id: String) : CatalogPage
}

/** The catalog's pages and what they show, kept over a rotation and while Settings is open. */
class CatalogModel(app: Application) : AndroidViewModel(app) {
    val api = SomiApi(app.cacheDir)
    private val known = app.getSharedPreferences("somi_films", Context.MODE_PRIVATE)
    private val mine = app.getSharedPreferences("somi_mine", Context.MODE_PRIVATE)

    /** My list, the last film added first. */
    var myList by mutableStateOf(SomiJson.keptList(mine.getString(LIST, null).orEmpty()))
        private set

    /** What the viewer said about a film: watched or not. It goes before what the player saw. */
    private val said = mutableStateMapOf<String, Boolean>().apply {
        mine.all.forEach { (key, value) -> if (key.startsWith(SEEN) && value is Boolean) put(key.removePrefix(SEEN), value) }
    }

    /**
     * The films whose every video was found deleted from the channel, and when. The catalog is not told of a
     * deletion, so a film stays in its lists: this device leaves it out from then on. For [GONE_FOR_MS] only,
     * as the film may be posted again.
     */
    private val gone = mutableStateMapOf<String, Long>().apply {
        mine.all.forEach { (key, value) -> if (key.startsWith(GONE) && value is Long) put(key.removePrefix(GONE), value) }
    }

    /** [films] without the ones found deleted. */
    fun here(films: List<Movie>): List<Movie> = if (gone.isEmpty()) films else stillHere(films, gone, System.currentTimeMillis())

    private fun foundGone(movie: Movie) {
        val now = System.currentTimeMillis()
        gone[movie.id] = now
        mine.edit().putLong(GONE + movie.id, now).apply()
        // Its own page has nothing left to offer.
        if ((page as? CatalogPage.Film)?.id == movie.id) back()
    }

    /** The films the player has seen the end of ([follow]). */
    private var finished by mutableStateOf<Set<String>>(emptySet())

    /** Raised when the search page should open its keyboard. */
    var typing by mutableStateOf(false)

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

    /** The newest years' rows on Home, read when the row is first shown. */
    val yearRows = mutableStateMapOf<Int, List<Movie>>()
    private val yearAsked = HashSet<Int>()

    /** The films that came out last in the world, the newest first; empty while there is no such list. */
    var newest by mutableStateOf<List<Movie>>(emptyList())
        private set

    /** The films that earned most this year, or null while there is no such list. */
    var boxOffice by mutableStateOf<BoxOffice?>(null)
        private set

    val films = mutableStateMapOf<String, Load<MovieDetail>>()

    var filter by mutableStateOf(MovieFilter())
        private set
    var results by mutableStateOf<Load<MoviePage>>(Load.Waiting)
        private set
    private var resultPage = 1
    private var searching: Job? = null
    private var loadingMore = false
    private var gettingAhead: Job? = null

    /** The rows of the years came with Home ([CatalogHome.years]) and need no question of their own. */
    private var rowsCame = false

    init {
        viewModelScope.launch {
            try {
                api.trim(if (Motion.television) TV_PICTURES else PICTURES)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "old pictures could not be cleared", e)
            }
        }
    }

    /** A film's video being looked up in the channel. */
    var opening by mutableStateOf(false)
        private set

    val homeScroll = pageListState()
    val gridScroll = LazyGridState()
    private val rowScrolls = HashMap<String, LazyListState>()

    fun rowScroll(key: String): LazyListState = rowScrolls.getOrPut(key) { LazyListState() }

    /** Follows the app's language: another one is another set of titles. */
    fun speak(language: String) {
        if (lang == language) return
        lang = language
        rowsCame = false
        yearRows.clear()
        yearAsked.clear()
        newest = emptyList()
        boxOffice = null
        films.clear()
        loadHome()
        translateMyList()
        if (CatalogPage.Browse in pages) search(filter, wait = false)
        pages.filterIsInstance<CatalogPage.Film>().forEach { loadFilm(it.id) }
    }

    /** Home was pulled down and is being read again. */
    var refreshing by mutableStateOf(false)
        private set

    fun refresh() {
        refreshing = true
        yearAsked.clear()
        loadHome()
    }

    /** The kept answer first, then a fresh one over it. */
    fun loadHome() {
        val asked = lang
        viewModelScope.launch {
            api.kept(SomiJson.facetsUrl(asked), SomiJson::facets)?.let { if (asked == lang) facets = it }
            ask(SomiJson.facetsUrl(asked), SomiJson::facets)?.let { if (asked == lang) facets = it }
        }
        viewModelScope.launch {
            val url = SomiJson.newestUrl(asked)
            val list = api.kept(url, SomiJson::newest)
            if (asked == lang && list != null) newest = list
            ask(url, SomiJson::newest)?.let { if (asked == lang && it.isNotEmpty()) newest = it }
        }
        viewModelScope.launch {
            val url = SomiJson.boxOfficeUrl(asked)
            val list = api.kept(url, SomiJson::boxOffice)
            if (asked == lang && list != null) boxOffice = list
            ask(url, SomiJson::boxOffice)?.let { if (asked == lang && it.films.isNotEmpty()) boxOffice = it }
        }
        viewModelScope.launch {
            if (home !is Load.Ready) home = Load.Waiting
            api.kept(SomiJson.homeUrl(asked), SomiJson::home)?.let { if (asked == lang) show(it) }
            val fresh = ask(SomiJson.homeUrl(asked), SomiJson::home)
            refreshing = false
            if (asked != lang) return@launch
            if (fresh != null) show(fresh) else if (home !is Load.Ready) home = Load.Failed
        }
    }

    private fun show(answer: CatalogHome) {
        home = Load.Ready(answer)
        rowsCame = answer.years.isNotEmpty()
        yearRows.putAll(wholeRows(answer.years))
        lookAhead(answer)
    }

    /** The covers further down Home, fetched while the first ones are looked at. Not over a connection that is paid for by size. */
    private fun lookAhead(answer: CatalogHome) {
        gettingAhead?.cancel()
        if (NetworkMonitor.metered.value) return
        val banner = answer.hero.flatMap { film -> listOfNotNull(film.logo, film.backdrop?.let { pictureAddress(it, BACKDROP_DECODE) }) }
        val rows = homeYears(answer.years.keys).mapNotNull(answer.years::get)
        val covers = rows.flatMap { it.take(CARDS_AHEAD) }.mapNotNull { film -> film.poster?.let { pictureAddress(it, POSTER_DECODE) } }
        gettingAhead = viewModelScope.launch {
            delay(AHEAD_AFTER_MS)
            api.ahead((banner + covers).distinct())
        }
    }

    fun wantYear(year: Int) {
        if (rowsCame && yearRows[year].orEmpty().size >= ROW_SIZE) return
        wantRow(year, MovieFilter(year = year, sort = MovieSort.Rating), yearRows, yearAsked)
    }

    private fun wantRow(key: Int, films: MovieFilter, rows: MutableMap<Int, List<Movie>>, taken: MutableSet<Int>) {
        if (!taken.add(key)) return
        val asked = lang
        val url = SomiJson.browseUrl(films, asked, 1, ROW_SIZE)
        viewModelScope.launch {
            api.kept(url, SomiJson::page)?.let { if (asked == lang) rows[key] = it.items }
            val fresh = ask(url, SomiJson::page)
            if (asked != lang) return@launch
            // Asked again the next time the row is shown when it could not be read.
            if (fresh != null) rows[key] = fresh.items else taken.remove(key)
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

    /** My list, from the bar: a page of its own over Home. */
    fun openMyList() {
        if (page == CatalogPage.MyList) return
        goHome()
        leftFrom.addLast(null)
        pages.add(CatalogPage.MyList)
    }

    /** The search page, from the bar, with its keyboard. */
    fun openSearch() {
        typing = true
        if (page == CatalogPage.Browse) return
        goHome()
        openBrowse(MovieFilter(), null)
    }

    fun inMyList(movie: Movie): Boolean = myList.any { it.id == movie.id }

    fun toggleMyList(movie: Movie) {
        myList = if (inMyList(movie)) myList.filterNot { it.id == movie.id } else listOf(movie) + myList
        writeMyList()
    }

    private fun writeMyList() {
        val json = JSONArray()
        myList.forEach { json.put(SomiJson.keep(it)) }
        mine.edit().putString(LIST, json.toString()).apply()
    }

    /** The kept films carry the names they had when they were added: read again in the language now. */
    private fun translateMyList() {
        val asked = lang
        viewModelScope.launch {
            for (film in myList) {
                val now = detailOf(film.id)?.movie ?: continue
                if (asked != lang) return@launch
                myList = myList.map { if (it.id == now.id) now else it }
            }
            writeMyList()
        }
    }

    fun isSeen(movie: Movie): Boolean = said[movie.id] ?: (movie.id in finished)

    fun toggleSeen(movie: Movie) {
        val seen = !isSeen(movie)
        said[movie.id] = seen
        mine.edit().putBoolean(SEEN + movie.id, seen).apply()
    }

    /** Takes in what the player knows: the videos watched to the end. */
    fun follow(watched: Collection<WatchedRecord>) {
        finished = watched.mapNotNullTo(HashSet()) { filmOf(it.chatId, it.messageId)?.id }
    }

    /** Plays [movie] from a card or the banner: its first video, the best the catalog has. */
    fun playNow(movie: Movie, onPlay: (MediaItem, String) -> Unit, onMessage: (String) -> Unit) {
        if (opening) return
        opening = true
        viewModelScope.launch {
            val detail = detailOf(movie.id)
            opening = false
            val version = detail?.versions?.firstOrNull()
            when {
                detail == null -> onMessage(CatalogWords.of(lang).failed)
                version == null -> onMessage(CatalogWords.of(lang).noVideo)
                else -> open(detail, version, onPlay, onMessage)
            }
        }
    }

    /**
     * Does what was said ([VoiceCommands]). [heard] is what the speech service made of it, the likeliest
     * first: a name is looked for in each until the catalog knows one. A name with one film is played, one
     * with several is shown to choose from, and words that are no command are looked for as a name.
     */
    fun hear(
        heard: List<String>,
        last: ResumeRecord?,
        onPlay: (MediaItem, String) -> Unit,
        onResume: (ResumeRecord) -> Unit,
        onMessage: (String) -> Unit,
    ) {
        val said = heard.filter { it.isNotBlank() }.take(HEARD)
        if (said.isEmpty()) return
        val words = CatalogWords.of(lang)
        val spoken = VoiceWords.now
        when (val command = said.firstNotNullOfOrNull(VoiceCommands::parse)) {
            VoiceCommand.Back -> back()
            VoiceCommand.Home -> goHome()
            VoiceCommand.MyList -> openMyList()
            is VoiceCommand.Browse -> {
                val genre = command.genre?.let { id -> facets.genres.firstOrNull { it.id == id } }
                if (command.genre != null && genre == null) return onMessage(spoken.nothing(said.first()))
                openBrowse(MovieFilter(genre = genre, year = command.year, audio = PERSIAN_DUB.takeIf { command.dubbed }), null)
            }
            is VoiceCommand.Sound -> if (command.dubbed) openBrowse(MovieFilter(audio = PERSIAN_DUB), null) else onMessage(spoken.nothing(said.first()))
            is VoiceCommand.Find -> look(said, playIt = false, onPlay, onMessage)
            is VoiceCommand.Play -> {
                val here = (page as? CatalogPage.Film)?.let { (films[it.id] as? Load.Ready)?.value }
                when {
                    command.title != null -> look(said, playIt = true, onPlay, onMessage)
                    here != null -> here.versions.firstOrNull()?.let { open(here, it, onPlay, onMessage) } ?: onMessage(words.noVideo)
                    last != null -> onResume(last)
                    else -> (home as? Load.Ready)?.value?.hero?.firstOrNull()?.let { playNow(it, onPlay, onMessage) }
                }
            }
            null -> look(said, playIt = false, onPlay, onMessage)
            // The player's own: nothing plays here.
            else -> onMessage(spoken.unclear(said.first()))
        }
    }

    private fun look(said: List<String>, playIt: Boolean, onPlay: (MediaItem, String) -> Unit, onMessage: (String) -> Unit) {
        val names = said.map(VoiceCommands::title).flatMap { name ->
            // "گلادیاتورو": the و of speech, heard as part of the name.
            listOfNotNull(name, name.removeSuffix("و").takeIf { it != name && it.length > 2 })
        }.filter { it.isNotBlank() }.distinct()
        if (names.isEmpty()) return onMessage(VoiceWords.now.nothing(said.first()))
        viewModelScope.launch {
            var answered = false
            for (name in names) {
                val filter = MovieFilter(query = name)
                val found = ask(SomiJson.browseUrl(filter, lang, 1, PAGE_SIZE), SomiJson::page) ?: continue
                answered = true
                val only = found.items.singleOrNull()
                when {
                    found.items.isEmpty() -> continue
                    only != null && playIt -> playNow(only, onPlay, onMessage)
                    only != null -> openFilm(only, null)
                    else -> openBrowse(filter, null)
                }
                return@launch
            }
            onMessage(if (answered) VoiceWords.now.nothing(names.first()) else CatalogWords.of(lang).failed)
        }
    }

    private suspend fun detailOf(id: String): MovieDetail? {
        (films[id] as? Load.Ready)?.let { return it.value }
        val url = SomiJson.movieUrl(id, lang)
        return ask(url, SomiJson::detail) ?: api.kept(url, SomiJson::detail)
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
                var played = version
                var found = find(version)
                // Deleted: another video of the film will do.
                if (found is PostOpen.OpenChat) {
                    for (other in detail.versions) {
                        if (other == version) continue
                        val answer = find(other)
                        if (answer is PostOpen.OpenChat) continue
                        found = answer
                        played = other
                        break
                    }
                }
                when (val found = found) {
                    is PostOpen.Play -> {
                        remember(found.item, detail.movie)
                        offerVoices(detail, played, found)
                        onPlay(found.item, found.chat?.title.orEmpty())
                    }
                    is PostOpen.Refused -> onMessage(found.reason)
                    is PostOpen.OpenChat -> {
                        onMessage(CatalogWords.of(lang).gone)
                        foundGone(detail.movie)
                    }
                    null -> onMessage(CatalogWords.of(lang).noVideo)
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

    /** Puts [version] on the app's own download queue, to be watched without a connection. */
    fun download(settings: SettingsStore, detail: MovieDetail, version: Version, onMessage: (String) -> Unit) {
        if (opening) return
        opening = true
        val words = CatalogWords.of(lang)
        viewModelScope.launch {
            try {
                when (val found = find(version)) {
                    is PostOpen.Play -> {
                        remember(found.item, detail.movie)
                        onMessage(queueDownloads(getApplication<Application>(), settings, listOf(found.item), byPress = true) { found.chat?.title.orEmpty() } ?: words.noDownload)
                    }
                    is PostOpen.Refused -> onMessage(found.reason)
                    is PostOpen.OpenChat, null -> onMessage(words.noVideo)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "a film could not be put on the queue", e)
                onMessage(words.failed)
            } finally {
                opening = false
            }
        }
    }

    /** Hands the player the film's other videos, so the sound can be changed between them where each is a file of its own. */
    private suspend fun offerVoices(detail: MovieDetail, playing: Version, found: PostOpen.Play) {
        OtherVoices.note(found.item, playing.audio == PERSIAN_DUB)
        val others = detail.versions.filter { it != playing }.take(OTHER_VIDEOS)
        if (others.isEmpty()) return
        // The video does not wait long for them: the player looks for copies in the channel as well.
        val items = withTimeoutOrNull(OTHER_VIDEOS_MS) {
            others.mapNotNull { other ->
                try {
                    (find(other) as? PostOpen.Play)?.item?.also { OtherVoices.note(it, other.audio == PERSIAN_DUB) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(TAG, "another video of the film could not be read", e)
                    null
                }
            }
        }.orEmpty()
        val title = found.chat?.title.orEmpty()
        CopyHandoff.offer(listOf(found.item) + items, if (title.isBlank()) emptyMap() else mapOf(found.item.chatId to title))
    }

    private suspend fun find(version: Version): PostOpen? {
        val actions = ChatRepository(Td.awaitAuthorizedSession().client)
        var refused: PostOpen? = null
        for (link in version.links()) {
            val answer = actions.openPost(link)
            // A name can pass to somebody else's channel: only a video of this one is played.
            if (answer is PostOpen.Play && answer.item.chatId == version.chatId) return answer
            // The channel's own answer says why ("you are not a member"), the name's only that it is gone.
            if (refused == null && answer !is PostOpen.Play) refused = answer
        }
        return refused
    }

    /** The message id TDLib gives [version]'s post: what records of it are kept under. */
    fun messageIdOf(version: Version): Long = version.postNumber() * TD_STEP

    /** Which film a video is, for its card under Continue watching. */
    private fun remember(item: MediaItem, movie: Movie) {
        known.edit().putString("${item.chatId}:${item.messageId}", SomiJson.keep(movie).toString()).apply()
    }

    fun filmOf(chatId: Long, messageId: Long): Movie? = known.getString("$chatId:$messageId", null)?.let(SomiJson::kept)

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
        const val LIST = "list"
        const val SEEN = "seen:"
        const val GONE = "gone:"
        const val PAGE_SIZE = 40
        const val TYPING_MS = 400L
        const val PERSIAN_DUB = "fa_dub"
        const val OTHER_VIDEOS = 3
        const val OTHER_VIDEOS_MS = 3_000L

        /** How many of the speech service's guesses are tried. */
        const val HEARD = 4

        /** The covers of a row that show before it is moved. */
        const val CARDS_AHEAD = 7
        const val AHEAD_AFTER_MS = 900L

        /** The most the catalog's pictures may keep of the device. */
        const val TV_PICTURES = 48L * 1024 * 1024
        const val PICTURES = 160L * 1024 * 1024
    }
}

private const val ROW_SIZE = 20

/**
 * The rows that came whole with Home, which reads only the films added last: after many old films a year has
 * a few there and hundreds in the catalog, and is asked for by itself.
 */
internal fun wholeRows(rows: Map<Int, List<Movie>>): Map<Int, List<Movie>> = rows.filterValues { it.size >= ROW_SIZE }

private const val GONE_FOR_MS = 7 * 86_400_000L

/** [films] without those in [gone], which holds when each was found deleted, unless that is long ago or a clock's mistake. */
internal fun stillHere(films: List<Movie>, gone: Map<String, Long>, now: Long): List<Movie> =
    films.filterNot { film -> gone[film.id]?.let { now - it in 0 until GONE_FOR_MS } == true }

/** TDLib's number of a post is the post's own times this. */
internal const val TD_STEP = 1L shl 20
private const val CHANNEL_OFFSET = 1_000_000_000_000L

/** The post's own number, which is what the catalog keeps. */
internal fun Version.postNumber(): Long = if (messageId >= TD_STEP && messageId % TD_STEP == 0L) messageId / TD_STEP else messageId

/**
 * Where the post is looked for: by the channel's id, which it keeps when it turns private, then by
 * its name for an account that is not in it while it is public.
 */
internal fun Version.links(): List<TgLink.Post> {
    val post = postNumber()
    val channelId = -chatId - CHANNEL_OFFSET
    return listOfNotNull(
        channelId.takeIf { it > 0L }?.let { TgLink.Post(username = null, channelId = it, messageId = post) },
        channel.ifBlank { null }?.let { TgLink.Post(username = it, channelId = null, messageId = post) },
    )
}
