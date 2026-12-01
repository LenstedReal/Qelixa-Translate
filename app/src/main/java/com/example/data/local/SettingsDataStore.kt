package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.domain.model.AppSettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.FormalityLevel
import com.example.domain.model.TranslationDomain
import com.example.domain.model.TranslationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "baglam_ceviri_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DEFAULT_SOURCE_LANG = stringPreferencesKey("default_source_lang")
        val DEFAULT_TARGET_LANG = stringPreferencesKey("default_target_lang")
        val DEFAULT_DOMAIN = stringPreferencesKey("default_domain")
        val DEFAULT_FORMALITY = stringPreferencesKey("default_formality")
        val PREFERRED_ENGINE = stringPreferencesKey("preferred_engine")
        val CUSTOM_BACKEND_URL = stringPreferencesKey("custom_backend_url")
        val LIBRE_TRANSLATE_URL = stringPreferencesKey("libre_translate_url")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ANALYTICS_CONSENT = booleanPreferencesKey("analytics_consent")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = AppThemeMode.fromId(prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.id),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            defaultSourceLang = prefs[Keys.DEFAULT_SOURCE_LANG] ?: "auto",
            defaultTargetLang = prefs[Keys.DEFAULT_TARGET_LANG] ?: "tr",
            defaultDomain = TranslationDomain.fromApiValue(
                prefs[Keys.DEFAULT_DOMAIN] ?: TranslationDomain.GENERAL.apiValue
            ),
            defaultFormality = FormalityLevel.fromApiValue(
                prefs[Keys.DEFAULT_FORMALITY] ?: FormalityLevel.NEUTRAL.apiValue
            ),
            preferredEngine = TranslationEngine.fromId(
                prefs[Keys.PREFERRED_ENGINE] ?: TranslationEngine.HYBRID_SMART.id
            ),
            customBackendUrl = prefs[Keys.CUSTOM_BACKEND_URL] ?: BuildConfig.BACKEND_URL,
            libreTranslateUrl = prefs[Keys.LIBRE_TRANSLATE_URL] ?: BuildConfig.LIBRE_TRANSLATE_URL,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            analyticsConsent = prefs[Keys.ANALYTICS_CONSENT] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f
        )
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun updateDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun updateDefaultLanguages(source: String, target: String) {
        context.dataStore.edit {
            it[Keys.DEFAULT_SOURCE_LANG] = source
            it[Keys.DEFAULT_TARGET_LANG] = target
        }
    }

    suspend fun updateDefaultDomain(domain: TranslationDomain) {
        context.dataStore.edit { it[Keys.DEFAULT_DOMAIN] = domain.apiValue }
    }

    suspend fun updateDefaultFormality(formality: FormalityLevel) {
        context.dataStore.edit { it[Keys.DEFAULT_FORMALITY] = formality.apiValue }
    }

    suspend fun updatePreferredEngine(engine: TranslationEngine) {
        context.dataStore.edit { it[Keys.PREFERRED_ENGINE] = engine.id }
    }

    suspend fun updateBackendUrls(customBackendUrl: String, libreTranslateUrl: String) {
        context.dataStore.edit {
            it[Keys.CUSTOM_BACKEND_URL] = customBackendUrl.trim()
            it[Keys.LIBRE_TRANSLATE_URL] = libreTranslateUrl.trim()
        }
    }

    suspend fun completeOnboarding(analyticsConsent: Boolean) {
        context.dataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = true
            it[Keys.ANALYTICS_CONSENT] = analyticsConsent
        }
    }

    suspend fun updateAnalyticsConsent(consent: Boolean) {
        context.dataStore.edit { it[Keys.ANALYTICS_CONSENT] = consent }
    }

    suspend fun updateSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.5f, 2.0f) }
    }
}
