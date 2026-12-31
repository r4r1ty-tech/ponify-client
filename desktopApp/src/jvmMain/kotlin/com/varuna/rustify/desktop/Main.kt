// desktopApp/src/jvmMain/kotlin/com/varuna/rustify/desktop/Main.kt
package com.varuna.rustify.desktop

import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.varuna.rustify.bridge.NativeEngine
import com.varuna.rustify.ui.theme.RustifyTheme
import com.varuna.rustify.engine.CorePlayerBackend
import com.varuna.rustify.engine.QueuePlayer
import com.varuna.rustify.jam.JamSession
import com.varuna.rustify.jam.NativeJamCore
import com.varuna.rustify.platform.AppDirs
import com.varuna.rustify.platform.FileStore
import com.varuna.rustify.platform.DesktopStores
import com.varuna.rustify.platform.Log
import com.varuna.rustify.platform.SpotikMode
import com.varuna.rustify.platform.defaultLanguage
import com.varuna.rustify.ui.DesktopLinks
import com.varuna.rustify.ui.DesktopSettings
import com.varuna.rustify.ui.DesktopTray
import com.varuna.rustify.ui.SingleInstance
import com.varuna.rustify.ui.UrlScheme
import java.io.File
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

// The computer's locale, before Settings' language replaces the JVM's default.
private val systemLocale: java.util.Locale = java.util.Locale.getDefault()

private fun applyLocale(code: String) {
    java.util.Locale.setDefault(if (code == "system") systemLocale else java.util.Locale.forLanguageTag(code))
}

// The app itself, started by the MCP relay when it was not running: its own process, not holding the
// agent's pipes, outliving the relay. Only from an installed launcher; a Gradle run has none.
private fun launchDetached() {
    val launcher = System.getProperty("jpackage.app-path") ?: return
    ProcessBuilder(launcher)
        .redirectInput(ProcessBuilder.Redirect.from(File(if (System.getProperty("os.name").startsWith("Windows")) "NUL" else "/dev/null")))
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
}

/** What the MCP tools act on: the window's own player and repository (docs serie-4.x/34). */
private class DesktopMcpHost(
    override val player: com.varuna.rustify.player.PlayerController,
    private val queuePlayer: QueuePlayer,
) : com.varuna.rustify.mcp.McpHost {
    val repo = java.util.concurrent.atomic.AtomicReference<com.varuna.rustify.bridge.SpotifyRepository?>(null)
    override fun repository() = repo.get()
    override val filesDir: java.io.File get() = AppDirs.data
    override fun openLink(url: String): Boolean = DesktopLinks.offer(url).also { if (it) DesktopLinks.raise() }
    override val volume: Float get() = queuePlayer.ui.value.volume
    override fun setVolume(level: Float): Boolean {
        queuePlayer.setVolume(level)
        return true
    }
}

private fun scaleWindowPosition(position: WindowPosition, ratio: Float): WindowPosition = when (position) {
    is WindowPosition.Absolute -> WindowPosition(
        (position.x.value * ratio).dp,
        (position.y.value * ratio).dp,
    )
    else -> position
}

