package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "modforge_prefs")

enum class AppThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

data class UserConverterDefaults(
    val targetBedrockVersion: String = "1.21.50",
    val convertItems: Boolean = true,
    val convertBlocks: Boolean = true,
    val convertRecipes: Boolean = true,
    val convertTextures: Boolean = true,
    val convertLang: Boolean = true,
    val convertSounds: Boolean = true,
    val includeScriptApi: Boolean = true,
    val cropAnimatedTextures: Boolean = true,
    val useAiProDevPorting: Boolean = true,
    val selectedAiModelId: String = "gemini-4-hydrogen"
)

class ConverterPreferences(private val context: Context) {

    private object Keys {
        val TARGET_VERSION = stringPreferencesKey("target_bedrock_version")
        val CONVERT_ITEMS = booleanPreferencesKey("convert_items")
        val CONVERT_BLOCKS = booleanPreferencesKey("convert_blocks")
        val CONVERT_RECIPES = booleanPreferencesKey("convert_recipes")
        val CONVERT_TEXTURES = booleanPreferencesKey("convert_textures")
        val CONVERT_LANG = booleanPreferencesKey("convert_lang")
        val CONVERT_SOUNDS = booleanPreferencesKey("convert_sounds")
        val INCLUDE_SCRIPT_API = booleanPreferencesKey("include_script_api")
        val CROP_ANIMATED = booleanPreferencesKey("crop_animated_textures")
        val USE_AI_PRO_DEV = booleanPreferencesKey("use_ai_pro_dev")
        val SELECTED_AI_MODEL = stringPreferencesKey("selected_ai_model_id")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
    }

    val themeModeFlow: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val defaultsFlow: Flow<UserConverterDefaults> = context.dataStore.data.map { prefs ->
        UserConverterDefaults(
            targetBedrockVersion = prefs[Keys.TARGET_VERSION] ?: "1.21.50",
            convertItems = prefs[Keys.CONVERT_ITEMS] ?: true,
            convertBlocks = prefs[Keys.CONVERT_BLOCKS] ?: true,
            convertRecipes = prefs[Keys.CONVERT_RECIPES] ?: true,
            convertTextures = prefs[Keys.CONVERT_TEXTURES] ?: true,
            convertLang = prefs[Keys.CONVERT_LANG] ?: true,
            convertSounds = prefs[Keys.CONVERT_SOUNDS] ?: true,
            includeScriptApi = prefs[Keys.INCLUDE_SCRIPT_API] ?: true,
            cropAnimatedTextures = prefs[Keys.CROP_ANIMATED] ?: true,
            useAiProDevPorting = prefs[Keys.USE_AI_PRO_DEV] ?: true,
            selectedAiModelId = prefs[Keys.SELECTED_AI_MODEL] ?: "gemini-4-hydrogen"
        )
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageKey
        }
    }

    suspend fun saveDefaults(defaults: UserConverterDefaults) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TARGET_VERSION] = defaults.targetBedrockVersion
            prefs[Keys.CONVERT_ITEMS] = defaults.convertItems
            prefs[Keys.CONVERT_BLOCKS] = defaults.convertBlocks
            prefs[Keys.CONVERT_RECIPES] = defaults.convertRecipes
            prefs[Keys.CONVERT_TEXTURES] = defaults.convertTextures
            prefs[Keys.CONVERT_LANG] = defaults.convertLang
            prefs[Keys.CONVERT_SOUNDS] = defaults.convertSounds
            prefs[Keys.INCLUDE_SCRIPT_API] = defaults.includeScriptApi
            prefs[Keys.CROP_ANIMATED] = defaults.cropAnimatedTextures
            prefs[Keys.USE_AI_PRO_DEV] = defaults.useAiProDevPorting
            prefs[Keys.SELECTED_AI_MODEL] = defaults.selectedAiModelId
        }
    }
}
