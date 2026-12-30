package com.varuna.rustify.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.varuna.rustify.ui.theme.SpotikTheme
import com.varuna.rustify.ui.theme.SpotikTokens

/**
 * Spike T11R gallery proving the Ponify M3 Expressive theme compiles and renders in both modes:
 * `Ponify --ponify-theme-demo --light` / `--dark` (optional `--amoled`).
 */
fun runSpotikThemeDemo(args: Array<String>) {
    val dark = "--light" !in args
    val amoled = "--amoled" in args
    val seed = SpotikTokens.Seed
    application {
        val state = rememberWindowState(width = 900.dp, height = 680.dp)
        Window(
            onCloseRequest = ::exitApplication,
            title = "Ponify M3E Theme (${if (dark) if (amoled) "AMOLED" else "Dark" else "Light"})",
            state = state,
        ) {
            SpotikTheme(darkTheme = dark, seed = seed, amoled = amoled) {
                DemoContent(dark = dark, amoled = amoled)
            }
        }
    }
}

@Composable
private fun DemoContent(dark: Boolean, amoled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Ponify — Material 3 Expressive",
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onBackground,
            )
            Text(
                "Кириллица: Любимые песни · Альбомы · Исполнители — Привет, Алексей",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
            )
            Text(
                "seed=#${SpotikTokens.Seed.value.shr(32).toString(16).takeLast(6)} · mode=${if (dark) if (amoled) "AMOLED" else "Dark" else "Light"}" +
                    " · MaterialExpressiveTheme + MotionScheme.expressive()",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Swatch("primary", scheme.primary, scheme.onPrimary)
                Swatch("secondary", scheme.secondary, scheme.onSecondary)
                Swatch("tertiary", scheme.tertiary, scheme.onTertiary)
                Swatch("primaryContainer", scheme.primaryContainer, scheme.onPrimaryContainer)
                Swatch("surfaceVariant", scheme.surfaceVariant, scheme.onSurfaceVariant)
                Swatch("surfaceContainerHigh", scheme.surfaceContainerHigh, scheme.onSurface)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {}) { Text("Слушать") }
                FilledTonalButton(onClick = {}) { Text("Докачать") }
                OutlinedButton(onClick = {}) { Text("Синк") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = true, onClick = {}, label = { Text("Треки") })
                FilterChip(selected = false, onClick = {}, label = { Text("Альбомы") })
                FilterChip(selected = false, onClick = {}, label = { Text("Исполнители") })
                FilterChip(selected = false, onClick = {}, label = { Text("Папки") })
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = SpotikTokens.Shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Сейчас играет", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    Text("Но уже", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                    Text("Spike Artist · Spike Album", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Shapes: 8 / 12 / 16 / 24 / 32 dp", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        Text("Spacing: 4 / 8 / 12 / 16 / 24 dp", style = MaterialTheme.typography.labelLarge, color = scheme.tertiary)
                    }
                }
            }
            Text(
                "Roboto Flex и Material Symbols в спайке не подключены (FontFamily.Default, Material Icons Extended); " +
                    "следующий шаг — дизайн-система Ponify с OFL-шрифтами и HCT-палитрой.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Swatch(label: String, bg: Color, fg: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(94.dp, 54.dp)) {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(label.take(3), color = fg, style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
