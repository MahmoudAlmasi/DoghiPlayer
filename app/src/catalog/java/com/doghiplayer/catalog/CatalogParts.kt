package com.doghiplayer.catalog

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.doghiplayer.data.FormFactor
import com.doghiplayer.R
import com.doghiplayer.data.ResumeRecord
import com.doghiplayer.data.Thumbnails
import com.doghiplayer.online.MetaImageSize
import com.doghiplayer.ui.components.pressable
import com.doghiplayer.ui.icons.DoghiIcons
import com.doghiplayer.ui.theme.Corner
import com.doghiplayer.ui.theme.Motion
import com.doghiplayer.ui.theme.Tone
import com.doghiplayer.ui.theme.focusFillOver
import com.doghiplayer.ui.theme.focusRing
import com.doghiplayer.ui.theme.rememberReducedMotion
import java.util.Locale
import kotlinx.coroutines.delay

/** How large things are on this device: a television is read from across the room, a tablet has the room. */
class CatalogSizes(val tv: Boolean, val wide: Boolean, val side: Dp, val poster: Dp, val still: Dp, val gap: Dp, val hero: Dp)

/** The copy of the picture at [url] that suits [decodeWidth] on this device: what is fetched, kept and looked for. */
fun pictureAddress(url: String, decodeWidth: Int): String = MetaImageSize.fit(url, Thumbnails.lighter(decodeWidth))

/**
 * A picture from the catalog, from memory, the disk or the network; null until it is here.
 *
 * Remembered by its address: a place that goes on to another film (the banner, a row read again) must
 * be empty until that film's picture is here, and used to show the last film's until then.
 */
@Composable
fun rememberPicture(api: SomiApi, url: String?, decodeWidth: Int, transparent: Boolean = false): ImageBitmap? {
    val address = url?.let { if (transparent) it else pictureAddress(it, decodeWidth) }
    return key(address, decodeWidth) {
        val picture by produceState(address?.let { Thumbnails.peekOnline(it, decodeWidth) }, address) {
            if (address == null || value != null) return@produceState
            for (wait in PICTURE_WAITS_MS) {
                delay(wait)
                value = Thumbnails.peekOnline(address, decodeWidth) ?: Thumbnails.online(address, decodeWidth, alpha = transparent) { api.picture(address) }
                if (value != null) return@produceState
            }
        }
        picture
    }
}

/** [rememberPicture] drawn, coming in softly when it had to be waited for. */
@Composable
fun CatalogPicture(
    api: SomiApi,
    url: String?,
    decodeWidth: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    val picture = rememberPicture(api, url, decodeWidth)
    // A television draws its pictures at once: a row of them fading in together is a second of dropped frames there.
    val still = rememberStill() || Motion.television
    val shown by animateFloatAsState(if (picture != null) 1f else 0f, Motion.standard(if (still) 0 else Motion.Slow), label = "picture")
    if (picture != null) {
        Image(picture, contentDescription = null, modifier = modifier.graphicsLayer { alpha = shown }, contentScale = contentScale, alignment = alignment)
    }
}

/** Whether this device should not move things for their looks: less motion asked for, or a weak one. */
@Composable
fun rememberStill(): Boolean = rememberReducedMotion() || Motion.reduced || Motion.lowEnd

/** The slow breathing of a page still being read, as an alpha. */
@Composable
fun rememberPulse(): State<Float> {
    if (rememberStill()) return remember { mutableFloatStateOf(0.7f) }
    return rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
}

/** A grey shape where something will be. */
@Composable
fun Ghost(pulse: State<Float>, modifier: Modifier, corner: Dp = Corner.Medium) {
    Box(modifier.graphicsLayer { alpha = pulse.value }.clip(RoundedCornerShape(corner)).background(Tone.surfaceHigh))
}

/** The cover of a film the catalog has no poster for: the dog and the film's name on a colour of its own. */
@Composable
fun DrawnCover(title: String, seed: String, modifier: Modifier = Modifier) {
    val (from, to) = COVERS[(seed.hashCode() and Int.MAX_VALUE) % COVERS.size]
    Box(modifier.background(Brush.linearGradient(listOf(Color(from), Color(to))))) {
        Image(
            painterResource(R.drawable.doghi_mark),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(34.dp).clip(CircleShape),
        )
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
}

/** A word on a picture's corner: 1080p, FA. */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(Corner.ExtraSmall)).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Takes the remote back to the card a closed page was opened from. */
@Composable
fun Modifier.returnHere(model: CatalogModel, key: String): Modifier {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (model.returnTo != key) return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester.requestFocus() }
        model.returnTo = null
    }
    return focusRequester(requester)
}

