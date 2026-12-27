package com.doghiplayer.catalog

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.doghiplayer.BuildHome
import com.doghiplayer.data.LocalDownloads
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.OfflineDownloads
import com.doghiplayer.data.ResumeRecord
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.WatchedRecord
import com.doghiplayer.player.VoiceWords
import com.doghiplayer.ui.browse.ScrollToTopOnReselect
import com.doghiplayer.ui.browse.toTop
import com.doghiplayer.ui.browse.TouchDestination
import com.doghiplayer.ui.browse.TouchPage
import com.doghiplayer.ui.browse.TouchPageSpec
import com.doghiplayer.ui.components.BrandLayout
import com.doghiplayer.ui.components.BrandLockup
import com.doghiplayer.ui.components.IndeterminateSpinner
import com.doghiplayer.ui.components.isTouch
import com.doghiplayer.ui.components.LocalBottomChrome
import com.doghiplayer.ui.components.pressable
import com.doghiplayer.ui.components.TouchPullRefresh
import com.doghiplayer.ui.components.TvSearchField
import com.doghiplayer.ui.components.rememberVoiceSearch
import com.doghiplayer.ui.i18n.LocalStrings
import com.doghiplayer.ui.icons.DoghiIcons
import com.doghiplayer.ui.theme.focusFillOver
import com.doghiplayer.ui.theme.focusRing
import com.doghiplayer.ui.theme.Motion
import com.doghiplayer.ui.theme.Tone
import com.doghiplayer.ui.theme.Tv
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The places the app's bar leads to. */
enum class CatalogPlace { Home, MyList, Search }

/**
 * The films of @somi2009: Home with its rows, My list, every film with search and filters, and a
 * page for each one. The titles and pictures come from the catalog ([SomiApi]), the videos from the
 * channel. On a phone the app's own floating bar leads round it, on a tablet the same bar down the
 * side, on a television the row of pills over Home.
 */
