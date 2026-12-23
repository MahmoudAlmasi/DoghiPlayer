package com.tmplayer.doghi

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tmplayer.data.MediaItem
import com.tmplayer.data.ResumeRecord
import com.tmplayer.data.SettingsStore
import com.tmplayer.ui.components.BrandLayout
import com.tmplayer.ui.components.BrandLockup
import com.tmplayer.ui.components.IndeterminateSpinner
import com.tmplayer.ui.components.TvSearchField
import com.tmplayer.ui.components.isTouch
import com.tmplayer.ui.components.pressable
import com.tmplayer.ui.i18n.LocalStrings
import com.tmplayer.ui.icons.TmIcons
import com.tmplayer.ui.theme.Tone
import com.tmplayer.ui.theme.Tv
import com.tmplayer.ui.theme.focusRing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The films of @somi2009: Home with its rows, every film with search and filters, and a page for
 * each one. The titles and pictures come from the catalog ([SomiApi]), the videos from the channel.
 */
@Composable
fun CatalogScreen(
    settings: SettingsStore,
    continueWatching: List<ResumeRecord>,
    onPlay: (MediaItem, String) -> Unit,
    onResume: (ResumeRecord) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val model: CatalogModel = viewModel()
    val tag = LocalStrings.current.tag
    val words = remember(tag) { CatalogWords.of(tag) }
    LaunchedEffect(tag) { model.speak(CatalogWords.catalogLanguage(tag)) }
    val scope = rememberCoroutineScope()
    val tv = !isTouch()
    val sizes = remember(tv) {
        if (tv) CatalogSizes(true, Tv.SafeH, 132.dp, 232.dp, 16.dp) else CatalogSizes(false, 16.dp, 118.dp, 220.dp, 12.dp)
    }
    BackHandler(enabled = model.pages.size > 1) { model.back() }
    Box(Modifier.fillMaxSize().background(Tone.background)) {
        when (val page = model.page) {
            CatalogPage.Home -> HomePage(
                model, words, sizes, continueWatching, onResume, onOpenSettings, onOpenDownloads,
                german = CatalogWords.catalogLanguage(tag) == "de",
                onLanguage = { next -> scope.launch { settings.setLanguage(next) } },
            )
            CatalogPage.Browse -> BrowsePage(model, words, sizes)
            is CatalogPage.Film -> androidx.compose.runtime.key(page.id) {
                FilmPage(model, page.id, words, sizes, onPlay, onMessage)
            }
        }
        if (model.opening) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.clip(CircleShape).background(Tone.surfaceHighest).padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IndeterminateSpinner(Modifier.size(22.dp), color = Tone.accent, strokeWidth = 2.dp)
                    Text(words.opening, color = Tone.text, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun HomePage(
    model: CatalogModel,
    words: CatalogWords,
    sizes: CatalogSizes,
    continueWatching: List<ResumeRecord>,
    onResume: (ResumeRecord) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    german: Boolean,
    onLanguage: (String) -> Unit,
) {
    val home = model.home
    val first = remember { FocusRequester() }
    val ready = home is Load.Ready
    LaunchedEffect(ready) {
        // The remote starts on the first film's button, unless it is going back to a card.
        if (!ready || !sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    LazyColumn(
        state = model.homeScroll,
        contentPadding = PaddingValues(bottom = 40.dp),
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(key = "bar") {
            FlowBar(sizes) {
                BrandLockup(layout = BrandLayout.Row, modifier = Modifier.padding(end = 12.dp))
                Pill(words.films, { model.openBrowse(MovieFilter(), "bar/films") }, Modifier.returnHere(model, "bar/films"), icon = TmIcons.Video)
                Pill(words.search, { model.openBrowse(MovieFilter(), "bar/films") }, icon = TmIcons.Search, iconOnly = !sizes.tv)
                Pill(words.downloads, onOpenDownloads, icon = TmIcons.Download, iconOnly = true)
                Pill(words.settings, onOpenSettings, icon = TmIcons.Settings, iconOnly = true)
                Pill(if (german) "DE" else "EN", { onLanguage(if (german) "en" else "de") }, icon = TmIcons.Language)
            }
        }
        when (home) {
            Load.Waiting -> item(key = "wait") { Waiting() }
            Load.Failed -> item(key = "failed") { Notice(words.failed, words.retry, model::loadHome) }
            is Load.Ready -> {
                val films = home.value
                if (films.hero.isNotEmpty()) item(key = "hero") { Hero(model, films.hero, words, sizes, first) }
                if (continueWatching.isNotEmpty()) {
                    item(key = "continue") {
                        Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                            RowTitle(words.continueWatching, sizes)
                            LazyRow(
                                state = model.rowScroll("continue"),
                                contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(sizes.gap),
                                modifier = Modifier.fillMaxWidth().focusRestorer().focusGroup(),
                            ) {
                                items(continueWatching, key = { "${it.chatId}:${it.messageId}" }) { record ->
                                    ContinueCard(model, record, { onResume(record) }, sizes)
                                }
                            }
                        }
                    }
                }
                filmRow(model, "recent", words.recent, films.recent, words, sizes)
                item(key = "genres") {
                    PillRow(sizes) {
                        items(model.facets.genres, key = { it.id }) { genre ->
                            Pill(genre.name, { model.openBrowse(MovieFilter(genre = genre), "genres/${genre.id}") }, Modifier.returnHere(model, "genres/${genre.id}"))
                        }
                    }
                }
                filmRow(model, "top", words.topRated, films.top, words, sizes)
                item(key = "decades") {
                    PillRow(sizes) {
                        items(model.facets.decades, key = { it }) { decade ->
                            Pill(words.decade(decade), { model.openBrowse(MovieFilter(decade = decade), "decades/$decade") }, Modifier.returnHere(model, "decades/$decade"))
                        }
                    }
                }
                items(model.facets.genres.filter { it.count >= GENRE_ROW_FROM }, key = { "genre${it.id}" }, contentType = { "row" }) { genre ->
                    LaunchedEffect(genre.id, model.lang) { model.wantGenre(genre) }
                    val row = model.genreRows[genre.id]
                    if (row == null) {
                        // The row's height while it is read, so the page below does not jump.
                        Column(Modifier.fillMaxWidth().padding(top = 20.dp).height(sizes.poster * 1.5f + 100.dp)) { RowTitle(genre.name, sizes) }
                    } else if (row.isNotEmpty()) {
                        FilmRow(model, "genre${genre.id}", genre.name, row, words, sizes)
                    }
                }
            }
        }
    }
}

/** The top bar: one line on a television, as many as it takes on a narrow phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowBar(sizes: CatalogSizes, content: @Composable () -> Unit) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.side, vertical = if (sizes.tv) Tv.SafeV else 10.dp)
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun PillRow(sizes: CatalogSizes, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).focusRestorer().focusGroup(),
        content = content,
    )
}

@Composable
private fun Waiting() {
    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { IndeterminateSpinner(color = Tone.accent) }
}

/** The newest films, one at a time over their own picture. It holds still while the remote is on it. */
@Composable
private fun Hero(model: CatalogModel, films: List<Movie>, words: CatalogWords, sizes: CatalogSizes, first: FocusRequester) {
    var index by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val film = films[index.coerceIn(films.indices)]
    LaunchedEffect(films.size, held, index) {
        if (held || films.size < 2) return@LaunchedEffect
        delay(HERO_MS)
        index = (index + 1) % films.size
    }
    val height = if (sizes.tv) 380.dp else 400.dp
    Box(Modifier.fillMaxWidth().height(height).onFocusChanged { held = it.hasFocus }) {
        ArtOver(model, film.backdrop, Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = sizes.side).padding(bottom = 16.dp).widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilmHeading(model, film, words, lines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(
                    words.details,
                    { model.openFilm(film, "hero") },
                    Modifier.focusRequester(first).returnHere(model, "hero"),
                    icon = TmIcons.PlaySolid,
                    primary = true,
                )
                if (films.size > 1) {
                    Pill("${index + 1} / ${films.size}", { index = (index + 1) % films.size }, icon = TmIcons.Refresh)
                }
            }
        }
    }
}

/** A film's wide picture fading into the page at its foot and its start. */
@Composable
private fun ArtOver(model: CatalogModel, url: String?, modifier: Modifier) {
    val ground = Tone.background
    Box(modifier) {
        androidx.compose.runtime.key(url) {
            CatalogPicture(model.api, url, BACKDROP_DECODE, Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ground.copy(alpha = 0.15f), 0.45f to ground.copy(alpha = 0.45f), 1f to ground)))
    }
}

/** The film's own logo or its name, its facts and what it is about. */
@Composable
private fun FilmHeading(model: CatalogModel, film: Movie, words: CatalogWords, lines: Int) {
    if (film.logo != null) {
        Box(Modifier.heightIn(max = 96.dp).semantics { heading() }) {
            CatalogPicture(
                model.api, film.logo, 500, Modifier.height(88.dp).widthIn(max = 340.dp),
                contentScale = ContentScale.Fit, alignment = Alignment.BottomStart, transparent = true,
            )
        }
    }
    Text(
        words.title(film),
        color = Tone.text,
        style = if (film.logo == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Rating(film.rating)
        Text(facts(film, words, long = true), color = Tone.text, style = MaterialTheme.typography.bodyMedium)
    }
    if (film.genres.isNotEmpty() && lines <= 3) {
        Text(film.genres.joinToString(", ") { it.name }, color = Tone.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (film.overview.isNotBlank()) {
        Text(film.overview, color = Tone.text, style = MaterialTheme.typography.bodyMedium, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/** Which filter's list is open. */
private enum class Chosen { Genre, Year, Country, Quality, Audio, Sort }

/** Every film, narrowed by words and filters. */
@Composable
private fun BrowsePage(model: CatalogModel, words: CatalogWords, sizes: CatalogSizes) {
    val filter = model.filter
    val facets = model.facets
    val results = model.results
    var open by remember { mutableStateOf<Chosen?>(null) }
    val field = remember { FocusRequester() }
    val width = with(androidx.compose.ui.platform.LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    LaunchedEffect(Unit) {
        if (!sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { field.requestFocus() }
    }
    // The next films are asked for while there are still two screens' worth to go.
    val nearEnd by remember(model) {
        derivedStateOf {
            val info = model.gridScroll.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - MORE_AHEAD
        }
    }
    LaunchedEffect(nearEnd, results) { if (nearEnd) model.more() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (sizes.tv) sizes.poster else if (width < 400.dp) 100.dp else 120.dp),
        state = model.gridScroll,
        contentPadding = PaddingValues(start = sizes.side, end = sizes.side, top = if (sizes.tv) Tv.SafeV else 12.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(sizes.gap),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(words.back, model::back, icon = TmIcons.ArrowBack, iconOnly = true)
                SearchBox(filter.query, words.searchHint, sizes.tv, Modifier.weight(1f).focusRequester(field)) { text ->
                    model.search(model.filter.copy(query = text), wait = true)
                }
            }
        }
        item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
            Filters(filter, words) { open = it }
        }
        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val total = (results as? Load.Ready)?.value?.total
                Text(if (total != null) words.count(total) else "", color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                if (filter.narrowed) {
                    Pill(words.clear, { model.search(MovieFilter(sort = filter.sort), wait = false) }, icon = TmIcons.Close)
                }
            }
        }
        when (results) {
            Load.Waiting -> item(key = "wait", span = { GridItemSpan(maxLineSpan) }) { Waiting() }
            Load.Failed -> item(key = "failed", span = { GridItemSpan(maxLineSpan) }) {
                Notice(words.failed, words.retry, { model.search(model.filter, wait = false) })
            }
            is Load.Ready -> if (results.value.items.isEmpty()) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) { Notice(words.nothing, null, {}) }
            } else {
                items(results.value.items, key = { it.id }) { film -> PosterCard(model, film, words, "grid/${film.id}") }
            }
        }
    }
    open?.let { which ->
        val pick: (MovieFilter) -> Unit = { model.search(it, wait = false) }
        val now = model.filter
        val choices = when (which) {
            Chosen.Genre -> listOf(Choice(words.all, now.genre == null) { pick(now.copy(genre = null)) }) +
                facets.genres.map { g -> Choice("${g.name} (${g.count})", now.genre?.id == g.id) { pick(now.copy(genre = g)) } }
            Chosen.Year -> listOf(Choice(words.all, now.year == null && now.decade == null) { pick(now.copy(year = null, decade = null)) }) +
                facets.decades.map { d -> Choice(words.decade(d), now.decade == d) { pick(now.copy(year = null, decade = d)) } } +
                facets.years.map { y -> Choice("$y", now.year == y) { pick(now.copy(year = y, decade = null)) } }
            Chosen.Country -> listOf(Choice(words.all, now.country == null) { pick(now.copy(country = null)) }) +
                facets.countries.map { it to words.country(it) }.sortedBy { it.second }
                    .map { (code, name) -> Choice(name, now.country == code) { pick(now.copy(country = code)) } }
            Chosen.Quality -> listOf(Choice(words.all, now.quality == null) { pick(now.copy(quality = null)) }) +
                facets.qualities.map { q -> Choice(q, now.quality == q) { pick(now.copy(quality = q)) } }
            Chosen.Audio -> listOf(Choice(words.all, now.audio == null) { pick(now.copy(audio = null)) }) +
                facets.audio.map { a -> Choice(words.audio(a), now.audio == a) { pick(now.copy(audio = a)) } }
            Chosen.Sort -> MovieSort.entries.map { by -> Choice(words.sort(by), now.sort == by) { pick(now.copy(sort = by)) } }
        }
        val title = when (which) {
            Chosen.Genre -> words.genre
            Chosen.Year -> words.year
            Chosen.Country -> words.country
            Chosen.Quality -> words.quality
            Chosen.Audio -> words.audio
            Chosen.Sort -> words.sort
        }
        Chooser(title, choices) { open = null }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(filter: MovieFilter, words: CatalogWords, onOpen: (Chosen) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        @Composable
        fun one(which: Chosen, name: String, value: String?) =
            Pill(value ?: name, { onOpen(which) }, icon = TmIcons.ChevronDown, selected = value != null)
        one(Chosen.Genre, words.genre, filter.genre?.name)
        one(Chosen.Year, words.year, filter.year?.toString() ?: filter.decade?.let(words::decade))
        one(Chosen.Country, words.country, filter.country?.let(words::country))
        one(Chosen.Quality, words.quality, filter.quality)
        one(Chosen.Audio, words.audio, filter.audio?.let(words::audio))
        Pill("${words.sort}: ${words.sort(filter.sort)}", { onOpen(Chosen.Sort) }, icon = TmIcons.Sort)
    }
}

@Composable
private fun SearchBox(query: String, hint: String, tv: Boolean, modifier: Modifier, onQuery: (String) -> Unit) {
    var text by remember { mutableStateOf(query) }
    // Emptied by "Clear filters": the box follows.
    LaunchedEffect(query) { if (query.isEmpty()) text = "" }
    val change: (String) -> Unit = {
        text = it
        onQuery(it)
    }
    if (tv) {
        TvSearchField(value = text, onValueChange = change, placeholder = hint, modifier = modifier)
    } else {
        val focus = LocalFocusManager.current
        OutlinedTextField(
            value = text,
            onValueChange = change,
            modifier = modifier,
            singleLine = true,
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(TmIcons.Search, contentDescription = null) },
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
    }
}

/** One film: what it is, who is in it, and its videos in the channel. */
@Composable
private fun FilmPage(
    model: CatalogModel,
    id: String,
    words: CatalogWords,
    sizes: CatalogSizes,
    onPlay: (MediaItem, String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val play = remember { FocusRequester() }
    val loaded = model.films[id]
    val detail = (loaded as? Load.Ready)?.value
    LaunchedEffect(detail != null) {
        if (detail == null || !sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { play.requestFocus() }
    }
    if (detail == null) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Pill(words.back, model::back, Modifier.padding(sizes.side, 12.dp), icon = TmIcons.ArrowBack, iconOnly = true)
            if (loaded == Load.Failed) Notice(words.failed, words.retry, { model.loadFilm(id) }) else Waiting()
        }
        return
    }
    val film = detail.movie
    val scroll = remember { LazyListState() }
    LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = 40.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "top") {
            Box(Modifier.fillMaxWidth()) {
                ArtOver(model, film.backdrop, Modifier.matchParentSize())
                Column(
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = sizes.side).padding(top = if (sizes.tv) Tv.SafeV else 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Pill(words.back, model::back, icon = TmIcons.ArrowBack, iconOnly = true)
                    Spacer(Modifier.height(if (sizes.tv) 70.dp else 120.dp))
                    Column(Modifier.widthIn(max = 680.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilmHeading(model, film, words, lines = 8)
                        if (detail.director.isNotBlank()) {
                            Text("${words.director}: ${detail.director}", color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (detail.countries.isNotEmpty()) {
                            Text(detail.countries.joinToString(", ") { words.country(it) }, color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Actions(model, detail, words, play, onPlay, onMessage) { key -> openTrailer(context, key) }
                }
            }
        }
        if (film.genres.isNotEmpty()) {
            item(key = "genres") {
                PillRow(sizes) {
                    items(film.genres, key = { it.id }) { genre -> Pill(genre.name, { model.openBrowse(MovieFilter(genre = genre), null) }) }
                }
            }
        }
        if (detail.cast.isNotEmpty()) {
            item(key = "cast") {
                Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                    RowTitle(words.cast, sizes)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(sizes.gap),
                        modifier = Modifier.fillMaxWidth().focusRestorer().focusGroup(),
                    ) {
                        items(detail.cast) { person -> PersonCard(model, person) }
                    }
                }
            }
        }
        filmRow(model, "similar$id", words.similar, detail.similar, words, sizes)
    }
}

/** Play for each video of the film, and its trailer. With one video there is one plain Play. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    model: CatalogModel,
    detail: MovieDetail,
    words: CatalogWords,
    play: FocusRequester,
    onPlay: (MediaItem, String) -> Unit,
    onMessage: (String) -> Unit,
    onTrailer: (String) -> Unit,
) {
    val versions = detail.versions
    if (versions.isEmpty()) Text(words.noVideo, color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        versions.forEachIndexed { index, version ->
            val about = listOfNotNull(
                version.quality.ifBlank { null },
                version.audio.ifBlank { null }?.let(words::audio),
                version.sizeBytes.takeIf { it > 0 }?.let(::sizeText),
            ).joinToString("  ·  ")
            Pill(
                if (about.isEmpty()) words.play else "${words.play}  ·  $about",
                { model.open(detail, version, onPlay, onMessage) },
                if (index == 0) Modifier.focusRequester(play) else Modifier,
                icon = TmIcons.PlaySolid,
                primary = index == 0,
            )
        }
        detail.trailerKey?.let { key ->
            Pill(words.trailer, { onTrailer(key) }, if (versions.isEmpty()) Modifier.focusRequester(play) else Modifier, icon = TmIcons.Trailer)
        }
    }
}

/** Someone in the film: a press finds their other films here. */
@Composable
private fun PersonCard(model: CatalogModel, person: Person) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Column(
        Modifier.widthIn(max = 104.dp).pressable(interactions) { model.openBrowse(MovieFilter(query = person.name), null) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(84.dp).focusRing(focused, CircleShape, filled = false).clip(CircleShape).background(Tone.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (person.photo == null) Text(person.name.take(1), color = Tone.muted, style = MaterialTheme.typography.headlineSmall)
            CatalogPicture(model.api, person.photo, 185, Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
        }
        Text(person.name, color = Tone.text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (person.character.isNotBlank()) {
            Text(person.character, color = Tone.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "2.4 GB" */
internal fun sizeText(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1) String.format(java.util.Locale.ROOT, "%.1f GB", gb) else "${bytes / 1_048_576} MB"
}

private fun openTrailer(context: Context, key: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private const val HERO_MS = 9_000L
private const val GENRE_ROW_FROM = 3
private const val MORE_AHEAD = 24