/** A pill: a filter, a page of the bar, an action. [primary] is the one action of a page. */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    primary: Boolean = false,
    iconOnly: Boolean = false,
    /** Over a picture: a see-through ground. */
    quiet: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val rest = when {
        primary -> Tone.accent
        selected -> Tone.selectedFill
        quiet -> Tone.surfaceHigh.copy(alpha = 0.55f)
        else -> Tone.surfaceHigh
    }
    val ink = when {
        primary -> Tone.onAccent
        focused -> Tone.onFocusFill
        selected -> Tone.onSelected
        else -> Tone.text
    }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .focusRing(focused, CircleShape, rest = rest)
            .clip(CircleShape)
            .background(if (focused) focusFillOver(rest) else rest)
            .pressable(interactions, onClick)
            .then(if (iconOnly) Modifier.semantics { contentDescription = text } else Modifier)
            .padding(horizontal = if (iconOnly) 13.dp else 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        if (!iconOnly) Text(text, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun RowTitle(text: String, sizes: CatalogSizes, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Tone.text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = sizes.side, end = sizes.side, bottom = 4.dp),
    )
}

/** "2004 · 2 h 8 min · FSK 0": the short facts of a film, those there are. */
fun facts(movie: Movie, words: CatalogWords, long: Boolean): String = listOfNotNull(
    movie.year.takeIf { it > 0 }?.toString(),
    movie.runtimeMin.takeIf { long && it > 0 }?.let(words::runtime),
    movie.certification.takeIf { long && it.isNotBlank() },
    movie.quality.takeIf { long && it.isNotBlank() },
).joinToString("  ·  ")

fun ratingText(rating: Double): String = String.format(Locale.ROOT, "%.1f", rating)

/** Whose score it is, as written beside it. */
fun ratingName(from: String): String = when (from) {
    "imdb" -> "IMDb"
    "tmdb" -> "TMDB"
    else -> ""
}

/** The score and its star, and with [from] whose it is. */
@Composable
fun Rating(rating: Double, modifier: Modifier = Modifier, from: String = "") {
    if (rating <= 0.0) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(DoghiIcons.Star, contentDescription = null, tint = Tone.caution, modifier = Modifier.size(16.dp))
        Text(ratingText(rating), color = Tone.text, style = MaterialTheme.typography.labelLarge)
        val name = ratingName(from)
        if (name.isNotEmpty()) Text(name, color = Tone.muted, style = MaterialTheme.typography.labelMedium)
    }
}

