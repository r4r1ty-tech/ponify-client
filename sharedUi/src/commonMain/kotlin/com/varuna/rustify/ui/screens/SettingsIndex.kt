package com.varuna.rustify.ui.screens

import com.varuna.rustify.ui.AppPlatform.Kind
import com.varuna.rustify.ui.SpotikUiPolicy
import com.varuna.rustify.ui.SettingsSlot
import com.varuna.rustify.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/** A setting the search finds: the name its section or row carries, its category, and where there is one. */
internal class Indexed(val name: StringResource, val slot: SettingsSlot, val kinds: Set<Kind>)

private val ALL = Kind.entries.toSet()
private val HERE = ALL - Kind.WEB
private val ANDROID = setOf(Kind.ANDROID)
private val DISK = setOf(Kind.ANDROID, Kind.DESKTOP)

private fun index(): List<Indexed> = buildList {
    add(Indexed(Res.string.settings_language, SettingsSlot.LOOK, ALL))
    add(Indexed(Res.string.appearance, SettingsSlot.LOOK, ALL))
    add(Indexed(Res.string.lights, SettingsSlot.LOOK, HERE))
    if (SpotikUiPolicy.showRadioAndPodcasts()) add(Indexed(Res.string.settings_autoplay_radio, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.song_join, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.song_insights, SettingsSlot.PLAYBACK, HERE))
    if (SpotikUiPolicy.showKaraokeAndDj()) add(Indexed(Res.string.karaoke, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.settings_pause_fade, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.settings_skip_silence, SettingsSlot.PLAYBACK, HERE))
    if (SpotikUiPolicy.showKaraokeAndDj()) add(Indexed(Res.string.settings_music_only, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.settings_previous_always, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.settings_shuffle_albums, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.settings_blocklist, SettingsSlot.PLAYBACK, ALL))
    add(Indexed(Res.string.alarm, SettingsSlot.PLAYBACK, ANDROID))
    add(Indexed(Res.string.settings_normalize_volume, SettingsSlot.SOUND, HERE))
    add(Indexed(Res.string.settings_replaygain, SettingsSlot.SOUND, HERE))
    add(Indexed(Res.string.settings_equalizer, SettingsSlot.SOUND, ALL))
    add(Indexed(Res.string.settings_autoeq, SettingsSlot.SOUND, ALL))
    add(Indexed(Res.string.settings_stereo, SettingsSlot.SOUND, ALL))
    add(Indexed(Res.string.settings_audio_backends, SettingsSlot.SOURCES, ALL))
    add(Indexed(Res.string.settings_addons, SettingsSlot.SOURCES, ALL))
    add(Indexed(Res.string.settings_local_music, SettingsSlot.SOURCES, HERE))
    if (SpotikUiPolicy.showUpstreamSources()) {
        add(Indexed(Res.string.settings_lyrics_providers, SettingsSlot.SOURCES, ALL))
        add(Indexed(Res.string.inv_title, SettingsSlot.SOURCES, ALL))
        add(Indexed(Res.string.backend_deezer, SettingsSlot.SOURCES, ALL))
        add(Indexed(Res.string.settings_subsonic, SettingsSlot.SOURCES, ALL))
    }
    add(Indexed(Res.string.settings_download_dir, SettingsSlot.DOWNLOADS, HERE))
    if (SpotikUiPolicy.showAutoDownloads()) {
        add(Indexed(Res.string.settings_custom_download, SettingsSlot.DOWNLOADS, DISK))
        add(Indexed(Res.string.smart_downloads, SettingsSlot.DOWNLOADS, HERE))
    }
    add(Indexed(Res.string.settings_cache_storage, SettingsSlot.DOWNLOADS, ALL))
    if (SpotikUiPolicy.showSettingsSlot(SettingsSlot.ACCOUNTS)) {
        add(Indexed(Res.string.settings_session, SettingsSlot.ACCOUNTS, ALL))
        if (SpotikUiPolicy.showYoutubeMusic()) add(Indexed(Res.string.ytm_account, SettingsSlot.ACCOUNTS, HERE))
    }
    if (SpotikUiPolicy.showSettingsSlot(SettingsSlot.DEVICES)) {
        add(Indexed(Res.string.my_devices, SettingsSlot.DEVICES, ALL))
        add(Indexed(Res.string.settings_casting, SettingsSlot.DEVICES, DISK))
        add(Indexed(Res.string.server_link_title, SettingsSlot.DEVICES, HERE))
    }
    if (SpotikUiPolicy.showSettingsSlot(SettingsSlot.BACKUP)) {
        add(Indexed(Res.string.settings_drive_title, SettingsSlot.BACKUP, ALL))
        add(Indexed(Res.string.settings_data_export, SettingsSlot.BACKUP, ALL))
        add(Indexed(Res.string.settings_local_data, SettingsSlot.BACKUP, ALL))
        add(Indexed(Res.string.settings_advanced_data, SettingsSlot.BACKUP, ALL))
    }
    add(Indexed(Res.string.settings_diagnostics, SettingsSlot.ADVANCED, ALL))
    if (SpotikUiPolicy.showRustifyLinkSettings()) {
        add(Indexed(Res.string.settings_rustify_link, SettingsSlot.ADVANCED, ALL))
        add(Indexed(Res.string.settings_share_as_rustify, SettingsSlot.ADVANCED, ALL))
    }
}

internal val SETTINGS_INDEX: List<Indexed> = index()

internal fun visibleSettingsIndex(kind: Kind): List<Indexed> =
    SETTINGS_INDEX.filter { kind in it.kinds && SpotikUiPolicy.showSettingsSlot(it.slot) }
