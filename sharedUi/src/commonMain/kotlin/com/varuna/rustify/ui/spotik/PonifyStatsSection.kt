@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_cancel
import com.varuna.rustify.ui.resources.ponify_stats_by_device
import com.varuna.rustify.ui.resources.ponify_stats_clear
import com.varuna.rustify.ui.resources.ponify_stats_clear_body
import com.varuna.rustify.ui.resources.ponify_stats_clear_server
import com.varuna.rustify.ui.resources.ponify_stats_clear_title
import com.varuna.rustify.ui.resources.ponify_stats_cleared
import com.varuna.rustify.ui.resources.ponify_stats_duration_hr_fmt
import com.varuna.rustify.ui.resources.ponify_stats_duration_hr_min_fmt
import com.varuna.rustify.ui.resources.ponify_stats_duration_min_fmt
import com.varuna.rustify.ui.resources.ponify_stats_duration_under_min
import com.varuna.rustify.ui.resources.ponify_stats_empty
import com.varuna.rustify.ui.resources.ponify_stats_enable
import com.varuna.rustify.ui.resources.ponify_stats_enable_desc
import com.varuna.rustify.ui.resources.ponify_stats_flushed_fmt
import com.varuna.rustify.ui.resources.ponify_stats_pending_fmt
import com.varuna.rustify.ui.resources.ponify_stats_period_30d
import com.varuna.rustify.ui.resources.ponify_stats_period_365d
import com.varuna.rustify.ui.resources.ponify_stats_period_7d
import com.varuna.rustify.ui.resources.ponify_stats_period_all
import com.varuna.rustify.ui.resources.ponify_stats_source_all_devices
import com.varuna.rustify.ui.resources.ponify_stats_source_local
import com.varuna.rustify.ui.resources.ponify_stats_sync_now
import com.varuna.rustify.ui.resources.ponify_stats_title
import com.varuna.rustify.ui.resources.ponify_stats_top_albums
import com.varuna.rustify.ui.resources.ponify_stats_top_artists
import com.varuna.rustify.ui.resources.ponify_stats_top_genres
import com.varuna.rustify.ui.resources.ponify_stats_top_tracks
import com.varuna.rustify.ui.resources.ponify_stats_total_plays
import com.varuna.rustify.ui.resources.ponify_stats_total_time
import com.varuna.rustify.ui.theme.RustifySwitch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Formats listening duration for M3E stats UI (`< 1 min`, `14 min`, `2 h 15 min`). */
@Composable
internal fun formatStatsDuration(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    if (safeMs < 60_000L) return stringResource(Res.string.ponify_stats_duration_under_min)
    val totalMin = safeMs / 60_000L
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours == 0L -> stringResource(Res.string.ponify_stats_duration_min_fmt, mins)
        mins == 0L -> stringResource(Res.string.ponify_stats_duration_hr_fmt, hours)
        else -> stringResource(Res.string.ponify_stats_duration_hr_min_fmt, hours, mins)
    }
}