@Composable
fun CatalogScreen(
    settings: SettingsStore,
    continueWatching: List<ResumeRecord>,
    watched: Collection<WatchedRecord>,
    onPlay: (MediaItem, String) -> Unit,
    onResume: (ResumeRecord) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onMessage: (String) -> Unit,
    update: String? = null,
    onUpdate: () -> Unit = {},
) {
    val model: CatalogModel = viewModel()
    val tag = LocalStrings.current.tag
    val words = remember(tag) { CatalogWords.of(tag) }
    LaunchedEffect(tag) { model.speak(CatalogWords.catalogLanguage(tag)) }
    LaunchedEffect(watched, model.lang) { if (model.lang.isNotEmpty()) model.follow(watched) }
    val asked by BuildHome.asked.collectAsStateWithLifecycle()
    LaunchedEffect(asked) {
        when (asked ?: return@LaunchedEffect) {
            CatalogPlace.Home -> model.goHome()
            CatalogPlace.MyList -> model.openMyList()
            CatalogPlace.Search -> model.openSearch()
        }
        BuildHome.asked.value = null
    }
    TouchPage(
        TouchPageSpec(
            current = when (model.page) {
                CatalogPage.Home -> TouchDestination.Home
                CatalogPage.MyList -> TouchDestination.Chats
                else -> null
            },
        ),
    )
    ScrollToTopOnReselect(TouchDestination.Home) { animate -> model.homeScroll.toTop(animate) }
    val scope = rememberCoroutineScope()
    val sizes = rememberSizes()
    val listen = rememberVoiceSearch(VoiceWords.now.prompt, onKeyboard = model::openSearch, language = VoiceWords.LANGUAGE) { heard ->
        model.hear(heard, continueWatching.firstOrNull(), onPlay, onResume, onMessage)
    }
    // Said in the player, where only the catalog has the answer.
    val fromPlayer by BuildHome.heard.collectAsStateWithLifecycle()
    LaunchedEffect(fromPlayer, model.lang) {
        val heard = fromPlayer ?: return@LaunchedEffect
        if (model.lang.isEmpty()) return@LaunchedEffect
        BuildHome.heard.value = null
        model.hear(heard, continueWatching.firstOrNull(), onPlay, onResume, onMessage)
    }
    val shell = Shell(
        words = words,
        sizes = sizes,
        german = CatalogWords.catalogLanguage(tag) == "de",
        onLanguage = { next -> scope.launch { settings.setLanguage(next) } },
        onPlay = onPlay,
        onOpenSettings = onOpenSettings,
        onOpenDownloads = onOpenDownloads,
        onMessage = onMessage,
        onUpdate = onUpdate.takeIf { update != null },
        onVoice = listen ?: { onMessage(VoiceWords.now.missing) },
    )
    BackHandler(enabled = model.pages.size > 1) { model.back() }
    // The remote's own search key, on the ones that hand it to the app, asks as the microphone does.
    Box(
        Modifier.fillMaxSize().background(Tone.background).onPreviewKeyEvent { event ->
            if (event.key != Key.Search) return@onPreviewKeyEvent false
            if (event.type == KeyEventType.KeyDown) shell.onVoice()
            true
        },
    ) {
        val page: @Composable (CatalogPage) -> Unit = { shown ->
            when (shown) {
                CatalogPage.Home -> HomePage(model, shell, continueWatching, onResume)
                CatalogPage.MyList -> MyListPage(model, shell)
                CatalogPage.Browse -> BrowsePage(model, words, sizes)
                is CatalogPage.Film -> FilmPage(model, shown.id, shell, settings, continueWatching)
            }
        }
        if (sizes.tv || rememberStill()) {
            androidx.compose.runtime.key(model.page) { page(model.page) }
        } else {
            AnimatedContent(
                targetState = model.page,
                transitionSpec = {
                    (fadeIn(Motion.standard(Motion.Normal)) + scaleIn(Motion.standard(Motion.Normal), initialScale = 0.97f)) togetherWith
                        fadeOut(Motion.standard(Motion.Fast))
                },
                label = "catalogPage",
            ) { shown -> page(shown) }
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

/** What every page of the catalog needs of the app around it. */
private class Shell(
    val words: CatalogWords,
    val sizes: CatalogSizes,
    val german: Boolean,
    val onLanguage: (String) -> Unit,
    val onPlay: (MediaItem, String) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onMessage: (String) -> Unit,
    /** Opens the window of a newer version, or null while there is none. */
    val onUpdate: (() -> Unit)?,
    /** Listens for a sentence ([CatalogModel.hear]), or says why it cannot. */
    val onVoice: () -> Unit,
)

@Composable
private fun rememberSizes(): CatalogSizes {
    val tv = !isTouch()
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    return remember(tv, window, density) {
        val width = with(density) { window.width.toDp() }
        val height = with(density) { window.height.toDp() }
        when {
            tv -> CatalogSizes(true, true, Tv.SafeH, 144.dp, 240.dp, 16.dp, 400.dp)
            width >= 600.dp -> CatalogSizes(false, true, 24.dp, 158.dp, 264.dp, 16.dp, (height * 0.5f).coerceIn(340.dp, 640.dp))
            else -> CatalogSizes(false, false, 16.dp, 124.dp, 232.dp, 12.dp, (height * 0.62f).coerceIn(320.dp, 580.dp))
        }
    }
}

/** The safe area a page keeps at its top and sides; its foot is the bar's ([LocalBottomChrome]). */
@Composable
private fun Modifier.pageInsets(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

@Composable
private fun footRoom() = LocalBottomChrome.current + 32.dp

@Composable
private fun HomePage(model: CatalogModel, shell: Shell, continueWatching: List<ResumeRecord>, onResume: (ResumeRecord) -> Unit) {
    val words = shell.words
    val sizes = shell.sizes
    val home = model.home
    val first = remember { FocusRequester() }
    val ready = home is Load.Ready
    LaunchedEffect(ready) {
        // The remote starts on the first film's button, unless it is going back to a card.
        if (!ready || !sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val rows: @Composable (Modifier) -> Unit = { page ->
        LazyColumn(state = model.homeScroll, contentPadding = PaddingValues(bottom = footRoom()), modifier = page.fillMaxSize()) {
            when (home) {
                Load.Waiting -> item(key = "wait") { HomeGhost(shell, model) }
                Load.Failed -> item(key = "failed") {
                    Column(Modifier.pageRow(Stand.Head).pageInsets()) {
                        TopBar(model, shell)
                        Notice(words.failed, words.retry, model::loadHome, Modifier.padding(top = 80.dp))
                    }
                }
                is Load.Ready -> homeRows(model, shell, home.value, continueWatching, onResume, first)
            }
        }
    }
    // Back from down the page goes to its top first, and leaves the app from there.
    val scope = rememberCoroutineScope()
    val down by remember(model) { derivedStateOf { model.homeScroll.firstVisibleItemIndex > 0 } }
    BackHandler(enabled = sizes.tv && down) {
        scope.launch {
            model.homeScroll.scrollToItem(0)
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }
    if (sizes.tv) RemotePage(model.homeScroll, tv = true, rows) else TouchPullRefresh(isRefreshing = model.refreshing, onRefresh = model::refresh, modifier = Modifier.fillMaxSize()) { rows(Modifier) }
}

private fun LazyListScope.homeRows(
    model: CatalogModel,
    shell: Shell,
    films: CatalogHome,
    continueWatching: List<ResumeRecord>,
    onResume: (ResumeRecord) -> Unit,
    first: FocusRequester,
) {
    val words = shell.words
    val sizes = shell.sizes
    item(key = "hero") {
        val hero = model.here(films.hero)
        if (hero.isNotEmpty()) Hero(model, hero, shell, first) else Box(Modifier.pageRow(Stand.Head).pageInsets()) { TopBar(model, shell) }
    }
    if (continueWatching.isNotEmpty()) {
        item(key = "continue") {
            Column(Modifier.pageRow().fillMaxWidth().padding(top = 22.dp)) {
                RowTitle(words.continueWatching, sizes)
                CatalogRow(sizes, state = model.rowScroll("continue")) {
                    items(continueWatching, key = { "${it.chatId}:${it.messageId}" }) { record ->
                        ContinueCard(model, record, words, { onResume(record) }, sizes)
                    }
                }
            }
        }
    }
    // On a television the genres are in the bar.
    if (!sizes.tv) {
        item(key = "genres") {
            PillRow(sizes) {
                item(key = "menu") { GenreMenu(model, words, "genres/menu") }
                item(key = "all") { Pill(words.allFilms, { model.openBrowse(MovieFilter(), "genres/all") }, Modifier.returnHere(model, "genres/all"), icon = DoghiIcons.Video) }
            }
        }
    }
    filmRow(model, "newest", words.newest, model.newest, words, sizes)
    items(homeYears(model.facets.years), key = { "year$it" }, contentType = { "row" }) { year ->
        LaunchedEffect(year, model.lang, model.refreshing) { model.wantYear(year) }
        val row = model.yearRows[year]?.let(model::here)
        if (row == null) {
            GhostRow(rememberPulse(), sizes)
        } else if (row.isNotEmpty()) {
            FilmRow(model, "year$year", "$year", row, words, sizes) { model.openBrowse(MovieFilter(year = year), null) }
        }
    }
    model.boxOffice?.let { filmRow(model, "boxoffice", words.boxOffice(it.year), it.films, words, sizes) }
}

/** The years with a row of their own on Home: 2026 and 2027, and from then on the newest two there are films of. */
internal fun homeYears(years: Collection<Int>): List<Int> = years.filter { it >= FIRST_HOME_YEAR }.distinct().sortedDescending().take(2)

/** Every genre behind one button, and every film as its first line. */
@Composable
private fun GenreMenu(model: CatalogModel, words: CatalogWords, cardKey: String) {
    var open by remember { mutableStateOf(false) }
    if (model.facets.genres.isEmpty()) return
    Pill(words.genres, { open = true }, Modifier.returnHere(model, cardKey), icon = DoghiIcons.ChevronDown)
    if (!open) return
    val choices = listOf(Choice(words.allFilms, false) { model.openBrowse(MovieFilter(), cardKey) }) +
        model.facets.genres.map { genre -> Choice("${genre.name} (${genre.count})", false) { model.openBrowse(MovieFilter(genre = genre), cardKey) } }
    Chooser(words.genres, choices) { open = false }
}

/** The name of the app and what stands beside it: on a television every place, else the language and Settings. */
@Composable
private fun TopBar(model: CatalogModel, shell: Shell, modifier: Modifier = Modifier) {
    val words = shell.words
    val sizes = shell.sizes
    Row(
        modifier.fillMaxWidth().padding(horizontal = sizes.side, vertical = if (sizes.tv) Tv.SafeV else 8.dp).focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandLockup(layout = BrandLayout.Row)
        Spacer(Modifier.weight(1f))
        // Its window comes up by itself once; this stays until the new version is in.
        shell.onUpdate?.let { Pill(words.update, it, icon = DoghiIcons.Refresh, primary = true) }
        Pill(VoiceWords.now.speak, shell.onVoice, icon = DoghiIcons.Mic, iconOnly = true, quiet = !sizes.tv)
        if (sizes.tv) {
            Pill(words.search, { model.openBrowse(MovieFilter(), "bar/search") }, Modifier.returnHere(model, "bar/search"), icon = DoghiIcons.Search)
            GenreMenu(model, words, "bar/genres")
            // Its name makes room for "Update" while there is one.
            Pill(words.myList, model::openMyList, icon = DoghiIcons.Bookmark, iconOnly = shell.onUpdate != null)
            Pill(words.downloads, shell.onOpenDownloads, icon = DoghiIcons.Download, iconOnly = true)
        }
        Pill(if (shell.german) "DE" else "EN", { shell.onLanguage(if (shell.german) "en" else "de") }, icon = DoghiIcons.Language, quiet = !sizes.tv)
        Pill(words.settings, shell.onOpenSettings, icon = DoghiIcons.Settings, iconOnly = true, quiet = !sizes.tv)
    }
}

@Composable
private fun PillRow(sizes: CatalogSizes, top: Dp = 16.dp, content: LazyListScope.() -> Unit) {
    CatalogRow(sizes, Modifier.pageRow().padding(top = top), gap = 8.dp, content = content)
}

/** Home before its first answer: the shapes of what is coming. */
@Composable
private fun HomeGhost(shell: Shell, model: CatalogModel) {
    val sizes = shell.sizes
    val pulse = rememberPulse()
    Column(Modifier.pageRow(Stand.Head).fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(sizes.hero)) {
            Column(
                Modifier.align(if (sizes.wide) Alignment.BottomStart else Alignment.BottomCenter).padding(horizontal = sizes.side, vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = if (sizes.wide) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                Ghost(pulse, Modifier.size(240.dp, 56.dp))
                Ghost(pulse, Modifier.size(300.dp, 16.dp))
                Ghost(pulse, Modifier.size(170.dp, 48.dp), corner = 24.dp)
            }
            Box(Modifier.pageInsets()) { TopBar(model, shell) }
        }
        repeat(2) { GhostRow(pulse, sizes) }
    }
}

/** One row still being read, as tall as it will be, so the page under it does not jump. */
@Composable
private fun GhostRow(pulse: State<Float>, sizes: CatalogSizes) {
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Ghost(pulse, Modifier.padding(start = sizes.side, top = 6.dp, bottom = 10.dp).size(150.dp, 20.dp), corner = 6.dp)
        LazyRow(
            userScrollEnabled = false,
            contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(sizes.gap),
            modifier = Modifier.fillMaxWidth(),
        ) { items(6) { Ghost(pulse, Modifier.padding(bottom = 48.dp).size(sizes.poster, sizes.poster * 1.5f)) } }
    }
}

/**
 * The newest films, one at a time over their own picture. A finger swipes them; on a television
 * Right on the last button and Left on the first one do. They move on by themselves, also under a remote
 * that rests on them, which is where it stands when Home opens; a press gives its film more time.
 */
@Composable
private fun Hero(model: CatalogModel, films: List<Movie>, shell: Shell, first: FocusRequester) {
    val sizes = shell.sizes
    val still = rememberStill()
    if (sizes.tv) {
        var index by remember { mutableIntStateOf(0) }
        var pressedAt by remember { mutableLongStateOf(0L) }
        val shown = index.coerceIn(films.indices)
        // Kept composed a little past the edge of the screen: out of sight it stands still and fetches nothing.
        val inSight by remember(model) { derivedStateOf { model.homeScroll.firstVisibleItemIndex == 0 } }
        // The next film's pictures are read while this one is up, so it comes whole and at once.
        val next = films[(shown + 1) % films.size]
        val art = if (inSight) rememberPicture(model.api, next.backdrop, BACKDROP_DECODE) else null
        if (inSight) rememberPicture(model.api, next.logo, 500, transparent = true)
        val nextIsHere by rememberUpdatedState(art != null || next.backdrop == null)
        LaunchedEffect(films.size, shown, inSight, pressedAt) {
            if (films.size < 2 || !inSight) return@LaunchedEffect
            delay(maxOf(HERO_MS, pressedAt + HERO_PRESSED_MS - SystemClock.uptimeMillis()))
            withTimeoutOrNull(HERO_WAIT_MS) { snapshotFlow { nextIsHere }.first { it } }
            index = (shown + 1) % films.size
        }
        Box(Modifier.pageRow(Stand.Head).fillMaxWidth().height(sizes.hero)) {
            Box(Modifier.fillMaxSize().onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) pressedAt = SystemClock.uptimeMillis(); false }) {
                HeroFilm(model, films[shown], shell, first) { step -> index = (shown + step + films.size) % films.size }
            }
            TopBar(model, shell)
            Dots(films.size, shown, Modifier.align(Alignment.BottomEnd).padding(end = sizes.side, bottom = 26.dp))
        }
    } else {
        val pager = rememberPagerState { films.size }
        LaunchedEffect(pager, films.size, still) {
            if (films.size < 2) return@LaunchedEffect
            while (true) {
                delay(HERO_MS)
                if (pager.isScrollInProgress) continue
                val next = (pager.currentPage + 1) % films.size
                if (still) pager.scrollToPage(next) else pager.animateScrollToPage(next, animationSpec = tween(600))
            }
        }
        Box(Modifier.fillMaxWidth().height(sizes.hero)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { films.getOrNull(it)?.id ?: it }) { at ->
                films.getOrNull(at)?.let { HeroFilm(model, it, shell, if (at == 0) first else null, null) }
            }
            Box(Modifier.pageInsets()) { TopBar(model, shell) }
            Dots(films.size, pager.currentPage, Modifier.align(if (sizes.wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(horizontal = sizes.side, vertical = if (sizes.wide) 26.dp else 6.dp))
        }
    }
}

/** Which of the banner's films is up. */
@Composable
private fun Dots(count: Int, at: Int, modifier: Modifier) {
    if (count < 2) return
    Row(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { dot ->
            val long by animateDpAsState(if (dot == at) 20.dp else 7.dp, Motion.standard(Motion.Normal), label = "dot")
            Box(Modifier.size(long, 7.dp).clip(CircleShape).background(if (dot == at) Tone.accent else Tone.text.copy(alpha = 0.35f)))
        }
    }
}

@Composable
private fun HeroFilm(model: CatalogModel, film: Movie, shell: Shell, first: FocusRequester?, onStep: ((Int) -> Unit)?) {
    val sizes = shell.sizes
    val words = shell.words
    val centred = !sizes.wide
    // The row runs the other way in a language read from right to left, and so do its ends.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val (back, on) = if (rtl) Key.DirectionRight to Key.DirectionLeft else Key.DirectionLeft to Key.DirectionRight
    fun Modifier.stepOn(key: Key, by: Int): Modifier = if (onStep == null) {
        this
    } else {
        onPreviewKeyEvent { event ->
            if (event.key != key) return@onPreviewKeyEvent false
            if (event.type == KeyEventType.KeyDown) onStep(by)
            true
        }
    }
    Box(Modifier.fillMaxSize().then(if (sizes.tv) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) { model.openFilm(film, null) })) {
        ArtOver(model, film.backdrop, Modifier.fillMaxSize())
        Column(
            Modifier
                .align(if (centred) Alignment.BottomCenter else Alignment.BottomStart)
                .padding(horizontal = sizes.side)
                .padding(bottom = if (centred) 26.dp else 18.dp)
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            FilmHeading(model, film, words, lines = if (centred) 2 else 3, centred = centred)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    words.play,
                    { model.playNow(film, shell.onPlay, shell.onMessage) },
                    (if (first != null) Modifier.focusRequester(first) else Modifier).returnHere(model, "hero").stepOn(back, -1).widthIn(min = 132.dp),
                    icon = DoghiIcons.PlaySolid,
                    primary = true,
                )
                val kept = model.inMyList(film)
                Pill(if (kept) words.inList else words.addList, { model.toggleMyList(film) }, icon = if (kept) DoghiIcons.Check else DoghiIcons.Add, iconOnly = true, selected = kept)
                Pill(words.info, { model.openFilm(film, "hero") }, Modifier.stepOn(on, 1), icon = DoghiIcons.Info)
            }
        }
    }
}

/** A film's wide picture fading into the page at its foot, and a little at its top for the bar over it. */
@Composable
private fun ArtOver(model: CatalogModel, url: String?, modifier: Modifier) {
    val ground = Tone.background
    Box(modifier) {
        androidx.compose.runtime.key(url) {
            CatalogPicture(model.api, url, BACKDROP_DECODE, Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to ground.copy(alpha = 0.72f), 0.2f to ground.copy(alpha = 0.12f), 0.45f to ground.copy(alpha = 0.3f), 0.8f to ground.copy(alpha = 0.88f), 1f to ground,
                ),
            ),
        )
    }
}

/** The film's own logo, or its name until that is here, its facts and what it is about. */
@Composable
private fun FilmHeading(model: CatalogModel, film: Movie, words: CatalogWords, lines: Int, centred: Boolean) {
    val align = if (centred) TextAlign.Center else TextAlign.Start
    val logo = rememberPicture(model.api, film.logo, 500, transparent = true)
    if (logo != null) {
        Image(
            logo,
            contentDescription = words.title(film),
            contentScale = ContentScale.Fit,
            alignment = if (centred) Alignment.BottomCenter else Alignment.BottomStart,
            modifier = Modifier.heightIn(max = 104.dp).widthIn(max = 320.dp).semantics { heading() },
        )
    } else {
        Text(
            words.title(film),
            color = Tone.text,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = align,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Rating(film.rating, from = film.ratingFrom)
        Text(facts(film, words, long = true), color = Tone.text, style = MaterialTheme.typography.bodyMedium)
    }
    if (film.genres.isNotEmpty()) {
        Text(film.genres.joinToString("  ·  ") { it.name }, color = Tone.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (film.overview.isNotBlank() && lines > 0) {
        Text(film.overview, color = Tone.text, style = MaterialTheme.typography.bodyMedium, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/** The films the viewer kept, the last one first. */
@Composable
private fun MyListPage(model: CatalogModel, shell: Shell) {
    val sizes = shell.sizes
    val back = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { back.requestFocus() }
    }
    val scroll = rememberLazyGridState()
    RemotePage(scroll, sizes.tv) { page -> LazyVerticalGrid(
        columns = GridCells.Adaptive(if (sizes.wide) sizes.poster else 104.dp),
        state = scroll,
        contentPadding = PaddingValues(start = sizes.side, end = sizes.side, top = if (sizes.tv) Tv.SafeV else 12.dp, bottom = footRoom()),
        horizontalArrangement = Arrangement.spacedBy(sizes.gap),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = page.fillMaxSize().pageInsets(),
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.pageRow(Stand.Card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sizes.tv) Pill(shell.words.back, model::back, Modifier.focusRequester(back), icon = DoghiIcons.ArrowBack, iconOnly = true)
                Text(shell.words.myList, color = Tone.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            }
        }
        if (model.myList.isEmpty()) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }) { Notice(shell.words.listEmpty, null, {}, Modifier.padding(top = 60.dp)) }
        } else {
            items(model.myList, key = { it.id }) { film -> PosterCard(model, film, shell.words, "mine/${film.id}", Modifier.pageRow(Stand.Card)) }
        }
    } }
}

@Composable
private fun Waiting() {
    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { IndeterminateSpinner(color = Tone.accent) }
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
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (!sizes.tv || model.returnTo != null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { field.requestFocus() }
    }
    // Search pressed on the bar: the keyboard comes with the page. A remote opens its own by a press.
    LaunchedEffect(model.typing) {
        if (!model.typing) return@LaunchedEffect
        withFrameNanos { }
        runCatching { field.requestFocus() }
        if (!sizes.tv) keyboard?.show()
        model.typing = false
    }
    // The next films are asked for while there are still two screens' worth to go.
    val nearEnd by remember(model) {
        derivedStateOf {
            val info = model.gridScroll.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - MORE_AHEAD
        }
    }
    LaunchedEffect(nearEnd, results) { if (nearEnd) model.more() }
    RemotePage(model.gridScroll, sizes.tv) { page -> LazyVerticalGrid(
        columns = GridCells.Adaptive(if (sizes.wide) sizes.poster else 104.dp),
        state = model.gridScroll,
        contentPadding = PaddingValues(start = sizes.side, end = sizes.side, top = if (sizes.tv) Tv.SafeV else 12.dp, bottom = footRoom()),
        horizontalArrangement = Arrangement.spacedBy(sizes.gap),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = page.fillMaxSize().pageInsets(),
    ) {
        item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.pageRow(Stand.Card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(words.back, model::back, icon = DoghiIcons.ArrowBack, iconOnly = true)
                SearchBox(filter.query, words.searchHint, sizes.tv, Modifier.weight(1f).focusRequester(field)) { text ->
                    model.search(model.filter.copy(query = text), wait = true)
                }
            }
        }
        item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.pageRow(Stand.Card)) { Filters(filter, words) { open = it } }
        }
        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.pageRow(Stand.Card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val total = (results as? Load.Ready)?.value?.total
                Text(if (total != null) words.count(total) else "", color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                if (filter.narrowed) {
                    Pill(words.clear, { model.search(MovieFilter(sort = filter.sort), wait = false) }, icon = DoghiIcons.Close)
                }
            }
        }
        when (results) {
            Load.Waiting -> item(key = "wait", span = { GridItemSpan(maxLineSpan) }) { Waiting() }
            Load.Failed -> item(key = "failed", span = { GridItemSpan(maxLineSpan) }) {
                Notice(words.failed, words.retry, { model.search(model.filter, wait = false) }, Modifier.pageRow(Stand.Card))
            }
            is Load.Ready -> if (results.value.items.isEmpty()) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) { Notice(words.nothing, null, {}) }
            } else {
                items(model.here(results.value.items), key = { it.id }) { film -> PosterCard(model, film, words, "grid/${film.id}", Modifier.pageRow(Stand.Card)) }
            }
        }
    } }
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
            Pill(value ?: name, { onOpen(which) }, icon = DoghiIcons.ChevronDown, selected = value != null)
        one(Chosen.Genre, words.genre, filter.genre?.name)
        one(Chosen.Year, words.year, filter.year?.toString() ?: filter.decade?.let(words::decade))
        one(Chosen.Country, words.country, filter.country?.let(words::country))
        one(Chosen.Quality, words.quality, filter.quality)
        one(Chosen.Audio, words.audio, filter.audio?.let(words::audio))
        Pill("${words.sort}: ${words.sort(filter.sort)}", { onOpen(Chosen.Sort) }, icon = DoghiIcons.Sort)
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
            leadingIcon = { Icon(DoghiIcons.Search, contentDescription = null) },
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
    }
}

