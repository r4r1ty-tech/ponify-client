package com.varuna.rustify.ui.spotik

import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_bridge_connected
import com.varuna.rustify.ui.resources.ponify_bridge_connection_config_missing
import com.varuna.rustify.ui.resources.ponify_bridge_connection_error
import com.varuna.rustify.ui.resources.ponify_bridge_connection_token_missing
import com.varuna.rustify.ui.resources.ponify_bridge_db_not_created
import com.varuna.rustify.ui.resources.ponify_bridge_empty_token
import com.varuna.rustify.ui.resources.ponify_bridge_fetcher_missing
import com.varuna.rustify.ui.resources.ponify_bridge_invalid_device_id
import com.varuna.rustify.ui.resources.ponify_bridge_invalid_server_url
import com.varuna.rustify.ui.resources.ponify_bridge_missing_server
import com.varuna.rustify.ui.resources.ponify_bridge_save_config_failed
import com.varuna.rustify.ui.resources.ponify_bridge_save_token_failed
import com.varuna.rustify.ui.resources.ponify_bridge_sync_done
import com.varuna.rustify.ui.resources.ponify_bridge_sync_error
import com.varuna.rustify.ui.resources.ponify_bridge_sync_failed_code
import com.varuna.rustify.ui.resources.ponify_bridge_sync_not_configured
import com.varuna.rustify.ui.resources.ponify_bridge_sync_offline
import com.varuna.rustify.ui.resources.ponify_bridge_token_not_saved
import com.varuna.rustify.ui.resources.ponify_bridge_token_saved
import com.varuna.rustify.ui.resources.ponify_bridge_download_already_running
import com.varuna.rustify.ui.resources.ponify_bridge_download_queued
import com.varuna.rustify.ui.resources.ponify_bridge_download_started
import com.varuna.rustify.ui.resources.ponify_bridge_unavailable
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_cancel
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_manual
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_not_found
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_retry
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_unknown_action
import com.varuna.rustify.ui.resources.ponify_bridge_wanted_update_failed
import org.jetbrains.compose.resources.getString

/**
 * Typed bridge notices. [key] is the stable resource name in `strings_ponify.xml`; the UI resolves
 * the text in the active locale through [localized], so no Russian text ships in Kotlin.
 */
enum class PonifyMessageCode(val key: String) {
    BRIDGE_UNAVAILABLE("ponify_bridge_unavailable"),
    MISSING_SERVER("ponify_bridge_missing_server"),
    INVALID_DEVICE_ID("ponify_bridge_invalid_device_id"),
    INVALID_SERVER_URL("ponify_bridge_invalid_server_url"),
    SAVE_CONFIG_FAILED("ponify_bridge_save_config_failed"),
    EMPTY_TOKEN("ponify_bridge_empty_token"),
    TOKEN_SAVED("ponify_bridge_token_saved"),
    SAVE_TOKEN_FAILED("ponify_bridge_save_token_failed"),
    CONNECTION_CONFIG_MISSING("ponify_bridge_connection_config_missing"),
    CONNECTION_TOKEN_MISSING("ponify_bridge_connection_token_missing"),
    CONNECTED("ponify_bridge_connected"),
    CONNECTION_ERROR("ponify_bridge_connection_error"),
    SYNC_NOT_CONFIGURED("ponify_bridge_sync_not_configured"),
    TOKEN_NOT_SAVED("ponify_bridge_token_not_saved"),
    SYNC_ERROR("ponify_bridge_sync_error"),
    SYNC_DONE("ponify_bridge_sync_done"),
    SYNC_OFFLINE("ponify_bridge_sync_offline"),
    SYNC_FAILED_CODE("ponify_bridge_sync_failed_code"),
    FETCHER_MISSING("ponify_bridge_fetcher_missing"),
    DB_NOT_CREATED("ponify_bridge_db_not_created"),
    WANTED_NOT_FOUND("ponify_bridge_wanted_not_found"),
    WANTED_UNKNOWN_ACTION("ponify_bridge_wanted_unknown_action"),
    WANTED_RETRY("ponify_bridge_wanted_retry"),
    WANTED_MANUAL("ponify_bridge_wanted_manual"),
    WANTED_CANCEL("ponify_bridge_wanted_cancel"),
    WANTED_UPDATE_FAILED("ponify_bridge_wanted_update_failed"),
    DOWNLOAD_STARTED("ponify_bridge_download_started"),
    DOWNLOAD_QUEUED("ponify_bridge_download_queued"),
    DOWNLOAD_ALREADY_RUNNING("ponify_bridge_download_already_running"),
}

