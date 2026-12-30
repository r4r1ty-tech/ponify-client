// Spotik sync core (spike prototype): models, HLC, reducer, Ktor API client, CLI + tests.
// JVM target only in the spike; the plan is a KMP module (androidLibrary + jvm) shared with PixelPlayer.

import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

val liveEnvKeys = listOf(
    "PONIFY_TEST_URL",
    "PONIFY_TEST_TOKEN_FILE",
    "PONIFY_TEST_TOKEN_FILE_B",
    "PONIFY_TEST_URL_429",
    "PONIFY_TEST_TOKEN_FILE_429",
)

kotlin {
    jvmToolchain(21)
    android {
        namespace = "com.varuna.rustify.spotik.core"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 29
    }
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            api(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okhttp)
        }
        val desktopMain = getByName("desktopMain")
        desktopMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okhttp)
            implementation(libs.sqlite.jdbc)
        }
        val desktopTest = getByName("desktopTest")
        desktopTest.dependencies {
            implementation(kotlin("test-junit"))
        }
    }
}

// The protocol vectors are bundled in src/desktopTest/resources so this module never depends on
// ../docs existing. When the fork sits next to the Spotik docs tree, the parity test compares the
// bundled copy against docs/protocol-test-vectors.json; otherwise that one test is skipped.
val docsVectors = rootProject.file("../docs/protocol-test-vectors.json")
val docsVectorsV2 = rootProject.file("../docs/protocol-test-vectors-v2.json")
tasks.withType<Test>().configureEach {
    if (docsVectors.isFile) {
        systemProperty("spotik.vectors.docs", docsVectors.absolutePath)
    }
    if (docsVectorsV2.isFile) {
        systemProperty("spotik.vectors.v2.docs", docsVectorsV2.absolutePath)
    }
    systemProperty("spotik.repoRoot", rootProject.projectDir.absolutePath)
    liveEnvKeys.forEach { key -> System.getenv(key)?.let { systemProperty(key, it) } }
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

// Explicit live-contract entry point. `desktopTest` keeps LiveContractTest in the suite and reports
// it as SKIPPED when the PONIFY_TEST_* env vars are absent; this task refuses to run without them
// so CI/scripts can never mistake a skipped live run for a green contract check.
val desktopTestCompilation = kotlin.jvm("desktop").compilations.getByName("test")
tasks.register<Test>("spotikLiveTest") {
    group = "verification"
    description = "Runs LiveContractTest against local ponify-syncd (needs PONIFY_TEST_* env vars)"
    dependsOn("desktopTestClasses")
    // The task checks PONIFY_TEST_* environment variables in doFirst and must not poison the
    // configuration cache when they are absent (the normal build stays cacheable).
    notCompatibleWithConfigurationCache("spotikLiveTest requires PONIFY_TEST_* env vars at execution time")
    testClassesDirs = desktopTestCompilation.output.classesDirs
    classpath = desktopTestCompilation.output.allOutputs + desktopTestCompilation.runtimeDependencyFiles
    include("**/LiveContractTest.class")
    doFirst {
        val required = listOf(
            "PONIFY_TEST_URL",
            "PONIFY_TEST_TOKEN_FILE",
            "PONIFY_TEST_TOKEN_FILE_B",
            "PONIFY_TEST_URL_429",
            "PONIFY_TEST_TOKEN_FILE_429",
        )
        val missing = required.filter { System.getenv(it).isNullOrBlank() }
        if (missing.isNotEmpty()) {
            throw org.gradle.api.GradleException("spotikLiveTest requires env vars: ${missing.joinToString()}")
        }
    }
}
