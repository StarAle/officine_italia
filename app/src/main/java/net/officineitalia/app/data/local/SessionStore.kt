package net.officineitalia.app.data.local

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Persistenza locale della sessione: token in EncryptedSharedPreferences.
 *
 * Il token non viene mai scritto su disco in chiaro.
 */
class SessionStore(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "officineitalia_session",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, value)
            }.apply()
        }

    var customerId: String?
        get() = prefs.getString(KEY_CUSTOMER_ID, null)
        set(value) = prefs.edit().putString(KEY_CUSTOMER_ID, value).apply()

    var nome: String?
        get() = prefs.getString(KEY_NOME, null)
        set(value) = prefs.edit().putString(KEY_NOME, value).apply()

    var cognome: String?
        get() = prefs.getString(KEY_COGNOME, null)
        set(value) = prefs.edit().putString(KEY_COGNOME, value).apply()

    var email: String?
        get() = prefs.getString(KEY_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    var telefono: String?
        get() = prefs.getString(KEY_TELEFONO, null)
        set(value) = prefs.edit().putString(KEY_TELEFONO, value).apply()

    val isLoggedIn: Boolean get() = !token.isNullOrBlank()

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_CUSTOMER_ID = "customer_id"
        const val KEY_NOME = "nome"
        const val KEY_COGNOME = "cognome"
        const val KEY_EMAIL = "email"
        const val KEY_TELEFONO = "telefono"
    }
}
