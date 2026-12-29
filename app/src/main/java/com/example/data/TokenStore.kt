package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class TokenStore(private val context: Context) {

    private val prefs: SharedPreferences by lazy { createEncryptedPrefs() }

    private fun createEncryptedPrefs(): SharedPreferences {
        return try {
            buildEncryptedPrefs()
        } catch (_: Exception) {
            // If Android Keystore key was invalidated (e.g. backup restore or lockscreen reset),
            // wipe only our encrypted prefs file and recreate cleanly.
            context.deleteSharedPreferences(PREFS_NAME)
            buildEncryptedPrefs()
        }
    }

    private fun buildEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveToken(token: String) {
        prefs.edit().putString(KEY_TOKEN, token.trim()).apply()
    }

    fun clearToken() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_LAST_USER)
            .apply()
    }

    fun getCachedUserLogin(): String? = prefs.getString(KEY_LAST_USER, null)?.takeIf { it.isNotBlank() }

    fun saveCachedUserLogin(login: String) {
        prefs.edit().putString(KEY_LAST_USER, login).apply()
    }

    companion object {
        const val PREFS_NAME = "zippush_secure_prefs"
        private const val KEY_TOKEN = "github_pat"
        private const val KEY_LAST_USER = "github_user_login"
    }
}
