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
import kotlin.math.abs

data class NiriDisplayInfo(
    val output: String,
    val scale: Float,
    val logicalWidth: Int,
    val logicalHeight: Int,
)

data class NiriWindowGeometry(
    val id: Long,
    val workspaceId: Int?,
    val output: String?,
    val focused: Boolean,
    val tileWidth: Float,
    val tileHeight: Float,
    val windowWidth: Int,
    val windowHeight: Int,
)

data class NiriWindowSelection(
    val window: NiriWindowGeometry?,
    val candidates: Int,
) {
    val ambiguous: Boolean get() = candidates > 1
}

data class NiriSnapshot(
    val display: SpotikDisplayScale,
    val window: NiriWindowGeometry?,
    val candidates: Int,
) {
    val ambiguous: Boolean get() = candidates > 1
}

/** Result of a poll: [snapshot] is null when the compositor changed mid-read and retries failed. */
data class NiriSnapshotPoll(
    val snapshot: NiriSnapshot?,
    val attempts: Int,
    val skippedReason: String? = null,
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
 * XWayland on niri exposes the physical monitor with AWT `defaultTransform.scale = 1.0`
 * (Xft.dpi 96), while niri's logical output is e.g. 1645x1028 at scale 1.75. Skiko/Compose
 * therefore renders at 1x and the UI is tiny. We ask niri's IPC for the output of our window
 * (so a window on a non-focused output gets its own scale), with explicit overrides
 * (`PONIFY_UI_SCALE` env, `ui_scale` in `~/.config/ponify/config.json`) and an AWT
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

    private fun outputsMap(outputsJson: String): Map<String, NiriDisplayInfo> = runCatching {
        val outputs = json.parseToJsonElement(outputsJson).jsonObject
        outputs.mapNotNull { (name, element) ->
            val logical = (element as? JsonObject)?.get("logical")?.jsonObject ?: return@mapNotNull null
            val scale = logical["scale"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
            if (!scale.isFinite() || scale <= 0f) return@mapNotNull null
            name to NiriDisplayInfo(
                output = name,
                scale = scale,
                logicalWidth = logical["width"]?.jsonPrimitive?.intOrNull ?: 0,
                logicalHeight = logical["height"]?.jsonPrimitive?.intOrNull ?: 0,
            )
        }.toMap()
    }.getOrDefault(emptyMap())

    private fun focusedWorkspaceOutput(workspacesJson: String): String? = runCatching {
        val workspaces = json.parseToJsonElement(workspacesJson).jsonArray.mapNotNull { it as? JsonObject }
        fun isTrue(ws: JsonObject, key: String): Boolean = ws[key]?.jsonPrimitive?.booleanOrNull == true
        (workspaces.firstOrNull { isTrue(it, "is_focused") }
            ?: workspaces.firstOrNull { isTrue(it, "is_active") })
            ?.get("output")?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    /** Pure parser for `niri msg --json outputs` + `niri msg --json workspaces` (focused output). */
    fun parseNiriDisplay(outputsJson: String, workspacesJson: String): NiriDisplayInfo? {
        val outputName = focusedWorkspaceOutput(workspacesJson) ?: return null
        return outputsMap(outputsJson)[outputName]
    }

    private fun floatPair(window: JsonObject, key: String): Pair<Float, Float>? {
        val arr = window["layout"]?.jsonObject?.get(key)?.jsonArray ?: return null
        val w = arr.getOrNull(0)?.jsonPrimitive?.floatOrNull ?: return null
        val h = arr.getOrNull(1)?.jsonPrimitive?.floatOrNull ?: return null
        return w to h
    }

    /**
     * All windows titled [title], parsed with output from their workspace. Selection prefers the
     * focused window; if none is focused and several match, the one on the focused output; otherwise
     * null (ambiguous) rather than acting on someone else's window.
     */
    fun parseNiriWindowGeometry(
        outputsJson: String,
        workspacesJson: String,
        windowsJson: String,
        title: String,
    ): NiriWindowSelection = runCatching {
        val outputs = outputsMap(outputsJson)
        val workspaces = json.parseToJsonElement(workspacesJson).jsonArray.mapNotNull { it as? JsonObject }
        val wsOutputs = workspaces.associate { ws ->
            (ws["id"]?.jsonPrimitive?.intOrNull ?: -1) to ws["output"]?.jsonPrimitive?.contentOrNull
        }
        val windows = json.parseToJsonElement(windowsJson).jsonArray.mapNotNull { it as? JsonObject }
        val candidates = windows.filter { it["title"]?.jsonPrimitive?.contentOrNull == title }.mapNotNull { w ->
            val id = w["id"]?.jsonPrimitive?.intOrNull?.toLong() ?: return@mapNotNull null
            val workspaceId = w["workspace_id"]?.jsonPrimitive?.intOrNull
            val focused = w["is_focused"]?.jsonPrimitive?.booleanOrNull == true
            val tile = floatPair(w, "tile_size") ?: (0f to 0f)
            val winSize = floatPair(w, "window_size")
            NiriWindowGeometry(
                id = id,
                workspaceId = workspaceId,
                output = workspaceId?.let { wsOutputs[it] },
                focused = focused,
                tileWidth = tile.first,
                tileHeight = tile.second,
                windowWidth = winSize?.first?.toInt() ?: tile.first.toInt(),
                windowHeight = winSize?.second?.toInt() ?: tile.second.toInt(),
            )
        }
        if (candidates.isEmpty()) return@runCatching NiriWindowSelection(null, 0)
        if (candidates.size == 1) return@runCatching NiriWindowSelection(candidates.single(), 1)
        val focused = candidates.filter { it.focused }
        if (focused.size == 1) return@runCatching NiriWindowSelection(focused.single(), candidates.size)
        val focusedOutput = focusedWorkspaceOutput(workspacesJson)
        if (focusedOutput != null) {
            val onFocused = candidates.filter { it.output == focusedOutput }
            if (onFocused.size == 1) return@runCatching NiriWindowSelection(onFocused.single(), candidates.size)
        }
        NiriWindowSelection(null, candidates.size)
    }.getOrElse { NiriWindowSelection(null, 0) }

    /**
     * Output of the window with [title], not the focused workspace: workspaces carry `output`, and
     * a window keeps its `workspace_id` even when another monitor is focused.
     */
    fun parseNiriWindowDisplay(
        outputsJson: String,
        workspacesJson: String,
        windowsJson: String,
        title: String,
    ): NiriDisplayInfo? {
        val selected = parseNiriWindowGeometry(outputsJson, workspacesJson, windowsJson, title).window
            ?: return null
        val output = selected.output ?: return null
        return outputsMap(outputsJson)[output]
    }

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

    private fun looksNiri(): Boolean {
        val env = System.getenv()
        return !env["NIRI_SOCKET"].isNullOrBlank() ||
            env["XDG_CURRENT_DESKTOP"].orEmpty().contains("niri", ignoreCase = true)
    }

    private data class RawNiri(
        val outputs: String,
        val workspaces: String,
        val windows: String,
        val windowsAfter: String,
    )

    // Read windows before AND after outputs/workspaces: the two window reads bracket the display
    // read, so a scale/mode switch mid-poll makes them disagree and the poll is retried/skipped.
    private fun readRaw(): RawNiri? {
        if (!looksNiri()) return null
        val windows = runCommand(listOf("niri", "msg", "--json", "windows")) ?: return null
        val outputs = runCommand(listOf("niri", "msg", "--json", "outputs")) ?: return null
        val workspaces = runCommand(listOf("niri", "msg", "--json", "workspaces")) ?: return null
        val windowsAfter = runCommand(listOf("niri", "msg", "--json", "windows")) ?: return null
        return RawNiri(outputs, workspaces, windows, windowsAfter)
    }

    private fun sameNiriWindow(a: NiriWindowGeometry?, b: NiriWindowGeometry?): Boolean {
        if (a == null || b == null) return a == null && b == null
        return a.id == b.id &&
            a.workspaceId == b.workspaceId &&
            a.output == b.output &&
            abs(a.tileWidth - b.tileWidth) <= 0.5f &&
            abs(a.tileHeight - b.tileHeight) <= 0.5f &&
            abs(a.windowWidth - b.windowWidth) <= 1 &&
            abs(a.windowHeight - b.windowHeight) <= 1
    }

    /**
     * Pure consistency check for one niri poll: the window geometry must be unchanged between the
     * two window reads, and its tile must fit the display's logical size (with a 5% margin for
     * borders/gaps). Catches a stale small output (e.g. logical 1097x617 at scale 1.75) paired with
     * a new large tile (1912x1031 at scale 1.0) after a scale switch.
     */
    fun isSnapshotConsistent(
        display: SpotikDisplayScale,
        window: NiriWindowGeometry?,
        reread: NiriWindowGeometry? = window,
    ): Boolean {
        if (!sameNiriWindow(window, reread)) return false
        val logicalW = display.niriLogicalWidth ?: return true
        val logicalH = display.niriLogicalHeight ?: return true
        if (logicalW <= 0 || logicalH <= 0) return true
        if (window == null || window.tileWidth <= 0f || window.tileHeight <= 0f) return true
        return window.tileWidth <= logicalW * 1.05f && window.tileHeight <= logicalH * 1.05f
    }

    /**
     * Poll niri with consistency validation. If outputs/workspaces and windows disagree (a switch
     * happened mid-read), re-read raw up to 2 extra times; if still inconsistent return a poll with
     * a null snapshot and [NiriSnapshotPoll.skippedReason] so the caller skips the tick and can log.
     */
    fun pollSnapshot(windowTitle: String = SpotikMode.APP_NAME): NiriSnapshotPoll? {
        var skipped: String? = null
        var attempts = 0
        repeat(3) { index ->
            attempts += 1
            val raw = readRaw()
            if (raw == null) {
                return if (skipped != null) NiriSnapshotPoll(null, attempts, skipped) else null
            }
            val selection = parseNiriWindowGeometry(raw.outputs, raw.workspaces, raw.windows, windowTitle)
            val reread = parseNiriWindowGeometry(raw.outputs, raw.workspaces, raw.windowsAfter, windowTitle)
            val outputInfo = selection.window?.output
                ?.let { outputsMap(raw.outputs)[it] }
                ?: reread.window?.output?.let { outputsMap(raw.outputs)[it] }
                ?: parseNiriDisplay(raw.outputs, raw.workspaces)
            val display = resolveFromNiri(outputInfo, {})
            val snapshot = NiriSnapshot(display, selection.window, selection.candidates)
            if (isSnapshotConsistent(display, selection.window, reread.window)) {
                return NiriSnapshotPoll(snapshot, attempts, null)
            }
            skipped = "window=${selection.window?.id ?: "-"}->${reread.window?.id ?: "-"} " +
                "tile=${selection.window?.tileWidth ?: 0f}x${selection.window?.tileHeight ?: 0f} " +
                "reread=${reread.window?.tileWidth ?: 0f}x${reread.window?.tileHeight ?: 0f} " +
                "logical=${display.niriLogicalWidth ?: 0}x${display.niriLogicalHeight ?: 0} " +
                "scale=${"%.4f".format(display.scale)}"
            if (index < 2) Thread.sleep(40)
        }
        return NiriSnapshotPoll(null, attempts, skipped)
    }

    /** One consistent poll of niri: display for our window's output + its tile geometry. */
    fun snapshot(windowTitle: String = SpotikMode.APP_NAME): NiriSnapshot? =
        pollSnapshot(windowTitle)?.snapshot

    /**
     * The niri display for the app window when [windowTitle] is given (so a window on a non-focused
     * output gets its own output's scale), falling back to the focused workspace at startup before
     * the window exists.
     */
    fun niriDisplayForIpc(windowTitle: String? = null): NiriDisplayInfo? {
        val raw = readRaw() ?: return null
        if (windowTitle != null) {
            parseNiriWindowDisplay(raw.outputs, raw.workspaces, raw.windows, windowTitle)?.let { return it }
        }
        return parseNiriDisplay(raw.outputs, raw.workspaces)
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

    private fun logEnvWarning(envRaw: String?, envScale: Float?, log: (String) -> Unit) {
        if (envRaw != null && envScale == null) {
            log("[PonifyUi] warn: ignoring invalid $ENV (expected ${allowedRange.start}..${allowedRange.endInclusive})")
        }
    }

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
        logEnvWarning(envRaw, envScale, log)
        return result
    }

    fun resolve(log: (String) -> Unit = { println(it) }): SpotikDisplayScale {
        val snap = snapshot(SpotikMode.APP_NAME)
        if (snap != null) {
            val envRaw = System.getenv(ENV)
            val envScale = parseScale(envRaw)
            log(describe(snap.display))
            logEnvWarning(envRaw, envScale, log)
            return snap.display
        }
        return resolveFromNiri(niriDisplayForIpc(SpotikMode.APP_NAME), log)
    }

    /** Re-resolve without logging (used by the monitor watcher; it logs only actual changes). */
    fun resolveCurrent(windowTitle: String = SpotikMode.APP_NAME): SpotikDisplayScale =
        snapshot(windowTitle)?.display ?: resolveFromNiri(niriDisplayForIpc(windowTitle), {})

    /** Parse window ids from `niri msg --json windows` (title match). Kept for callers/tests. */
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

    fun tileHeight(windowsJson: String, id: Long): Int? = runCatching {
        val window = json.parseToJsonElement(windowsJson).jsonArray
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it["id"]?.jsonPrimitive?.intOrNull?.toLong() == id } ?: return@runCatching null
        val size = window["layout"]?.jsonObject?.get("tile_size")?.jsonArray ?: return@runCatching null
        size.getOrNull(1)?.jsonPrimitive?.floatOrNull?.toInt()
    }.getOrNull()

    /** Full niri tile: both width and height near the output's available area (not just width). */
    fun isNiriTileFull(tileWidth: Float, tileHeight: Float, logicalWidth: Int, logicalHeight: Int): Boolean {
        if (logicalWidth <= 0 || logicalHeight <= 0 || tileWidth <= 0f || tileHeight <= 0f) return false
        return tileWidth >= logicalWidth * 0.95f && tileHeight >= logicalHeight * 0.90f
    }

    /**
     * Desired WindowState size (platform dp) for a niri tile. [ratio] = scale/awtScale; the X11
     * window frame insets (if any, physical px) are added so the Compose client surface matches the
     * tile exactly instead of losing the bottom strip.
     */
    fun windowStateSizeForTile(
        tileLogicalWidth: Float,
        tileLogicalHeight: Float,
        ratio: Float,
        insetPxX: Float = 0f,
        insetPxY: Float = 0f,
        awtScale: Float = 1f,
    ): Pair<Float, Float> {
        val awt = awtScale.coerceAtLeast(0.1f)
        return (tileLogicalWidth * ratio + insetPxX / awt) to
            (tileLogicalHeight * ratio + insetPxY / awt)
    }

    /**
     * Initial WindowState size for startup: on niri always the logical output size (for all scales,
     * ratio applied), otherwise the saved logical window size. The watcher later replaces this with
     * the actual maximized tile size.
     */
    fun initialWindowStateSize(
        isNiri: Boolean,
        niriLogicalWidth: Int?,
        niriLogicalHeight: Int?,
        savedLogicalWidth: Float,
        savedLogicalHeight: Float,
        ratio: Float,
    ): Pair<Float, Float> {
        val useNiri = isNiri && (niriLogicalWidth ?: 0) > 0 && (niriLogicalHeight ?: 0) > 0
        return if (useNiri) {
            (niriLogicalWidth!! * ratio) to (niriLogicalHeight!! * ratio)
        } else {
            savedLogicalWidth * ratio to savedLogicalHeight * ratio
        }
    }

    /**
     * niri tiles new columns at the configured default width (1/2 here). On niri maximize the
     * column at ANY scale (1.0 included) so the window fills the output; no-op on X11/Xvfb.
     * Checks both width and height of the tile, and avoids re-toggling maximize-column when the
     * first call already resized the column. Returns the latest geometry of our window.
     */
    fun maximizeNiriWindowIfNeeded(
        info: SpotikDisplayScale,
        log: (String) -> Unit = { println(it) },
        force: Boolean = false,
    ): NiriWindowGeometry? {
        if (!info.isNiri) return null
        val title = SpotikMode.APP_NAME
        val deadline = System.currentTimeMillis() + 5000L
        var selection: NiriWindowSelection? = null
        // Reuse outputs/workspaces while waiting for the window to map; refresh windows each poll.
        val outputs = runCommand(listOf("niri", "msg", "--json", "outputs"))
        val workspaces = runCommand(listOf("niri", "msg", "--json", "workspaces"))
        while (System.currentTimeMillis() < deadline) {
            val windows = runCommand(listOf("niri", "msg", "--json", "windows")) ?: break
            if (outputs != null && workspaces != null) {
                selection = parseNiriWindowGeometry(outputs, workspaces, windows, title)
                if (selection.window != null || selection.candidates > 1) break
            } else {
                val id = findWindowId(windows, title)
                if (id != null) {
                    selection = NiriWindowSelection(
                        NiriWindowGeometry(id, null, null, false, 0f, 0f, 0, 0), 1,
                    )
                    break
                }
            }
            Thread.sleep(120)
        }
        val sel = selection
        val current = sel?.window
        if (sel != null && sel.candidates > 1) {
            log(
                "[PonifyUi] niri window ambiguity: title=$title candidates=${sel.candidates} " +
                    "chosen=${current?.id ?: "-"} focused=${current?.focused ?: "-"} force=$force",
            )
        }
        if (current == null) {
            if (sel == null || sel.candidates <= 1) {
                log("[PonifyUi] niri window not found for maximize (title=$title)")
            }
            return null
        }
        val id = current.id
        // Let niri settle the initial tile before deciding it is already full.
        Thread.sleep(300)
        val logicalW = info.niriLogicalWidth ?: 0
        val logicalH = info.niriLogicalHeight ?: 0
        fun readTile(): Pair<Float, Float>? {
            val windows = runCommand(listOf("niri", "msg", "--json", "windows")) ?: return null
            val tile = runCatching {
                val win = json.parseToJsonElement(windows).jsonArray
                    .mapNotNull { it as? JsonObject }
                    .firstOrNull { it["id"]?.jsonPrimitive?.intOrNull?.toLong() == id }
                    ?: return@runCatching null
                floatPair(win, "tile_size")
            }.getOrNull() ?: return null
            return tile
        }
        var tile = readTile() ?: (current.tileWidth to current.tileHeight)
        if (isNiriTileFull(tile.first, tile.second, logicalW, logicalH)) {
            log("[PonifyUi] niri tile already full window=$id tile=${tile.first}x${tile.second} logical=${logicalW}x${logicalH}")
            return current.copy(tileWidth = tile.first, tileHeight = tile.second)
        }
        var attempt = 0
        while (attempt < 4 && !isNiriTileFull(tile.first, tile.second, logicalW, logicalH)) {
            attempt += 1
            if (attempt > 1) Thread.sleep(180)
            val beforeW = tile.first
            val beforeH = tile.second
            val focused = runCommand(
                listOf("niri", "msg", "action", "focus-window", "--id", id.toString()),
                requireOutput = false,
            )
            val maximized = runCommand(
                listOf("niri", "msg", "action", "maximize-column"),
                requireOutput = false,
            )
            Thread.sleep(280)
            val afterTile = readTile()
            if (afterTile != null) tile = afterTile
            log(
                "[PonifyUi] niri maximize-column attempt=$attempt window=$id " +
                    "tile_before=${beforeW}x${beforeH} tile_after=${tile.first}x${tile.second} " +
                    "logical=${logicalW}x${logicalH} ok=${maximized != null} focus=${focused != null}",
            )
            if (afterTile == null || maximized == null) break
            if (isNiriTileFull(tile.first, tile.second, logicalW, logicalH)) break
            // A change means the action already took effect. Do not call the toggle again
            // (a second maximize-column would un-maximize), just wait briefly for animation.
            if (tile.first != beforeW || tile.second != beforeH) {
                Thread.sleep(180)
                readTile()?.let { tile = it }
                break
            }
        }
        return current.copy(tileWidth = tile.first, tileHeight = tile.second)
    }
}
