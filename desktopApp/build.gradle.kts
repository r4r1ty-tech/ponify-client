// Rustify for Windows, Linux and macOS (docs 24 §2–§5, 25).
//
// Compose Multiplatform on a JVM, over the same core as the APK through the same JNI bridges, with
// the core's own audio engine (`desktop-audio`) instead of Media3. Opt-in from settings.gradle.kts:
//
//   ./gradlew -Prustify.desktop=true :desktopApp:run
//   ./gradlew -Prustify.desktop=true :desktopApp:packageDistributionForCurrentOS
//
// Packages, one host per format (jpackage cannot cross-build): Windows → .msi and .exe, Linux → .deb,
// .rpm and AppImage, macOS → .dmg. Each carries the core and the sign-in window (desktopApp/login)
// built for the host it was made on.

import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    jvm()

    sourceSets {
        jvmMain.dependencies {
            implementation(project(":shared"))
            implementation(project(":sharedUi"))
            implementation(project(":spotik-core"))
            // Since Compose Multiplatform 1.13 these carry the native binaries of every desktop OS
            // (packaging drops the others), so `compose.desktop.currentOs` is no longer needed.
            implementation(libs.compose.ui)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            // The player's icons (skip, pause, repeat...): the same Material set the phone draws.
            implementation(libs.compose.material.icons.extended)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

// --- THE ICONS IT DRAWS, NOT ALL OF THEM ---------------------------------------------------------
//
// Material's extended set is 11,000 icons in 38 MB, a third of every package, and Rustify draws under a
// hundred. The phone's R8 drops the rest by itself; here the library is rewritten with the icons the
// project's own classes name, and takes the whole one's place when the app runs or is packaged.
@CacheableTask
abstract class TrimIcons : DefaultTask() {
    @get:InputFiles @get:Classpath abstract val library: ConfigurableFileCollection
    @get:InputFiles @get:Classpath abstract val users: ConfigurableFileCollection
    @get:OutputFile abstract val out: RegularFileProperty

    @TaskAction
    fun trim() {
        val icon = Regex("androidx/compose/material/icons/[a-z]+/(?:[a-z]+/)?\\w+Kt")
        val used = HashSet<String>()
        fun read(classFile: ByteArray) = icon.findAll(String(classFile, Charsets.ISO_8859_1)).forEach { used += it.value + ".class" }
        users.files.forEach { file ->
            if (file.isDirectory) file.walk().filter { it.extension == "class" }.forEach { read(it.readBytes()) }
            else if (file.exists()) ZipFile(file).use { jar ->
                jar.entries().asSequence().filter { it.name.endsWith(".class") }.forEach { read(jar.getInputStream(it).readBytes()) }
            }
        }
        val written = HashSet<String>()
        ZipOutputStream(out.get().asFile.outputStream()).use { to ->
            library.files.forEach { file ->
                ZipFile(file).use { jar ->
                    jar.entries().asSequence().filter { it.name.endsWith(".class") }.forEach { entry ->
                        if (icon.matches(entry.name.removeSuffix(".class")) && entry.name !in used) return@forEach
                        if (!written.add(entry.name)) return@forEach
                        to.putNextEntry(ZipEntry(entry.name).apply { time = 0 })
                        jar.getInputStream(entry).use { it.copyTo(to) }
                        to.closeEntry()
                    }
                }
            }
        }
        // One missing is a window with nothing in it, and only when it opens.
        val missing = used + "androidx/compose/material/icons/Icons.class" - written
        check(used.isNotEmpty() && missing.isEmpty()) { "Icons the app draws and the package would lack: $missing" }
        logger.lifecycle("${used.size} icons kept")
    }
}

val iconsLibrary = libs.compose.material.icons.extended.get()
val trimIcons = tasks.register<TrimIcons>("trimIcons") {
    library.from(
        configurations.detachedConfiguration(
            // The common ones, and what they all stand on, are in -core.
            *listOf(iconsLibrary.name, iconsLibrary.name.replace("-extended", "-core")).map {
                dependencies.create("${iconsLibrary.group}:$it-desktop:${iconsLibrary.version}")
            }.toTypedArray()
        ).apply { isTransitive = false }
    )
    users.from(kotlin.jvm().compilations["main"].output.classesDirs)
    users.from(configurations.named("jvmCompileClasspath").map { classpath ->
        classpath.incoming.artifactView { componentFilter { it is ProjectComponentIdentifier } }.files
    })
    out.set(layout.buildDirectory.file("icons/material-icons-used.jar"))
}
configurations.named("jvmRuntimeClasspath") {
    exclude(group = iconsLibrary.group, module = iconsLibrary.name)
    exclude(group = iconsLibrary.group, module = "${iconsLibrary.name}-desktop")
}
dependencies { "jvmMainRuntimeOnly"(files(trimIcons)) }

// --- THE CORE, BUILT FOR THIS HOST ---------------------------------------------------------------
//
// cargo with `desktop-audio` into its own target directory (the Android ABIs keep theirs), then the
// library is copied where Compose puts per-OS resources: `<root>/<os>-<arch>/`. At run time the app
// finds it through the `compose.application.resources.dir` property (desktop/CoreLoader.kt).

val hostOs: String = System.getProperty("os.name").lowercase().let {
    when {
        it.contains("win") -> "windows"
        it.contains("mac") -> "macos"
        else -> "linux"
    }
}
val hostArch: String = System.getProperty("os.arch").lowercase().let {
    if (it == "aarch64" || it == "arm64") "arm64" else "x64"
}
val coreLibraryName: String = when (hostOs) {
    "windows" -> "core_engine.dll"
    "macos" -> "libcore_engine.dylib"
    else -> "libcore_engine.so"
}
// The app's versionName ("5.0.0b") as jpackage accepts it ("5.0.0"). Read from app/build.gradle.kts
// rather than repeated here, where it was once written by hand and stayed behind.
val appPackageVersion: String = run {
    val propName = providers.gradleProperty("ponify.versionName").orNull
    val name = propName ?: run {
        val appBuild = rootProject.file("app/build.gradle.kts").readText()
        Regex("""versionName\s*=\s*"([^"]+)"""").find(appBuild)?.groupValues?.get(1)
    }
    name?.let { Regex("""^\d+\.\d+\.\d+""").find(it)?.value }
        ?: error("No versionName of the form MAJOR.MINOR.PATCH found in gradle.properties or app/build.gradle.kts")
}

val coreTargetDir = rootProject.file("core_engine/target/desktop")
val cargoCommand: String = run {
    val exe = if (hostOs == "windows") "cargo.exe" else "cargo"
    val home = System.getenv("CARGO_HOME") ?: (System.getProperty("user.home") + "/.cargo")
    val installed = file("$home/bin/$exe")
    if (installed.exists()) installed.absolutePath else exe
}

val buildRustCoreDesktop = tasks.register<Exec>("buildRustCoreDesktop") {
    group = "rust"
    description = "Builds core_engine for this host with the desktop audio engine and media controls"
    workingDir = rootProject.file("core_engine")
    environment("CARGO_TARGET_DIR", coreTargetDir.absolutePath)
    commandLine(cargoCommand, "build", "--release", "--lib", "--features", "desktop-audio,media-controls,secure-store,window-style")
    inputs.dir(rootProject.file("core_engine/src"))
    inputs.file(rootProject.file("core_engine/Cargo.toml"))
    outputs.file(File(coreTargetDir, "release/$coreLibraryName"))
}

// --- THE SIGN-IN WINDOW, BUILT FOR THIS HOST -----------------------------------------------------
//
// rustify-login (desktopApp/login): the Spotify login page in the system's own webview, in a process
// of its own, answering the `sp_dc` cookie on standard output (DesktopAppShell.SignIn). It ships next
// to the core, in the same per-OS resources. A failed cargo build fails the desktop build; only
// `-Prustify.loginHelper=false` leaves it out, and then the app offers the pasted cookie alone.
// On Linux it builds against libwebkit2gtk-4.1-dev and libgtk-3-dev.

val loginHelperEnabled: Boolean =
    providers.gradleProperty("rustify.loginHelper").map { it.toBoolean() }.getOrElse(true)
val loginHelperName: String = if (hostOs == "windows") "rustify-login.exe" else "rustify-login"
val loginTargetDir: File = layout.buildDirectory.dir("login-target").get().asFile

val buildLoginHelper = tasks.register<Exec>("buildLoginHelper") {
    group = "rust"
    description = "Builds rustify-login, the Spotify sign-in window over the system's webview"
    enabled = loginHelperEnabled
    workingDir = project.file("login")
    environment("CARGO_TARGET_DIR", loginTargetDir.absolutePath)
    commandLine(cargoCommand, "build", "--release")
    inputs.dir(project.file("login/src"))
    inputs.file(project.file("login/Cargo.toml"))
    outputs.file(File(loginTargetDir, "release/$loginHelperName"))
}

val coreResources = layout.buildDirectory.dir("core-resources")

val copyRustCoreDesktop = tasks.register<Copy>("copyRustCoreDesktop") {
    group = "rust"
    dependsOn(buildRustCoreDesktop)
    from(File(coreTargetDir, "release/$coreLibraryName"))
    if (loginHelperEnabled) {
        dependsOn(buildLoginHelper)
        // Executable whatever the copy started from; the app also checks before running it.
        from(File(loginTargetDir, "release/$loginHelperName")) {
            filePermissions { unix("rwxr-xr-x") }
        }
    }
    from(rootProject.file("LICENSE")) { rename { "LICENSE" } }
    from(rootProject.file("NOTICE")) { rename { "NOTICE" } }
    from(rootProject.file("THIRD-PARTY-NOTICES")) { rename { "THIRD-PARTY-NOTICES" } }
    into(coreResources.map { it.dir("$hostOs-$hostArch") })
}

compose.desktop {
    application {
        mainClass = "com.varuna.rustify.desktop.MainKt"
        // Java's own choice for a PC is a server's: a heap that starts at 1/64 of the machine's memory
        // and a collector with a thread per core. Measured on a 32-thread PC with 64 GB (docs 37): 990 MB
        // taken by an app that keeps under 100 MB of objects, 399 with these and the archive below.
        // Only the JVM's quick compiler: a frame of a scrolling list takes the same (0.96 ms against 0.89),
        // and compiling everything a second time cost two to four times the processor while the app warmed up.
        jvmArgs("-XX:+UseSerialGC", "-Xms48m", "-XX:TieredStopAtLevel=1")

        nativeDistributions {
            // Per host, because jpackage only builds for the system it runs on, and because asking a
            // Mac for AppImage too makes packageDmg read packageAppImage's output undeclared (CI).
            when (hostOs) {
                "windows" -> targetFormats(TargetFormat.Msi, TargetFormat.Exe)
                "macos" -> targetFormats(TargetFormat.Dmg)
                // No TargetFormat.AppImage: since Compose 1.13 packageAppImage writes over the folder
                // createDistributable makes, without the app's resources, and every Linux package of
                // 5.8.1 to 5.8.3 left without the core (#4). The .AppImage file never needed it:
                // tools/desktop/make-appimage.sh wraps createDistributable's folder.
                else -> targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            }
            packageName = "Ponify"
            // jpackage wants MAJOR.MINOR.PATCH with numbers only (an MSI refuses "5.0.0b"): the
            // app's versionName without the beta letter, read from the app's build so the desktop's
            // version (and so its update check) moves with every release instead of being pinned.
            packageVersion = appPackageVersion
            description = "Ponify — local FLAC/Opus music player with Ponify sync"
            vendor = "Ponify fork (based on Rustify by Pablo Soage Rodas)"
            copyright = "Copyright (C) 2026 Ponify fork contributors; Rustify (C) 2026 Pablo Soage Rodas. GPL-3.0-only."
            licenseFile.set(rootProject.file("LICENSE"))
            appResourcesRootDir.set(coreResources)
            // What jlink keeps besides the modules Compose already needs: Preferences backs the
            // settings (PreferencesStore). Check with ./gradlew :desktopApp:suggestRuntimeModules.
            // java.net.http: the covers (ui/RemoteImage.kt) are fetched with the JDK's client.
            // jdk.httpserver: the loopback MCP endpoint for AI agents (DesktopMcp, docs serie-4.x/34).
            modules("java.prefs", "java.net.http", "jdk.httpserver", "java.sql", "java.naming", "jdk.crypto.ec")

            windows {
                menuGroup = "Ponify"
                // New UUID for the fork (never shares the upstream Rustify upgrade identity).
                upgradeUuid = "B4F2A6D1-7C3E-4A9B-9F21-6E8D5C4B3A10"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("icons/ponify.ico"))
            }
            linux {
                packageName = "ponify-linux"
                appCategory = "AudioVideo"
                // The fork installs its own desktop file `fun.r4r1ty.ponify.desktop` (spotikRpm).
                shortcut = false
                iconFile.set(project.file("icons/ponify.png"))
            }
            macOS {
                bundleID = "fun.r4r1ty.ponify"
                iconFile.set(project.file("icons/ponify.icns"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>Ponify listens to tell you what song is playing around you.</string>
                    """.trimIndent()
                }
            }
        }
    }
}

// Every task that reads the app's resources needs the core (and, through the same copy, the sign-in
// window) in them first: `run`, the distributable and every package. Matched by name because Compose
// creates them after this script runs.
tasks.matching { it.name == "prepareAppResources" || it.name == "run" || it.name.startsWith("package") || it.name.startsWith("createDistributable") }
    .configureEach { dependsOn(copyRustCoreDesktop) }

// --- PONIFY RPM ---------------------------------------------------------------------------------
//
// jpackage builds the app-image and its own intermediate RPM, but names the desktop file
// `<package>-<name>.desktop`. Ponify needs the stable desktop id `fun.r4r1ty.ponify.desktop` and
// package name `ponify-linux`, so the final RPM is assembled from the app-image with rpmbuild and a
// minimal spec (installed under /opt/ponify-linux, desktop file + icon + symlink + license/NOTICE).
abstract class SpotikRpmTask : DefaultTask() {
    @get:Input abstract val spotikVersion: Property<String>
    @get:Input abstract val spotikArch: Property<String>
    @get:InputFile abstract val icon: RegularFileProperty
    @get:InputFile abstract val license: RegularFileProperty
    @get:InputFile abstract val notice: RegularFileProperty
    @get:InputFile abstract val thirdParty: RegularFileProperty
    @get:InputFile abstract val systemdService: RegularFileProperty
    @get:InputFile abstract val systemdTimer: RegularFileProperty
    @get:InputFile abstract val configExample: RegularFileProperty
    @get:InputFile abstract val readmeSpotik: RegularFileProperty
    @get:Internal abstract val appImageDir: DirectoryProperty
    @get:Internal abstract val outDir: DirectoryProperty
    @get:Internal abstract val workDir: DirectoryProperty

    @TaskAction
    fun assemble() {
        val version = spotikVersion.get()
        val arch = spotikArch.get()
        val appImage = appImageDir.get().asFile
        check(appImage.isDirectory) { "app-image not found: $appImage" }
        val rpmDir = outDir.get().asFile
        rpmDir.mkdirs()
        rpmDir.listFiles { f -> f.name.endsWith(".rpm") }?.forEach { it.delete() }
        val top = workDir.get().asFile
        listOf("BUILD", "RPMS", "SOURCES", "SPECS", "SRPMS").forEach { File(top, it).mkdirs() }
        val desktop = File(top, "SOURCES/fun.r4r1ty.ponify.desktop")
        desktop.writeText(
            listOf(
                "[Desktop Entry]",
                "Type=Application",
                "Name=Ponify",
                "Comment=Local FLAC/Opus music player with Ponify sync",
                "Exec=/opt/ponify-linux/bin/Ponify",
                "Icon=fun.r4r1ty.ponify",
                "Terminal=false",
                "Categories=AudioVideo;Audio;Player;",
                "StartupNotify=true",
                "",
            ).joinToString("\n")
        )
        val spec = File(top, "SPECS/ponify-linux.spec")
        spec.writeText(
            """
            Name: ponify-linux
            Version: $version
            Release: 1
            Summary: Ponify music player
            License: GPL-3.0-only
            BuildArch: $arch
            AutoReqProv: no

            %description
            Ponify — local FLAC/Opus music library player with Ponify sync, forked from Rustify.

            %install
            mkdir -p %{buildroot}/opt/ponify-linux
            cp -a "$appImage"/. %{buildroot}/opt/ponify-linux/
            install -d -m 755 %{buildroot}/usr/share/applications
            install -m 644 "$desktop" %{buildroot}/usr/share/applications/fun.r4r1ty.ponify.desktop
            install -d -m 755 %{buildroot}/usr/share/icons/hicolor/512x512/apps
            install -m 644 "${icon.get().asFile}" %{buildroot}/usr/share/icons/hicolor/512x512/apps/fun.r4r1ty.ponify.png
            install -d -m 755 %{buildroot}/usr/bin
            ln -s /opt/ponify-linux/bin/Ponify %{buildroot}/usr/bin/ponify-linux
            install -d -m 755 %{buildroot}/usr/share/licenses/ponify-linux
            install -m 644 "${license.get().asFile}" %{buildroot}/usr/share/licenses/ponify-linux/LICENSE
            install -m 644 "${notice.get().asFile}" %{buildroot}/usr/share/licenses/ponify-linux/NOTICE
            install -m 644 "${thirdParty.get().asFile}" %{buildroot}/usr/share/licenses/ponify-linux/THIRD-PARTY-NOTICES
            install -d -m 755 %{buildroot}/usr/lib/systemd/user
            install -m 644 "${systemdService.get().asFile}" %{buildroot}/usr/lib/systemd/user/ponify-sync.service
            install -m 644 "${systemdTimer.get().asFile}" %{buildroot}/usr/lib/systemd/user/ponify-sync.timer
            install -d -m 755 %{buildroot}/usr/share/doc/ponify-linux
            install -m 644 "${configExample.get().asFile}" %{buildroot}/usr/share/doc/ponify-linux/config.example.json
            install -m 644 "${readmeSpotik.get().asFile}" %{buildroot}/usr/share/doc/ponify-linux/README.PONIFY.md

            %post
            update-desktop-database -q /usr/share/applications || :
            gtk-update-icon-cache -q -t /usr/share/icons/hicolor || :

            %postun
            update-desktop-database -q /usr/share/applications || :
            gtk-update-icon-cache -q -t /usr/share/icons/hicolor || :

            %files
            /opt/ponify-linux
            /usr/bin/ponify-linux
            /usr/share/applications/fun.r4r1ty.ponify.desktop
            /usr/share/icons/hicolor/512x512/apps/fun.r4r1ty.ponify.png
            /usr/share/licenses/ponify-linux/LICENSE
            /usr/share/licenses/ponify-linux/NOTICE
            /usr/share/licenses/ponify-linux/THIRD-PARTY-NOTICES
            /usr/lib/systemd/user/ponify-sync.service
            /usr/lib/systemd/user/ponify-sync.timer
            /usr/share/doc/ponify-linux/config.example.json
            /usr/share/doc/ponify-linux/README.PONIFY.md
            """.trimIndent() + "\n"
        )
        val process = ProcessBuilder(
            "rpmbuild", "-bb",
            "--define", "_topdir $top",
            "--define", "__os_install_post %{nil}",
            "--define", "debug_package %{nil}",
            spec.absolutePath,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        val rc = process.waitFor()
        check(rc == 0) { "rpmbuild failed ($rc):\n$output" }
        val built = File(top, "RPMS/$arch/ponify-linux-$version-1.$arch.rpm")
        check(built.isFile) { "rpmbuild produced no rpm; output:\n$output" }
        built.copyTo(File(rpmDir, built.name), overwrite = true)
        logger.lifecycle("The distribution is written to ${File(rpmDir, built.name)}")
    }
}

// Compose/jpackage launchers inherit the process locale. Java NIO derives sun.jnu.encoding from
// it before -D options apply, so an ASCII locale under systemd would mangle non-ASCII library
// paths (Cyrillic tags). Wrap the native launcher with a tiny POSIX shell script that forces a
// UTF-8 locale, then execs the original binary (kept as bin/Ponify.bin).
abstract class WrapSpotikLauncher : DefaultTask() {
    @get:Internal abstract val appImage: DirectoryProperty

    @TaskAction
    fun wrap() {
        val binDir = appImage.get().asFile.resolve("bin")
        val launcher = binDir.resolve("Ponify")
        val real = binDir.resolve("Ponify.bin")
        check(launcher.isFile) { "launcher not found: $launcher" }
        val current = runCatching { launcher.readBytes().toString(Charsets.ISO_8859_1) }.getOrDefault("")
        if (!current.startsWith("#!/bin/sh")) {
            Files.move(launcher.toPath(), real.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } else {
            check(real.isFile) { "wrapped launcher missing ${real}" }
        }
        launcher.writeText(
            """
            #!/bin/sh
            # Ponify launcher wrapper: ensure UTF-8 filesystem encoding for Java NIO paths.
            SELF="${'$'}0"
            case "${'$'}SELF" in
              */*)
                RL=""
                [ -x /usr/bin/readlink ] && RL=/usr/bin/readlink
                [ -z "${'$'}RL" ] && [ -x /bin/readlink ] && RL=/bin/readlink
                if [ -n "${'$'}RL" ]; then
                  SELF="${'$'}("${'$'}RL" -f "${'$'}SELF" 2>/dev/null || printf '%s' "${'$'}SELF")"
                fi
                ;;
            esac
            case "${'$'}SELF" in
              */*) DIR="${'$'}{SELF%/*}"; [ -n "${'$'}DIR" ] || DIR=/ ;;
              *) DIR=. ;;
            esac
            case "${'$'}{LC_ALL:-${'$'}{LANG:-}}" in
              *UTF-8*|*utf-8*|*UTF8*|*utf8*) ;;
              *) export LC_ALL=C.UTF-8; export LANG=C.UTF-8 ;;
            esac
            exec "${'$'}DIR/Ponify.bin" "${'$'}@"
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )
        launcher.setExecutable(true, false)
        // jpackage derives the config file name from the executable basename.
        val cfgDir = appImage.get().asFile.resolve("lib/app")
        val cfg = cfgDir.resolve("Ponify.cfg")
        if (cfg.isFile) {
            Files.copy(cfg.toPath(), cfgDir.resolve("Ponify.bin.cfg").toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

val wrapSpotikLauncher = tasks.register<WrapSpotikLauncher>("wrapSpotikLauncher") {
    group = "distribution"
    description = "Wraps the generated app-image launcher to force a UTF-8 locale for Java paths"
    appImage.set(layout.buildDirectory.dir("compose/binaries/main/app/Ponify"))
    outputs.upToDateWhen { false }
}

val spotikRpm = tasks.register<SpotikRpmTask>("spotikRpm") {
    group = "distribution"
    description = "Builds the final ponify-linux RPM from the Ponify app-image"
    dependsOn("createDistributable", "wrapSpotikLauncher")
    spotikVersion.set(appPackageVersion)
    spotikArch.set(when (hostArch) { "arm64" -> "aarch64"; else -> "x86_64" })
    icon.set(file("icons/ponify.png"))
    license.set(rootProject.file("LICENSE"))
    notice.set(rootProject.file("NOTICE"))
    thirdParty.set(rootProject.file("THIRD-PARTY-NOTICES"))
    systemdService.set(rootProject.file("packaging/systemd/ponify-sync.service"))
    systemdTimer.set(rootProject.file("packaging/systemd/ponify-sync.timer"))
    configExample.set(rootProject.file("packaging/config.example.json"))
    readmeSpotik.set(rootProject.file("README.PONIFY.md"))
    appImageDir.set(layout.buildDirectory.dir("compose/binaries/main/app/Ponify"))
    outDir.set(layout.buildDirectory.dir("compose/binaries/main/rpm"))
    workDir.set(layout.buildDirectory.dir("ponify-rpm"))
}
// `packageRpm` runs jpackage's intermediate RPM and then replaces it with the Ponify RPM.
tasks.matching { it.name == "packageRpm" }.configureEach { finalizedBy(spotikRpm) }
tasks.matching { it.name == "createDistributable" }.configureEach { finalizedBy(wrapSpotikLauncher) }

// The JDK's own classes, already parsed, for the JVM to map at start: every JDK ships this archive and
// jlink leaves it out. The image has no `java` to write it with, so the JDK's is lent for the while.
tasks.matching { it.name == "createRuntimeImage" }.configureEach {
    val jdk = File(compose.desktop.application.javaHome)
    val image = layout.buildDirectory.dir("compose/tmp/main/runtime")
    val java = if (hostOs == "windows") "bin/java.exe" else "bin/java"
    // The JDK's classes compressed, 55 MB to 25 installed; the archive below holds the ones a start needs.
    (this as org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask).freeArgs.addAll("--compress", "zip-6")
    doLast {
        // What a C program links against to embed a JVM.
        image.get().file("lib/jvm.lib").asFile.delete()
        val lent = image.get().file(java).asFile
        check(!lent.exists()) { "The runtime image has a java of its own now: use it" }
        jdk.resolve(java).copyTo(lent)
        try {
            lent.setExecutable(true)
            val result = ProcessBuilder(lent.absolutePath, "-Xshare:dump")
                .redirectErrorStream(true)
                .redirectOutput(File(temporaryDir, "cds.log"))
                .start().waitFor()
            check(result == 0) { "Could not write the class archive: ${File(temporaryDir, "cds.log")}" }
        } finally {
            lent.delete()
        }
    }
}

// jpackage converts JVM startup options using the Windows process code page.
// Set it before the JVM sees the classpath, including for the installer image.
if (hostOs == "windows") {
    val patchLauncher = rootProject.file("tools/desktop/windows-utf8.ps1")
    val launcher = layout.buildDirectory.file("compose/binaries/main/app/Ponify/Ponify.exe")
    tasks.matching { it.name == "createDistributable" }.configureEach {
        inputs.file(patchLauncher)
        doLast {
            val result = ProcessBuilder(
                "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
                "-File", patchLauncher.absolutePath, launcher.get().asFile.absolutePath
            ).inheritIO().start().waitFor()
            check(result == 0) { "Failed to enable UTF-8 in the Windows launcher" }
        }
    }
}
