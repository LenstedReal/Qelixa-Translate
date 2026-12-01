package com.example.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class LanguageOption(
    val code: String,
    val nameTr: String,
    val nameEn: String,
    val localeTag: String,
    val flagEmoji: String
)

object SupportedLanguages {
    val all: List<LanguageOption> = listOf(
        LanguageOption("auto", "Otomatik Algıla", "Auto Detect", "en-US", "✨"),
        LanguageOption("tr", "Türkçe", "Turkish", "tr-TR", "🇹🇷"),
        LanguageOption("en", "İngilizce", "English", "en-US", "🇬🇧"),
        LanguageOption("de", "Almanca", "German", "de-DE", "🇩🇪"),
        LanguageOption("fr", "Fransızca", "French", "fr-FR", "🇫🇷"),
        LanguageOption("es", "İspanyolca", "Spanish", "es-ES", "🇪🇸"),
        LanguageOption("ar", "Arapça", "Arabic", "ar-SA", "🇸🇦"),
        LanguageOption("ru", "Rusça", "Russian", "ru-RU", "🇷🇺"),
        LanguageOption("ja", "Japonca", "Japanese", "ja-JP", "🇯🇵"),
        LanguageOption("zh", "Çince", "Chinese", "zh-CN", "🇨🇳"),
        LanguageOption("it", "İtalyanca", "Italian", "it-IT", "🇮🇹"),
        LanguageOption("pt", "Portekizce", "Portuguese", "pt-PT", "🇵🇹"),
        LanguageOption("ko", "Korece", "Korean", "ko-KR", "🇰🇷"),
        LanguageOption("nl", "Felemenkçe", "Dutch", "nl-NL", "🇳🇱"),
        LanguageOption("az", "Azerbaycan Türkçesi", "Azerbaijani", "az-AZ", "🇦🇿")
    )

    val targetLanguages: List<LanguageOption> = all.filter { it.code != "auto" }

    fun findByCode(code: String): LanguageOption =
        all.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: LanguageOption(code, code.uppercase(), code.uppercase(), code, "🌐")
}

enum class TranslationDomain(
    val apiValue: String,
    val labelTr: String,
    val descriptionTr: String
) {
    GENERAL("general", "Genel", "Günlük ve standart metinler"),
    SCIENTIFIC("scientific", "Bilimsel & Akademik", "Makale, araştırma, STEM ve hakemli yayınlar"),
    TECHNICAL("technical", "Teknik & Yazılım", "API dokümantasyonu, mühendislik ve BT"),
    LEGAL("legal", "Hukuki & Resmi", "Sözleşmeler, mevzuat ve gizlilik metinleri"),
    LITERARY("literary", "Edebi & Sanatsal", "Roman, deneme, şiir ve öykü"),
    MARKETING("marketing", "Pazarlama & Ürün", "Uygulama mağazası, reklam ve kreatif metin"),
    CASUAL("casual", "Günlük Konuşma", "Doğal diyalog, mesajlaşma ve altyazı");

    companion object {
        fun fromApiValue(value: String): TranslationDomain =
            entries.firstOrNull { it.apiValue == value } ?: GENERAL
    }
}

enum class FormalityLevel(
    val apiValue: String,
    val labelTr: String
) {
    FORMAL("formal", "Resmi (Siz / Kurumsal)"),
    NEUTRAL("neutral", "Nötr (Dengeli)"),
    INFORMAL("informal", "Samimi (Sen / Doğal)");

    companion object {
        fun fromApiValue(value: String): FormalityLevel =
            entries.firstOrNull { it.apiValue == value } ?: NEUTRAL
    }
}

enum class TranslationMode(
    val apiValue: String,
    val labelTr: String
) {
    TRANSLATION_ONLY("translation_only", "Yalnızca Çeviri"),
    EXPLAIN("explain", "Açıklamalı & Analizli");

    companion object {
        fun fromApiValue(value: String): TranslationMode =
            entries.firstOrNull { it.apiValue == value } ?: TRANSLATION_ONLY
    }
}

