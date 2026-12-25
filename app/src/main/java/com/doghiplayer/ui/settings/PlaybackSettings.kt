package com.doghiplayer.ui.settings

import android.os.Build
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doghiplayer.data.ChatGate
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.FormatFacts
import com.doghiplayer.data.LowEndProbe
import com.doghiplayer.data.PlayerEngine
import com.doghiplayer.player.EngineAdvice
import com.doghiplayer.player.EngineAdvisor
import com.doghiplayer.player.EngineAvailability
import com.doghiplayer.player.EngineCrashWatch
import com.doghiplayer.player.EngineDevice
import com.doghiplayer.player.EngineHistory
import com.doghiplayer.player.EngineInput
import com.doghiplayer.player.EngineChoice
import com.doghiplayer.player.EngineOptions
import com.doghiplayer.player.ExternalPlay
import com.doghiplayer.player.InstalledPlayers
import com.doghiplayer.player.PlayerChoice
import com.doghiplayer.player.RangeChoice
import com.doghiplayer.player.ToneMapChoice
import com.doghiplayer.player.TunneledMode
import com.doghiplayer.ui.components.ChoiceLine
import com.doghiplayer.ui.components.ChoiceList
import com.doghiplayer.ui.components.ChoiceSheet
import com.doghiplayer.ui.components.FocusOnOpen
import com.doghiplayer.ui.i18n.LocalStrings
import com.doghiplayer.ui.icons.DoghiIcons
import kotlinx.coroutines.launch

/**
 * Settings, Playback: the default player and the engine rows (PR4, PR5), added to the page as one
 * block so the page itself only says where they go.
 *
 * "Open videos in another app" is not a row of its own: it lives in [DefaultPlayerRow] (one home
 * per job), whose sheet lists DoghiPlayer, Ask every time and the installed players, and resets to
 * Ask. The player engine offers VLC only where [EngineAvailability] says so, and with the switch
 * beside it is drawn only there ([vlcShown]); the decoder sits between them. Advanced is collapsed ([advancedOpen]) and holds the
 * switches most people never need; each is left out where the device cannot use it, not greyed.
 */
