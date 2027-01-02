// sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsAudioSections.kt
package com.varuna.rustify.ui.screens

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.engine.EffectsConfig
import com.varuna.rustify.engine.ReplayGainMode
import com.varuna.rustify.engine.SongJoin
import com.varuna.rustify.engine.StereoConfig
import com.varuna.rustify.player.AlbumShuffle
import com.varuna.rustify.player.AutoEqEntry
import com.varuna.rustify.player.AutoEqProfiles
import com.varuna.rustify.player.Blocklist
import com.varuna.rustify.player.SongInsights
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.LocalAppServices
import com.varuna.rustify.ui.resources.*
import com.varuna.rustify.ui.theme.RustifySwitch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What Settings has about how music sounds and how the queue moves, on every platform (docs
// serie-4.x/27 §2.5). Each platform places these where it wants them; the phone, where it always did.

/**
 * Autoplay radio: when a queue runs out, songs like the last one follow instead of silence, and they
 * are added to the queue, somewhere you can find them again.
 */
@Composable
fun AutoplayRadioSection() {
    val audio = LocalAppServices.current.audioSettings
    var enabled by remember { mutableStateOf(audio.autoplayRadio()) }

    SettingsTitle(stringResource(Res.string.settings_autoplay_radio))
    SettingsCard {
        SettingSwitchRow(stringResource(Res.string.settings_autoplay_radio_enabled), stringResource(Res.string.settings_autoplay_radio_desc), enabled) { on ->
                    enabled = on
                    audio.setAutoplayRadio(on)
                }
    }
}

/**
 * Loudness normalisation (4.2): loud recordings turned down to YouTube's reference, so consecutive
 * songs from different uploads sound equally loud. On by default; local files are never touched.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NormalizeVolumeSection() {
    val prefs = LocalAppServices.current.audioSettings.prefs
    var enabled by remember { mutableStateOf(prefs.getBoolean(EffectsConfig.KEY_NORMALIZE, true)) }
    SettingsCard {
        SettingSwitchRow(stringResource(Res.string.settings_normalize_volume), stringResource(Res.string.settings_normalize_volume_desc), enabled) { on ->
                    enabled = on
                    prefs.putBoolean(EffectsConfig.KEY_NORMALIZE, on)
                }

        // ReplayGain for local files (4.10): the tags the user's tagger wrote.
        var rgMode by remember {
            mutableStateOf(EffectsConfig.fromSettings(prefs).level.replayGain)
        }
        var preamp by remember { mutableStateOf(prefs.getInt(EffectsConfig.KEY_REPLAYGAIN_PREAMP, 4)) }
        Spacer(Modifier.height(16.dp))
        SettingName(stringResource(Res.string.settings_replaygain))
        Hint(stringResource(Res.string.settings_replaygain_desc))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            listOf(
                ReplayGainMode.OFF to Res.string.settings_replaygain_off,
                ReplayGainMode.AUTO to Res.string.settings_replaygain_auto,
                ReplayGainMode.TRACK to Res.string.settings_replaygain_track,
                ReplayGainMode.ALBUM to Res.string.settings_replaygain_album
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = rgMode == mode,
                    onClick = { rgMode = mode; prefs.putString(EffectsConfig.KEY_REPLAYGAIN_MODE, mode.name) },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        if (rgMode != ReplayGainMode.OFF) {
            Hint(stringResource(Res.string.settings_replaygain_preamp), Modifier.padding(top = 8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 2, 4, 6).forEach { db ->
                    FilterChip(
                        selected = preamp == db,
                        onClick = { preamp = db; prefs.putInt(EffectsConfig.KEY_REPLAYGAIN_PREAMP, db) },
                        label = {
                            Text(
                                text = "+$db dB",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    )
                }
            }
        }
    }
}

/** Formats an equaliser band centre frequency (e.g. `60` -> `"60 Hz"`, `3600` -> `"3.6 kHz"`). */
internal fun formatEqFrequency(hz: Int): String {
    if (hz < 1000) return "$hz Hz"
    val tenths = (hz + 50) / 100
    val whole = tenths / 10
    val frac = tenths % 10
    return if (frac == 0) "$whole kHz" else "$whole.$frac kHz"
}

/** Formats an equaliser band gain in millibels to signed whole dB (e.g. `200` -> `"+2 dB"`, `0` -> `"0 dB"`). */
internal fun formatEqGainDb(mb: Int): String {
    val db = (mb / 100.0).roundToInt()
    return when {
        db > 0 -> "+$db dB"
        db == 0 -> "0 dB"
        else -> "$db dB"
    }
}

/**
 * The equaliser (4.4): on/off, the presets, and its bands as sliders. Moving a band turns the preset
 * into a custom curve. What the platform offers decides how many bands there are.
 */
@Composable
fun EqualizerSection() {
    val eq = LocalAppServices.current.audioSettings
    val colors = MaterialTheme.colorScheme
    val revision by eq.eqRevision.collectAsState()
    var enabled by remember(revision) { mutableStateOf(eq.eqEnabled()) }
    var preset by remember(revision) { mutableStateOf(eq.eqPreset()) }
    var bands by remember(revision) { mutableStateOf(eq.eqBands()) }
    val presets = remember(revision) { eq.eqPresets() }

    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            SettingName(stringResource(Res.string.settings_equalizer), Modifier.weight(1f))
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    enabled = on
                    eq.setEqEnabled(on)
                    bands = eq.eqBands()
                },
                colors = RustifySwitch.colors(),
            )
        }
        if (bands.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(Res.string.settings_equalizer_start_playback_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            return@SettingsCard
        }
        if (enabled) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "custom") {
                        FilterChip(
                            selected = preset == -1,
                            onClick = {
                                preset = -1
                                eq.commitEqBands(bands.map { it.levelMb })
                            },
                            label = {
                                Text(
                                    text = stringResource(Res.string.settings_equalizer_custom),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                        )
                    }
                    items(presets.size) { i ->
                        FilterChip(
                            selected = preset == i,
                            onClick = {
                                preset = i
                                eq.setEqPreset(i)
                                bands = eq.eqBands()
                            },
                            label = {
                                Text(
                                    text = presets[i],
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        eq.resetEqFlat()
                        preset = -1
                        bands = bands.map { it.copy(levelMb = 0) }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.settings_equalizer_reset),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val sliderColors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceContainerHighest,
            )
            bands.forEach { band ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatEqFrequency(band.centerHz),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 58.dp),
                    )
                    Slider(
                        value = band.levelMb.toFloat(),
                        valueRange = band.minMb.toFloat()..band.maxMb.toFloat(),
                        onValueChange = { v ->
                            val newLevel = v.roundToInt().coerceIn(band.minMb, band.maxMb)
                            preset = -1
                            bands = bands.map { if (it.index == band.index) it.copy(levelMb = newLevel) else it }
                            eq.previewEqBand(band.index, newLevel)
                        },
                        onValueChangeFinished = {
                            eq.commitEqBands(bands.map { it.levelMb })
                        },
                        colors = sliderColors,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatEqGainDb(band.levelMb),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 58.dp),
                    )
                }
            }
        }
    }
}

