// shared/src/desktopMain/kotlin/com/varuna/rustify/platform/SpotikUiScale.kt
package com.varuna.rustify.platform

import com.varuna.rustify.spotik.core.SpotikConfigLoader
import com.varuna.rustify.spotik.core.SpotikPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.util.concurrent.TimeUnit

data class NiriDisplayInfo(
    val output: String,
    val scale: Float,
    val logicalWidth: Int,
    val logicalHeight: Int,
)

data class SpotikDisplayScale(
    val scale: Float,
    val source: String,
    val niriOutput: String? = null,
    val niriLogicalWidth: Int? = null,
    val niriLogicalHeight: Int? = null,
    val awtScale: Float = 1f,
    val envScale: Float? = null,
    val configScale: Float? = null,
    val niriScale: Float? = null,
) {
    val isNiri: Boolean get() = niriOutput != null
    /** WindowState units per logical dp (Compose window multiplies dp by the AWT density). */
    val windowStateRatio: Float get() = scale / awtScale.coerceAtLeast(0.1f)
}

/**
 * Desktop UI scale resolver.
 *
 * XWayland on niri exposes the physical 2880x1800 monitor with AWT `defaultTransform.scale = 1.0`
 * (Xft.dpi 96), while niri's logical output is 1645x1028 at scale 1.75. Skiko/Compose therefore
 * renders at 1x and the UI is tiny. We ask niri's IPC for the focused output scale, with explicit
 * overrides (`PONIFY_UI_SCALE` env, `ui_scale` in `~/.config/ponify/config.json`) and an AWT
 * `defaultTransform`/GDK_SCALE fallback for 1x monitors, X11 and Xvfb (default 1.0).
 */
object SpotikUiScaleResolver {
    const val ENV = "PONIFY_UI_SCALE"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val allowedRange = 0.5f..4.0f

    fun parseScale(raw: String?): Float? {
        val value = raw?.trim()?.replace(',', '.')?.toFloatOrNull() ?: return null
        if (!value.isFinite() || value !in allowedRange) return null
        return value
    }

    /** Pure parser for `niri msg --json outputs` + `niri msg --json workspaces`. */
    fun parseNiriDisplay(outputsJson: String, workspacesJson: String): NiriDisplayInfo? {
        return runCatching {
            val outputs = json.parseToJsonElement(outputsJson).jsonObject
            val workspaces = json.parseToJsonElement(workspacesJson).jsonArray
                .mapNotNull { it as? JsonObject }
            fun isTrue(ws: JsonObject, key: String): Boolean =
                ws[key]?.jsonPrimitive?.booleanOrNull == true
            val focused = workspaces.firstOrNull { isTrue(it, "is_focused") }
                ?: workspaces.firstOrNull { isTrue(it, "is_active") }
                ?: return null
            val outputName = focused["output"]?.jsonPrimitive?.contentOrNull ?: return null
            val logical = outputs[outputName]?.jsonObject?.get("logical")?.jsonObject ?: return null
            val scale = logical["scale"]?.jsonPrimitive?.floatOrNull ?: return null
            if (!scale.isFinite() || scale <= 0f) return null
            NiriDisplayInfo(
                output = outputName,
                scale = scale,
                logicalWidth = logical["width"]?.jsonPrimitive?.intOrNull ?: 0,
                logicalHeight = logical["height"]?.jsonPrimitive?.intOrNull ?: 0,
            )
        }.getOrNull()
    }