/** One film: what it is, who is in it, and its videos in the channel. */
@Composable
private fun FilmPage(model: CatalogModel, id: String, shell: Shell, settings: SettingsStore, continueWatching: List<ResumeRecord>) {
    val words = shell.words
    val sizes = shell.sizes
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
        Column(Modifier.fillMaxSize().pageInsets()) {
            Pill(words.back, model::back, Modifier.padding(sizes.side, 12.dp), icon = DoghiIcons.ArrowBack, iconOnly = true)
            if (loaded == Load.Failed) Notice(words.failed, words.retry, { model.loadFilm(id) }) else Waiting()
        }
        return
    }
    val film = detail.movie
    val centred = !sizes.wide
    val scroll = remember { pageListState() }
    RemotePage(scroll, sizes.tv) { page -> LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = footRoom()), modifier = page.fillMaxSize()) {
        item(key = "top") {
            Box(Modifier.pageRow(Stand.Head).fillMaxWidth()) {
                ArtOver(model, film.backdrop, Modifier.fillMaxWidth().height(sizes.hero))
                Column(
                    Modifier.pageInsets().padding(horizontal = sizes.side).padding(top = if (sizes.tv) Tv.SafeV else 8.dp, bottom = 12.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    Pill(words.back, model::back, Modifier.align(Alignment.Start), icon = DoghiIcons.ArrowBack, iconOnly = true, quiet = !sizes.tv)
                    Spacer(Modifier.height(if (sizes.tv) 40.dp else sizes.hero * 0.34f))
                    FilmHeading(model, film, words, lines = 0, centred = centred)
                    Actions(model, detail, shell, settings, continueWatching, play) { key -> openTrailer(context, key) }
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (film.overview.isNotBlank()) Text(film.overview, color = Tone.text, style = MaterialTheme.typography.bodyLarge)
                        if (detail.director.isNotBlank()) {
                            Text("${words.director}: ${detail.director}", color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (detail.countries.isNotEmpty()) {
                            Text(detail.countries.joinToString(", ") { words.country(it) }, color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (film.genres.isNotEmpty() || film.year > 0) {
            item(key = "genres") {
                PillRow(sizes) {
                    if (film.year > 0) item(key = "year") { Pill("${film.year}", { model.openBrowse(MovieFilter(year = film.year), null) }) }
                    items(film.genres, key = { it.id }) { genre -> Pill(genre.name, { model.openBrowse(MovieFilter(genre = genre), null) }) }
                }
            }
        }
        if (detail.cast.isNotEmpty()) {
            item(key = "cast") {
                Column(Modifier.pageRow().fillMaxWidth().padding(top = 22.dp)) {
                    RowTitle(words.cast, sizes)
                    CatalogRow(sizes) {
                        items(detail.cast) { person -> PersonCard(model, person) }
                    }
                }
            }
        }
        filmRow(model, "similar$id", words.similar, detail.similar, words, sizes)
    } }
}

/** Play (or carry on), the other videos of the film when there are some, and what else can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    model: CatalogModel,
    detail: MovieDetail,
    shell: Shell,
    settings: SettingsStore,
    continueWatching: List<ResumeRecord>,
    play: FocusRequester,
    onTrailer: (String) -> Unit,
) {
    val words = shell.words
    val sizes = shell.sizes
    val film = detail.movie
    val versions = detail.versions
    val main = versions.firstOrNull()
    val wideButton = if (sizes.wide) Modifier.widthIn(min = 260.dp) else Modifier.fillMaxWidth()
    if (main == null) {
        Text(words.noVideo, color = Tone.muted, style = MaterialTheme.typography.bodyMedium)
    } else {
        val messageId = model.messageIdOf(main)
        val under = continueWatching.firstOrNull { it.chatId == main.chatId && it.messageId == messageId }
        val label = if (under == null) words.play else "${words.resume}  ·  ${words.left(under.durationMs - under.positionMs)}"
        Pill(label, { model.open(detail, main, shell.onPlay, shell.onMessage) }, wideButton.focusRequester(play), icon = DoghiIcons.PlaySolid, primary = true)
        if (under != null) {
            Box(wideButton.height(4.dp).clip(CircleShape).background(Tone.track)) {
                Box(Modifier.fillMaxWidth(under.fraction).height(4.dp).background(Tone.accent))
            }
        }
        Text(about(main, words), color = Tone.muted, style = MaterialTheme.typography.bodySmall)
    }
    FlowRow(
        Modifier.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (sizes.wide) 18.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val kept = model.inMyList(film)
        val seen = model.isSeen(film)
        RoundAction(words.myList, if (kept) DoghiIcons.Check else DoghiIcons.Add, kept, if (main == null) Modifier.focusRequester(play) else Modifier) { model.toggleMyList(film) }
        RoundAction(words.seen, if (seen) DoghiIcons.Visibility else DoghiIcons.VisibilityOff, seen) { model.toggleSeen(film) }
        if (main != null) DownloadAction(model, detail, main, shell, settings)
        detail.trailerKey?.let { key -> RoundAction(words.trailer, DoghiIcons.Trailer, false) { onTrailer(key) } }
    }
    if (versions.size > 1) {
        Text(words.versions, color = Tone.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        versions.drop(1).forEach { version ->
            Pill(about(version, words), { model.open(detail, version, shell.onPlay, shell.onMessage) }, icon = DoghiIcons.PlaySolid)
        }
    }
}

/** Download, how far it has come, or that it is here; a press on the last two opens Downloads. */
@Composable
private fun DownloadAction(model: CatalogModel, detail: MovieDetail, version: Version, shell: Shell, settings: SettingsStore) {
    val words = shell.words
    val messageId = model.messageIdOf(version)
    val active by OfflineDownloads.active.collectAsStateWithLifecycle()
    val running = active.values.firstOrNull { it.request.chatId == version.chatId && it.request.messageId == messageId }
    val here by produceState(false, version.id(), running == null) {
        value = LocalDownloads.videoFor(settings, version.chatId, messageId) != null
    }
    val label = when {
        running != null -> words.loading(((running.fraction ?: 0f) * 100).toInt())
        here -> words.downloaded
        else -> words.download
    }
    RoundAction(label, if (here && running == null) DoghiIcons.CheckCircle else DoghiIcons.Download, here || running != null) {
        if (here || running != null) shell.onOpenDownloads() else model.download(settings, detail, version, shell.onMessage)
    }
}

private fun Version.id(): String = "$chatId:$messageId"

/** "1080p  ·  Persian dub  ·  2.4 GB" */
private fun about(version: Version, words: CatalogWords): String = listOfNotNull(
    version.quality.takeIf { it.isNotBlank() && it != "unknown" },
    version.audio.takeIf { it.isNotBlank() && it != "unknown" }?.let(words::audio),
    version.sizeBytes.takeIf { it > 0 }?.let(::sizeText),
).joinToString("  ·  ").ifEmpty { words.play }

/** A round button with its word under it. */
@Composable
private fun RoundAction(text: String, icon: ImageVector, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val rest = if (on) Tone.selectedFill else Tone.surfaceHigh
    Column(
        modifier.width(84.dp).pressable(interactions, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(52.dp).focusRing(focused, CircleShape, rest = rest).clip(CircleShape).background(if (focused) focusFillOver(rest) else rest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (focused) Tone.onFocusFill else if (on) Tone.onSelected else Tone.text, modifier = Modifier.size(24.dp))
        }
        Text(text, color = Tone.text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

/** How long a film of the banner is up, after a press on it too, and how long its follower's picture is waited for. */
private const val HERO_MS = 6_000L
private const val HERO_PRESSED_MS = 12_000L
private const val HERO_WAIT_MS = 4_000L

private const val FIRST_HOME_YEAR = 2026
private const val MORE_AHEAD = 24
