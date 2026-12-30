package com.varuna.rustify.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpotikUiScaleTest {
    private val outputs = """
        {
          "eDP-1": {
            "name": "eDP-1",
            "logical": {"x": 0, "y": 0, "width": 1645, "height": 1028, "scale": 1.75},
            "modes": [{"width": 2880, "height": 1800, "refresh_rate": 60000, "is_preferred": true}]
          },
          "HDMI-A-1": {
            "logical": {"x": 1646, "y": 0, "width": 1920, "height": 1080, "scale": 1.0}
          }
        }
    """.trimIndent()
    private val workspaces = """
        [
          {"id": 1, "output": "HDMI-A-1", "is_active": true, "is_focused": false},
          {"id": 2, "output": "eDP-1", "is_active": true, "is_focused": true},
          {"id": 3, "output": "HDMI-A-1", "is_active": false, "is_focused": false}
        ]
    """.trimIndent()

    @Test
    fun parsesFocusedNiriOutputAndLogicalSize() {
        val info = SpotikUiScaleResolver.parseNiriDisplay(outputs, workspaces)
        assertEquals("eDP-1", info?.output)
        assertEquals(1.75f, info?.scale)
        assertEquals(1645, info?.logicalWidth)
        assertEquals(1028, info?.logicalHeight)
        assertNull(SpotikUiScaleResolver.parseNiriDisplay("not json", workspaces))
        assertNull(SpotikUiScaleResolver.parseNiriDisplay(outputs, "[]"))
        val activeFallback = workspaces.replace("\"is_focused\": true", "\"is_focused\": false")
        assertEquals("HDMI-A-1", SpotikUiScaleResolver.parseNiriDisplay(outputs, activeFallback)?.output)
        assertEquals(1.0f, SpotikUiScaleResolver.parseNiriDisplay(outputs, activeFallback)?.scale)
    }

    @Test
    fun precedenceEnvConfigNiriAwtGdkDefaultAndValidation() {
        assertEquals("PONIFY_UI_SCALE", SpotikUiScaleResolver.ENV)
        assertEquals(2.5f to "env", SpotikUiScaleResolver.chooseScale(2.5f, 2f, 1.75f, 1.5f, 2f))
        assertEquals(2f to "config", SpotikUiScaleResolver.chooseScale(null, 2f, 1.75f, 1.5f, 2f))
        assertEquals(1.75f to "niri", SpotikUiScaleResolver.chooseScale(null, null, 1.75f, 1.5f, 2f))
        assertEquals(1.5f to "awt", SpotikUiScaleResolver.chooseScale(null, null, null, 1.5f, 2f))
        assertEquals(2f to "gdk", SpotikUiScaleResolver.chooseScale(null, null, null, 1f, 2f))
        assertEquals(1f to "default", SpotikUiScaleResolver.chooseScale(null, null, null, 1f, null))
        // niri scale is clamped to 0.5..4.0; invalid overrides parse to null.
        assertEquals(4f to "niri", SpotikUiScaleResolver.chooseScale(null, null, 9f, 1f, null))
        assertEquals(1.75f, SpotikUiScaleResolver.parseScale("1.75"))
        assertEquals(1.5f, SpotikUiScaleResolver.parseScale("1,5"))
        assertNull(SpotikUiScaleResolver.parseScale("0"))
        assertNull(SpotikUiScaleResolver.parseScale("9"))
        assertNull(SpotikUiScaleResolver.parseScale("abc"))
        assertNull(SpotikUiScaleResolver.parseScale(null))
    }

    @Test
    fun parsesWindowIdAndTileWidth() {
        val windows = """
            [
              {"id": 16, "title": "OpenCode", "layout": {"tile_size": [1912.0, 1030.0]}},
              {"id": 42, "title": "Ponify", "layout": {"tile_size": [1638.2857, 980.0]}}
            ]
        """.trimIndent()
        assertEquals(42L, SpotikUiScaleResolver.findWindowId(windows, "Ponify"))
        assertNull(SpotikUiScaleResolver.findWindowId(windows, "Missing"))
        assertEquals(1638, SpotikUiScaleResolver.tileWidth(windows, 42L))
        assertTrue(SpotikUiScaleResolver.tileWidth(windows, 999L) == null)
    }

    @Test
    fun resolvesScaleFromWindowOutputEvenWhenAnotherOutputIsFocused() {
        val windowsOnHdmi = """
            [
              {"id": 55, "title": "OpenCode", "workspace_id": 2},
              {"id": 77, "title": "Ponify", "workspace_id": 1}
            ]
        """.trimIndent()
        val hdmi = SpotikUiScaleResolver.parseNiriWindowDisplay(outputs, workspaces, windowsOnHdmi, "Ponify")
        assertEquals("HDMI-A-1", hdmi?.output)
        assertEquals(1.0f, hdmi?.scale)
        assertEquals(1920, hdmi?.logicalWidth)
        assertEquals(1080, hdmi?.logicalHeight)

        val windowsOnEdp = """
            [
              {"id": 55, "title": "OpenCode", "workspace_id": 1},
              {"id": 77, "title": "Ponify", "workspace_id": 2}
            ]
        """.trimIndent()
        val edp = SpotikUiScaleResolver.parseNiriWindowDisplay(outputs, workspaces, windowsOnEdp, "Ponify")
        assertEquals("eDP-1", edp?.output)
        assertEquals(1.75f, edp?.scale)
        assertEquals(1645, edp?.logicalWidth)

        assertNull(SpotikUiScaleResolver.parseNiriWindowDisplay(outputs, workspaces, windowsOnEdp, "Missing"))
        assertNull(SpotikUiScaleResolver.parseNiriWindowDisplay(outputs, workspaces, "not json", "Ponify"))
        val unknownWorkspace = """[{"id": 77, "title": "Ponify", "workspace_id": 99}]"""
        assertNull(SpotikUiScaleResolver.parseNiriWindowDisplay(outputs, workspaces, unknownWorkspace, "Ponify"))
        assertTrue(edp != hdmi)
    }

    @Test
    fun selectsOwnWindowWhenSeveralTitlesExist() {
        val windows = """
            [
              {"id": 108, "title": "Ponify", "workspace_id": 2, "is_focused": false,
               "layout": {"tile_size": [1638.0, 980.0], "window_size": [1638, 980]}},
              {"id": 111, "title": "Ponify", "workspace_id": 1, "is_focused": true,
               "layout": {"tile_size": [954.0, 1030.0], "window_size": [954, 1030]}}
            ]
        """.trimIndent()
        val focused = SpotikUiScaleResolver.parseNiriWindowGeometry(outputs, workspaces, windows, "Ponify")
        assertEquals(2, focused.candidates)
        assertTrue(focused.ambiguous)
        assertEquals(111L, focused.window?.id)
        assertEquals("HDMI-A-1", focused.window?.output)
        assertEquals(954f, focused.window?.tileWidth)
        assertEquals(1030f, focused.window?.tileHeight)

        // Neither focused: the unique candidate on the focused output (eDP-1) is chosen.
        val unfocused = windows.replace("\"is_focused\": true", "\"is_focused\": false")
        val onFocused = SpotikUiScaleResolver.parseNiriWindowGeometry(outputs, workspaces, unfocused, "Ponify")
        assertTrue(onFocused.ambiguous)
        assertEquals(108L, onFocused.window?.id)
        assertEquals("eDP-1", onFocused.window?.output)

        // Both on the same (non-focused) output and neither focused: refuse to guess.
        val sameOutput = """
            [
              {"id": 1, "title": "Ponify", "workspace_id": 3, "is_focused": false,
               "layout": {"tile_size": [954.0, 1030.0], "window_size": [954, 1030]}},
              {"id": 2, "title": "Ponify", "workspace_id": 3, "is_focused": false,
               "layout": {"tile_size": [954.0, 1030.0], "window_size": [954, 1030]}}
            ]
        """.trimIndent()
        val ambiguous = SpotikUiScaleResolver.parseNiriWindowGeometry(outputs, workspaces, sameOutput, "Ponify")
        assertNull(ambiguous.window)
        assertEquals(2, ambiguous.candidates)
        assertTrue(ambiguous.ambiguous)
    }

    @Test
    fun tileFullnessChecksBothWidthAndHeightAndStateSizeUsesTile() {
        // eDP maximized tile: 1638x980 of 1645x1028 logical.
        assertTrue(SpotikUiScaleResolver.isNiriTileFull(1638f, 980f, 1645, 1028))
        // HDMI maximized tile: 1910x1050 of 1920x1080 logical.
        assertTrue(SpotikUiScaleResolver.isNiriTileFull(1910f, 1050f, 1920, 1080))
        // Half-width column (the startup niri default) must not count as full.
        assertFalse(SpotikUiScaleResolver.isNiriTileFull(954f, 1030f, 1920, 1080))
        assertFalse(SpotikUiScaleResolver.isNiriTileFull(817f, 980f, 1645, 1028))
        // Full width but half/short height must not count as full either.
        assertFalse(SpotikUiScaleResolver.isNiriTileFull(1910f, 600f, 1920, 1080))
        assertFalse(SpotikUiScaleResolver.isNiriTileFull(0f, 0f, 1920, 1080))

        // Desired WindowState size for a tile: logical tile * ratio, plus frame insets / awtScale.
        assertEquals(1638f to 980f, SpotikUiScaleResolver.windowStateSizeForTile(1638f, 980f, 1f))
        assertEquals(2866.5f to 1715f, SpotikUiScaleResolver.windowStateSizeForTile(1638f, 980f, 1.75f))
        assertEquals(
            2876.5f to 1745f,
            SpotikUiScaleResolver.windowStateSizeForTile(1638f, 980f, 1.75f, insetPxX = 10f, insetPxY = 30f),
        )
        assertEquals(
            964f to 1060f,
            SpotikUiScaleResolver.windowStateSizeForTile(954f, 1030f, 1f, insetPxX = 10f, insetPxY = 30f),
        )
    }

    @Test
    fun snapshotConsistencyRejectsStaleDisplayOrMidReadWindowChange() {
        fun window(tileW: Float, tileH: Float, id: Long = 42L): NiriWindowGeometry =
            NiriWindowGeometry(
                id = id,
                workspaceId = 2,
                output = "eDP-1",
                focused = true,
                tileWidth = tileW,
                tileHeight = tileH,
                windowWidth = tileW.toInt(),
                windowHeight = tileH.toInt(),
            )

        val oldEdp = SpotikDisplayScale(
            scale = 1.75f,
            source = "niri",
            niriOutput = "eDP-1",
            niriLogicalWidth = 1097,
            niriLogicalHeight = 617,
            niriScale = 1.75f,
        )
        val newEdp = SpotikDisplayScale(
            scale = 1.0f,
            source = "niri",
            niriOutput = "eDP-1",
            niriLogicalWidth = 1920,
            niriLogicalHeight = 1080,
            niriScale = 1.0f,
        )
        val fullEdp = oldEdp.copy(niriLogicalWidth = 1645, niriLogicalHeight = 1028)
        // Reported race: stale 1.75 output (1097x617) paired with the new 1.0 tile (1912x1031).
        assertFalse(SpotikUiScaleResolver.isSnapshotConsistent(oldEdp, window(1912f, 1031f)))
        // A full 2880x1800 tile does not fit the 1920x1080@1.75 logical size either.
        assertFalse(SpotikUiScaleResolver.isSnapshotConsistent(oldEdp, window(1638.8572f, 980f)))
        // Normal maximized tiles at each scale are consistent.
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(fullEdp, window(1638.8572f, 980f)))
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(newEdp, window(1912f, 1030f)))
        // Half column / small min-size tiles are also consistent.
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(oldEdp, window(1090.8572f, 568f)))
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(newEdp, window(954f, 1030f)))
        // The two window reads disagree (a switch happened between them) -> inconsistent.
        assertFalse(
            SpotikUiScaleResolver.isSnapshotConsistent(
                newEdp, window(1912f, 1030f), window(954f, 1030f),
            ),
        )
        assertFalse(SpotikUiScaleResolver.isSnapshotConsistent(newEdp, window(1912f, 1030f), null))
        assertFalse(
            SpotikUiScaleResolver.isSnapshotConsistent(
                newEdp, window(1912f, 1030f, id = 42L), window(1912f, 1030f, id = 43L),
            ),
        )
        // Missing logical size / floating window without a tile cannot be validated -> accepted.
        val noLogical = oldEdp.copy(niriLogicalWidth = null, niriLogicalHeight = null)
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(noLogical, window(1912f, 1030f)))
        assertTrue(SpotikUiScaleResolver.isSnapshotConsistent(newEdp, null))
    }

    @Test
    fun initialWindowStateSizeUsesNiriLogicalOutputAtAnyScaleAndSavedSizeOnX11() {
        assertEquals(
            1920f to 1080f,
            SpotikUiScaleResolver.initialWindowStateSize(true, 1920, 1080, 1100f, 760f, 1f),
        )
        assertEquals(
            2878.75f to 1799f,
            SpotikUiScaleResolver.initialWindowStateSize(true, 1645, 1028, 1100f, 760f, 1.75f),
        )
        assertEquals(
            1100f to 760f,
            SpotikUiScaleResolver.initialWindowStateSize(false, 1920, 1080, 1100f, 760f, 1f),
        )
        assertEquals(
            1650f to 1140f,
            SpotikUiScaleResolver.initialWindowStateSize(false, 1920, 1080, 1100f, 760f, 1.5f),
        )
        // Missing niri logical dimensions fall back to the saved size.
        assertEquals(
            1100f to 760f,
            SpotikUiScaleResolver.initialWindowStateSize(true, null, null, 1100f, 760f, 1f),
        )
    }
}
