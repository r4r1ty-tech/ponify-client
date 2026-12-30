package com.varuna.rustify.platform

import kotlin.test.Test
import kotlin.test.assertEquals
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
}