internal fun LazyListScope.playerRows(
    settings: SettingsStore,
    touch: Boolean,
    advancedOpen: Boolean,
    /**
     * Whether the engine rows are drawn: VLC is offered here, or is the stored choice (so the row
     * can say it is unavailable and be put back). Without VLC, Automatic and ExoPlayer are the one
     * engine and there is nothing to switch to, so both rows would do nothing (U20).
     */
    vlcShown: Boolean,
    onToggleAdvanced: () -> Unit,
    /** The decoder, beside the engine it is part of. */
    decoderRow: LazyListScope.() -> Unit,
) {
    item { DefaultPlayerRow(settings) }
    if (vlcShown) item { EngineRow(settings) }
    decoderRow()
    if (vlcShown) {
        switchItem {
            val s = LocalStrings.current
            val scope = rememberCoroutineScope()
            val on by settings.switchEngineOnError.collectAsStateWithLifecycle(initialValue = true)
            ToggleRow(
                title = s.settingsEngineSwitch,
                subtitle = if (on) s.settingsEngineSwitchOn else s.settingsEngineSwitchOff,
                icon = DoghiIcons.Refresh,
                checked = on,
                onToggle = { scope.launch { settings.setSwitchEngineOnError(!on) } },
            )
        }
    }
    // "Suggest VLC when playback cannot keep up" was here: stored, but read by nothing, so a
    // switch that changed nothing (U20). Its key is still read for old backups.
    item {
        val s = LocalStrings.current
        ActionRow(
            title = s.settingsAdvanced,
            subtitle = s.settingsAdvancedDetail,
            icon = if (advancedOpen) DoghiIcons.ChevronUp else DoghiIcons.ChevronDown,
            onClick = onToggleAdvanced,
        )
    }
    if (!advancedOpen) return
    // The television's own: frame-rate matching (Android 12 and later, where the display can be
    // asked) and tunneled playback. Not drawn on a phone, which has neither.
    if (!touch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        switchItem {
            val s = LocalStrings.current
            val scope = rememberCoroutineScope()
            val on by settings.frameRateMatching.collectAsStateWithLifecycle(initialValue = true)
            ToggleRow(
                title = s.settingsFrameRateMatching,
                subtitle = if (on) s.settingsFrameRateMatchingOn else s.settingsFrameRateMatchingOff,
                icon = DoghiIcons.Frames,
                checked = on,
                onToggle = { scope.launch { settings.setFrameRateMatching(!on) } },
            )
        }
    }
    if (!touch) {
        item {
            val s = LocalStrings.current
            val scope = rememberCoroutineScope()
            val mode by settings.tunneledMode.collectAsStateWithLifecycle(initialValue = TunneledMode.Auto)
            val modes = TunneledMode.entries
            StepperRow(
                title = s.settingsTunneled,
                subtitle = s.settingsTunneledDetail,
                value = s.tunneledLabel(mode),
                icon = DoghiIcons.Sync,
                canDecrease = mode != modes.first(),
                canIncrease = mode != modes.last(),
                onStep = { direction ->
                    val next = modes[(modes.indexOf(mode) + direction).coerceIn(0, modes.lastIndex)]
                    scope.launch { settings.setTunneledMode(next) }
                },
                onWrap = { scope.launch { settings.setTunneledMode(modes.first()) } },
            )
        }
        // Audio passthrough (A2): on, Dolby and DTS go out as they are where the output takes
        // them; off, they are decoded here. A phone's speaker and the desktop's mpv only ever get
        // PCM, so the row is the television's. Read as a video opens: the next video follows it.
        switchItem {
            val s = LocalStrings.current
            val scope = rememberCoroutineScope()
            val on by settings.audioPassthrough.collectAsStateWithLifecycle(initialValue = true)
            ToggleRow(
                title = s.settingsAudioPassthrough,
                subtitle = if (on) s.settingsAudioPassthroughOn else s.settingsAudioPassthroughOff,
                icon = DoghiIcons.Audio,
                checked = on,
                onToggle = { scope.launch { settings.setAudioPassthrough(!on) } },
            )
        }
    }
    // Stored now; the overlay itself comes in a later version, which the row says.
    switchItem {
        val s = LocalStrings.current
        val scope = rememberCoroutineScope()
        val on by settings.playbackStats.collectAsStateWithLifecycle(initialValue = false)
        ToggleRow(
            title = s.settingsPlaybackStats,
            subtitle = if (on) s.settingsPlaybackStatsOn else s.settingsPlaybackStatsOff,
            icon = DoghiIcons.Info,
            checked = on,
            onToggle = { scope.launch { settings.setPlaybackStats(!on) } },
        )
    }
    // The picture (HX114, issue #40: "every video too dark"): on a phone and a television alike, as
    // both play through the same decoder. Automatic is how every build before played. Read as a
    // video opens, so the next video follows a change. Last in the group, so the rows the remote
    // already knew keep their order.
    item {
        val s = LocalStrings.current
        val scope = rememberCoroutineScope()
        val tone by settings.pictureToneMapping.collectAsStateWithLifecycle(initialValue = ToneMapChoice.Auto)
        val tones = ToneMapChoice.entries
        StepperRow(
            title = s.settingsPictureTone,
            subtitle = s.settingsPictureToneDetail,
            value = s.toneLabel(tone),
            icon = DoghiIcons.Palette,
            canDecrease = tone != tones.first(),
            canIncrease = tone != tones.last(),
            onStep = { direction ->
                val next = tones[(tones.indexOf(tone) + direction).coerceIn(0, tones.lastIndex)]
                scope.launch { settings.setPictureToneMapping(next) }
            },
            onWrap = { scope.launch { settings.setPictureToneMapping(tones.first()) } },
        )
    }
    item {
        val s = LocalStrings.current
        val scope = rememberCoroutineScope()
        val range by settings.pictureRange.collectAsStateWithLifecycle(initialValue = RangeChoice.Auto)
        val ranges = RangeChoice.entries
        StepperRow(
            title = s.settingsPictureRange,
            subtitle = s.settingsPictureRangeDetail,
            value = s.rangeLabel(range),
            icon = DoghiIcons.Image,
            canDecrease = range != ranges.first(),
            canIncrease = range != ranges.last(),
            onStep = { direction ->
                val next = ranges[(ranges.indexOf(range) + direction).coerceIn(0, ranges.lastIndex)]
                scope.launch { settings.setPictureRange(next) }
            },
            onWrap = { scope.launch { settings.setPictureRange(ranges.first()) } },
        )
    }
}

internal fun com.doghiplayer.i18n.Strings.toneLabel(choice: ToneMapChoice): String = when (choice) {
    ToneMapChoice.Auto -> settingsPictureToneAuto
    ToneMapChoice.On -> settingsPictureToneOn
    ToneMapChoice.Off -> settingsPictureToneOff
}

internal fun com.doghiplayer.i18n.Strings.rangeLabel(choice: RangeChoice): String = when (choice) {
    RangeChoice.Auto -> settingsPictureRangeAuto
    RangeChoice.Limited -> settingsPictureRangeLimited
    RangeChoice.Full -> settingsPictureRangeFull
}