/** Settings card for listening statistics: toggle, unsynced counter, sync & clear actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyStatsSettingsCard(
    bridge: PonifyBridge,
    onStatsChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val enabled by bridge.statsEnabled.collectAsState()
    val pending by bridge.statsPendingCount.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }
    var includeServer by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.BarChart, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(Res.string.ponify_stats_enable), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(Res.string.ponify_stats_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { next -> scope.launch { bridge.setStatsEnabled(next) } },
                    colors = RustifySwitch.colors(),
                )
            }

            Text(
                text = stringResource(Res.string.ponify_stats_pending_fmt, pending),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            val flushed = bridge.flushStatsNow()
                            notice = getString(Res.string.ponify_stats_flushed_fmt, flushed)
                            onStatsChanged()
                            busy = false
                        }
                    },
                    enabled = !busy && enabled,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_stats_sync_now))
                }
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_stats_clear))
                }
            }

            notice?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(Res.string.ponify_stats_clear_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(Res.string.ponify_stats_clear_body))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeServer, onCheckedChange = { includeServer = it })
                        Text(
                            stringResource(Res.string.ponify_stats_clear_server),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            bridge.clearStats(includeServer = includeServer)
                            notice = getString(Res.string.ponify_stats_cleared)
                            onStatsChanged()
                            showClearDialog = false
                            busy = false
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.ponify_stats_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.ponify_cancel))
                }
            },
        )
    }
}

/** Summary card displaying listening statistics by period (`7d` / `30d` / `365d` / `all`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyStatsSummaryCard(
    bridge: PonifyBridge,
    refreshKey: Int = 0,
    modifier: Modifier = Modifier,
) {
    var period by remember { mutableStateOf(PonifyStatsPeriod.DAYS_30) }
    var summary by remember { mutableStateOf(PonifyStatsSummary(period = period.key)) }
    val enabled by bridge.statsEnabled.collectAsState()
    val connectDevices by bridge.connectDevices.collectAsState()

    val deviceNames = remember(connectDevices) {
        connectDevices.associate { it.deviceId to it.deviceName.ifBlank { it.deviceId } }
    }

    LaunchedEffect(period, enabled, refreshKey) {
        summary = runCatching { bridge.loadStatsSummary(period) }
            .getOrElse { PonifyStatsSummary(period = period.key) }
    }

    val periodLabels = listOf(
        PonifyStatsPeriod.DAYS_7 to stringResource(Res.string.ponify_stats_period_7d),
        PonifyStatsPeriod.DAYS_30 to stringResource(Res.string.ponify_stats_period_30d),
        PonifyStatsPeriod.DAYS_365 to stringResource(Res.string.ponify_stats_period_365d),
        PonifyStatsPeriod.ALL to stringResource(Res.string.ponify_stats_period_all),
    )

    val colors = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.ponify_stats_title),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                PonifyPill(
                    text = stringResource(
                        if (summary.fromServer) Res.string.ponify_stats_source_all_devices
                        else Res.string.ponify_stats_source_local,
                    ),
                    containerColor = if (summary.fromServer) colors.secondaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (summary.fromServer) colors.onSecondaryContainer else colors.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                periodLabels.forEach { (p, label) ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(label) },
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = formatStatsDuration(summary.totalListenedMs),
                            style = MaterialTheme.typography.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(Res.string.ponify_stats_total_time),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = summary.totalPlays.toString(),
                            style = MaterialTheme.typography.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                        Text(
                            stringResource(Res.string.ponify_stats_total_plays),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            val hasData = summary.totalPlays > 0L || summary.totalListenedMs > 0L
            if (!hasData) {
                Text(
                    stringResource(Res.string.ponify_stats_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                if (summary.topTracks.isNotEmpty()) {
                    val items = summary.topTracks.take(5)
                    val maxMs = items.maxOf { it.listenedMs }.coerceAtLeast(1L)
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_tracks))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.forEachIndexed { idx, t ->
                            StatsBarRow(
                                label = "${idx + 1}. ${t.title.ifBlank { t.trackId }}",
                                listenedMs = t.listenedMs,
                                plays = t.plays,
                                fraction = (t.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f),
                                barColor = colors.primary,
                            )
                        }
                    }
                }
                if (summary.topArtists.isNotEmpty()) {
                    val items = summary.topArtists.take(5)
                    val maxMs = items.maxOf { it.listenedMs }.coerceAtLeast(1L)
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_artists))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.forEachIndexed { idx, a ->
                            StatsBarRow(
                                label = "${idx + 1}. ${a.name}",
                                listenedMs = a.listenedMs,
                                plays = a.plays,
                                fraction = (a.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f),
                                barColor = colors.secondary,
                            )
                        }
                    }
                }
                if (summary.topAlbums.isNotEmpty()) {
                    val items = summary.topAlbums.take(5)
                    val maxMs = items.maxOf { it.listenedMs }.coerceAtLeast(1L)
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_albums))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.forEachIndexed { idx, al ->
                            StatsBarRow(
                                label = "${idx + 1}. ${al.name}",
                                listenedMs = al.listenedMs,
                                plays = al.plays,
                                fraction = (al.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f),
                                barColor = colors.tertiary,
                            )
                        }
                    }
                }
                if (summary.byDevice.isNotEmpty()) {
                    val items = summary.byDevice.take(5)
                    val maxMs = items.maxOf { it.listenedMs }.coerceAtLeast(1L)
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_by_device))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.forEach { d ->
                            val label = deviceNames[d.deviceId] ?: d.deviceId
                            StatsBarRow(
                                label = label,
                                listenedMs = d.listenedMs,
                                plays = d.plays,
                                fraction = (d.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f),
                                barColor = colors.primary,
                            )
                        }
                    }
                }
                if (summary.topGenres.isNotEmpty()) {
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_genres))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        summary.topGenres.take(8).forEach { g ->
                            PonifyPill(
                                text = "${g.name} (${g.plays})",
                                containerColor = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsBarRow(
    label: String,
    listenedMs: Long,
    plays: Long,
    fraction: Float,
    barColor: Color,
) {
    val colors = MaterialTheme.colorScheme
    val durationText = formatStatsDuration(listenedMs)
    val metaText = if (plays > 0L) "$durationText · $plays" else durationText
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = metaText,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}
