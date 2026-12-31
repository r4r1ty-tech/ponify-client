@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_cancel
import com.varuna.rustify.ui.resources.ponify_stats_clear
import com.varuna.rustify.ui.resources.ponify_stats_clear_body
import com.varuna.rustify.ui.resources.ponify_stats_clear_server
import com.varuna.rustify.ui.resources.ponify_stats_clear_title
import com.varuna.rustify.ui.resources.ponify_stats_cleared
import com.varuna.rustify.ui.resources.ponify_stats_empty
import com.varuna.rustify.ui.resources.ponify_stats_enable
import com.varuna.rustify.ui.resources.ponify_stats_enable_desc
import com.varuna.rustify.ui.resources.ponify_stats_flushed_fmt
import com.varuna.rustify.ui.resources.ponify_stats_pending_fmt
import com.varuna.rustify.ui.resources.ponify_stats_period_30d
import com.varuna.rustify.ui.resources.ponify_stats_period_365d
import com.varuna.rustify.ui.resources.ponify_stats_period_7d
import com.varuna.rustify.ui.resources.ponify_stats_period_all
import com.varuna.rustify.ui.resources.ponify_stats_sync_now
import com.varuna.rustify.ui.resources.ponify_stats_title
import com.varuna.rustify.ui.resources.ponify_stats_top_artists
import com.varuna.rustify.ui.resources.ponify_stats_top_genres
import com.varuna.rustify.ui.resources.ponify_stats_top_tracks
import com.varuna.rustify.ui.resources.ponify_stats_min_plays_fmt
import com.varuna.rustify.ui.resources.ponify_stats_total_minutes
import com.varuna.rustify.ui.resources.ponify_stats_total_plays
import com.varuna.rustify.ui.theme.RustifySwitch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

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
    val pending by bridge.statsPendingCount.collectAsState()

    LaunchedEffect(period, enabled, pending, refreshKey) {
        summary = runCatching { bridge.loadStatsSummary(period) }
            .getOrElse { PonifyStatsSummary(period = period.key) }
    }

    val periodLabels = listOf(
        PonifyStatsPeriod.DAYS_7 to stringResource(Res.string.ponify_stats_period_7d),
        PonifyStatsPeriod.DAYS_30 to stringResource(Res.string.ponify_stats_period_30d),
        PonifyStatsPeriod.DAYS_365 to stringResource(Res.string.ponify_stats_period_365d),
        PonifyStatsPeriod.ALL to stringResource(Res.string.ponify_stats_period_all),
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.ponify_stats_title), style = MaterialTheme.typography.titleMediumEmphasized)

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
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = (summary.totalListenedMs / 60_000L).toString(),
                            style = MaterialTheme.typography.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(stringResource(Res.string.ponify_stats_total_minutes), style = MaterialTheme.typography.labelMedium)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = summary.totalPlays.toString(),
                            style = MaterialTheme.typography.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(stringResource(Res.string.ponify_stats_total_plays), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (summary.totalPlays == 0L) {
                Text(
                    stringResource(Res.string.ponify_stats_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (summary.topTracks.isNotEmpty()) {
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_tracks))
                    summary.topTracks.take(5).forEachIndexed { idx, t ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${idx + 1}. ${t.title.ifBlank { t.trackId }}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(Res.string.ponify_stats_min_plays_fmt, t.listenedMs / 60_000L, t.plays),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (summary.topArtists.isNotEmpty()) {
                    PonifySectionTitle(stringResource(Res.string.ponify_stats_top_artists))
                    summary.topArtists.take(5).forEachIndexed { idx, a ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "${idx + 1}. ${a.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(Res.string.ponify_stats_min_plays_fmt, a.listenedMs / 60_000L, a.plays),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}