/** How one song goes into the next, and how long it takes. */
@Composable
fun SongJoinSection() {
    val audio = LocalAppServices.current.audioSettings
    val web = LocalAppPlatform.current.kind == com.varuna.rustify.ui.AppPlatform.Kind.WEB
    var join by remember { mutableStateOf(audio.songJoin()) }
    var seconds by remember { mutableIntStateOf(audio.fadeSeconds()) }
    val names = listOf(
        SongJoin.GAPLESS to stringResource(Res.string.song_join_gapless),
        SongJoin.FADE to stringResource(Res.string.song_join_fade),
        SongJoin.OVERLAP to stringResource(Res.string.song_join_overlap),
        SongJoin.MIX to stringResource(Res.string.song_join_mix),
    ).filter { !web || it.first == SongJoin.GAPLESS || it.first == SongJoin.FADE }
    SettingsCard {
        SettingChoice(stringResource(Res.string.song_join), names, join) {
            join = it
            audio.setSongJoin(it)
            seconds = audio.fadeSeconds()
        }
        if (join == SongJoin.FADE || join == SongJoin.OVERLAP) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = seconds.toFloat(),
                    onValueChange = { seconds = it.toInt() },
                    onValueChangeFinished = { audio.setFadeSeconds(seconds) },
                    valueRange = 1f..EffectsConfig.MAX_FADE_BETWEEN_SECONDS.toFloat(),
                    steps = EffectsConfig.MAX_FADE_BETWEEN_SECONDS - 2,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f),
                )
                Text("$seconds s", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Hint(stringResource(when (join) {
            SongJoin.GAPLESS -> Res.string.song_join_gapless_desc
            SongJoin.FADE -> Res.string.song_join_fade_desc
            SongJoin.OVERLAP -> Res.string.song_join_overlap_desc
            SongJoin.MIX -> Res.string.song_join_mix_desc
        }))
    }
}

