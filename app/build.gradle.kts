import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    val propertiesFile = rootProject.file("local.properties")
    if (propertiesFile.exists()) {
        propertiesFile.inputStream().use { load(it) }
    }
}

val allSupportedAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")
val requestedAbis = providers.gradleProperty("ponify.abis")
    .orNull
    ?.split(',')
    ?.map { it.trim() }
    ?.filter { it.isNotEmpty() && it in allSupportedAbis }
    ?.ifEmpty { null }
    ?: allSupportedAbis
val universalApkEnabled = providers.gradleProperty("ponify.universalApk")
    .getOrElse("false")
    .toBoolean()

val configuredSdkDir = localProperties.getProperty("sdk.dir")
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")
val preferredNdkVersion = "29.0.14206865"
val resolvedNdkVersion = if (configuredSdkDir != null && file("$configuredSdkDir/ndk/$preferredNdkVersion").isDirectory) {
    preferredNdkVersion
} else {
    configuredSdkDir
        ?.let { file("$it/ndk") }
        ?.listFiles { f -> f.isDirectory }
        ?.map { it.name }
        ?.sortedDescending()
        ?.firstOrNull()
        ?: preferredNdkVersion
}

val ponifyVersionCode = providers.gradleProperty("ponify.versionCode")
    .orNull
    ?.trim()
    ?.toIntOrNull()
    ?: 4
val ponifyVersionName = providers.gradleProperty("ponify.versionName")
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "0.0.0-dev4"