/** A film's poster with its name under it. [cardKey] is where the remote comes back to. */
@Composable
fun PosterCard(model: CatalogModel, movie: Movie, words: CatalogWords, cardKey: String, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Corner.Medium)
    val title = words.title(movie)
    Column(
        modifier
            .returnHere(model, cardKey)
            .pressable(interactions) { model.openFilm(movie, cardKey) },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .focusRing(focused, shape, filled = false)
                .clip(shape)
                .background(Tone.surfaceHigh),
        ) {
            if (movie.poster == null) DrawnCover(title, movie.id, Modifier.fillMaxSize()) else CatalogPicture(model.api, movie.poster, POSTER_DECODE, Modifier.fillMaxSize())
            if (movie.quality.isNotBlank() && movie.quality != "unknown") Tag(movie.quality, Modifier.align(Alignment.TopEnd).padding(6.dp))
            if (movie.rank > 0) {
                Text(
                    "${movie.rank}",
                    color = Tone.onAccent,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).background(Tone.accent, RoundedCornerShape(bottomEnd = Corner.Medium)).padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            val sound = if (movie.dub) words.dubShort else if (movie.sub) words.subShort else null
            if (sound != null && movie.poster != null) Tag(sound, Modifier.align(Alignment.BottomEnd).padding(6.dp))
            if (model.isSeen(movie)) {
                // Seen from across the room: the picture steps back and the word stands on it.
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.clip(CircleShape).background(Tone.accent).padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(DoghiIcons.Check, contentDescription = null, tint = Tone.onAccent, modifier = Modifier.size(20.dp))
                        Text(words.seen, color = Tone.onAccent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = if (focused) Tone.accent else Tone.text,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(movie.released.takeIf { it.isNotEmpty() }?.let(words::day) ?: facts(movie, words, long = false), color = Tone.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Rating(movie.rating)
        }
    }
}

/** One row of films under its heading; nothing at all while it has none. [onAll] opens the whole of it. */
fun LazyListScope.filmRow(
    model: CatalogModel,
    key: String,
    title: String,
    films: List<Movie>,
    words: CatalogWords,
    sizes: CatalogSizes,
    onAll: (() -> Unit)? = null,
) {
    val here = model.here(films)
    if (here.isEmpty()) return
    item(key = key, contentType = "row") { FilmRow(model, key, title, here, words, sizes, onAll) }
}

@Composable
fun FilmRow(
    model: CatalogModel,
    key: String,
    title: String,
    films: List<Movie>,
    words: CatalogWords,
    sizes: CatalogSizes,
    onAll: (() -> Unit)? = null,
) {
    Column(Modifier.pageRow().fillMaxWidth().padding(top = 22.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RowTitle(title, sizes, Modifier.weight(1f))
            // On a television the row's last card does this, where the remote passes anyway.
            if (onAll != null && !sizes.tv) {
                Row(
                    Modifier
                        .padding(end = sizes.side - 8.dp)
                        .clip(CircleShape)
                        .pressable(remember { MutableInteractionSource() }, onAll)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(words.all, color = Tone.accent, style = MaterialTheme.typography.labelLarge)
                    Icon(DoghiIcons.ChevronRight, contentDescription = null, tint = Tone.accent, modifier = Modifier.size(20.dp))
                }
            }
        }
        CatalogRow(sizes, state = model.rowScroll(key)) {
            items(films, key = { it.id }) { film ->
                PosterCard(model, film, words, "$key/${film.id}", Modifier.width(sizes.poster))
            }
            if (onAll != null && sizes.tv) {
                item(key = "all") {
                    Box(Modifier.height(sizes.poster * 1.5f), contentAlignment = Alignment.Center) { Pill(words.all, onAll, icon = DoghiIcons.ChevronRight) }
                }
            }
        }
    }
}

/** A film under way: its wide picture, how far it has come, and a press that carries on. */
@Composable
fun ContinueCard(model: CatalogModel, record: ResumeRecord, words: CatalogWords, onResume: () -> Unit, sizes: CatalogSizes) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Corner.Medium)
    val film = remember(record.chatId, record.messageId) { model.filmOf(record.chatId, record.messageId) }
    val title = film?.let(words::title) ?: record.title
    Column(Modifier.width(sizes.still).pressable(interactions, onResume)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .focusRing(focused, shape, filled = false)
                .clip(shape)
                .background(Tone.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            val art = film?.backdrop ?: film?.poster
            if (art == null) DrawnCover(title, "${record.messageId}", Modifier.fillMaxSize()) else CatalogPicture(model.api, art, WIDE_DECODE, Modifier.fillMaxSize())
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(DoghiIcons.PlaySolid, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Tone.track)) {
                Box(Modifier.fillMaxWidth(record.fraction).height(4.dp).background(Tone.accent))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = if (focused) Tone.accent else Tone.text,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (record.durationMs > record.positionMs) {
            Text(words.left(record.durationMs - record.positionMs), color = Tone.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

/** Why there is nothing to show, with the one thing to do about it. */
@Composable
fun Notice(text: String, action: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(action) {
        if (action == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text, color = Tone.muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (action != null) Pill(action, onAction, Modifier.focusRequester(requester), icon = DoghiIcons.Refresh, primary = true)
    }
}

/** One line of a [Chooser]. */
class Choice(val text: String, val selected: Boolean, val pick: () -> Unit)

/** A list to choose one filter value from, over the page. The remote starts on the chosen line. */
@Composable
fun Chooser(title: String, choices: List<Choice>, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        val start = remember { FocusRequester() }
        val chosen = choices.indexOfFirst { it.selected }.coerceAtLeast(0)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { start.requestFocus() }
        }
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Corner.ExtraLarge))
                .background(Tone.surface)
                .padding(vertical = 20.dp),
        ) {
            Text(
                title,
                color = Tone.text,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
            )
            val scroll = remember { androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = (chosen - 2).coerceAtLeast(0)) }
            OneStep(scroll, Orientation.Vertical, margin = 56.dp, tv = FormFactor.isTv(LocalContext.current)) { walked -> LazyColumn(
                walked.fillMaxWidth().heightIn(max = 400.dp),
                state = scroll,
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                items(choices.size) { index ->
                    val choice = choices[index]
                    val interactions = remember { MutableInteractionSource() }
                    val focused by interactions.collectIsFocusedAsState()
                    val ink = if (focused) Tone.onFocusFill else Tone.text
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (index == chosen) Modifier.focusRequester(start) else Modifier)
                            .heightIn(min = 48.dp)
                            .focusRing(focused, RoundedCornerShape(Corner.Medium))
                            .clip(RoundedCornerShape(Corner.Medium))
                            .background(if (focused) Tone.focusFill else Tone.surface)
                            .pressable(interactions) {
                                choice.pick()
                                onClose()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(choice.text, color = ink, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (choice.selected) Icon(DoghiIcons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                    }
                }
            } }
        }
    }
}

/** When a picture is asked for: at once, and again when it could not be had. */
private val PICTURE_WAITS_MS = longArrayOf(0L, 2_500L, 10_000L)

const val POSTER_DECODE = 342
const val WIDE_DECODE = 640
const val BACKDROP_DECODE = 1280

/** The colours of the covers this app draws itself, dark enough for white words. */
private val COVERS = listOf(
    0xFF1B4E8A to 0xFF0B1F3A,
    0xFF7A2E4D to 0xFF2A0F1C,
    0xFF1F6B5C to 0xFF0A2822,
    0xFF6A4A1E to 0xFF26190A,
    0xFF4B3A8C to 0xFF1A1436,
    0xFF8A3B22 to 0xFF30140B,
)