/** Listening to each song once, for its tempo, key, chords and waveform. */
@Composable
fun SongInsightsSection() {
    val prefs = LocalAppPlatform.current.prefs()
    var on by remember { mutableStateOf(SongInsights.enabled(prefs)) }
    AudioSwitchCard(Res.string.song_insights, Res.string.song_insights_desc, on) {
        on = it
        SongInsights.setEnabled(prefs, it)
    }
}

/** One setting that is a switch with its explanation under it, in its own card. */
@Composable
private fun AudioSwitchCard(title: StringResource, description: StringResource, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsCard {
        SettingSwitchRow(stringResource(title), stringResource(description), checked, onChange)
    }
}

/** What "previous" does well into a song (4.9) — see `player::Action::PreviousTrack` in the core. */
@Composable
fun PreviousButtonSection() {
    val audio = LocalAppServices.current.audioSettings
    var always by remember { mutableStateOf(audio.previousAlways()) }
    AudioSwitchCard(Res.string.settings_previous_always, Res.string.settings_previous_always_desc, always) { on ->
        always = on
        audio.setPreviousAlways(on)
    }
}

/** A short fade on pause and resume (4.10). */
@Composable
fun PauseFadeSection() {
    val prefs = LocalAppServices.current.audioSettings.prefs
    var on by remember { mutableStateOf(prefs.getBoolean(EffectsConfig.KEY_PAUSE_FADE, true)) }
    AudioSwitchCard(Res.string.settings_pause_fade, Res.string.settings_pause_fade_desc, on) { v ->
        on = v
        prefs.putBoolean(EffectsConfig.KEY_PAUSE_FADE, v)
    }
}

/** Skipping silence (`18`). */
@Composable
fun SkipSilenceSection() {
    val audio = LocalAppServices.current.audioSettings
    var on by remember { mutableStateOf(audio.skipSilence()) }
    AudioSwitchCard(Res.string.settings_skip_silence, Res.string.settings_skip_silence_desc, on) { v ->
        on = v
        audio.setSkipSilence(v)
    }
}

/** Skipping what of a video is not its song ([com.varuna.rustify.player.MusicOnly]). */
@Composable
fun MusicOnlySection() {
    val prefs = LocalAppServices.current.audioSettings.prefs
    var on by remember { mutableStateOf(prefs.getBoolean(com.varuna.rustify.player.MusicOnly.ENABLED, false)) }
    AudioSwitchCard(Res.string.settings_music_only, Res.string.settings_music_only_desc, on) { v ->
        on = v
        prefs.putBoolean(com.varuna.rustify.player.MusicOnly.ENABLED, v)
    }
}

/** Shuffle song by song, or album by album (4.10, [AlbumShuffle]). */
@Composable
fun ShuffleSection() {
    val prefs = LocalAppServices.current.audioSettings.prefs
    var byAlbum by remember { mutableStateOf(AlbumShuffle.enabled(prefs)) }
    AudioSwitchCard(Res.string.settings_shuffle_albums, Res.string.settings_shuffle_albums_desc, byAlbum) { on ->
        byAlbum = on
        AlbumShuffle.setEnabled(prefs, on)
    }
}

/**
 * AutoEq per output device (`21`): find the headphones in AutoEq's index, and their correction is
 * applied whenever music goes to this output. One profile per device.
 */
