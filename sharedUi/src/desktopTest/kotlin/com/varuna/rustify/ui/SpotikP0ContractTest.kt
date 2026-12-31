package com.varuna.rustify.ui

import com.varuna.rustify.Screen
import com.varuna.rustify.platform.SpotikMode
import com.varuna.rustify.platform.SpotikSecrets
import com.varuna.rustify.ui.screens.LibraryTab
import com.varuna.rustify.ui.screens.visibleSettingsIndex
import com.varuna.rustify.util.AppLinksHosts
import com.varuna.rustify.util.ProblemReport
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P0 contract: Spotik rebranding, disabled upstream integrations, hidden UI sections, token fallback. */
class SpotikP0ContractTest {
    private fun repoRoot(): File {
        System.getProperty("spotik.repoRoot")?.let { return File(it) }
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null && !File(dir, "settings.gradle.kts").isFile) dir = dir.parentFile
        return dir ?: error("repo root not found")
    }

    private fun stripComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        var inString = false
        var quote = '\u0000'
        while (i < source.length) {
            val c = source[i]
            val n = source.getOrNull(i + 1)
            if (inString) {
                out.append(c)
                if (c == '\\' && i + 1 < source.length) {
                    out.append(source[i + 1]); i += 2; continue
                }
                if (c == quote) inString = false
                i++; continue
            }
            if (c == '"' || c == '\'') {
                inString = true; quote = c; out.append(c); i++; continue
            }
            if (c == '/' && n == '/') {
                while (i < source.length && source[i] != '\n') i++
                continue
            }
            if (c == '/' && n == '*') {
                i += 2
                while (i + 1 < source.length && !(source[i] == '*' && source[i + 1] == '/')) i++
                i += 2
                continue
            }
            out.append(c); i++
        }
        return out.toString()
    }

    @Test
    fun spotikIdentifiersAndIntegrationSwitches() {
        assertEquals("Ponify", SpotikMode.APP_NAME)
        assertEquals("fun.r4r1ty.ponify", SpotikMode.APP_ID)
        assertEquals("fun.r4r1ty.ponify.desktop", SpotikMode.DESKTOP_FILE)
        assertEquals("fun.r4r1ty.ponify", SpotikMode.MPRIS_DBUS_NAME)
        assertEquals("org.mpris.MediaPlayer2.fun.r4r1ty.ponify", SpotikMode.MPRIS_BUS_NAME)
        assertEquals("fun.r4r1ty.ponify", SpotikMode.KEYRING_SERVICE)
        assertFalse(SpotikMode.UPDATES)
        assertFalse(SpotikMode.PROBLEM_REPORT)
        assertFalse(SpotikMode.MCP)
        assertFalse(SpotikMode.SERVER_LINK)
        assertFalse(SpotikMode.URL_SCHEME)
        assertFalse(SpotikMode.VOICE_MODEL_DOWNLOAD)
        assertFalse(SpotikMode.SPOTIFY)
        assertFalse(SpotikMode.YOUTUBE_MUSIC)
        assertFalse(SpotikMode.DRIVE)
        assertFalse(SpotikMode.DJ_AI)
        assertFalse(SpotikMode.PODCASTS)
        assertFalse(SpotikMode.RADIO)
        assertFalse(SpotikMode.WEAR)
    }

    @Test
    fun dataConfigStateAndTokenPathsAreSpotikOwned() {
        // Resolve AppDirs in an isolated child JVM with temporary XDG/HOME so no real ~/.config/ponify
        // (or ~/.local/share/ponify etc.) is ever created by this test.
        val tmp = Files.createTempDirectory("ponify-p0-paths")
        try {
            val home = File(tmp.toFile(), "home").apply { mkdirs() }
            val dataBase = File(tmp.toFile(), "xdg-data")
            val configBase = File(tmp.toFile(), "xdg-config")
            val stateBase = File(tmp.toFile(), "xdg-state")
            val cacheBase = File(tmp.toFile(), "xdg-cache")
            val expectedData = File(dataBase, "ponify")
            val expectedConfig = File(configBase, "ponify")
            val expectedState = File(stateBase, "ponify")
            val expectedCache = File(cacheBase, "ponify")

            val java = File(System.getProperty("java.home"), "bin/java").absolutePath
            val classpath = System.getProperty("java.class.path")
            val pb = ProcessBuilder(java, "-Duser.home=${home.absolutePath}", "-cp", classpath, "com.varuna.rustify.ui.PonifyPathsProbeKt")
            pb.redirectErrorStream(true)
            pb.environment().apply {
                remove("PONIFY_PORTABLE_DIR")
                remove("XDG_DATA_HOME"); remove("XDG_CONFIG_HOME"); remove("XDG_STATE_HOME"); remove("XDG_CACHE_HOME")
                put("HOME", home.absolutePath)
                put("XDG_DATA_HOME", dataBase.absolutePath)
                put("XDG_CONFIG_HOME", configBase.absolutePath)
                put("XDG_STATE_HOME", stateBase.absolutePath)
                put("XDG_CACHE_HOME", cacheBase.absolutePath)
            }
            val process = pb.start()
            val output = process.inputStream.bufferedReader().readText()
            val code = process.waitFor()
            assertEquals(0, code, "probe failed:\n$output")
            val values = output.lineSequence().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            fun check(key: String, expected: File) = assertEquals(expected.absolutePath, values[key], "AppDirs.$key")

            check("data", expectedData)
            check("config", expectedConfig)
            check("state", expectedState)
            check("cache", expectedCache)
            assertEquals("ponify", values["dataName"])
            assertEquals("ponify", values["configName"])
            assertEquals("ponify", values["stateName"])
            assertEquals("ponify", values["cacheName"])
            check("database", File(File(expectedData, "ponify"), "ponify.sqlite"))
            check("tokenFile", File(expectedConfig, "token"))
            check("configFile", File(expectedConfig, "config.json"))
            check("syncLock", File(expectedState, "sync.lock"))
            check("appLog", File(expectedState, "app.log"))
            assertTrue(expectedData.isDirectory && expectedConfig.isDirectory && expectedState.isDirectory && expectedCache.isDirectory)
            val all = values.values.joinToString("\n")
            assertFalse("/rustify" in all, "rustify path leaked: $all")
            assertFalse("/spotik" in all, "spotik path leaked: $all")
            assertFalse(File(home, ".config/ponify").exists(), "XDG override must avoid real home config")
            assertFalse(File(home, ".local/share/ponify").exists(), "XDG override must avoid real home data")
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun tokenFallbackIs0600AndMissingErrorExplainsKeyringFallback() {
        assertEquals("fun.r4r1ty.ponify", SpotikSecrets.SERVICE)
        assertEquals("service", SpotikSecrets.SERVICE_ATTRIBUTE)
        assertEquals("username", SpotikSecrets.USERNAME_ATTRIBUTE)

        val dir = Files.createTempDirectory("spotik-p0-contract-token")
        try {
            val target = dir.resolve("nested/ponify/token").toFile()
            val missing = runCatching { SpotikSecrets.readTokenFallback(target) }.exceptionOrNull()
            assertTrue(missing is IllegalStateException, "missing token should be IllegalStateException")
            val msg = missing.message.orEmpty()
            assertTrue("Secret Service" in msg && "0600" in msg && "token" in msg, msg)

            SpotikSecrets.writeTokenFallback("ponify-test-token", target)
            val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            val dirOwnerOnly = ownerOnly + PosixFilePermission.OWNER_EXECUTE
            assertEquals(ownerOnly, Files.getPosixFilePermissions(target.toPath()))
            assertEquals(dirOwnerOnly, Files.getPosixFilePermissions(target.parentFile.toPath()))
            assertEquals("ponify-test-token", SpotikSecrets.readTokenFallback(target))

            Files.setPosixFilePermissions(
                target.toPath(),
                ownerOnly + setOf(PosixFilePermission.GROUP_READ, PosixFilePermission.OTHERS_READ),
            )
            val unsafe = runCatching { SpotikSecrets.readTokenFallback(target) }.exceptionOrNull()
            assertTrue(unsafe is IllegalStateException && "0600" in unsafe.message.orEmpty(), unsafe?.toString())
        } finally {
            dir.toFile().deleteRecursively()
        }
        assertFalse(dir.toFile().exists(), "temp token directory should be cleaned up")
    }

    @Test
    fun spotikModePolicyHidesUpstreamSectionsAndNavigation() {
        val slots = SpotikUiPolicy.settingsSlots()
        assertFalse(SettingsSlot.DJ in slots)
        assertFalse(SettingsSlot.ACCOUNTS in slots)
        assertFalse(SettingsSlot.DEVICES in slots)
        assertFalse(SettingsSlot.BACKUP in slots)
        assertTrue(SettingsSlot.LOOK in slots && SettingsSlot.SOUND in slots && SettingsSlot.SOURCES in slots)
        assertTrue(SpotikUiPolicy.showLibraryTab(LibraryTab.LOCAL))
        assertFalse(SpotikUiPolicy.showLibraryTab(LibraryTab.YTMUSIC))
        assertFalse(SpotikUiPolicy.showLibraryTab(LibraryTab.PLAYLISTS))
        assertTrue(SpotikUiPolicy.forceLocalMusicEnabled())
        assertFalse(SpotikUiPolicy.showLibraryMenu())
        assertTrue(SpotikUiPolicy.showSettingsShortcutInLibrary)
        assertEquals(Screen.Library, SpotikUiPolicy.startScreen)
        assertTrue(SpotikUiPolicy.showNavDestination(Screen.Library))
        assertTrue(SpotikUiPolicy.showNavDestination(Screen.Home))
        assertTrue(SpotikUiPolicy.showNavDestination(Screen.Search))
        assertTrue(SpotikUiPolicy.showPaletteDestination(Screen.Library))
        assertTrue(SpotikUiPolicy.showPaletteDestination(Screen.Settings))
        assertFalse(SpotikUiPolicy.showPaletteDestination(Screen.LogViewer))
        assertTrue(SpotikUiPolicy.showPaletteDestination(Screen.Home))
        assertTrue(SpotikUiPolicy.showPaletteDestination(Screen.Search))
        assertFalse(SpotikUiPolicy.showPaletteDestination(Screen.Dj))
        assertTrue(SpotikUiPolicy.showPaletteGlobalSearch())
        assertFalse(SpotikUiPolicy.showUpstreamOverlays())
        assertFalse(SpotikUiPolicy.showCrashPrompt())
        assertFalse(SpotikUiPolicy.showStartupEffects())
        assertFalse(SpotikUiPolicy.showKaraokeAndDj())
        assertFalse(SpotikUiPolicy.showRadioAndPodcasts())
        assertFalse(SpotikUiPolicy.showYoutubeMusic())
        assertFalse(SpotikUiPolicy.showRustifyLinkSettings())
        assertFalse(SpotikUiPolicy.showAutoDownloads())
        assertFalse(SpotikUiPolicy.showUpstreamSources())
        assertFalse(SpotikUiPolicy.showAdvancedTools())
        assertFalse(SpotikUiPolicy.showAlarm())
        assertTrue(SpotikUiPolicy.useSpotikVersionLine())
        assertFalse(SpotikUiPolicy.showDesktopSection("updates"))
        assertFalse(SpotikUiPolicy.showDesktopSection("mcp"))
        assertFalse(SpotikUiPolicy.showDesktopSection("casting"))
        assertFalse(SpotikUiPolicy.showDesktopSection("customDownload"))
        assertFalse(SpotikUiPolicy.showDesktopSection("spotifyHashInspector"))
        val visible = visibleSettingsIndex(AppPlatform.Kind.DESKTOP)
        assertTrue(visible.isNotEmpty())
        assertTrue(visible.all { SpotikUiPolicy.showSettingsSlot(it.slot) }, "hidden slot leaked into settings index")
        assertTrue(visible.none { it.slot == SettingsSlot.ACCOUNTS || it.slot == SettingsSlot.DEVICES || it.slot == SettingsSlot.BACKUP })
    }

    @Test
    fun noUpstreamNetworkInSpotikMode() {
        assertFalse(DesktopUpdate.ENABLED)
        assertFalse(UrlScheme.ENABLED)
        assertFalse(ProblemReport.ENABLED)
        assertEquals("", ProblemReport.RELAY)
        assertEquals("", ProblemReport.issueAddress("a & b"))

        val update = DesktopUpdate.UpdateInfo(
            tag = "v1",
            title = "v1",
            body = "notes",
            htmlUrl = "https://github.com/PabloSoage/Rustify/releases/tag/v1",
            asset = "Rustify-1-linux-x86_64.rpm",
            file = DesktopUpdate.Package(
                "https://github.com/PabloSoage/Rustify/releases/download/v1/Rustify-1-linux-x86_64.rpm",
                "00".repeat(32),
                1,
            ),
        )
        val requested = mutableListOf<URI>()
        val previous = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                if (uri != null) requested += uri
                return listOf(Proxy.NO_PROXY)
            }
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) = Unit
        })
        try {
            assertNull(runBlocking { DesktopUpdate.check("6.1.2") })
            val downloadError = runCatching { runBlocking { DesktopUpdate.download(update) {} } }.exceptionOrNull()
            assertTrue(downloadError is IllegalStateException, "DesktopUpdate.download must be disabled")
            assertFalse(runBlocking { DesktopUpdate.open(File("/tmp/spotik-should-not-open.rpm")) })
            val reportError = runCatching {
                runBlocking { ProblemReport.send("report body", "contact") }
            }.exceptionOrNull()
            assertTrue(reportError is IllegalStateException, "ProblemReport.send must be disabled")
            UrlScheme.registerIfNeeded()
            assertFalse(DesktopLinks.offer("https://github.com/PabloSoage/Rustify"))
            assertFalse(DesktopLinks.offer("https://github.com/sponsors/PabloSoage"))
            assertFalse(DesktopLinks.offer("https://api.github.com/repos/PabloSoage/Rustify/releases"))
        } finally {
            ProxySelector.setDefault(previous)
        }
        assertTrue(requested.isEmpty(), "unexpected network in spotikMode: $requested")
    }

    @Test
    fun userVisibleResourcesUsePonifyBranding() {
        val root = repoRoot()
        val bad = mutableListOf<String>()
        for (dir in listOf("sharedUi/src/commonMain/composeResources", "app/src/main/res")) {
            val base = File(root, dir)
            base.walkTopDown().filter { it.isFile && it.extension == "xml" }.forEach { file ->
                val text = file.readText()
                val rel = file.relativeTo(root).path
                if ("Spotik" in text || "fun.r4r1ty.spotik" in text) bad += rel
                if (file.name == "strings.xml" && file.parentFile.name.startsWith("values")) {
                    val appName = Regex("""<string name="app_name">([^<]*)</string>""")
                        .find(text)?.groupValues?.get(1)
                    if (appName != null && appName != "Ponify") bad += "$rel: app_name=$appName"
                }
            }
        }
        assertTrue(bad.isEmpty(), "old branding in user-visible resources:\n" + bad.joinToString("\n"))
        val resRoot = File(root, "sharedUi/src/commonMain/composeResources")
        for (dir in listOf("values", "values-ru", "values-de", "values-es", "values-fr", "values-it", "values-ja", "values-pt", "values-zh")) {
            val f = File(resRoot, "$dir/strings_ponify.xml")
            assertTrue(f.isFile, "missing $dir/strings_ponify.xml")
            val text = f.readText()
            assertTrue("Ponify" in text && "Spotik" !in text, "$dir/strings_ponify.xml branding")
            assertTrue("ponify_liked_title" in text && "ponify_sync_title" in text, "$dir/strings_ponify.xml keys")
        }
        assertTrue("Liked songs" in File(resRoot, "values/strings_ponify.xml").readText(), "English base strings")
        assertTrue("Любимые песни" in File(resRoot, "values-ru/strings_ponify.xml").readText(), "Russian translations")
    }

    @Test
    fun runtimeSourcesHaveNoUpstreamIdentifiersOrUrls() {
        val root = repoRoot()
        val files = listOf(
            "sharedUi/src/commonMain", "sharedUi/src/desktopMain",
            "shared/src/commonMain", "shared/src/desktopMain",
            "desktopApp/src", "core_engine/src",
            "spotik-core/src/desktopMain", "spotik-core/src/commonMain",
            "app/src/main/java", "app/src/main/kotlin",
        ).filter { File(root, it).exists() }.flatMap { dir ->
            File(root, dir).walkTopDown().filter { it.isFile && it.extension in setOf("kt", "rs", "java") }.toList()
        }
        val forbidden = listOf(
            "api.github.com/repos/PabloSoage",
            "github.com/PabloSoage/Rustify",
            "github.com/sponsors/PabloSoage",
            "org.mpris.MediaPlayer2.rustify",
            "fun.r4r1ty.spotik",
            "Spotik Linux",
            "COM.VARUNA.RUSTIFY",
            "rustify-music.github.io",
            "pablosoage.github.io",
        )
        val hits = mutableListOf<String>()
        for (file in files) {
            val rel = file.relativeTo(root).path
            if (rel.endsWith("jni_bridge.rs")) continue // JNI symbol names use the Kotlin namespace
            val code = stripComments(file.readText())
            val codeNoPackage = code.lineSequence().filterNot { it.trimStart().startsWith("package ") || it.trimStart().startsWith("import ") }.joinToString("\n")
            for (needle in forbidden) if (needle in codeNoPackage) hits += "$rel: $needle"
            if (rel.endsWith("secrets.rs") && "com.varuna.rustify" in codeNoPackage) hits += "$rel: SERVICE com.varuna.rustify"
            if (rel.endsWith("AppDirs.kt") && "rustify" in codeNoPackage.lowercase()) hits += "$rel: rustify path"
            if (rel.endsWith("DesktopStores.kt") && "com/varuna/rustify" in codeNoPackage) hits += "$rel: rustify prefs node"
            if (rel.endsWith("UrlScheme.kt") && ("x-scheme-handler" in codeNoPackage || "rustify" in codeNoPackage.lowercase())) {
                hits += "$rel: URL scheme registration"
            }
        }
        assertTrue(hits.isEmpty(), "upstream runtime remnants:\n" + hits.joinToString("\n"))

        assertTrue(AppLinksHosts.verifiedHosts.isEmpty(), "Android wrapper hosts must be removed")
        assertEquals("", AppLinksHosts.DEFAULT_HOST)

        val appGradle = File(root, "app/build.gradle.kts").readText()
        assertTrue("applicationId = \"fun.r4r1ty.ponify\"" in appGradle, "Android applicationId must be Ponify's")
        assertTrue("namespace = \"com.varuna.rustify\"" in appGradle, "Kotlin namespace must stay unchanged")
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertFalse("android:scheme=\"rustify\"" in manifest, "rustify:// registration must be removed")
        assertFalse("rustify-music.github.io" in manifest, "upstream App Link host must be removed")
        assertFalse("pablosoage.github.io" in manifest, "upstream App Link host must be removed")
        val desktopBuild = File(root, "desktopApp/build.gradle.kts").readText()
        assertTrue("fun.r4r1ty.ponify.desktop" in desktopBuild)
        assertTrue("packageName = \"ponify-linux\"" in desktopBuild)
        assertTrue("hicolor/512x512/apps" in desktopBuild)
        assertTrue("bundleID = \"fun.r4r1ty.ponify\"" in desktopBuild)
        assertFalse("bundleID = \"com.varuna.rustify.desktop\"" in desktopBuild)
        assertFalse("CFBundleURLSchemes" in desktopBuild)
        val notice = File(root, "NOTICE").readText()
        assertTrue("opus-pure 0.2.7" in notice && "BSD-3-Clause" in notice && "Stephen Berry" in notice)
        val media = File(root, "core_engine/src/media_controls.rs").readText()
        assertTrue("dbus_name: \"fun.r4r1ty.ponify\"" in media)
        assertFalse("dbus_name: \"rustify\"" in media)
        val secrets = File(root, "core_engine/src/secrets.rs").readText()
        assertTrue("pub const SERVICE: &str = \"fun.r4r1ty.ponify\"" in secrets)
        val voice = File(root, "core_engine/src/voice/mod.rs").readText()
        assertTrue("MODEL_DOWNLOAD_ENABLED: bool = false" in voice)
        assertFalse("PabloSoage" in voice)
    }

    @Test
    fun upstreamNetworkAndUpdaterPathsKeepTheirGuards() {
        val root = repoRoot()
        val appUpdate = File(root, "app/src/main/java/com/varuna/rustify/update/AppUpdate.kt").readText()
        assertTrue("const val ENABLED = false" in appUpdate, "Android updater must be disabled")
        assertTrue("if (!ENABLED) return@withContext null" in appUpdate, "AppUpdate.check must return before network")
        assertTrue("check(ENABLED)" in appUpdate, "AppUpdate.download/getJson must guard before network")
        val openReleaseGuard = Regex("fun openReleasePage\\([^)]*\\) \\{\\s*if \\(!ENABLED\\) return")
        assertTrue(openReleaseGuard.containsMatchIn(appUpdate), "openReleasePage must be disabled before opening a URL")
        assertFalse("api.github.com" in appUpdate)
        assertFalse("github.com" in appUpdate)
    }

    @Test
    fun realUiScreensUseThePolicyInsteadOfBypassingIt() {
        val root = repoRoot()
        fun source(rel: String): String = File(root, rel).readText()
        val rustifyApp = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/RustifyApp.kt")
        for (call in listOf(
            "SpotikUiPolicy.startScreen",
            "SpotikUiPolicy.showNavDestination",
            "SpotikUiPolicy.showStartupEffects",
            "SpotikUiPolicy.showCrashPrompt",
            "SpotikUiPolicy.showLibraryTab",
        )) assertTrue(call in rustifyApp, "RustifyApp must use $call")
        assertFalse("SpotikMode.ENABLED" in rustifyApp, "RustifyApp must not bypass SpotikUiPolicy")
        assertTrue("com.varuna.rustify.ui.screens.AppOverlays(shell, host)" in rustifyApp, "overlays must still be drawn (palette/visualizer)")

        val palette = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/CommandPalette.kt")
        for (call in listOf(
            "SpotikUiPolicy.showUpstreamOverlays",
            "SpotikUiPolicy.showPaletteDestination",
            "SpotikUiPolicy.showPaletteGlobalSearch",
        )) assertTrue(call in palette, "CommandPalette must use $call")
        assertTrue("if (Overlays.palette) CommandPalette" in palette)
        assertTrue("if (Overlays.visualizer) Visualizer" in palette)

        val library = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/LibraryScreen.kt")
        for (call in listOf(
            "SpotikUiPolicy.showLibraryTab",
            "SpotikUiPolicy.showLibraryMenu",
            "SpotikUiPolicy.showYoutubeMusic",
            "SpotikUiPolicy.showSettingsShortcutInLibrary",
            "SpotikUiPolicy.forceLocalMusicEnabled",
        )) assertTrue(call in library, "LibraryScreen must use $call")
        assertFalse("SpotikMode.ENABLED" in library)

        val settingsRoot = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsRoot.kt")
        for (call in listOf(
            "SpotikUiPolicy.showSettingsSlot",
            "SpotikUiPolicy.showKaraokeAndDj",
            "SpotikUiPolicy.showRadioAndPodcasts",
            "SpotikUiPolicy.showRustifyLinkSettings",
            "SpotikUiPolicy.showAutoDownloads",
            "SpotikUiPolicy.showUpstreamSources",
            "SpotikUiPolicy.showAdvancedTools",
            "SpotikUiPolicy.showAlarm",
            "SpotikUiPolicy.useSpotikVersionLine",
            "visibleSettingsIndex",
        )) assertTrue(call in settingsRoot, "SettingsRoot must use $call")
        assertFalse("SpotikMode.ENABLED" in settingsRoot)

        val localMusic = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsLocalMusicSections.kt")
        assertTrue("SpotikUiPolicy.showYoutubeMusic" in localMusic)
        assertFalse("SpotikMode.ENABLED" in localMusic)

        val settingsIndex = source("sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsIndex.kt")
        for (call in listOf(
            "SpotikUiPolicy.showRadioAndPodcasts",
            "SpotikUiPolicy.showKaraokeAndDj",
            "SpotikUiPolicy.showUpstreamSources",
            "SpotikUiPolicy.showAutoDownloads",
            "SpotikUiPolicy.showRustifyLinkSettings",
            "SpotikUiPolicy.showYoutubeMusic",
        )) assertTrue(call in settingsIndex, "SettingsIndex must use $call")
        assertFalse("SpotikMode.ENABLED" in settingsIndex)

        val desktopShell = source("sharedUi/src/desktopMain/kotlin/com/varuna/rustify/ui/DesktopAppShell.kt")
        assertTrue("SpotikUiPolicy.showStartupEffects" in desktopShell)
        assertTrue("SpotikUiPolicy.showDesktopSection" in desktopShell)
        assertFalse("SpotikMode.ENABLED" in desktopShell)

        val desktopSections = source("sharedUi/src/desktopMain/kotlin/com/varuna/rustify/ui/DesktopSettingsSections.kt")
        assertTrue("SpotikUiPolicy.showDesktopSection" in desktopSections)
        assertFalse("SpotikMode.ENABLED" in desktopSections)

        val androidSettings = source("app/src/main/java/com/varuna/rustify/ui/screens/SettingsScreen.kt")
        assertTrue("SpotikUiPolicy.showUpstreamSources" in androidSettings)
        assertFalse("SpotikMode.ENABLED" in androidSettings)
    }
}
