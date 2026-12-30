package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.varuna.rustify.Screen

/** A navigation request from the legacy screen world into the Ponify shell. */
data class PonifyTarget(
    val route: String,
    val category: String? = null,
    val setting: String? = null,
)

/** Route bridge between CommandPalette / legacy Screen navigation and the Ponify desktop shell. */
object PonifyNavigation {
    var pending: PonifyTarget? by mutableStateOf(null)

    fun request(target: String) { pending = PonifyTarget(target) }

    fun requestSettings(category: String?, setting: String? = null) {
        pending = PonifyTarget("settings", category, setting)
    }

    fun requestLegacyScreen(screen: Screen?, category: String? = null, setting: String? = null) {
        val target = when (screen) {
            Screen.Home -> "home"
            Screen.Search -> "search"
            Screen.Library -> "library"
            Screen.Settings -> "settings"
            else -> null
        } ?: return
        pending = if (target == "settings" && !category.isNullOrBlank()) {
            PonifyTarget(target, category, setting)
        } else {
            PonifyTarget(target)
        }
    }

    fun consume(): PonifyTarget? {
        val value = pending
        pending = null
        return value
    }
}