@Composable
fun AutoEqSection() {
    val ae = LocalAppServices.current.audioSettings
    val platform = LocalAppPlatform.current
    var device by remember { mutableStateOf(ae.currentOutput()) }
    var profiles by remember { mutableStateOf(AutoEqProfiles.all(ae.prefs)) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AutoEqEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val failed = stringResource(Res.string.settings_autoeq_failed)
    LaunchedEffect(Unit) {
        ae.refreshOutput()
        device = ae.currentOutput()
    }
    SettingsCard {
        SettingName(stringResource(Res.string.settings_autoeq))
        Hint(stringResource(Res.string.settings_autoeq_desc))
        Spacer(Modifier.height(8.dp))
        val d = device
        if (d == null) {
            Text(stringResource(Res.string.settings_autoeq_no_device), color = MaterialTheme.colorScheme.tertiary, fontSize = 13.sp)
        } else {
            val key = d.key
            val current = profiles[key]
            Text(stringResource(Res.string.settings_autoeq_device, d.name), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
            if (current != null) {
                Text(stringResource(Res.string.settings_autoeq_using, current.name, current.source), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                androidx.compose.material3.TextButton(onClick = {
                    ae.setAutoEqProfile(key, null); profiles = AutoEqProfiles.all(ae.prefs)
                }) { Text(stringResource(Res.string.settings_autoeq_remove), color = MaterialTheme.colorScheme.error) }
            }
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.settings_autoeq_search)) },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.material3.TextButton(enabled = query.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch { results = AutoEqProfiles.search(query); busy = false }
            }) { Text(stringResource(Res.string.settings_autoeq_find), color = MaterialTheme.colorScheme.primary) }
            results.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) {
                        busy = true
                        scope.launch {
                            val p = AutoEqProfiles.download(entry)
                            busy = false
                            if (p == null) platform.toast(failed)
                            else { ae.setAutoEqProfile(key, p); profiles = AutoEqProfiles.all(ae.prefs); results = emptyList(); query = "" }
                        }
                    }.padding(vertical = 6.dp)
                ) {
                    Column {
                        Text(entry.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                        Text(entry.source, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** What the user blocked (`23` §2), to look at and take back. See [Blocklist]. */
@Composable
fun BlocklistSection() {
    val prefs = LocalAppServices.current.audioSettings.prefs
    val bl = Blocklist
    LaunchedEffect(Unit) { bl.current(prefs) }
    val lists by bl.lists.collectAsState()
    SettingsCard {
        SettingName(stringResource(Res.string.settings_blocklist))
        Hint(stringResource(Res.string.settings_blocklist_desc))
        if (lists.tracks.isEmpty() && lists.artists.isEmpty()) {
            Hint(stringResource(Res.string.settings_blocklist_empty), Modifier.padding(top = 8.dp))
        }
        lists.artists.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.settings_blocklist_artist, a.name), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { bl.toggleArtist(prefs, a.id, a.name) }) {
                    Text(stringResource(Res.string.settings_blocklist_unblock), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        lists.tracks.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(t.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                    if (t.detail.isNotBlank()) Text(t.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                androidx.compose.material3.TextButton(onClick = {
                    bl.toggleTrack(prefs, FullTrack(id = t.id, name = t.name))
                }) {
                    Text(stringResource(Res.string.settings_blocklist_unblock), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Crossfeed, balance, mono and voice reduction (`22` §7). */
@Composable
fun StereoToolsSection() {
    val st = LocalAppServices.current.audioSettings
    var s by remember { mutableStateOf(st.stereo()) }
    fun update(n: StereoConfig) {
        s = n
        st.setStereo(n)
    }
    @Composable
    fun toggle(label: StringResource, desc: StringResource, on: Boolean, set: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(label), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                Hint(stringResource(desc))
            }
            Switch(checked = on, onCheckedChange = set, colors = RustifySwitch.colors())
        }
        Spacer(Modifier.height(6.dp))
    }
    SettingsCard {
        SettingName(stringResource(Res.string.settings_stereo))
        Hint(stringResource(Res.string.settings_stereo_desc))
        Spacer(Modifier.height(8.dp))
        toggle(Res.string.settings_stereo_crossfeed, Res.string.settings_stereo_crossfeed_desc, s.crossfeed) { update(s.copy(crossfeed = it)) }
        toggle(Res.string.settings_stereo_mono, Res.string.settings_stereo_mono_desc, s.mono) { update(s.copy(mono = it)) }
        toggle(Res.string.settings_stereo_voice, Res.string.settings_stereo_voice_desc, s.voiceReduction) { update(s.copy(voiceReduction = it)) }
        Text(stringResource(Res.string.settings_stereo_balance, s.balance), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
        Slider(
            value = s.balance.toFloat(),
            onValueChange = { update(s.copy(balance = (it / 5).toInt() * 5)) },
            valueRange = -100f..100f,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
        )
    }
}
