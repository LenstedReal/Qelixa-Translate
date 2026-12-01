package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.GeminiApiService
import com.example.data.remote.LingvaApiService
import com.example.data.remote.MultiEngineTranslationService
import com.example.data.remote.MyMemoryApiService
import com.example.data.remote.TranslateApi
import com.example.data.repository.TranslationRepository
import com.example.util.SpeechAndTtsManager
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Ağ modülü (Retrofit + OkHttp + kotlinx.serialization)
 * ve uygulama bağımlılık konteyneri.
 */
object NetworkModule {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val customBackendCache = ConcurrentHashMap<String, TranslateApi>()
    private val lingvaCache = ConcurrentHashMap<String, LingvaApiService>()

    val geminiApiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiApiService::class.java)
    }

    val myMemoryApiService: MyMemoryApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mymemory.translated.net/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MyMemoryApiService::class.java)
    }

    val lingvaApiService: LingvaApiService by lazy {
        createLingvaApi("https://lingva.ml/")
    }

    fun isValidHttpsBaseUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        val parsed = normalized.toHttpUrlOrNull() ?: return false
        return parsed.isHttps && parsed.host.contains(".")
    }

    fun normalizeHttpsBaseUrl(rawUrl: String, fallback: String): String {
        val trimmed = rawUrl.trim()
        if (!isValidHttpsBaseUrl(trimmed)) return fallback
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun createLingvaApi(baseUrl: String): LingvaApiService {
        val normalized = normalizeHttpsBaseUrl(baseUrl, "https://lingva.ml/")
        return lingvaCache.getOrPut(normalized) {
            Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(LingvaApiService::class.java)
        }
    }

    fun createCustomBackendApi(baseUrl: String): TranslateApi {
        val normalized = normalizeHttpsBaseUrl(baseUrl, "https://api.mymemory.translated.net/")
        return customBackendCache.getOrPut(normalized) {
            Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(TranslateApi::class.java)
        }
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val multiEngineTranslationService: MultiEngineTranslationService by lazy {
        MultiEngineTranslationService(
            geminiApi = NetworkModule.geminiApiService,
            myMemoryApi = NetworkModule.myMemoryApiService,
            lingvaApiProvider = { url -> NetworkModule.createLingvaApi(url) },
            customBackendProvider = { url -> NetworkModule.createCustomBackendApi(url) },
            json = NetworkModule.json
        )
    }

    val translationRepository: TranslationRepository by lazy {
        TranslationRepository(
            translationService = multiEngineTranslationService,
            historyDao = database.historyDao(),
            glossaryDao = database.glossaryDao()
        )
    }

    val speechAndTtsManager: SpeechAndTtsManager by lazy {
        SpeechAndTtsManager(appContext)
    }
}
