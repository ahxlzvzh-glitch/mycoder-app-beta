package ir.mycoder.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Gateway token storage.
 *
 * The old HTML build shipped `LOCKED_WORKER` + `LOCKED_PASS="nigga"` + a Firebase apiKey
 * inside the page. Nothing like that exists here: the gateway address is user input and
 * the token is written to an EncryptedSharedPreferences file backed by the Android
 * Keystore (excluded from backup in res/xml/backup_rules.xml).
 */
class SecretStore(context: Context) {

    /** True when the Keystore path failed and we had to fall back to plain private prefs. */
    var usingFallback: Boolean = false
        private set

    private val prefs: SharedPreferences = try {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE,
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (t: Throwable) {
        // Rare broken-ROM case: keep the app usable, but tell the user in Settings.
        usingFallback = true
        context.getSharedPreferences(FILE_FALLBACK, Context.MODE_PRIVATE)
    }

    var gatewayUrl: String
        get() = prefs.getString(KEY_GATEWAY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_GATEWAY, value.trim().trimEnd('/')).apply()
        }

    var token: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_TOKEN, value.trim()).apply()
        }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val FILE = "mycoder_secrets"
        private const val FILE_FALLBACK = "mycoder_secrets_plain"
        private const val KEY_GATEWAY = "gateway_url"
        private const val KEY_TOKEN = "gateway_token"
    }
}
