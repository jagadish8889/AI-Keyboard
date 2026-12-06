package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    val vibrationIntensity: Float = 0.65f,
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.65f,
    val keyboardHeightScale: Float = 1.0f,
    val keyFontScale: Float = 1.0f,
    val keyShapeStyle: String = "rounded",
    val showNumberRow: Boolean = true,
    val autoCapitalize: Boolean = true,
    // Pro Keyboard Features (like Gboard / SwiftKey)
    val doubleSpacePeriod: Boolean = true,
    val oneHandedMode: String = "off", // "off", "left", "right"
    val spacebarCursorSwipe: Boolean = true,
    val longPressSymbols: Boolean = true,
    // Subscription-gated Photo & Custom Theme Studio settings
    val photoBackgroundPath: String = "",
    val photoBackgroundUpdatedAt: Long = 0L,
    val photoBackgroundDim: Float = 0.42f,
    val keyOpacity: Float = 0.78f,
    val customKeyTextColorHex: Long = 0L,
    val customAccentColorHex: Long = 0L,
    val themeEditorUnlockedCache: Boolean = false,
    // Language & Account Session
    val selectedTranslateCodes: List<String> = listOf("ar", "cs", "da", "de", "el"),
    val pinnedLanguageCodes: List<String> = listOf("ar", "cs", "da", "de", "el", "es-ES", "fr", "hi", "te"),
    val customBackendBaseUrl: String = "https://ai.vjpinfotech.in/api",
    val authToken: String = "",
    val cachedUsername: String = "",
    val cachedEmail: String = "",
    val cachedDisplayName: String = ""
) {
    val isLoggedIn: Boolean get() = authToken.isNotBlank()
    val hasActivePhotoTheme: Boolean
        get() = themeEditorUnlockedCache && photoBackgroundPath.isNotBlank()
}

class KeyboardPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val APP_DARK_MODE = booleanPreferencesKey("app_dark_mode")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val VIBRATION_INTENSITY = floatPreferencesKey("vibration_intensity")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val KEYBOARD_HEIGHT_SCALE = floatPreferencesKey("keyboard_height_scale")
        val KEY_FONT_SCALE = floatPreferencesKey("key_font_scale")
        val KEY_SHAPE_STYLE = stringPreferencesKey("key_shape_style")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
        val DOUBLE_SPACE_PERIOD = booleanPreferencesKey("double_space_period")
        val ONE_HANDED_MODE = stringPreferencesKey("one_handed_mode")
        val SPACEBAR_CURSOR_SWIPE = booleanPreferencesKey("spacebar_cursor_swipe")
        val LONG_PRESS_SYMBOLS = booleanPreferencesKey("long_press_symbols")
        val PHOTO_BG_PATH = stringPreferencesKey("photo_bg_path")
        val PHOTO_BG_UPDATED_AT = longPreferencesKey("photo_bg_updated_at")
        val PHOTO_BG_DIM = floatPreferencesKey("photo_bg_dim")
        val KEY_OPACITY = floatPreferencesKey("key_opacity")
        val CUSTOM_KEY_TEXT_COLOR = longPreferencesKey("custom_key_text_color")
        val CUSTOM_ACCENT_COLOR = longPreferencesKey("custom_accent_color")
        val THEME_EDITOR_UNLOCKED = booleanPreferencesKey("theme_editor_unlocked_cache")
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
            vibrationIntensity = (prefs[Keys.VIBRATION_INTENSITY] ?: 0.65f).coerceIn(0.05f, 1.0f),
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            soundVolume = (prefs[Keys.SOUND_VOLUME] ?: 0.65f).coerceIn(0.05f, 1.0f),
            keyboardHeightScale = (prefs[Keys.KEYBOARD_HEIGHT_SCALE] ?: 1.0f).coerceIn(0.80f, 1.35f),
            keyFontScale = (prefs[Keys.KEY_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
            keyShapeStyle = prefs[Keys.KEY_SHAPE_STYLE] ?: "rounded",
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true,
            autoCapitalize = prefs[Keys.AUTO_CAPITALIZE] ?: true,
            doubleSpacePeriod = prefs[Keys.DOUBLE_SPACE_PERIOD] ?: true,
            oneHandedMode = prefs[Keys.ONE_HANDED_MODE] ?: "off",
            spacebarCursorSwipe = prefs[Keys.SPACEBAR_CURSOR_SWIPE] ?: true,
            longPressSymbols = prefs[Keys.LONG_PRESS_SYMBOLS] ?: true,
            photoBackgroundPath = prefs[Keys.PHOTO_BG_PATH] ?: "",
            photoBackgroundUpdatedAt = prefs[Keys.PHOTO_BG_UPDATED_AT] ?: 0L,
            photoBackgroundDim = (prefs[Keys.PHOTO_BG_DIM] ?: 0.42f).coerceIn(0.0f, 0.85f),
            keyOpacity = (prefs[Keys.KEY_OPACITY] ?: 0.78f).coerceIn(0.0f, 1.0f),
            customKeyTextColorHex = prefs[Keys.CUSTOM_KEY_TEXT_COLOR] ?: 0L,
            customAccentColorHex = prefs[Keys.CUSTOM_ACCENT_COLOR] ?: 0L,
            themeEditorUnlockedCache = prefs[Keys.THEME_EDITOR_UNLOCKED] ?: false,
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
            prefs[Keys.THEME_EDITOR_UNLOCKED] = false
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

    suspend fun setVibrationIntensity(intensity: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.VIBRATION_INTENSITY] = intensity.coerceIn(0.05f, 1.0f) }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setSoundVolume(volume: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.SOUND_VOLUME] = volume.coerceIn(0.05f, 1.0f) }
    }

    suspend fun setKeyboardHeightScale(scale: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.KEYBOARD_HEIGHT_SCALE] = scale.coerceIn(0.80f, 1.35f) }
    }

    suspend fun setKeyFontScale(scale: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setKeyShapeStyle(styleId: String) {
        context.keyboardPrefsDataStore.edit { it[Keys.KEY_SHAPE_STYLE] = styleId }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun setAutoCapitalize(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
    }

    suspend fun setDoubleSpacePeriod(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.DOUBLE_SPACE_PERIOD] = enabled }
    }

    suspend fun setOneHandedMode(mode: String) {
        val cleaned = if (mode in listOf("off", "left", "right")) mode else "off"
        context.keyboardPrefsDataStore.edit { it[Keys.ONE_HANDED_MODE] = cleaned }
    }

    suspend fun setSpacebarCursorSwipe(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.SPACEBAR_CURSOR_SWIPE] = enabled }
    }

    suspend fun setLongPressSymbols(enabled: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.LONG_PRESS_SYMBOLS] = enabled }
    }

    suspend fun setPhotoBackground(path: String) {
        context.keyboardPrefsDataStore.edit {
            it[Keys.PHOTO_BG_PATH] = path
            it[Keys.PHOTO_BG_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun setPhotoBackgroundDim(dim: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.PHOTO_BG_DIM] = dim.coerceIn(0.0f, 0.85f) }
    }

    suspend fun setKeyOpacity(opacity: Float) {
        context.keyboardPrefsDataStore.edit { it[Keys.KEY_OPACITY] = opacity.coerceIn(0.0f, 1.0f) }
    }

    suspend fun setCustomKeyTextColorHex(argbHex: Long) {
        context.keyboardPrefsDataStore.edit { it[Keys.CUSTOM_KEY_TEXT_COLOR] = argbHex }
    }

    suspend fun setCustomAccentColorHex(argbHex: Long) {
        context.keyboardPrefsDataStore.edit { it[Keys.CUSTOM_ACCENT_COLOR] = argbHex }
    }

    suspend fun setThemeEditorUnlockedCache(unlocked: Boolean) {
        context.keyboardPrefsDataStore.edit { it[Keys.THEME_EDITOR_UNLOCKED] = unlocked }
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
