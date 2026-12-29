package com.varuna.rustify.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.material_symbols_rounded

/** Material Symbols Rounded codepoints used by Spotik chrome (verified against the bundled font). */
object SpotikSymbols {
    const val Home = "\uE9B2"
    const val Search = "\uEF7A"
    const val LibraryMusic = "\uE030"
    const val Settings = "\uE8B8"
    const val Palette = "\uE40A"
    const val PlayArrow = "\uE037"
    const val Pause = "\uE034"
    const val SkipNext = "\uE044"
    const val SkipPrevious = "\uE045"
    const val Shuffle = "\uE043"
    const val Repeat = "\uE040"
    const val GraphicEq = "\uE1B8"
    const val QueueMusic = "\uE03D"
    const val MusicNote = "\uE405"
    const val LightMode = "\uE518"
    const val DarkMode = "\uE51C"
    const val Contrast = "\uEB37"
    const val Favorite = "\uE87E"
    const val MoreVert = "\uE5D4"
    const val Folder = "\uE2C7"
    const val ArrowBack = "\uE5C4"
    const val Clear = "\uE5CD"
    const val Check = "\uE668"
    const val Close = "\uE5CD"
}

/** The bundled Material Symbols Rounded variable font (Apache-2.0). */
@Composable
fun spotikSymbolFamily(): FontFamily = FontFamily(
    Font(
        Res.font.material_symbols_rounded,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("FILL", 1f),
            FontVariation.Setting("opsz", 24f),
            FontVariation.Setting("GRAD", 0f),
        ),
    ),
)

/** A Material Symbols Rounded glyph rendered from the bundled variable font. */
@Composable
fun SpotikSymbol(
    symbol: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    val family = spotikSymbolFamily()
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else Modifier
    Box(modifier.size(size).then(semanticsModifier), contentAlignment = Alignment.Center) {
        Text(
            text = symbol,
            color = tint,
            fontFamily = family,
            fontSize = (size.value * 0.92f).sp,
            lineHeight = size.value.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
