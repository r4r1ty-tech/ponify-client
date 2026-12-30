package com.varuna.rustify.ponify

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.varuna.rustify.spotik.core.SpotikLog

/**
 * Storage contract for the Ponify Bearer token.
 * Production builds ONLY use [AndroidKeystoreTokenVault] (Android Keystore + EncryptedSharedPreferences).
 * Plain SharedPreferences fallback is intentionally forbidden.
 */
interface PonifyTokenVault {
    val isAvailable: Boolean
    fun getToken(): String?
    fun setToken(token: String)
    fun clearToken()
}

/** Exception thrown when Android Keystore / EncryptedSharedPreferences cannot be initialized. */
class PonifyKeystoreUnavailableException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/** Production [PonifyTokenVault] backed strictly by Android Keystore and [EncryptedSharedPreferences]. */
class AndroidKeystoreTokenVault(context: Context) : PonifyTokenVault {
    private val appContext = context.applicationContext

    private val encryptedPrefsResult: Result<SharedPreferences> by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                ENCRYPTED_PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.onFailure { err ->
            Log.e(TAG, "Android Keystore unavailable; refusing plain-text token storage: ${err.javaClass.simpleName}")
        }
    }

    override val isAvailable: Boolean
        get() = encryptedPrefsResult.isSuccess

    override fun getToken(): String? {
        val prefs = encryptedPrefsResult.getOrNull() ?: return null
        val token = runCatching { prefs.getString(KEY_BEARER_TOKEN, null) }
            .onFailure { err -> Log.e(TAG, "Failed to read encrypted token: ${err.javaClass.simpleName}") }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (token != null) SpotikLog.registerSecret(token)
        return token
    }

    override fun setToken(token: String) {
        val clean = token.trim()
        require(clean.isNotEmpty()) { "Token must not be empty" }
        val prefs = encryptedPrefsResult.getOrElse { err ->
            throw PonifyKeystoreUnavailableException(
                "Android Keystore is unavailable; token was not persisted",
                err,
            )
        }
        SpotikLog.registerSecret(clean)
        val ok = prefs.edit().putString(KEY_BEARER_TOKEN, clean).commit()
        if (!ok) {
            throw PonifyKeystoreUnavailableException("Failed to commit encrypted token")
        }
    }

    override fun clearToken() {
        val prefs = encryptedPrefsResult.getOrNull() ?: return
        runCatching { prefs.edit().remove(KEY_BEARER_TOKEN).commit() }
            .onFailure { err -> Log.w(TAG, "Failed to clear encrypted token: ${err.javaClass.simpleName}") }
    }

    companion object {
        private const val TAG = "PonifyAccount"
        const val ENCRYPTED_PREFS_FILE = "ponify_secure_token"
        private const val KEY_BEARER_TOKEN = "bearer_token"
    }
}

/** Non-secret Ponify account metadata storage (server URL, device id, UnifiedPush endpoint). */
interface PonifyMetaPrefs {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

class AndroidPonifyMetaPrefs(context: Context) : PonifyMetaPrefs {
    private val prefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        val edit = prefs.edit()
        if (value == null) edit.remove(key) else edit.putString(key, value)
        edit.apply()
    }

    companion object {
        const val PREFS_NAME = "ponify_account_meta"
    }
}

/**
 * Manages non-secret account configuration alongside the Keystore-backed Bearer token.
 * If Keystore is unavailable, tokens are never written to plain SharedPreferences.
 */
class AndroidPonifyAccountStore(
    private val tokenVault: PonifyTokenVault,
    private val metaPrefs: PonifyMetaPrefs,
) {
    constructor(context: Context) : this(
        tokenVault = AndroidKeystoreTokenVault(context.applicationContext),
        metaPrefs = AndroidPonifyMetaPrefs(context.applicationContext),
    )

    val isSecureStorageAvailable: Boolean
        get() = tokenVault.isAvailable

    var serverUrl: String
        get() = metaPrefs.getString(KEY_SERVER_URL).orEmpty().trim()
        set(value) {
            metaPrefs.putString(KEY_SERVER_URL, value.trim().ifEmpty { null })
        }

    var deviceId: String
        get() = metaPrefs.getString(KEY_DEVICE_ID).orEmpty().trim()
        set(value) {
            metaPrefs.putString(KEY_DEVICE_ID, value.trim().ifEmpty { null })
        }

    var pushEndpoint: String?
        get() = metaPrefs.getString(KEY_PUSH_ENDPOINT)?.trim()?.takeIf { it.isNotEmpty() }
        set(value) {
            metaPrefs.putString(KEY_PUSH_ENDPOINT, value?.trim()?.ifEmpty { null })
        }

    var pushDistributor: String?
        get() = metaPrefs.getString(KEY_PUSH_DISTRIBUTOR)?.trim()?.takeIf { it.isNotEmpty() }
        set(value) {
            metaPrefs.putString(KEY_PUSH_DISTRIBUTOR, value?.trim()?.ifEmpty { null })
        }

    fun getToken(): String? = tokenVault.getToken()

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun saveToken(token: String): Result<Unit> {
        val clean = token.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Token must not be empty"))
        }
        return runCatching {
            if (!tokenVault.isAvailable) {
                throw PonifyKeystoreUnavailableException(
                    "Android Keystore is unavailable; token was not stored in plain SharedPreferences",
                )
            }
            tokenVault.setToken(clean)
            SpotikLog.registerSecret(clean)
        }
    }

    fun clearToken() {
        tokenVault.clearToken()
    }

    companion object {
        const val KEY_SERVER_URL = "server_url"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_PUSH_ENDPOINT = "push_endpoint"
        const val KEY_PUSH_DISTRIBUTOR = "push_distributor"
    }
}