    /**
     * Output of the window with [title], not the focused workspace: workspaces carry `output`, and
     * a window keeps its `workspace_id` even when another monitor is focused.
     */
    fun parseNiriWindowDisplay(
        outputsJson: String,
        workspacesJson: String,
        windowsJson: String,
        title: String,
    ): NiriDisplayInfo? = runCatching {
        val outputs = json.parseToJsonElement(outputsJson).jsonObject
        val windows = json.parseToJsonElement(windowsJson).jsonArray
            .mapNotNull { it as? JsonObject }
        val window = windows.firstOrNull { it["title"]?.jsonPrimitive?.contentOrNull == title }
            ?: return@runCatching null
        val workspaceId = window["workspace_id"]?.jsonPrimitive?.intOrNull ?: return@runCatching null
        val workspaces = json.parseToJsonElement(workspacesJson).jsonArray
            .mapNotNull { it as? JsonObject }
        val workspace = workspaces.firstOrNull { it["id"]?.jsonPrimitive?.intOrNull == workspaceId }
            ?: return@runCatching null
        val outputName = workspace["output"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val logical = outputs[outputName]?.jsonObject?.get("logical")?.jsonObject ?: return@runCatching null
        val scale = logical["scale"]?.jsonPrimitive?.floatOrNull ?: return@runCatching null
        if (!scale.isFinite() || scale <= 0f) return@runCatching null
        NiriDisplayInfo(
            output = outputName,
            scale = scale,
            logicalWidth = logical["width"]?.jsonPrimitive?.intOrNull ?: 0,
            logicalHeight = logical["height"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }.getOrNull()

    fun awtScale(): Float = runCatching {
        if (GraphicsEnvironment.isHeadless()) return@runCatching 1f
        val transform = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .defaultScreenDevice.defaultConfiguration.defaultTransform
        val scale = transform.scaleX.toFloat()
        if (scale.isFinite() && scale > 0f) scale else 1f
    }.getOrDefault(1f)

    private fun configScale(): Float? = runCatching {
        val path = SpotikPaths.configFile
        if (!Files.isRegularFile(path)) return@runCatching null
        val value = SpotikConfigLoader.parse(Files.readString(path), path).uiScale ?: return@runCatching null
        if (!value.isFinite() || value <= 0.0) return@runCatching null
        parseScale(value.toString())
    }.getOrNull()

    private fun runCommand(
        command: List<String>,
        timeoutMs: Long = 1500L,
        requireOutput: Boolean = true,
    ): String? {
        val candidates = listOf(command, listOf("/usr/bin/${command.first()}") + command.drop(1))
        for (cmd in candidates) {
            try {
                val process = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    continue
                }
                if (process.exitValue() != 0) continue
                val out = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (out.isNotBlank()) return out
                if (!requireOutput) return ""
            } catch (_: Exception) {
                // Try the absolute fallback path, then give up (X11/Xvfb/other compositor).
            }
        }
        return null
    }

    /**
     * The niri display for the app window when [windowTitle] is given (so a window on a non-focused
     * output gets its own output's scale), falling back to the focused workspace at startup before
     * the window exists.
     */
    fun niriDisplayForIpc(windowTitle: String? = null): NiriDisplayInfo? {
        val env = System.getenv()
        val looksNiri = !env["NIRI_SOCKET"].isNullOrBlank() ||
            env["XDG_CURRENT_DESKTOP"].orEmpty().contains("niri", ignoreCase = true)
        if (!looksNiri) return null
        val outputs = runCommand(listOf("niri", "msg", "--json", "outputs")) ?: return null
        val workspaces = runCommand(listOf("niri", "msg", "--json", "workspaces")) ?: return null
        if (windowTitle != null) {
            val windows = runCommand(listOf("niri", "msg", "--json", "windows"))
            if (windows != null) {
                parseNiriWindowDisplay(outputs, workspaces, windows, windowTitle)?.let { return it }
            }
        }
        return parseNiriDisplay(outputs, workspaces)
    }

    fun niriDisplayFromIpc(): NiriDisplayInfo? = niriDisplayForIpc(null)

    /** Precedence: env override > config override > niri output of the window > AWT > GDK > 1.0. */
    fun chooseScale(
        envScale: Float?,
        configScale: Float?,
        niriScale: Float?,
        awtScale: Float,
        gdkScale: Float?,
    ): Pair<Float, String> = when {
        envScale != null -> envScale to "env"
        configScale != null -> configScale to "config"
        niriScale != null && niriScale.isFinite() && niriScale > 0f ->
            niriScale.coerceIn(allowedRange) to "niri"
        awtScale > 1.01f -> awtScale.coerceIn(allowedRange) to "awt"
        gdkScale != null && gdkScale > 1f -> gdkScale.coerceIn(allowedRange) to "gdk"
        else -> 1f to "default"
    }

    fun describe(info: SpotikDisplayScale): String =
        "[PonifyUi] ui_scale=${"%.4f".format(info.scale)} source=${info.source} " +
            "output=${info.niriOutput ?: "-"} niri_output=${info.niriOutput ?: "-"} " +
            "niri_scale=${info.niriScale ?: "-"} " +
            "niri_logical=${info.niriLogicalWidth ?: 0}x${info.niriLogicalHeight ?: 0} " +
            "awt_scale=${info.awtScale} env_override=${info.envScale != null} " +
            "config_override=${info.configScale != null}"

    private fun resolveFromNiri(niri: NiriDisplayInfo?, log: (String) -> Unit): SpotikDisplayScale {
        val envRaw = System.getenv(ENV)
        val envScale = parseScale(envRaw)
        val cfgScale = configScale()
        val awt = awtScale()
        val gdk = parseScale(System.getenv("GDK_SCALE"))
        val (scale, source) = chooseScale(envScale, cfgScale, niri?.scale, awt, gdk)
        val result = SpotikDisplayScale(
            scale = scale,
            source = source,
            niriOutput = niri?.output,
            niriLogicalWidth = niri?.logicalWidth?.takeIf { it > 0 },
            niriLogicalHeight = niri?.logicalHeight?.takeIf { it > 0 },
            awtScale = awt,
            envScale = envScale,
            configScale = cfgScale,
            niriScale = niri?.scale,
        )
        log(describe(result))
        if (envRaw != null && envScale == null) {
            log("[PonifyUi] warn: ignoring invalid $ENV (expected ${allowedRange.start}..${allowedRange.endInclusive})")
        }
        return result
    }

    fun resolve(log: (String) -> Unit = { println(it) }): SpotikDisplayScale =
        resolveFromNiri(niriDisplayForIpc(SpotikMode.APP_NAME), log)

    /** Re-resolve without logging (used by the monitor watcher; it logs only actual changes). */
    fun resolveCurrent(windowTitle: String = SpotikMode.APP_NAME): SpotikDisplayScale =
        resolveFromNiri(niriDisplayForIpc(windowTitle), {})

    /** Parse window ids from `niri msg --json windows` (title match). */
    fun findWindowId(windowsJson: String, title: String): Long? = runCatching {
        json.parseToJsonElement(windowsJson).jsonArray
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it["title"]?.jsonPrimitive?.contentOrNull == title }
            ?.get("id")?.jsonPrimitive?.intOrNull?.toLong()
    }.getOrNull()

    fun tileWidth(windowsJson: String, id: Long): Int? = runCatching {
        val window = json.parseToJsonElement(windowsJson).jsonArray
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it["id"]?.jsonPrimitive?.intOrNull?.toLong() == id } ?: return@runCatching null
        val size = window["layout"]?.jsonObject?.get("tile_size")?.jsonArray ?: return@runCatching null
        size.firstOrNull()?.jsonPrimitive?.floatOrNull?.toInt()
    }.getOrNull()

