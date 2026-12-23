package com.tmplayer.doghi

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tmplayer.data.ResumeRecord
import com.tmplayer.data.Thumbnails
import com.tmplayer.ui.components.pressable
import com.tmplayer.ui.icons.TmIcons
import com.tmplayer.ui.theme.Corner
import com.tmplayer.ui.theme.Tone
import com.tmplayer.ui.theme.focusFillOver
import com.tmplayer.ui.theme.focusRing
import java.util.Locale

/** How wide things are on this device: a television is read from across the room. */
class CatalogSizes(val tv: Boolean, val side: Dp, val poster: Dp, val wide: Dp, val gap: Dp)

/** A picture from the catalog, from memory, the disk or the network. Nothing is drawn until it is here. */
@Composable
fun CatalogPicture(
    api: SomiApi,
    url: String?,
    decodeWidth: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    transparent: Boolean = false,
) {
    val picture by produceState<ImageBitmap?>(url?.let { Thumbnails.peekOnline(it, decodeWidth) }, url, decodeWidth) {
        value = if (url == null) {
            null
        } else {
            Thumbnails.peekOnline(url, decodeWidth) ?: Thumbnails.online(url, decodeWidth, alpha = transparent) { api.picture(url) }
        }
    }
    picture?.let { Image(it, contentDescription = null, modifier = modifier, contentScale = contentScale, alignment = alignment) }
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
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val rest = when {
        primary -> Tone.accent
        selected -> Tone.selectedFill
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

/** The score and its star. */
@Composable
fun Rating(rating: Double, modifier: Modifier = Modifier) {
    if (rating <= 0.0) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(TmIcons.Star, contentDescription = null, tint = Tone.caution, modifier = Modifier.size(16.dp))
        Text(ratingText(rating), color = Tone.text, style = MaterialTheme.typography.labelLarge)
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
            contentAlignment = Alignment.Center,
        ) {
            if (movie.poster == null) {
                Text(
                    title,
                    color = Tone.muted,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp),
                )
            }
            CatalogPicture(model.api, movie.poster, POSTER_DECODE, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = if (focused) Tone.text else Tone.muted,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(facts(movie, words, long = false), color = Tone.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Rating(movie.rating)
        }
    }
}

/** One row of films under its heading; nothing at all while it has none. */
fun LazyListScope.filmRow(
    model: CatalogModel,
    key: String,
    title: String,
    films: List<Movie>,
    words: CatalogWords,
    sizes: CatalogSizes,
) {
    if (films.isEmpty()) return
    item(key = key, contentType = "row") { FilmRow(model, key, title, films, words, sizes) }
}

@Composable
fun FilmRow(model: CatalogModel, key: String, title: String, films: List<Movie>, words: CatalogWords, sizes: CatalogSizes) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        RowTitle(title, sizes)
        LazyRow(
            state = model.rowScroll(key),
            contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(sizes.gap),
            modifier = Modifier.fillMaxWidth().focusRestorer().focusGroup(),
        ) {
            items(films, key = { it.id }) { film ->
                PosterCard(model, film, words, "$key/${film.id}", Modifier.width(sizes.poster))
            }
        }
    }
}

/** A film under way: its wide picture, how far it has come, and a press that carries on. */
@Composable
fun ContinueCard(model: CatalogModel, record: ResumeRecord, onResume: () -> Unit, sizes: CatalogSizes) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Corner.Medium)
    val film = remember(record.chatId, record.messageId) { model.filmOf(record.chatId, record.messageId) }
    Column(Modifier.width(sizes.wide).pressable(interactions, onResume)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .focusRing(focused, shape, filled = false)
                .clip(shape)
                .background(Tone.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            CatalogPicture(model.api, film?.backdrop ?: film?.poster, WIDE_DECODE, Modifier.fillMaxSize())
            Box(Modifier.size(44.dp).clip(CircleShape).background(Tone.scrim), contentAlignment = Alignment.Center) {
                Icon(TmIcons.PlaySolid, contentDescription = null, tint = Tone.onArt, modifier = Modifier.size(22.dp))
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Tone.track)) {
                Box(Modifier.fillMaxWidth(record.fraction).height(4.dp).background(Tone.accent))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            film?.title ?: record.title,
            color = if (focused) Tone.text else Tone.muted,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
        if (action != null) Pill(action, onAction, Modifier.focusRequester(requester), icon = TmIcons.Refresh, primary = true)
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
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 400.dp),
                state = remember { androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = (chosen - 2).coerceAtLeast(0)) },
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
                        if (choice.selected) Icon(TmIcons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

const val POSTER_DECODE = 342
const val WIDE_DECODE = 640
const val BACKDROP_DECODE = 1280
