package com.clouddroid.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecurePrefs(context: Context) {
    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "clouddroid_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            context.getSharedPreferences("clouddroid_fallback_prefs", Context.MODE_PRIVATE)
        }
    }

    var githubToken: String
        get() = prefs.getString("github_token", "") ?: ""
        set(value) = prefs.edit().putString("github_token", value.trim()).apply()

    var githubUsername: String
        get() = prefs.getString("github_username", "") ?: ""
        set(value) = prefs.edit().putString("github_username", value.trim()).apply()

    var selfRepoSlug: String
        get() = prefs.getString("self_repo_slug", "") ?: ""
        set(value) = prefs.edit().putString("self_repo_slug", value.trim()).apply()
}
