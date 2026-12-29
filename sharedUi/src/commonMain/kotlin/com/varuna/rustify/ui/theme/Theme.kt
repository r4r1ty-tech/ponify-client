package com.varuna.rustify.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.LocalAppServices

@Composable
fun RustifyTheme(
    content: @Composable () -> Unit
) {
    val platform = LocalAppPlatform.current
    val prefs = platform.prefs()
    val services = LocalAppServices.current
    val system = services.systemAccent()
    val matugen = remember(platform) { services.matugenAccent() }
    remember(prefs, system, matugen) { Look.load(prefs, system, matugen) }
    // Snapshot state: Appearance switches recompose the whole scheme live (light/dark/AMOLED,
    // seed preset / cover / matugen / system accent).
    val accent = Look.accent
    val dark = Look.dark
    val black = Look.black
    SpotikTheme(darkTheme = dark, seed = accent, amoled = black, content = content)
}
