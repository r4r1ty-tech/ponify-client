package com.varuna.rustify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.LocalAppServices
import com.varuna.rustify.ui.resources.*
import com.varuna.rustify.ui.theme.Look
import com.varuna.rustify.ui.theme.RustifySwitch
import com.varuna.rustify.ui.theme.SpotikShapeCache
import com.varuna.rustify.ui.theme.SpotikSymbol
import com.varuna.rustify.ui.theme.SpotikSymbols
import org.jetbrains.compose.resources.stringResource

/** Accent source (presets, cover, matugen, system), light/dark and AMOLED — persisted in prefs. */
@Composable
internal fun AppearanceSettings() {
    val prefs = LocalAppPlatform.current.prefs()
    val system = LocalAppServices.current.systemAccent()
    val matugen = LocalAppServices.current.matugenAccent().takeIf { it != null } ?: Look.matugen
    val label = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline
    val shape = SpotikShapeCache.softBurst
    Text(stringResource(Res.string.look_colour), color = label)
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Look.COLOURS.forEach { colour ->
            val name = if (colour == Look.GREEN) "" else Look.named(colour)
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(colour)
                    .then(if (Look.choice == name) Modifier.border(3.dp, label, CircleShape) else Modifier)
                    .clickable { Look.choose(prefs, name, system, matugen) },
            )
        }
    }
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(shape = shape, selected = Look.choice == Look.COVER, onClick = { Look.choose(prefs, Look.COVER, system, matugen) }, label = { Text(stringResource(Res.string.look_cover)) })
        if (matugen != null) {
            FilterChip(
                shape = shape,
                selected = Look.choice == Look.MATUGEN,
                onClick = { Look.choose(prefs, Look.MATUGEN, system, matugen) },
                label = { Text(stringResource(Res.string.look_matugen)) },
                leadingIcon = { Box(Modifier.size(16.dp).clip(CircleShape).background(matugen)) },
            )
        }
        if (system != null) FilterChip(shape = shape, selected = Look.choice == Look.SYSTEM, onClick = { Look.choose(prefs, Look.SYSTEM, system, matugen) }, label = { Text(stringResource(Res.string.look_system)) })
    }
    Row(Modifier.fillMaxWidth().clickable { Look.setDark(prefs, !Look.dark) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SpotikSymbol(SpotikSymbols.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary, size = 22.dp)
        Box(Modifier.padding(start = 12.dp).weight(1f)) { Text(stringResource(Res.string.look_dark), color = label) }
        Switch(checked = Look.dark, onCheckedChange = { Look.setDark(prefs, it) }, colors = RustifySwitch.colors())
    }
    Row(Modifier.fillMaxWidth().clickable { Look.setBlack(prefs, !Look.black) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SpotikSymbol(SpotikSymbols.Contrast, contentDescription = null, tint = MaterialTheme.colorScheme.primary, size = 22.dp)
        Box(Modifier.padding(start = 12.dp).weight(1f)) { Text(stringResource(Res.string.look_black), color = label) }
        Switch(checked = Look.black, onCheckedChange = { Look.setBlack(prefs, it) }, colors = RustifySwitch.colors())
    }
}
