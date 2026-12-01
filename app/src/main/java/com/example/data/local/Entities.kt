package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val detectedLanguage: String? = null,
    val domain: String = "general",
    val formality: String = "neutral",
    val mode: String = "translation_only",
    val notes: String? = null,
    val engineUsed: String = "",
    val isFavorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "glossary_terms")
data class GlossaryTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceTerm: String,
    val targetTerm: String,
    val sourceLang: String = "en",
    val targetLang: String = "tr",
    val domain: String = "general",
    val notes: String = "",
    val isActive: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()
)
