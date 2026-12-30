// desktopApp/src/jvmMain/kotlin/com/varuna/rustify/desktop/WindowMemory.kt
package com.varuna.rustify.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.varuna.rustify.platform.DesktopStores
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/**
 * Where the window was, how big, and whether it was maximised, from one run to the next — in the
 * desktop's settings (`DesktopStores.named("desktop_window")`), so a portable copy keeps it in its
 * folder. The size and place kept are the last ones it had un-maximised, so un-maximising after a
 * restart gives back that window rather than one the size of the screen.
 *
 * A place that no screen shows any more (a monitor unplugged since) is dropped: the system places the
 * window instead.
 */
object WindowMemory {
    /**
     * The smallest window that still fits the narrow Ponify shell (bottom bar, stacked cards) and
     * the legacy settings screens; low enough for a half-width window on a 1440–1472 logical output.
     */
    val MIN_SIZE = DpSize(640.dp, 480.dp)
    private val DEFAULT_SIZE = DpSize(1100.dp, 760.dp)

    private val store by lazy { DesktopStores.named("desktop_window") }

    private const val X = "x"
    private const val Y = "y"
    private const val WIDTH = "width"
    private const val HEIGHT = "height"
    private const val MAXIMISED = "maximised"

    data class Saved(val placement: WindowPlacement, val position: WindowPosition, val size: DpSize)

    fun load(): Saved {
        val width = store.getFloat(WIDTH, DEFAULT_SIZE.width.value)
        val height = store.getFloat(HEIGHT, DEFAULT_SIZE.height.value)
        val size = DpSize(
            width.coerceAtLeast(MIN_SIZE.width.value).dp,
            height.coerceAtLeast(MIN_SIZE.height.value).dp,
        )
        val x = store.getString(X)?.toFloatOrNull()
        val y = store.getString(Y)?.toFloatOrNull()
        val position = if (x != null && y != null && onSomeScreen(x, y, size)) WindowPosition(x.dp, y.dp) else WindowPosition.PlatformDefault
        val placement = if (store.getBoolean(MAXIMISED, false)) WindowPlacement.Maximized else WindowPlacement.Floating
        return Saved(placement, position, size)
    }

    /**
     * [geometryRatio] converts Compose window-state dp (already multiplied by the AWT density) back
     * to logical dp: state = logical * uiScale / awtScale, so stored prefs stay logical.
     */
    fun save(state: WindowState, geometryRatio: Float = 1f, saveGeometry: Boolean = true) {
        // On niri the compositor owns tiling geometry at every scale; never persist it.
        if (!saveGeometry) return
        val maximised = state.placement != WindowPlacement.Floating
        store.putBoolean(MAXIMISED, maximised)
        // A minimised or maximised window's size and place are not the ones to come back to.
        if (maximised || state.isMinimized) return
        val ratio = geometryRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
        store.putFloat(WIDTH, state.size.width.value / ratio)
        store.putFloat(HEIGHT, state.size.height.value / ratio)
        val position = state.position
        if (position is WindowPosition.Absolute) {
            store.putString(X, (position.x.value / ratio).toString())
            store.putString(Y, (position.y.value / ratio).toString())
        }
    }

    /** Whether enough of the window's title bar would be on a screen to grab it. */
    private fun onSomeScreen(x: Float, y: Float, size: DpSize): Boolean = runCatching {
        val titleBar = Rectangle(x.toInt(), y.toInt(), size.width.value.toInt(), 40)
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { device ->
            val visible = device.defaultConfiguration.bounds.intersection(titleBar)
            !visible.isEmpty && visible.width >= 120 && visible.height >= 20
        }
    }.getOrDefault(false)
}