enum class TranslationEngine(
    val id: String,
    val titleTr: String,
    val badgeTr: String,
    val descriptionTr: String
) {
    HYBRID_SMART(
        id = "hybrid",
        titleTr = "Akıllı Hibrit (Gemini AI + Açık Kaynak)",
        badgeTr = "Önerilen • Kalite & Ücretsiz",
        descriptionTr = "Derin bağlam için Gemini 3.5 Flash AI ve açık kaynaklı ücretsiz API'leri (MyMemory + Lingva) birlikte kullanır."
    ),
    MYMEMORY_FREE(
        id = "mymemory",
        titleTr = "MyMemory Çeviri Belleği (Ücretsiz API)",
        badgeTr = "100% Ücretsiz • Anahtarsız",
        descriptionTr = "API anahtarı gerektirmeyen, dünya çapında açık çeviri belleği ve makine çevirisi motoru."
    ),
    LINGVA_OPEN_SOURCE(
        id = "lingva",
        titleTr = "Lingva / LibreTranslate (Açık Kaynak)",
        badgeTr = "Açık Kaynak • Gizlilik Odaklı",
        descriptionTr = "Açık kaynaklı Lingva ve LibreTranslate uç noktaları üzerinden izlemesiz çeviri."
    ),
    GEMINI_AI(
        id = "gemini",
        titleTr = "Gemini 3.5 Flash (Bağlam & Bilim Motoru)",
        badgeTr = "Yapay Zeka • Maksimum Kalite",
        descriptionTr = "Terim sözlüğü, alan, resmiyet, önceki bağlam ve dilbilimsel açıklama destekli LLM motoru."
    ),
    CUSTOM_BACKEND(
        id = "custom_backend",
        titleTr = "Özel Sunucu (POST /v1/translate)",
        badgeTr = "Kurumsal Backend",
        descriptionTr = "Kendi sunucunuzdaki /v1/translate uç noktasına standart JSON şemasıyla istek gönderir."
    );

    companion object {
        fun fromId(id: String): TranslationEngine =
            entries.firstOrNull { it.id == id } ?: HYBRID_SMART
    }
}

@Serializable
data class GlossaryEntryDto(
    val source: String,
    val target: String
)

@Serializable
data class TranslateRequest(
    val text: String,
    @SerialName("source_language") val sourceLanguage: String = "auto",
    @SerialName("target_language") val targetLanguage: String,
    @SerialName("translation_mode") val mode: String = "translation_only",
    val domain: String = "general",
    val style: String = "",
    val formality: String = "neutral",
    val locale: String = "tr-TR",
    val glossary: List<GlossaryEntryDto> = emptyList(),
    val context: String = "",
    @SerialName("preserve_formatting") val preserveFormatting: Boolean = true,
    @SerialName("custom_instructions") val customInstructions: String = ""
)

@Serializable
data class TranslateResponse(
    val translation: String,
    @SerialName("detected_language") val detectedLanguage: String? = null,
    val notes: String? = null,
    val alternatives: List<String> = emptyList(),
    val engineName: String = "",
    val appliedGlossary: List<GlossaryEntryDto> = emptyList()
)

enum class LineTranslationStatus {
    IDLE,
    SKIPPED_NON_TEXT,
    TRANSLATING,
    COMPLETED,
    ERROR
}

data class DocumentLineItem(
    val lineNumber: Int,
    val rawLine: String,
    val isTranslatable: Boolean,
    val timestampOrPrefix: String? = null,
    val sourceText: String,
    val translatedText: String = "",
    val notes: String? = null,
    val engineUsed: String = "",
    val status: LineTranslationStatus = if (isTranslatable) LineTranslationStatus.IDLE else LineTranslationStatus.SKIPPED_NON_TEXT,
    val appliedGlossaryTerms: List<String> = emptyList()
)

enum class AppThemeMode(val id: String, val labelTr: String) {
    SYSTEM("system", "Sistem Varsayılanı"),
    LIGHT("light", "Açık Tema"),
    DARK("dark", "Koyu Tema");

    companion object {
        fun fromId(id: String): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val defaultSourceLang: String = "auto",
    val defaultTargetLang: String = "tr",
    val defaultDomain: TranslationDomain = TranslationDomain.GENERAL,
    val defaultFormality: FormalityLevel = FormalityLevel.NEUTRAL,
    val preferredEngine: TranslationEngine = TranslationEngine.HYBRID_SMART,
    val customBackendUrl: String = "https://api.mymemory.translated.net/",
    val libreTranslateUrl: String = "https://lingva.ml/",
    val onboardingCompleted: Boolean = false,
    val analyticsConsent: Boolean = false,
    val speechRate: Float = 1.0f
)
