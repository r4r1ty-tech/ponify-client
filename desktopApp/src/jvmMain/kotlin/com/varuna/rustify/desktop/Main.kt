// desktopApp/src/jvmMain/kotlin/com/varuna/rustify/desktop/Main.kt
package com.varuna.rustify.desktop

import kotlinx.coroutines.launch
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
    val niriHiDpi = display.isNiri && display.scale > 1.05f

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
        val niriLogicalW = display.niriLogicalWidth
        val niriLogicalH = display.niriLogicalHeight
        val initialLogicalSize = if (niriHiDpi && niriLogicalW != null && niriLogicalH != null) {
            DpSize(niriLogicalW.dp, niriLogicalH.dp)
        } else {
            savedWindow.size
        }
        val initialPosition = if (display.isNiri) WindowPosition.PlatformDefault
        else scaleWindowPosition(savedWindow.position, geometryRatio)
        val windowState = rememberWindowState(
            placement = savedWindow.placement,
            position = initialPosition,
            size = DpSize(
                (initialLogicalSize.width.value * geometryRatio).dp,
                (initialLogicalSize.height.value * geometryRatio).dp,
            ),
        )
        // Hidden, not closed, when closing keeps the music playing: the tray brings it back.
        var windowVisible by remember { mutableStateOf(true) }
        val traySupported = remember { DesktopSettings.traySupported }

        // Closing waits, briefly, for the last listen to be stored and scrobbled and the Jam room to
        // be told: launched and then exited, all three were lost.
        fun quit() {
            runCatching {
                val ratio = currentDisplay.windowStateRatio
                val hiDpi = currentDisplay.isNiri && currentDisplay.scale > 1.05f
                WindowMemory.save(windowState, ratio, saveGeometry = !hiDpi)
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
                    val hiDpi = currentDisplay.isNiri && currentDisplay.scale > 1.05f
                    WindowMemory.save(windowState, ratio, saveGeometry = !hiDpi)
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

        val shortcuts = remember { Shortcuts(controller, { player.ui.value.volume }, player::setVolume) }
        Window(
            onCloseRequest = ::closeRequested,
            title = SpotikMode.APP_NAME,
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
            // niri tiles new columns at the default 1/2 width; on HiDPI maximize the column so the
            // window fills the output (no-op on 1x/X11/Xvfb)
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    com.varuna.rustify.platform.SpotikUiScaleResolver.maximizeNiriWindowIfNeeded(display)
                }
            }
            // Follow the output the window is on: moving between monitors with different niri scale
            // re-resolves Density, min/current window sizes, saved geometry and maximize-column.
            LaunchedEffect(display.isNiri) {
                if (!display.isNiri) return@LaunchedEffect
                while (isActive) {
                    delay(1500)
                    val next = withContext(Dispatchers.IO) {
                        runCatching { com.varuna.rustify.platform.SpotikUiScaleResolver.resolveCurrent(SpotikMode.APP_NAME) }.getOrNull()
                    } ?: continue
                    val prev = currentDisplay
                    val changed = next.niriOutput != prev.niriOutput ||
                        kotlin.math.abs(next.scale - prev.scale) > 0.0001f ||
                        next.niriLogicalWidth != prev.niriLogicalWidth ||
                        next.niriLogicalHeight != prev.niriLogicalHeight ||
                        next.source != prev.source
                    if (!changed) continue
                    println(com.varuna.rustify.platform.SpotikUiScaleResolver.describe(next))
                    println(
                        "[PonifyUi] monitor change: output=${prev.niriOutput ?: "-"}->${next.niriOutput ?: "-"} " +
                            "scale=${"%.4f".format(prev.scale)}->${"%.4f".format(next.scale)}",
                    )
                    currentDisplay = next
                    val ratio = next.windowStateRatio
                    val lw = next.niriLogicalWidth ?: 0
                    val lh = next.niriLogicalHeight ?: 0
                    window.minimumSize = java.awt.Dimension(
                        (WindowMemory.MIN_SIZE.width.value * ratio).toInt(),
                        (WindowMemory.MIN_SIZE.height.value * ratio).toInt(),
                    )
                    if (lw > 0 && lh > 0) {
                        windowState.size = DpSize((lw * ratio).dp, (lh * ratio).dp)
                    }
                    runCatching {
                        WindowMemory.save(windowState, ratio, saveGeometry = !(next.isNiri && next.scale > 1.05f))
                    }
                    if (next.isNiri) {
                        withContext(Dispatchers.IO) {
                            com.varuna.rustify.platform.SpotikUiScaleResolver.maximizeNiriWindowIfNeeded(
                                info = next,
                                log = { line -> println(line) },
                                force = true,
                            )
                        }
                    }
                }
            }
            // Kept as the user leaves it, a moment after they stop moving it.
            LaunchedEffect(windowState) {
                snapshotFlow { listOf(windowState.placement, windowState.position, windowState.size, windowState.isMinimized) }
                    .collectLatest {
                        delay(500)
                        runCatching {
                            val ratio = currentDisplay.windowStateRatio
                            val hiDpi = currentDisplay.isNiri && currentDisplay.scale > 1.05f
                            WindowMemory.save(windowState, ratio, saveGeometry = !hiDpi)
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