fun main(args: Array<String>) {
    // `--mcp`: disabled in Ponify mode (P0) — never serve the loopback/stdin relay.
    if ("--mcp" in args) {
        if (!SpotikMode.MCP) {
            System.err.println("${SpotikMode.APP_NAME}: MCP is disabled")
            exitProcess(2)
        }
        com.varuna.rustify.mcp.StdioBridge(AppDirs.data, launchApp = ::launchDetached)
            .run(System.`in`.bufferedReader(Charsets.UTF_8), java.io.PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out), true, Charsets.UTF_8))
        exitProcess(0)
    }

    // Ponify headless sync (`--ponify-sync`, spike T11R): runs without a window and without the Rust
    // core, so the app-image launcher doubles as the systemd timer entry point (no `java` in jlink).
    if (args.firstOrNull() == "--ponify-sync") {
        com.varuna.rustify.spotik.core.SpotikSyncCli.main(args.drop(1).toTypedArray())
        return
    }

    // Ponify M3 Expressive theme gallery for the spike: `--ponify-theme-demo --light|--dark [--amoled]`.
    if (args.firstOrNull() == "--ponify-theme-demo") {
        runSpotikThemeDemo(args.drop(1).toTypedArray())
        return
    }

    // One Rustify per data folder. A second launch (the browser opening a rustify:// link, a link on
    // the command line) hands its arguments to the first and leaves, before loading anything.
    val instance = SingleInstance.claim(AppDirs.data)
    if (instance == null && !SingleInstance.unlockable) {
        val forwarded = SingleInstance.forward(AppDirs.data, args.toList())
        if (!forwarded) System.err.println("${SpotikMode.APP_NAME} is already running for ${AppDirs.data} and did not answer.")
        exitProcess(if (forwarded) 0 else 1)
    }

    // Before anything names NativeEngine: on the desktop the library is not on java.library.path.
    CoreLoader.install()
    // The log viewer's buffer, from the first line on.
    com.varuna.rustify.util.DesktopLogBook.install()
    com.varuna.rustify.platform.CrashNote.install(AppDirs.data)
    // The macOS title bar in dark, as Windows' (WindowStyle): AWT reads it before the first window.
    System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua")

    coil3.SingletonImageLoader.setSafe {
        com.varuna.rustify.ui.newRustifyImageLoader(
            coil3.PlatformContext.INSTANCE,
            AppDirs.cache,
            DesktopStores.named(com.varuna.rustify.ui.AppPlatform.SETTINGS),
        )
    }

    // The links this launch was for, and the ones later launches and macOS hand over, in the
    // phone's `intentFlow`: the root opens them once it is up (DesktopLinks).
    if (!SpotikMode.ENABLED) {
        DesktopLinks.installSystemHandlers()
        args.forEach { DesktopLinks.offer(it) }
    }
    instance?.let {
        runCatching {
            it.listen { forwarded ->
                if (!SpotikMode.ENABLED) forwarded.forEach { link -> DesktopLinks.offer(link) }
                DesktopLinks.raise()
            }
        }.onFailure { e -> Log.w("Main", "a second launch will not reach this one", e) }
    }
    if (SpotikMode.URL_SCHEME) {
        thread(name = "ponify-url-scheme", isDaemon = true) { UrlScheme.registerIfNeeded() }
    }

    val display = com.varuna.rustify.platform.SpotikUiScaleResolver.resolve()
    val geometryRatio = display.windowStateRatio

    application {
        var currentDisplay by remember { mutableStateOf(display) }
        androidx.compose.runtime.CompositionLocalProvider(
            com.varuna.rustify.ui.theme.LocalSpotikUiScale provides currentDisplay.scale,
        ) {
        val scope = rememberCoroutineScope()
        val player = remember {
            QueuePlayer(scope, CorePlayerBackend, FileStore(File(AppDirs.data, "player"))).also { it.restore() }
        }

        // What the shared screens (docs serie-4.x/26) take from the platform: the phone has these
        // over Android; here they are over the desktop's folders, preferences and the core's engine.
        val appPlatform = remember {
            com.varuna.rustify.ui.DesktopAppPlatform(systemCountry = systemLocale.country).also { DesktopLinks.toasts = it }
        }
        val controller = remember { com.varuna.rustify.player.DesktopPlayerController(player, scope, appPlatform) }
        // AI agents' tools over the same player: disabled in Ponify mode (no endpoint, no port).
        val mcpHost = remember {
            if (SpotikMode.MCP) {
                DesktopMcpHost(controller, player).also { host ->
                    com.varuna.rustify.mcp.DesktopMcp.install(AppDirs.data) {
                        com.varuna.rustify.mcp.rustifyMcpServer(host, appPlatform.appVersion)
                    }
                }
            } else null
        }

        // The language picked in Settings ("system" = the computer's), the phone's `app_language`.
        // Applied as the JVM's default locale, which is what Compose's resources read; the window's
        // content is recomposed under it, as Android recreates the activity.
        var language by remember {
            mutableStateOf(appPlatform.prefs().getString("app_language") ?: "system").also { applyLocale(it.value) }
        }
        val shell = remember {
            com.varuna.rustify.ui.DesktopAppShell(onLanguage = { code ->
                applyLocale(code)
                NativeEngine.setLanguageNative(defaultLanguage())
                language = code
            })
        }

        // The computer's name is what the others in a Jam see, unless one is set in the Jam tab. From
        // the environment, not InetAddress.getLocalHost(): that can wait on a reverse DNS lookup, and
        // this runs on the UI thread.
        val jam = remember {
            val host = System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME")
            JamSession(scope, NativeJamCore, player, DesktopStores.named(null), host?.takeIf { it.isNotBlank() } ?: SpotikMode.APP_NAME)
        }
        val appServices = remember {
            // While the DJ speaks the music goes down to about a fifth, as on the phone, and back.
            var volumeBeforeVoice = 1f
            com.varuna.rustify.ui.DesktopAppServices(platform = appPlatform, onVoice = { speaking ->
                if (speaking) {
                    volumeBeforeVoice = player.ui.value.volume
                    player.setVolume(volumeBeforeVoice * 0.22f)
                } else {
                    player.setVolume(volumeBeforeVoice)
                }
            }, jamRoom = jam, inJam = { jam.ui.collectAsState().value.role != JamSession.Role.NONE }, jamDialog = { onDismiss ->
                androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
                    androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(560.dp, 640.dp)) {
                            com.varuna.rustify.ui.screens.JamSection(jam)
                        }
                    }
                }
            })
        }

        // Size, place and maximised as the last run left them (WindowMemory). On HiDPI niri the
        // requested window covers the monitor (tile is maximized via IPC); elsewhere logical dp are
        // converted to Compose window-state dp (state = logical * uiScale / awtScale).
        val savedWindow = remember { WindowMemory.load() }
        val initialSize = com.varuna.rustify.platform.SpotikUiScaleResolver.initialWindowStateSize(
            isNiri = display.isNiri,
            niriLogicalWidth = display.niriLogicalWidth,
            niriLogicalHeight = display.niriLogicalHeight,
            savedLogicalWidth = savedWindow.size.width.value,
            savedLogicalHeight = savedWindow.size.height.value,
            ratio = geometryRatio,
        )
        val initialPosition = if (display.isNiri) WindowPosition.PlatformDefault
        else scaleWindowPosition(savedWindow.position, geometryRatio)
        val windowState = rememberWindowState(
            placement = savedWindow.placement,
            position = initialPosition,
            size = DpSize(initialSize.first.dp, initialSize.second.dp),
        )
        // Hidden, not closed, when closing keeps the music playing: the tray brings it back.
        var windowVisible by remember { mutableStateOf(true) }
        val traySupported = remember { DesktopSettings.traySupported }

        // Closing waits, briefly, for the last listen to be stored and scrobbled and the Jam room to
        // be told: launched and then exited, all three were lost.
        fun quit() {
            runCatching {
                val ratio = currentDisplay.windowStateRatio
                WindowMemory.save(windowState, ratio, saveGeometry = !currentDisplay.isNiri)
            }
            // The next launch is the first again.
            instance?.close()
            if (SpotikMode.MCP) com.varuna.rustify.mcp.DesktopMcp.stop()
            // The DJ's model server is a child process: it goes with the window.
            appServices.close()
            runBlocking {
                withTimeoutOrNull(3_000) {
                    com.varuna.rustify.ui.Lights.stop()
                    jam.leaveNow()
                    player.close()
                    controller.awaitScrobbles()
                }
            }
            exitApplication()
        }

        // The screens wait for the core's start-up: restoring the Spotify session before the client
        // knows its cache folder would work, and then forget what it learned.
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            // The same start-up the Android app does, with the desktop's folders.
            NativeEngine.initCacheDir(AppDirs.data.absolutePath)
            NativeEngine.initSpotifyCacheDir(AppDirs.cache.absolutePath)
            NativeEngine.setLanguageNative(defaultLanguage())
            player.start()
            ready = true
            // The alarm, for as long as Rustify is open. By the clock and not one long wait: a computer
            // that slept wakes up late, and an alarm more than a few minutes old is not one any more.
            launch {
                val prefs = appPlatform.prefs()
                val alarms = com.varuna.rustify.player.AlarmClock
                alarms.set(prefs, appServices, alarms.load(prefs))
                while (true) {
                    delay(5_000)
                    val late = System.currentTimeMillis() - (appServices.alarmAt.value ?: continue)
                    if (late < 0) continue
                    val alarm = alarms.alarm
                    alarms.again(prefs, appServices)
                    if (late < 5 * 60_000) alarms.ring(controller, alarm)
                }
            }
            if (SpotikMode.MCP) com.varuna.rustify.mcp.DesktopMcp.apply(appPlatform.prefs().getBoolean(com.varuna.rustify.mcp.DesktopMcp.ENABLED, false))
        }

        // Closing quits, as it always did, unless Settings says to keep playing (and there is a tray
        // to come back from).
        fun closeRequested() {
            if (traySupported && appPlatform.prefs().getBoolean(DesktopSettings.CLOSE_TO_TRAY, false)) {
                runCatching {
                    val ratio = currentDisplay.windowStateRatio
                    WindowMemory.save(windowState, ratio, saveGeometry = !currentDisplay.isNiri)
                }
                windowVisible = false
            } else {
                quit()
            }
        }

        // The phone's launcher icon, in the title bar, the taskbar and the tray.
        val icon = androidx.compose.ui.res.painterResource("ponify.png")

        // The phone's widget, as a tray icon (docs serie-4.x/27 §2.11), in the interface's language.
        if (traySupported) {
            key(language) {
                DesktopTray(icon = icon, player = controller, onShow = DesktopLinks::raise, onFloat = { com.varuna.rustify.ui.FloatingPlayer.run { show(appPlatform.prefs(), !open) } }, onQuit = ::quit)
            }
        }

        remember { com.varuna.rustify.ui.FloatingPlayer.load(appPlatform.prefs()) }
        androidx.compose.runtime.CompositionLocalProvider(
            com.varuna.rustify.ui.LocalAppPlatform provides appPlatform,
            com.varuna.rustify.ui.LocalAppServices provides appServices,
        ) {
            key(language) { RustifyTheme { com.varuna.rustify.ui.FloatingPlayer.Show(controller, icon, DesktopLinks::raise) } }
        }

        val downloadProgress by appServices.ponifyBridge().downloadProgress.collectAsState()
        val windowTitle = com.varuna.rustify.ui.spotik.formatDesktopWindowTitle(downloadProgress)
        val shortcuts = remember { Shortcuts(controller, { player.ui.value.volume }, player::setVolume) }
        Window(
            onCloseRequest = ::closeRequested,
            title = windowTitle,
            icon = icon,
            state = windowState,
            visible = windowVisible,
            onKeyEvent = shortcuts::handle,
        ) {
            // Narrower or shorter than this and the tablet layout gives way to the phone's.
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(
                    (WindowMemory.MIN_SIZE.width.value * geometryRatio).toInt(),
                    (WindowMemory.MIN_SIZE.height.value * geometryRatio).toInt(),
                )
            }
            // Apply a niri tile's logical size to WindowState, with frame insets and verification.
            // [decorW]/[decorH] are niri server-side decoration sizes (logical) if the compositor draws
            // a titlebar/border inside the tile; they are measured back from the real client size so
            // the tile never grows in a feedback loop on niri configs without prefer-no-csd.
            suspend fun applyNiriTileSize(
                windowId: Long,
                tileW: Float,
                tileH: Float,
                ratio: Float,
                reason: String,
                decorW: Float,
                decorH: Float,
            ): Pair<Float, Float> {
                val insets = window.insets
                val insetX = (insets.left + insets.right).toFloat()
                val insetY = (insets.top + insets.bottom).toFloat()
                val awt = currentDisplay.awtScale.coerceAtLeast(0.1f)
                val scale = currentDisplay.scale.coerceAtLeast(0.1f)
                var dw = decorW
                var dh = decorH
                var attempt = 0
                var success = false
                while (attempt < 4) {
                    attempt += 1
                    val (tw, th) = com.varuna.rustify.platform.SpotikUiScaleResolver.windowStateSizeForTile(
                        tileLogicalWidth = (tileW - dw).coerceAtLeast(1f),
                        tileLogicalHeight = (tileH - dh).coerceAtLeast(1f),
                        ratio = ratio,
                        insetPxX = insetX,
                        insetPxY = insetY,
                        awtScale = awt,
                    )
                    val targetPxW = (tw * awt).roundToInt()
                    val targetPxH = (th * awt).roundToInt()
                    windowState.size = DpSize(tw.dp, th.dp)
                    delay(140)
                    val actualW = window.width
                    val actualH = window.height
                    val stateW = windowState.size.width.value
                    val stateH = windowState.size.height.value
                    val stateOk = abs(stateW - tw) <= 1.5f && abs(stateH - th) <= 1.5f
                    val actualOk = abs(actualW - targetPxW) <= 3 && abs(actualH - targetPxH) <= 3
                    val clientLogicalW = (actualW - insetX) / scale
                    val clientLogicalH = (actualH - insetY) / scale
                    // Re-read niri's tile after the resize: with server-side decorations niri adds a
                    // titlebar to the tile, so the tile grows even when the client matches the request.
                    // Only a fresh tile exposes that delta; the pre-resize tile would measure zero and
                    // the next poll would request a larger client again (endless column growth).
                    val freshTile = withContext(Dispatchers.IO) {
                        runCatching {
                            com.varuna.rustify.platform.SpotikUiScaleResolver
                                .snapshot(SpotikMode.APP_NAME)?.window
                        }.getOrNull()
                    }?.takeIf { it.id == windowId }
                    val currentTileW = freshTile?.tileWidth ?: tileW
                    val currentTileH = freshTile?.tileHeight ?: tileH
                    val measuredDW = (currentTileW - clientLogicalW).coerceIn(0f, 40f)
                    val measuredDH = (currentTileH - clientLogicalH).coerceIn(0f, 80f)
                    val decorStable = abs(measuredDW - dw) <= 1.5f && abs(measuredDH - dh) <= 1.5f
                    println(
                        "[PonifyUi] window resize reason=$reason attempt=$attempt tile=${tileW}x${tileH} " +
                            "fresh_tile=${currentTileW}x${currentTileH} " +
                            "decor=${dw}x${dh} ratio=$ratio insets=${insetX}x${insetY} " +
                            "target=${"%.2f".format(tw)}x${"%.2f".format(th)} " +
                            "state=${"%.2f".format(stateW)}x${"%.2f".format(stateH)} actual=${actualW}x${actualH} " +
                            "expected_px=${targetPxW}x${targetPxH} state_ok=$stateOk actual_ok=$actualOk " +
                            "measured_decor=${"%.1f".format(measuredDW)}x${"%.1f".format(measuredDH)}",
                    )
                    if (stateOk && actualOk && decorStable) {
                        success = true
                        break
                    }
                    dw = measuredDW
                    dh = measuredDH
                }
                if (!success) {
                    println("[PonifyUi] window resize warning: reason=$reason tile=${tileW}x${tileH} decor=${decorW}x${decorH} actual=${window.width}x${window.height}")
                }
                // Update the minimum only after the target resize, so AWT never clamps upward before it.
                window.minimumSize = java.awt.Dimension(
                    (WindowMemory.MIN_SIZE.width.value * ratio).toInt(),
                    (WindowMemory.MIN_SIZE.height.value * ratio).toInt(),
                )
                return dw to dh
            }
            // Single niri poll loop: display/scale, startup/display-change maximize, and tile resize
            // sync (manual maximize/resize included). 600 ms keeps reaction under a second without
            // spawning niri commands when nothing changes.
            LaunchedEffect(display.isNiri) {
                if (!display.isNiri) return@LaunchedEffect
                var startupMaximizeDone = false
                var lastTileW = -1f
                var lastTileH = -1f
                var decorW = 0f
                var decorH = 0f
                var lastAmbiguityKey = ""
                var lastSkipKey = ""
                while (isActive) {
                    val poll = withContext(Dispatchers.IO) {
                        runCatching {
                            com.varuna.rustify.platform.SpotikUiScaleResolver.pollSnapshot(SpotikMode.APP_NAME)
                        }.getOrNull()
                    }
                    val snapshot = poll?.snapshot
                    if (snapshot == null) {
                        val reason = poll?.skippedReason
                        if (reason != null) {
                            val key = "skip:$reason"
                            if (key != lastSkipKey) {
                                lastSkipKey = key
                                println("[PonifyUi] niri snapshot skipped: $reason attempts=${poll.attempts}")
                            }
                        }
                    } else {
                        lastSkipKey = ""
                        val next = snapshot.display
                        val prev = currentDisplay
                        val displayChanged = next.niriOutput != prev.niriOutput ||
                            abs(next.scale - prev.scale) > 0.0001f ||
                            next.niriLogicalWidth != prev.niriLogicalWidth ||
                            next.niriLogicalHeight != prev.niriLogicalHeight ||
                            next.source != prev.source
                        if (displayChanged) {
                            println(com.varuna.rustify.platform.SpotikUiScaleResolver.describe(next))
                            println(
                                "[PonifyUi] monitor change: output=${prev.niriOutput ?: "-"}->${next.niriOutput ?: "-"} " +
                                    "scale=${"%.4f".format(prev.scale)}->${"%.4f".format(next.scale)} " +
                                    "logical=${prev.niriLogicalWidth ?: 0}x${prev.niriLogicalHeight ?: 0}->${next.niriLogicalWidth ?: 0}x${next.niriLogicalHeight ?: 0}",
                            )
                            currentDisplay = next
                        }
                        val win = snapshot.window
                        if (win != null) {
                            if (snapshot.candidates > 1) {
                                val key = "${snapshot.candidates}:${win.id}"
                                if (key != lastAmbiguityKey) {
                                    lastAmbiguityKey = key
                                    println(
                                        "[PonifyUi] niri window ambiguity: title=${SpotikMode.APP_NAME} " +
                                            "candidates=${snapshot.candidates} chosen=${win.id} focused=${win.focused}",
                                    )
                                }
                            }
                            var tileW = win.tileWidth
                            var tileH = win.tileHeight
                            if (!startupMaximizeDone || displayChanged) {
                                val display = currentDisplay
                                val full = com.varuna.rustify.platform.SpotikUiScaleResolver.isNiriTileFull(
                                    tileW, tileH, display.niriLogicalWidth ?: 0, display.niriLogicalHeight ?: 0,
                                )
                                if (!full) {
                                    val updated = withContext(Dispatchers.IO) {
                                        runCatching {
                                            com.varuna.rustify.platform.SpotikUiScaleResolver.maximizeNiriWindowIfNeeded(
                                                info = display,
                                                log = { line -> println(line) },
                                                force = true,
                                            )
                                        }.getOrNull()
                                    }
                                    if (updated != null && updated.id == win.id) {
                                        tileW = updated.tileWidth
                                        tileH = updated.tileHeight
                                    }
                                } else {
                                    println(
                                        "[PonifyUi] niri tile already full window=${win.id} tile=${tileW}x${tileH} " +
                                            "logical=${display.niriLogicalWidth}x${display.niriLogicalHeight}",
                                    )
                                }
                                startupMaximizeDone = true
                            }
                            val display = currentDisplay
                            val ratio = display.windowStateRatio
                            val tileChanged = abs(tileW - lastTileW) > 0.5f || abs(tileH - lastTileH) > 0.5f
                            val insets = window.insets
                            val expected = com.varuna.rustify.platform.SpotikUiScaleResolver.windowStateSizeForTile(
                                tileLogicalWidth = (tileW - decorW).coerceAtLeast(1f),
                                tileLogicalHeight = (tileH - decorH).coerceAtLeast(1f),
                                ratio = ratio,
                                insetPxX = (insets.left + insets.right).toFloat(),
                                insetPxY = (insets.top + insets.bottom).toFloat(),
                                awtScale = display.awtScale.coerceAtLeast(0.1f),
                            )
                            val stateMismatch = abs(windowState.size.width.value - expected.first) > 1.5f ||
                                abs(windowState.size.height.value - expected.second) > 1.5f
                            if (displayChanged || tileChanged || stateMismatch) {
                                val reason = when {
                                    displayChanged -> "display-change"
                                    tileChanged -> "tile-change"
                                    else -> "state-sync"
                                }
                                val measured = applyNiriTileSize(win.id, tileW, tileH, ratio, reason, decorW, decorH)
                                decorW = measured.first
                                decorH = measured.second
                                lastTileW = tileW
                                lastTileH = tileH
                            }
                        }
                    }
                    delay(600)
                }
            }
            // Kept as the user leaves it, a moment after they stop moving it.
            LaunchedEffect(windowState) {
                snapshotFlow { listOf(windowState.placement, windowState.position, windowState.size, windowState.isMinimized) }
                    .collectLatest {
                        delay(500)
                        runCatching {
                            val ratio = currentDisplay.windowStateRatio
                            WindowMemory.save(windowState, ratio, saveGeometry = !currentDisplay.isNiri)
                        }
                    }
            }
            // Up and in front: a second launch, a link, the tray, the Dock, the media overlay.
            LaunchedEffect(Unit) {
                DesktopLinks.raiseRequests.collect {
                    windowVisible = true
                    window.isVisible = true
                    windowState.isMinimized = false
                    window.toFront()
                    // Windows keeps a window from taking the foreground on its own; a moment on top
                    // is what lets it come up over the browser that opened the link.
                    window.isAlwaysOnTop = true
                    window.isAlwaysOnTop = false
                    window.requestFocus()
                }
            }
            // The window's native handle is what Windows attaches the media overlay to.
            val handle = window.windowHandle
            LaunchedEffect(handle) { com.varuna.rustify.engine.WindowStyle.darkFrame(handle) }
            LaunchedEffect(handle) {
                MediaKeys.run(
                    player = player,
                    windowHandle = handle,
                    onRaise = DesktopLinks::raise,
                    onQuit = ::quit,
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.varuna.rustify.ui.LocalAppPlatform provides appPlatform,
                com.varuna.rustify.ui.LocalAppServices provides appServices,
                com.varuna.rustify.player.LocalPlayer provides controller,
            ) {
                // The repository the phone's screens read, created once the core knows its folders.
                val repo = remember(ready) {
                    if (ready) com.varuna.rustify.bridge.SpotifyRepository(appPlatform, com.varuna.rustify.ui.DesktopLocalMusicScanner()) else null
                }
                androidx.compose.runtime.SideEffect { mcpHost?.repo?.set(repo) }
                androidx.compose.runtime.key(language) {
                    com.varuna.rustify.ui.RememberStringEnvironment()
                    RustifyTheme {
                        androidx.compose.foundation.layout.Box {
                            // The phone's app, as the tablet lays it out (docs serie-4.x/26).
                            if (repo != null) {
                                com.varuna.rustify.ui.RustifyApp(
                                    spotifyRepo = repo,
                                    shell = shell,
                                    intentFlow = DesktopLinks.intents,
                                )
                            }
                            com.varuna.rustify.ui.Toasts(appPlatform.toasts, androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        }
    }
}
