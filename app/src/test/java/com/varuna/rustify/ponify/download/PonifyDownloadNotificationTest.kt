package com.varuna.rustify.ponify.download

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PonifyDownloadNotificationTest {

    @Test
    fun shortCriticalTextRespectsMaxLengthAndFormatsPhases() {
        val percent = PonifyLiveUpdateFormatter.shortCriticalText(
            fraction = 0.47f,
            phase = SpotikWantedStates.DOWNLOADING,
            doneCount = 0,
            totalCount = 1,
        )
        assertEquals("47%", percent)
        assertTrue(percent.length <= 7)

        val queue = PonifyLiveUpdateFormatter.shortCriticalText(
            fraction = null,
            phase = SpotikWantedStates.DOWNLOADING,
            doneCount = 2,
            totalCount = 10,
        )
        assertEquals("2/10", queue)
        assertTrue(queue.length <= 7)

        val searching = PonifyLiveUpdateFormatter.shortCriticalText(
            fraction = 0.5f,
            phase = SpotikWantedStates.SEARCHING,
            doneCount = 1,
            totalCount = 10,
        )
        assertEquals("...", searching)
        assertTrue(searching.length <= 7)

        val hugeQueue = PonifyLiveUpdateFormatter.shortCriticalText(
            fraction = null,
            phase = SpotikWantedStates.PENDING,
            doneCount = 9999,
            totalCount = 10000,
        )
        assertTrue(hugeQueue.length <= 7)
    }

    @Test
    fun progressStyleValueMapsAllSegmentsToZeroHundredScale() {
        assertNull(PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.SEARCHING, 0.5f))
        assertNull(PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.DOWNLOADING, null))
        assertEquals(0, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.DOWNLOADING, 0f))
        assertEquals(35, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.DOWNLOADING, 0.5f))
        assertEquals(70, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.DOWNLOADING, 1f))
        assertEquals(78, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.VERIFYING, 1f))
        assertEquals(92, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.IMPORTING, 1f))
        assertEquals(100, PonifyLiveUpdateFormatter.progressStyleValue(SpotikWantedStates.DONE, 1f))
    }

    @Test
    fun buildContentTextIncludesPhaseSourcePercentAndEta() {
        val full = PonifyLiveUpdateFormatter.buildContentText(
            phase = SpotikWantedStates.DOWNLOADING,
            source = "YouTube",
            fraction = 0.47f,
            etaSeconds = 14L,
        )
        assertEquals("Скачивание · YouTube · 47% · ~14 сек", full)

        val searching = PonifyLiveUpdateFormatter.buildContentText(
            phase = SpotikWantedStates.SEARCHING,
            source = "Soulseek",
            fraction = null,
            etaSeconds = null,
        )
        assertEquals("Поиск источника · Soulseek", searching)

        val minutesEta = PonifyLiveUpdateFormatter.buildContentText(
            phase = SpotikWantedStates.DOWNLOADING,
            source = "Torrent",
            fraction = 0.25f,
            etaSeconds = 90L,
        )
        assertEquals("Скачивание · Torrent · 25% · ~1 мин 30 сек", minutesEta)
    }

    @Test
    fun manifestDeclaresPostPromotedNotificationsPermission() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val manifest = candidates.firstOrNull { it.isFile }
            ?: error("AndroidManifest.xml not found from ${File(".").absolutePath}")
        val text = manifest.readText()
        assertTrue(
            "AndroidManifest.xml must declare POST_PROMOTED_NOTIFICATIONS",
            text.contains("android.permission.POST_PROMOTED_NOTIFICATIONS"),
        )
        assertEquals("ponify_download_live", PonifyDownloadNotification.CHANNEL_ID)
    }

    @Test
    fun staticDownloadIconResourceExistsAndIsMonochrome() {
        val candidates = listOf(
            File("src/main/res/drawable/ic_ponify_download_stat.xml"),
            File("app/src/main/res/drawable/ic_ponify_download_stat.xml"),
        )
        val iconFile = candidates.firstOrNull { it.isFile }
            ?: error("ic_ponify_download_stat.xml not found from ${File(".").absolutePath}")
        val xml = iconFile.readText()
        assertTrue(xml.contains("""android:width="24dp""""))
        assertTrue(xml.contains("""android:height="24dp""""))
        assertTrue(xml.contains("#FFFFFFFF") || xml.contains("#FFFFFF"))
        assertTrue(com.varuna.rustify.R.drawable.ic_ponify_download_stat != 0)
    }
}
