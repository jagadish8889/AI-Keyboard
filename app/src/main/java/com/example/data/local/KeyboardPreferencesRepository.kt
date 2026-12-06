package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.keyboardPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keycraft_keyboard_prefs"
)

data class KeyboardPreferences(
    val themeId: String = "obsidian_cyan",
    val appDarkMode: Boolean = true,
    val hapticFeedback: Boolean = true,
    val showNumberRow: Boolean = true,
    val autoCapitalize: Boolean = true,
    val selectedTranslateCodes: List<String> = listOf("ar", "cs", "da", "de", "el"),
    val pinnedLanguageCodes: List<String> = listOf("ar", "cs", "da", "de", "el", "es-ES", "fr", "hi", "te"),
    val customBackendBaseUrl: String = "https://ai.vjpinfotech.in/api",
    val authToken: String = "",
    val cachedUsername: String = "",
    val cachedEmail: String = "",
    val cachedDisplayName: String = ""
) {
    val isLoggedIn: Boolean get() = authToken.isNotBlank()
}

class KeyboardPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val APP_DARK_MODE = booleanPreferencesKey("app_dark_mode")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
        val SELECTED_TRANSLATE_CODES = stringPreferencesKey("selected_translate_codes")
        val PINNED_LANGUAGE_CODES = stringPreferencesKey("pinned_language_codes")
        val CUSTOM_BACKEND_URL = stringPreferencesKey("custom_backend_url")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val CACHED_USERNAME = stringPreferencesKey("cached_username")
        val CACHED_EMAIL = stringPreferencesKey("cached_email")
        val CACHED_DISPLAY_NAME = stringPreferencesKey("cached_display_name")
    }

    val preferencesFlow: Flow<KeyboardPreferences> = context.keyboardPrefsDataStore.data.map { prefs ->
        val selectedCodes = prefs[Keys.SELECTED_TRANSLATE_CODES]
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: listOf("ar", "de", "el")

        val pinnedCodes = prefs[Keys.PINNED_LANGUAGE_CODES]
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: listOf("ar", "cs", "da", "de", "el", "es-ES", "fr", "hi", "te")

        KeyboardPreferences(
            themeId = prefs[Keys.THEME_ID] ?: "obsidian_cyan",
            appDarkMode = prefs[Keys.APP_DARK_MODE] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true,
            autoCapitalize = prefs[Keys.AUTO_CAPITALIZE] ?: true,
            selectedTranslateCodes = selectedCodes,
            pinnedLanguageCodes = pinnedCodes,
            customBackendBaseUrl = prefs[Keys.CUSTOM_BACKEND_URL] ?: "https://ai.vjpinfotech.in/api",
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            cachedUsername = prefs[Keys.CACHED_USERNAME] ?: "",
            cachedEmail = prefs[Keys.CACHED_EMAIL] ?: "",
            cachedDisplayName = prefs[Keys.CACHED_DISPLAY_NAME] ?: ""
        )
    }

    suspend fun saveSession(token: String, username: String, email: String, displayName: String) {
        context.keyboardPrefsDataStore.edit { prefs ->
            prefs[Keys.AUTH_TOKEN] = token
            prefs[Keys.CACHED_USERNAME] = username
            prefs[Keys.CACHED_EMAIL] = email
            prefs[Keys.CACHED_DISPLAY_NAME] = displayName
        }
    }

    suspend fun clearSession() {
        context.keyboardPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.AUTH_TOKEN)
            prefs.remove(Keys.CACHED_USERNAME)
            prefs.remove(Keys.CACHED_EMAIL)
            prefs.remove(Keys.CACHED_DISPLAY_NAME)
        }
    }

    suspend fun setThemeId(themeId: String) {
        context.keyboardPrefsDataStore.edit { it[Keys.THEME_ID] = themeId }
    }

    suspend fun setAppDarkMode(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.APP_DARK_MODE] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun setAutoCapitalize(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
    }

    suspend fun setSelectedTranslateCodes(codes: List<String>) {
        val cleaned = codes.distinct().ifEmpty { listOf("ar") }
        context.keyboardPrefsDataStore.edit {
            it[Keys.SELECTED_TRANSLATE_CODES] = cleaned.joinToString(",")
        }
    }

    suspend fun togglePinnedLanguage(code: String) {
        context.keyboardPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_LANGUAGE_CODES]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?.toMutableList()
                ?: mutableListOf("ar", "cs", "da", "de", "el", "es-ES", "fr", "hi", "te")
            if (current.contains(code)) {
                if (current.size > 1) current.remove(code)
            } else {
                current.add(0, code)
            }
            prefs[Keys.PINNED_LANGUAGE_CODES] = current.distinct().joinToString(",")
        }
    }

    suspend fun setCustomBackendBaseUrl(url: String) {
        context.keyboardPrefsDataStore.edit {
            it[Keys.CUSTOM_BACKEND_URL] = url.trim().ifEmpty { "https://ai.vjpinfotech.in/api" }
        }
    }
}