    /**
     * niri tiles new columns at the configured default width (1/2 here). On HiDPI XWayland the full
     * width keeps the desktop layout readable and fills the output; maximize the column via IPC once
     * the window appears. No-op on X11/Xvfb/1x monitors or when already full-width.
     */
    fun maximizeNiriWindowIfNeeded(
        info: SpotikDisplayScale,
        log: (String) -> Unit = { println(it) },
        force: Boolean = false,
    ) {
        if (!info.isNiri) return
        if (!force && info.scale <= 1.05f) return
        val title = SpotikMode.APP_NAME
        val deadline = System.currentTimeMillis() + 5000L
        var windowsJson: String? = null
        var windowId: Long? = null
        while (System.currentTimeMillis() < deadline && windowId == null) {
            windowsJson = runCommand(listOf("niri", "msg", "--json", "windows"))
            windowId = windowsJson?.let { findWindowId(it, title) }
            if (windowId == null) Thread.sleep(120)
        }
        val id = windowId
        if (id == null) {
            log("[PonifyUi] niri window not found for maximize (title=$title)")
            return
        }
        // The new window may briefly inherit the previous column's animated width; let niri settle
        // before deciding it is already full.
        Thread.sleep(400)
        val settledJson = runCommand(listOf("niri", "msg", "--json", "windows"))
        val currentTile = settledJson?.let { tileWidth(it, id) }
            ?: windowsJson?.let { tileWidth(it, id) } ?: 0
        val fullWidth = info.niriLogicalWidth ?: 0
        if (fullWidth > 0 && currentTile >= (fullWidth * 0.95f).toInt()) {
            log("[PonifyUi] niri column already full width (tile=$currentTile logical=$fullWidth)")
            return
        }
        // The window may still be settling its initial AWT geometry right after mapping; retry until
        // niri's tile covers the output (later Compose/AWT size assertions can reset a half tile).
        var tileAfter = currentTile
        var attempt = 0
        val target = if (fullWidth > 0) (fullWidth * 0.85f).toInt() else Int.MAX_VALUE
        while (attempt < 6 && (fullWidth <= 0 || tileAfter < target)) {
            attempt += 1
            if (attempt > 1) Thread.sleep(250)
            val focused = runCommand(
                listOf("niri", "msg", "action", "focus-window", "--id", id.toString()),
                requireOutput = false,
            )
            val maximized = runCommand(
                listOf("niri", "msg", "action", "maximize-column"),
                requireOutput = false,
            )
            Thread.sleep(300)
            val afterJson = runCommand(listOf("niri", "msg", "--json", "windows"))
            val after = afterJson?.let { tileWidth(it, id) }
            log(
                "[PonifyUi] niri maximize-column attempt=$attempt window=$id tile_before=${currentTile} " +
                    "tile_after=${after ?: "-"} logical_width=$fullWidth ok=${maximized != null} " +
                    "focus=${focused != null}",
            )
            if (after == null) break
            tileAfter = after
            if (maximized == null) break
        }
    }
}