private fun com.doghiplayer.i18n.Strings.tunneledLabel(mode: TunneledMode): String = when (mode) {
    TunneledMode.Auto -> settingsTunneledAuto
    TunneledMode.On -> settingsTunneledOn
    TunneledMode.Off -> settingsTunneledOff
}

/**
 * Default player: what is picked, in words that also say why it may not apply (the kids lock,
 * nothing else installed, an app that is gone). Pressing it opens [DefaultPlayerSheet], where the
 * pick is changed or reset to Ask. The sheet is a window, so the row keeps the remote under it and
 * takes it back when the sheet closes.
 */
@Composable
private fun DefaultPlayerRow(settings: SettingsStore) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val choice by settings.defaultPlayer.collectAsStateWithLifecycle(initialValue = PlayerChoice.DoghiPlayer)
    val locked = ChatGate.allowed.collectAsStateWithLifecycle().value != null
    var open by rememberSaveable { mutableStateOf(false) }
    // Asked again each time the sheet opens, so an app installed since is there.
    val installed by produceState<List<InstalledPlayers.Found>?>(null, open) { value = InstalledPlayers.find(context) }
    val subtitle = defaultPlayerSummary(s, choice, installed, locked)
    ActionRow(
        title = s.settingsDefaultPlayer,
        subtitle = subtitle,
        icon = DoghiIcons.OpenExternal,
        onClick = { open = true },
    )
    if (open) {
        DefaultPlayerSheet(
            current = choice,
            apps = installed.orEmpty(),
            onPick = { picked -> scope.launch { settings.setDefaultPlayer(picked) } },
            onClose = { open = false },
        )
    }
}

/** The row's second line. Pure of the screen, so a test can read it. */
internal fun defaultPlayerSummary(
    s: com.doghiplayer.i18n.Strings,
    choice: PlayerChoice,
    installed: List<InstalledPlayers.Found>?,
    locked: Boolean,
): String = when {
    locked -> s.settingsDefaultPlayerLocked
    choice is PlayerChoice.App -> {
        val app = installed?.firstOrNull { it.app.packageName == choice.packageName }
        when {
            app != null -> s.settingsDefaultPlayerAppDetail(app = app.app.label)
            // Not listed yet (still asking) reads as the app; listed without it reads as gone.
            installed == null -> s.settingsDefaultPlayerAppDetail(app = ExternalPlay.nameOf(choice.packageName))
            else -> s.settingsDefaultPlayerGone(app = ExternalPlay.nameOf(choice.packageName))
        }
    }
    choice == PlayerChoice.Ask -> s.settingsDefaultPlayerAsk
    installed != null && installed.isEmpty() -> s.settingsDefaultPlayerNone
    else -> s.externalDoghiplayer
}

/**
 * The Default player's list (PR4): DoghiPlayer, Ask every time, then every installed player (VLC and
 * MX Player first), the one in force ticked, and Reset to Ask every time at the foot while
 * something else is picked. A line saves and closes. Under a remote the tick's line takes focus on
 * open, and the list scrolls inside the panel; with nothing else installed only DoghiPlayer and Ask
 * are there, and the note says why.
 */
@Composable
internal fun DefaultPlayerSheet(
    current: PlayerChoice,
    apps: List<InstalledPlayers.Found>,
    onPick: (PlayerChoice) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalStrings.current
    val names = remember(apps) { ExternalPlay.displayNames(apps.map { it.app }) }
    val focus = remember { FocusRequester() }
    fun pick(choice: PlayerChoice) {
        onPick(choice)
        onClose()
    }
    val goneApp = (current as? PlayerChoice.App)?.takeIf { c -> apps.none { it.app.packageName == c.packageName } }
    val note = when {
        goneApp != null -> s.settingsDefaultPlayerGone(app = ExternalPlay.nameOf(goneApp.packageName))
        apps.isEmpty() -> s.settingsDefaultPlayerNone
        else -> s.settingsDefaultPlayerNote
    }
    ChoiceSheet(title = s.settingsDefaultPlayer, note = note, onDismiss = onClose, onClose = onClose) {
        ChoiceList {
            fun marked(selected: Boolean) = if (selected) Modifier.focusRequester(focus) else Modifier
            ChoiceLine(
                title = s.externalDoghiplayer,
                detail = s.externalDoghiplayerDetail,
                selected = current == PlayerChoice.DoghiPlayer,
                modifier = marked(current == PlayerChoice.DoghiPlayer),
            ) { pick(PlayerChoice.DoghiPlayer) }
            ChoiceLine(
                title = s.settingsDefaultPlayerAsk,
                detail = s.settingsDefaultPlayerAskDetail,
                selected = current == PlayerChoice.Ask,
                modifier = if (goneApp != null) Modifier.focusRequester(focus) else marked(current == PlayerChoice.Ask),
            ) { pick(PlayerChoice.Ask) }
            apps.forEachIndexed { i, found ->
                val selected = current is PlayerChoice.App && current.packageName == found.app.packageName
                ChoiceLine(title = names[i], selected = selected, modifier = marked(selected)) { pick(found.app.choice) }
            }
            if (current != PlayerChoice.Ask) {
                ChoiceLine(title = s.settingsDefaultPlayerReset, icon = DoghiIcons.Refresh) { pick(PlayerChoice.Ask) }
            }
        }
        FocusOnOpen(focus)
    }
}

