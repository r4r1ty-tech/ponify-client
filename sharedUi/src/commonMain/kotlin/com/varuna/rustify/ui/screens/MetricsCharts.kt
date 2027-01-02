package com.varuna.rustify.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val ChartGreen: Color
    @Composable get() = MaterialTheme.colorScheme.primary
private val ChartCard: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
internal val ChartBackground: Color
    @Composable get() = MaterialTheme.colorScheme.surface

@Composable
internal fun StatGrid(cells: List<Triple<String, String, Color>>) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 420.dp) 2 else 3
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            cells.chunked(columns).forEach { rowCells ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowCells.forEach { (value, label, color) ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ChartCard),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = value,
                                    color = color,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = label,
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Radial 24h clock: one bar per hour, length proportional to the value; schedule icon in the center. */
@Composable
internal fun RadialHourClock(values: List<Float>, label: String, color: Color, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val maxV = (values.maxOrNull() ?: 0f).coerceAtLeast(0.0001f)
    val guideColor = colors.surfaceContainerHighest
    val tickStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontFeatureSettings = "tnum",
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = ChartCard),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(148.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val inner = size.minDimension * 0.22f
                    val outer = size.minDimension * 0.48f
                    drawCircle(
                        color = guideColor,
                        radius = outer,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1f),
                    )
                    for (h in 0 until 24) {
                        val frac = (values.getOrElse(h) { 0f } / maxV).coerceIn(0f, 1f)
                        val len = inner + (outer - inner) * frac
                        val ang = ((h / 24.0) * 360.0 - 90.0) * (PI / 180.0)
                        val sx = cx + inner * cos(ang).toFloat()
                        val sy = cy + inner * sin(ang).toFloat()
                        val ex = cx + len * cos(ang).toFloat()
                        val ey = cy + len * sin(ang).toFloat()
                        drawLine(
                            color = color.copy(alpha = 0.35f + 0.65f * frac),
                            start = Offset(sx, sy),
                            end = Offset(ex, ey),
                            strokeWidth = 5f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text("0", color = colors.onSurfaceVariant, style = tickStyle, modifier = Modifier.align(Alignment.TopCenter))
                Text("6", color = colors.onSurfaceVariant, style = tickStyle, modifier = Modifier.align(Alignment.CenterEnd))
                Text("12", color = colors.onSurfaceVariant, style = tickStyle, modifier = Modifier.align(Alignment.BottomCenter))
                Text("18", color = colors.onSurfaceVariant, style = tickStyle, modifier = Modifier.align(Alignment.CenterStart))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Simple vertical bars (no Canvas): one per entry, height proportional to the maximum.
 * Scrolls horizontally when there are more than 12 bars so labels stay readable.
 */
@Composable
internal fun MiniBarChart(values: List<Pair<String, Float>>, color: Color) {
    val colors = MaterialTheme.colorScheme
    val maxV = (values.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(0.0001f)
    val needsScroll = values.size > 12
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Card(
        colors = CardDefaults.cardColors(containerColor = ChartCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val rowModifier = if (needsScroll) {
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(160.dp).padding(12.dp)
        } else {
            Modifier.fillMaxWidth().height(160.dp).padding(12.dp)
        }
        Row(rowModifier, verticalAlignment = Alignment.Bottom) {
            values.forEach { (lbl, v) ->
                val frac = (v / maxV).coerceIn(0f, 1f)
                val colModifier = if (needsScroll) {
                    Modifier.width(34.dp).fillMaxHeight()
                } else {
                    Modifier.weight(1f).fillMaxHeight()
                }
                Column(colModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (v > 0f) v.toInt().toString() else "",
                        color = colors.onSurfaceVariant,
                        style = labelStyle,
                        maxLines = 1,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.55f)
                                .fillMaxHeight(frac.coerceAtLeast(0.015f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(color.copy(alpha = 0.35f + 0.65f * frac)),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = lbl,
                        color = colors.onSurfaceVariant,
                        style = labelStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Line for a time series (full history), normalized to the Canvas height. */
@Composable
internal fun LineChartView(points: List<Float>, color: Color, label: String) {
    val colors = MaterialTheme.colorScheme
    val maxV = (points.maxOrNull() ?: 0f).coerceAtLeast(0.0001f)
    Card(
        colors = CardDefaults.cardColors(containerColor = ChartCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                if (points.size < 2) return@Canvas
                val w = size.width
                val h = size.height
                val dx = w / (points.size - 1)
                val line = Path()
                val fill = Path()
                points.forEachIndexed { i, v ->
                    val x = i * dx
                    val y = h - (v / maxV).coerceIn(0f, 1f) * h
                    if (i == 0) {
                        line.moveTo(x, y)
                        fill.moveTo(x, h)
                        fill.lineTo(x, y)
                    } else {
                        line.lineTo(x, y)
                        fill.lineTo(x, y)
                    }
                }
                fill.lineTo(w, h)
                fill.close()
                drawPath(fill, color = color.copy(alpha = 0.15f))
                drawPath(line, color = color, style = Stroke(width = 3f, cap = StrokeCap.Round))
            }
        }
    }
}