val signingPropsPath = providers.gradleProperty("ponify.signingProps")
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val signingPropsFile = if (signingPropsPath != null) {
    File(signingPropsPath)
} else {
    File(System.getProperty("user.home"), ".config/ponify/signing.properties")
}
val signingProperties = Properties().apply {
    if (signingPropsFile.isFile) {
        signingPropsFile.inputStream().use { load(it) }
    }
}
val releaseStoreFile = System.getenv("PONIFY_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?: signingProperties.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }
val releaseStorePassword = System.getenv("PONIFY_KEYSTORE_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: signingProperties.getProperty("storePassword")?.takeIf { it.isNotEmpty() }
val releaseKeyAlias = System.getenv("PONIFY_KEYSTORE_ALIAS")
    ?.takeIf { it.isNotBlank() }
    ?: signingProperties.getProperty("keyAlias")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyPassword = System.getenv("PONIFY_KEY_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: signingProperties.getProperty("keyPassword")?.takeIf { it.isNotEmpty() }

android {
    namespace = "com.varuna.rustify"
    compileSdk {
        // 37.1: Compose 1.13 and Coil 3.7 declare it as their minimum compileSdk.
        version = release(37) { minorApiLevel = 1 }
    }
    ndkVersion = resolvedNdkVersion

    defaultConfig {
        applicationId = "fun.r4r1ty.ponify"
        minSdk = 29
        targetSdk = 37
        versionCode = ponifyVersionCode
        versionName = ponifyVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // E50 (B) — AppAuth requires this placeholder to merge its manifest; our own
        // RedirectUriReceiverActivity (tools:node="replace") uses an https App Link instead, so this
        // custom scheme is effectively unused but must be defined to satisfy the merge.
        manifestPlaceholders["appAuthRedirectScheme"] = "com.varuna.rustify"

        // Inject Google Drive OAuth credentials dynamically
        val defaultWebClientId = localProperties.getProperty("default_web_client_id", "")
        val driveAppauthClientId = localProperties.getProperty("drive_appauth_client_id", "")
        val driveAppauthClientSecret = localProperties.getProperty("drive_appauth_client_secret", "")

        resValue("string", "default_web_client_id", defaultWebClientId)
        resValue("string", "drive_appauth_client_id", driveAppauthClientId)
        resValue("string", "drive_appauth_client_secret", driveAppauthClientSecret)
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*requestedAbis.toTypedArray())
            isUniversalApk = universalApkEnabled
        }
    }

    bundle {
        language {
            @Suppress("UnstableApiUsage")
            enableSplit = false
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols.add("**/libytdlp.zip.so")
            keepDebugSymbols.add("**/libpython.zip.so")
            // trimPython's, not the library's own: the project's files come first.
            pickFirsts.add("**/libpython.zip.so")
            pickFirsts.add("**/libc++_shared.so")
            // cargo-ndk copies it beside the core, which has it inside already.
            excludes.add("**/librten.so")
        }
        resources {
            excludes += setOf(
                "google/protobuf/*.proto",
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES",
            )
        }
    }

    lint {
        disable += "MissingTranslation"
        disable += "OldTargetApi"
        disable += "IconDuplicates"
        abortOnError = false
    }

    signingConfigs {
        val keystoreFile = releaseStoreFile?.let { File(it) }
        if (
            keystoreFile != null &&
            keystoreFile.isFile &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null
        ) {
            create("release") {
                storeFile = keystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // Installs beside the release build instead of over it: a phone that has the real app,
            // signed with the release key, refuses a debug-signed APK with the same id, and wiping
            // that app to test is wiping someone's library. Things keyed by the package (the file
            // provider) follow it; the Drive sign-in redirect scheme stays the release one's.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
        // The release build — R8, shrunk resources — under its own id and the debug key, so it can
        // be measured on a phone that has the real app without touching it (`23` §5, against
        // Spotube). A debug build is no yardstick: unminified, debuggable, and slower to start.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".bench"
            versionNameSuffix = "-bench"
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        resValues = true
    }

    testOptions {
        unitTests {
            // The JVM unit tests reach code that logs — `AudioSourceChain` logs every provider
            // attempt, which is the line that says whether a backend was slow or hung. Without this
            // the stub `android.util.Log` throws, so the only testable code would be the code that
            // never logs, and the chain's own ordering rules would stay untested.
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.directories.add("src/main/jniLibs")
            // Rustify's own audio-only ffmpeg/ffprobe for yt-dlp, built by tools/ffmpeg/build.sh
            // and checked in (jniLibs above is the Rust core's build output, and is not).
            jniLibs.directories.add("src/main/ffmpeg")
            // The link with the watch, compiled into both apps.
            kotlin.directories.add("../wear/link/main")
        }
        getByName("debug") { kotlin.directories.add("../wear/link/debug") }
        getByName("release") { kotlin.directories.add("../wear/link/release") }
        maybeCreate("benchmark").kotlin.directories.add("../wear/link/release")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols.add("**/libpython.zip.so")
            excludes.add("**/librten.so")
        }
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    // Models, pure logic and NativeEngine, shared with the desktop app and iOS (docs 24/25). Same
    // packages as before the move, so no import in the app changed.
    implementation(project(":shared"))
    // The interface, shared with the desktop (docs serie-4.x/26).
    implementation(project(":sharedUi"))
    // Spotik sync store, wire models, HLC, and log redaction.
    implementation(project(":spotik-core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // Home-screen widget (4.9).
    implementation(libs.androidx.glance.appwidget)
    // Glance alone would bring WorkManager 2.7.1, which crashes the minified build (see the catalog).
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation("androidx.media3:media3-muxer:${libs.versions.media3.get()}")
    // Embedded Ponify downloader (YouTube, torrent, tagging, encrypted creds, push).
    implementation(libs.newpipe.extractor)
    implementation(libs.libtorrent4j)
    val libtorrent4jVersion = libs.versions.libtorrent4j.get()
    implementation("org.libtorrent4j:libtorrent4j-android-arm64:$libtorrent4jVersion")
    implementation("org.libtorrent4j:libtorrent4j-android-arm:$libtorrent4jVersion")
    implementation("org.libtorrent4j:libtorrent4j-android-x86_64:$libtorrent4jVersion")
    implementation(libs.taglib)
    implementation(libs.jaudiotagger)
    implementation(libs.androidx.security.crypto)
    implementation(libs.unifiedpush.connector) {
        // UnifiedPush pulls JVM tink (which depends on full protobuf-java), clashing with
        // tink-android (from security-crypto) and protobuf-javalite (from NewPipeExtractor/ML Kit).
        exclude(group = "com.google.crypto.tink", module = "tink")
        exclude(group = "com.google.protobuf", module = "protobuf-java")
    }
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // YouTubeDL Android (JunkFood02 Fork - actively maintained, yt-dlp)
    implementation(libs.youtubedl.android)
    // Its last release asks for versions of these with known vulnerabilities; they ship in the APK.
    constraints {
        implementation("com.fasterxml.jackson.core:jackson-databind:2.18.11")
        implementation("com.fasterxml.jackson.core:jackson-core:2.18.11")
        implementation("commons-io:commons-io:2.22.0")
        implementation("org.apache.commons:commons-compress:1.28.0")
        implementation("com.google.guava:guava:33.7.2-android")
    }
    // No FFmpeg AAR since 4.9: yt-dlp runs Rustify's own static audio-only build from
    // src/main/ffmpeg (tools/ffmpeg/build.sh) — 35.6 MB per ABI less in the APK.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.profileinstaller)
    // E50 — Google Drive sync (AppData folder + REST v3).
    implementation(libs.play.services.auth)
    // The watch app's messages (watch/).
    implementation(libs.play.services.wearable)
    // E50 (B) — AppAuth browser/PKCE backend (cert-independent single client).
    implementation(libs.appauth)
    implementation(libs.androidx.webkit)
    implementation(libs.okhttp)
    // E99 — open-source keyless map (travel playlist).
    implementation(libs.maplibre.android)
    // P — generated decoders for the engine's wire types (bridge/SpotifyModels.kt).
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.reorderable)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
}

// --- YT-DLP'S PYTHON, WITHOUT WHAT NOTHING OPENS ---
//
// youtubedl-android's Python carries a static library of QuickJS (6 MB; the JavaScript engine yt-dlp
// runs is libqjs.so), Python's own tests, and the terminal and database libraries of an interactive
// one. Each phone keeps it twice: in the APK and unpacked. The entries that stay are copied as they
// are, still compressed, with the links and permissions java.util.zip would lose.
@CacheableTask
abstract class TrimPython : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val library: ConfigurableFileCollection
    @get:Input abstract val abis: ListProperty<String>
    @get:OutputDirectory abstract val out: DirectoryProperty

    private val unused = listOf(
        "usr/lib/quickjs/",
        """usr/lib/lib(c\+\+_shared|n?cursesw?|tinfo|termcap|tic|formw?|menuw?|panelw?|readline|history|gdbm(_compat)?)\.so.*""",
        """usr/lib/python3\.\d+/lib-dynload/(_test\w*|_ctypes_test|_xxtestfuzz|xx\w+|_curses(_panel)?|readline|_g?dbm)\..*""",
        """usr/lib/python3\.\d+/(lib2to3|idlelib|tkinter|turtledemo|pydoc_data|curses|ensurepip|venv|test)/.*""",
        """usr/lib/python3\.\d+/(pydoc|doctest|turtle)\.py""",
        """.*\.(a|orig)""",
    ).map(::Regex)

    @TaskAction
    fun trim() {
        val aar = org.apache.commons.compress.archivers.zip.ZipFile.builder().setFile(library.singleFile).get()
        aar.use {
            abis.get().forEach { abi ->
                val whole = File(temporaryDir, "$abi.zip")
                aar.getInputStream(aar.getEntry("jni/$abi/libpython.zip.so")).use { from -> whole.outputStream().use(from::copyTo) }
                val slim = out.get().file("$abi/libpython.zip.so").asFile.apply { parentFile.mkdirs() }
                org.apache.commons.compress.archivers.zip.ZipFile.builder().setFile(whole).get().use { zip ->
                    org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream(slim).use { to ->
                        zip.entriesInPhysicalOrder.asSequence()
                            .filter { entry -> unused.none { it.matches(entry.name) } }
                            .forEach { to.addRawArchiveEntry(it, zip.getRawInputStream(it)) }
                    }
                }
                whole.delete()
            }
        }
    }
}

val trimPython = tasks.register<TrimPython>("trimPython") {
    val youtubedl = libs.youtubedl.android.get()
    library.from(
        configurations.detachedConfiguration(dependencies.create("${youtubedl.module}:${youtubedl.version}@aar"))
            .apply { isTransitive = false }
    )
    abis.set(requestedAbis)
    out.set(layout.buildDirectory.dir("trimmed-python"))
}

androidComponents {
    onVariants { it.sources.jniLibs?.addGeneratedSourceDirectory(trimPython, TrimPython::out) }
}

// --- RUST CORE INTEGRATION ---

// Target architectures: controlled via -Pponify.abis=arm64-v8a,x86_64 (defaults to all three).
val targets = requestedAbis

data class RustAbiTarget(
    val rustTriple: String,
    val clangPrefix: String,
    val sysrootLibDir: String,
)

val rustAbiMap = mapOf(
    "arm64-v8a" to RustAbiTarget("aarch64-linux-android", "aarch64-linux-android", "aarch64-linux-android"),
    "armeabi-v7a" to RustAbiTarget("armv7-linux-androideabi", "armv7a-linux-androideabi", "arm-linux-androideabi"),
    "x86_64" to RustAbiTarget("x86_64-linux-android", "x86_64-linux-android", "x86_64-linux-android"),
)

// Detect the host operating system to invoke the correct executable file for Cargo
val isWindows = System.getProperty("os.name").lowercase().contains("windows")
val cargoExecutableName = if (isWindows) "cargo.exe" else "cargo"
val cargoHome = System.getenv("CARGO_HOME") ?: (System.getProperty("user.home") + "/.cargo")
val cargoPath = file("$cargoHome/bin/$cargoExecutableName")
val cargoCommand: String = if (cargoPath.exists()) cargoPath.absolutePath else cargoExecutableName
val cargoNdkExeName = if (isWindows) "cargo-ndk.exe" else "cargo-ndk"
val hasCargoNdk: Boolean = file("$cargoHome/bin/$cargoNdkExeName").isFile ||
    (System.getenv("PATH") ?: "")
        .split(File.pathSeparator)
        .any { dir -> dir.isNotBlank() && file("$dir/$cargoNdkExeName").isFile }

// Optional flags for safe local development:
//   -Pponify.skipRustCore=true   skip Rust compilation tasks
//   -Pponify.abis=arm64-v8a,...  restrict ABIs built and packaged
//   -Pponify.universalApk=true   enable splits.abi.isUniversalApk
//   CARGO_BUILD_JOBS=<n>         override parallel cargo job count (defaults to 1 when cargo-ndk absent)
val skipRustCoreProvider = providers.gradleProperty("ponify.skipRustCore")
    .map { it.toBoolean() }
    .orElse(false)
val skipRustCore = skipRustCoreProvider.get()
val cargoBuildJobs = System.getenv("CARGO_BUILD_JOBS")
    ?.trim()
    ?.toIntOrNull()
    ?.takeIf { it > 0 }
    ?: 1

// Dynamically register an individual Gradle 'Exec' task for each specified architecture
targets.forEach { target ->
    val abiSpec = rustAbiMap[target] ?: error("Unsupported Rust ABI: $target")
    val skipProp = skipRustCoreProvider
    val useCargoNdk = hasCargoNdk
    val localCargoCmd = cargoCommand
    val localJobs = cargoBuildJobs.toString()
    val localTriple = abiSpec.rustTriple
    val localClangPrefix = abiSpec.clangPrefix
    val localSysrootLibDir = abiSpec.sysrootLibDir

    tasks.register<Exec>("buildRustCore_${target}") {
        group = "rust"
        description = "Compiles the Rust core_engine for $target architecture"
        workingDir = file("../core_engine")
        onlyIf { !skipProp.get() }

        val androidComponents = project.extensions.getByType<com.android.build.api.variant.ApplicationAndroidComponentsExtension>()
        val ndkDir = androidComponents.sdkComponents.ndkDirectory.get().asFile
        val sdkDir = androidComponents.sdkComponents.sdkDirectory.get().asFile

        val isWin = System.getProperty("os.name").lowercase().contains("windows")
        val isMac = System.getProperty("os.name").lowercase().contains("mac")
        val hostTag = if (isWin) "windows-x86_64" else if (isMac) "darwin-x86_64" else "linux-x86_64"
        val noSpaceNdkDir = file("${project.layout.buildDirectory.get().asFile.absolutePath}/ndk_link")
        val needsJunction = isWin && ndkDir.absolutePath.contains(" ")
        val effectiveNdkDir = if (needsJunction) noSpaceNdkDir else ndkDir

        val targetDir = file("../core_engine/target/ndk-$target")
        val toolchainBin = file("${effectiveNdkDir.absolutePath}/toolchains/llvm/prebuilt/$hostTag/bin")
        val apiLevel = 29
        val linkerExt = if (isWin) ".cmd" else ""
        val clangBinary = file("${toolchainBin.absolutePath}/${localClangPrefix}${apiLevel}-clang$linkerExt")
        val clangxxBinary = file("${toolchainBin.absolutePath}/${localClangPrefix}${apiLevel}-clang++$linkerExt")
        val arBinary = file("${toolchainBin.absolutePath}/llvm-ar${if (isWin) ".exe" else ""}")
        val tripleUpper = localTriple.uppercase().replace('-', '_')
        val tripleSnake = localTriple.replace('-', '_')

        environment("ANDROID_NDK_HOME", effectiveNdkDir.absolutePath)
        environment("ANDROID_HOME", sdkDir.absolutePath)
        environment("CARGO_TARGET_DIR", targetDir.absolutePath)

        // Resolve a host-compatible libclang (NDK 27.x ships only musl/lib/libclang.so on Linux,
        // which cannot be loaded into a glibc Rust build-script process).
        val ndkLib64 = file("${effectiveNdkDir.absolutePath}/toolchains/llvm/prebuilt/$hostTag/lib64")
        val sysLib64 = file("/usr/lib64")
        val sysLib = file("/usr/lib")
        val resolvedLibclangDir = when {
            isWin -> toolchainBin
            file("${ndkLib64.absolutePath}/libclang.so").exists() || file("${ndkLib64.absolutePath}/libclang.dylib").exists() -> ndkLib64
            file("${sysLib64.absolutePath}/libclang.so").exists() -> sysLib64
            file("${sysLib.absolutePath}/libclang.so").exists() -> sysLib
            else -> ndkLib64
        }
        environment("LIBCLANG_PATH", resolvedLibclangDir.absolutePath)
        if (isWin) {
            val currentPath = System.getenv("PATH") ?: ""
            environment("PATH", "${toolchainBin.absolutePath};$currentPath")
        }

        if (!useCargoNdk) {
            environment("CARGO_TARGET_${tripleUpper}_LINKER", clangBinary.absolutePath)
            environment("CC_$tripleSnake", clangBinary.absolutePath)
            environment("CXX_$tripleSnake", clangxxBinary.absolutePath)
            environment("AR_$tripleSnake", arBinary.absolutePath)
            environment("RANLIB_$tripleSnake", file("${toolchainBin.absolutePath}/llvm-ranlib${if (isWin) ".exe" else ""}").absolutePath)
            // Keep rustc/bindgen targeting NDK headers cleanly.
            val sysroot = file("${effectiveNdkDir.absolutePath}/toolchains/llvm/prebuilt/$hostTag/sysroot")
            environment("BINDGEN_EXTRA_CLANG_ARGS_$tripleSnake", "--sysroot=${sysroot.absolutePath} --target=${localClangPrefix}$apiLevel")
        }

        val outAbiDir = file("src/main/jniLibs/$target")
        val builtSo = file("${targetDir.absolutePath}/$localTriple/release/libcore_engine.so")
        val sysrootCppSo = file("${effectiveNdkDir.absolutePath}/toolchains/llvm/prebuilt/$hostTag/sysroot/usr/lib/$localSysrootLibDir/libc++_shared.so")
        val ndkDirPath = ndkDir.absolutePath
        val noSpaceNdkPath = noSpaceNdkDir.absolutePath

        doFirst {
            if (needsJunction && !File(noSpaceNdkPath).exists()) {
                File(noSpaceNdkPath).parentFile?.mkdirs()
                Runtime.getRuntime().exec(arrayOf("cmd", "/c", "mklink", "/J", noSpaceNdkPath, ndkDirPath)).waitFor()
            }
            outAbiDir.mkdirs()
        }

        inputs.dir("../core_engine/src")
        inputs.files("../core_engine/Cargo.toml", "../core_engine/Cargo.lock", "../core_engine/.cargo/config.toml")
        outputs.dir(outAbiDir)

        if (useCargoNdk) {
            commandLine(
                localCargoCmd, "ndk",
                "-t", target,
                "-o", "../app/src/main/jniLibs",
                "build", "--release",
                "-j", localJobs
            )
        } else {
            commandLine(
                localCargoCmd, "build",
                "--target", localTriple,
                "--release",
                "-j", localJobs
            )
        }

        doLast {
            if (!useCargoNdk) {
                if (!builtSo.isFile) {
                    throw GradleException("Expected Rust output not found: ${builtSo.absolutePath}")
                }
                builtSo.copyTo(File(outAbiDir, "libcore_engine.so"), overwrite = true)
                if (sysrootCppSo.isFile && !File(outAbiDir, "libc++_shared.so").isFile) {
                    sysrootCppSo.copyTo(File(outAbiDir, "libc++_shared.so"), overwrite = true)
                }
            }
        }
    }
}

// Orchestrator task that triggers the compilation of all defined Rust architectures
run {
    val skipProp = skipRustCoreProvider
    val deps = targets.map { "buildRustCore_${it}" }
    tasks.register("buildRustCoreAll") {
        group = "rust"
        description = "Compiles the Rust core_engine for all configured Android ABIs"
        onlyIf { !skipProp.get() }
        dependsOn(deps)
    }
}

// Hook into the Android build lifecycle to automate Rust compilation
// This intercepts the package generation phase right before Android merges the native JNI libraries
tasks.configureEach {
    if (!skipRustCore && name.startsWith("merge") && name.endsWith("JniLibFolders")) {
        dependsOn("buildRustCoreAll")
    }
}