/**
 * Player engine: Automatic, ExoPlayer, and VLC where it is offered ([EngineAvailability]). The row
 * says which engine is recommended for this device and why (what Automatic would pick, the same
 * decision the player makes), and the sheet marks that engine with a badge.
 */
@Composable
private fun EngineRow(settings: SettingsStore) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stored by settings.engineChoice.collectAsStateWithLifecycle(initialValue = EngineChoice.Automatic)
    var open by rememberSaveable { mutableStateOf(false) }
    val vlc = EngineAvailability.vlcOffered
    val advice by produceState(initialValue = recommend(context, vlc, EngineHistory.None), vlc) {
        val history = runCatching { settings.engineHistoryNow() }.getOrDefault(EngineHistory.None)
        value = recommend(context, vlc, history)
    }
    val recommended = s.settingsEngineRecommendedShort(engine = s.adviceEngineName(advice.engine))
    ActionRow(
        title = s.settingsEngine,
        subtitle = if (EngineOptions.storedButUnavailable(stored, vlc)) s.settingsEngineVlcUnavailable else "${s.engineLabel(stored)}. $recommended",
        icon = DoghiIcons.Play,
        onClick = { open = true },
    )
    if (open) {
        val focus = remember { FocusRequester() }
        val offered = EngineOptions.offered(vlc)
        val badge = listOf(FormatFacts.Tag(FormatFacts.Kind.Codec, s.settingsEngineRecommended))
        ChoiceSheet(title = s.settingsEngine, note = s.adviceLine(advice), onDismiss = { open = false }, onClose = { open = false }) {
            ChoiceList {
                offered.forEach { engine ->
                    val selected = engine == stored
                    ChoiceLine(
                        title = s.engineLabel(engine),
                        detail = s.engineDetail(engine),
                        selected = selected,
                        tags = if (engine.engine == advice.engine) badge else emptyList(),
                        modifier = if (selected || (engine == EngineChoice.Automatic && stored !in offered)) Modifier.focusRequester(focus) else Modifier,
                    ) {
                        scope.launch { settings.setEngineChoice(engine) }
                        open = false
                    }
                }
            }
            FocusOnOpen(focus)
        }
    }
}

/** What Automatic would pick on this device now ([EngineAdvisor]): the one decision the player makes too. */
private fun recommend(context: android.content.Context, vlcAvailable: Boolean, history: EngineHistory): EngineAdvice =
    EngineAdvisor.recommend(
        EngineInput(
            choice = EngineChoice.Automatic,
            device = EngineDevice.facts(),
            history = history,
            vlcAvailable = vlcAvailable,
            vlcCrashes = EngineCrashWatch.crashes(context).count,
        ),
        light = LowEndProbe.isLowEnd(context),
    )

/** The engine a choice names, for the badge; Automatic names none. */
private val EngineChoice.engine: PlayerEngine?
    get() = when (this) {
        EngineChoice.ExoPlayer -> PlayerEngine.ExoPlayer
        EngineChoice.Vlc -> PlayerEngine.Vlc
        EngineChoice.Automatic -> null
    }

private fun com.doghiplayer.i18n.Strings.engineLabel(engine: EngineChoice): String = when (engine) {
    EngineChoice.Automatic -> settingsEngineAutomatic
    EngineChoice.ExoPlayer -> settingsEngineExoplayer
    EngineChoice.Vlc -> settingsEngineVlc
}

private fun com.doghiplayer.i18n.Strings.engineDetail(engine: EngineChoice): String = when (engine) {
    EngineChoice.Automatic -> settingsEngineAutomaticDetail
    EngineChoice.ExoPlayer -> settingsEngineExoplayerDetail
    EngineChoice.Vlc -> settingsEngineVlcDetail
}