data class PonifyMessage(
    val code: PonifyMessageCode,
    val arg1: String? = null,
    val arg2: String? = null,
    val arg3: String? = null,
)

suspend fun PonifyMessage.localized(): String = when (code) {
    PonifyMessageCode.BRIDGE_UNAVAILABLE -> getString(Res.string.ponify_bridge_unavailable)
    PonifyMessageCode.MISSING_SERVER -> getString(Res.string.ponify_bridge_missing_server)
    PonifyMessageCode.INVALID_DEVICE_ID -> getString(Res.string.ponify_bridge_invalid_device_id)
    PonifyMessageCode.INVALID_SERVER_URL -> getString(Res.string.ponify_bridge_invalid_server_url)
    PonifyMessageCode.SAVE_CONFIG_FAILED -> getString(Res.string.ponify_bridge_save_config_failed, arg1.orEmpty())
    PonifyMessageCode.EMPTY_TOKEN -> getString(Res.string.ponify_bridge_empty_token)
    PonifyMessageCode.TOKEN_SAVED -> getString(Res.string.ponify_bridge_token_saved)
    PonifyMessageCode.SAVE_TOKEN_FAILED -> getString(Res.string.ponify_bridge_save_token_failed, arg1.orEmpty())
    PonifyMessageCode.CONNECTION_CONFIG_MISSING -> getString(Res.string.ponify_bridge_connection_config_missing)
    PonifyMessageCode.CONNECTION_TOKEN_MISSING -> getString(Res.string.ponify_bridge_connection_token_missing)
    PonifyMessageCode.CONNECTED -> getString(
        Res.string.ponify_bridge_connected,
        arg1.orEmpty(),
        arg2.orEmpty(),
        arg3.orEmpty(),
    )
    PonifyMessageCode.CONNECTION_ERROR -> getString(Res.string.ponify_bridge_connection_error, arg1.orEmpty())
    PonifyMessageCode.SYNC_NOT_CONFIGURED -> getString(Res.string.ponify_bridge_sync_not_configured)
    PonifyMessageCode.TOKEN_NOT_SAVED -> getString(Res.string.ponify_bridge_token_not_saved, arg1.orEmpty())
    PonifyMessageCode.SYNC_ERROR -> getString(Res.string.ponify_bridge_sync_error, arg1.orEmpty())
    PonifyMessageCode.SYNC_DONE -> getString(Res.string.ponify_bridge_sync_done, arg1.orEmpty())
    PonifyMessageCode.SYNC_OFFLINE -> getString(Res.string.ponify_bridge_sync_offline)
    PonifyMessageCode.SYNC_FAILED_CODE -> getString(Res.string.ponify_bridge_sync_failed_code, arg1.orEmpty())
    PonifyMessageCode.FETCHER_MISSING -> getString(Res.string.ponify_bridge_fetcher_missing)
    PonifyMessageCode.DB_NOT_CREATED -> getString(Res.string.ponify_bridge_db_not_created)
    PonifyMessageCode.WANTED_NOT_FOUND -> getString(Res.string.ponify_bridge_wanted_not_found)
    PonifyMessageCode.WANTED_UNKNOWN_ACTION -> getString(Res.string.ponify_bridge_wanted_unknown_action)
    PonifyMessageCode.WANTED_RETRY -> getString(Res.string.ponify_bridge_wanted_retry)
    PonifyMessageCode.WANTED_MANUAL -> getString(Res.string.ponify_bridge_wanted_manual)
    PonifyMessageCode.WANTED_CANCEL -> getString(Res.string.ponify_bridge_wanted_cancel)
    PonifyMessageCode.WANTED_UPDATE_FAILED -> getString(Res.string.ponify_bridge_wanted_update_failed, arg1.orEmpty())
    PonifyMessageCode.DOWNLOAD_STARTED -> getString(Res.string.ponify_bridge_download_started)
    PonifyMessageCode.DOWNLOAD_QUEUED -> getString(Res.string.ponify_bridge_download_queued, arg1 ?: "1")
    PonifyMessageCode.DOWNLOAD_ALREADY_RUNNING -> getString(Res.string.ponify_bridge_download_already_running)
}
