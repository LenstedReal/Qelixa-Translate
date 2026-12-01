package com.example.data.repository

import com.example.BuildConfig
import com.example.data.local.GlossaryDao
import com.example.data.local.GlossaryTermEntity
import com.example.data.local.TranslationHistoryDao
import com.example.data.local.TranslationHistoryEntity
import com.example.data.remote.MultiEngineTranslationService
import com.example.domain.model.GlossaryEntryDto
import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslateResponse
import com.example.domain.model.TranslationEngine
import kotlinx.coroutines.flow.Flow

data class TranslationExecutionResult(
    val response: TranslateResponse,
    val savedHistoryId: Long? = null
)

class TranslationRepository(
    private val translationService: MultiEngineTranslationService,
    private val historyDao: TranslationHistoryDao,
    private val glossaryDao: GlossaryDao
) {
    val allHistory: Flow<List<TranslationHistoryEntity>> = historyDao.getAllHistory()
    val favoriteHistory: Flow<List<TranslationHistoryEntity>> = historyDao.getFavoriteHistory()
    val allGlossaryTerms: Flow<List<GlossaryTermEntity>> = glossaryDao.getAllTerms()

    fun searchHistory(query: String): Flow<List<TranslationHistoryEntity>> =
        historyDao.searchHistory(query)

    fun isGeminiKeyConfigured(): Boolean = translationService.isGeminiKeyConfigured()

    suspend fun translateText(
        request: TranslateRequest,
        engine: TranslationEngine,
        customBackendUrl: String = BuildConfig.BACKEND_URL,
        lingvaBaseUrl: String = BuildConfig.LIBRE_TRANSLATE_URL,
        saveToHistory: Boolean = true
    ): TranslationExecutionResult {
        val activeTerms = glossaryDao.getActiveTermsOnce()
        val combinedGlossary = (request.glossary + activeTerms.map {
            GlossaryEntryDto(source = it.sourceTerm, target = it.targetTerm)
        }).distinctBy { it.source.lowercase() to it.target.lowercase() }

        val finalRequest = request.copy(glossary = combinedGlossary)
        val response = translationService.translate(
            request = finalRequest,
            engine = engine,
            customBackendUrl = customBackendUrl,
            lingvaBaseUrl = lingvaBaseUrl
        )

        var insertedId: Long? = null
        if (saveToHistory && request.text.isNotBlank() && response.translation.isNotBlank()) {
            insertedId = historyDao.insertHistory(
                TranslationHistoryEntity(
                    sourceText = request.text,
                    translatedText = response.translation,
                    sourceLanguage = request.sourceLanguage,
                    targetLanguage = request.targetLanguage,
                    detectedLanguage = response.detectedLanguage,
                    domain = request.domain,
                    formality = request.formality,
                    mode = request.mode,
                    notes = response.notes,
                    engineUsed = response.engineName
                )
            )
        }

        return TranslationExecutionResult(response = response, savedHistoryId = insertedId)
    }

    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        historyDao.setFavorite(id, isFavorite)
    }

    suspend fun deleteHistoryItem(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearAllHistory() {
        historyDao.clearAllHistory()
    }

    suspend fun addOrUpdateGlossaryTerm(term: GlossaryTermEntity) {
        glossaryDao.insertTerm(term)
    }

    suspend fun toggleGlossaryTermActive(id: Long, isActive: Boolean) {
        glossaryDao.setTermActive(id, isActive)
    }

    suspend fun deleteGlossaryTerm(id: Long) {
        glossaryDao.deleteTermById(id)
    }

    suspend fun clearAllGlossary() {
        glossaryDao.clearAllTerms()
    }

    suspend fun importGlossaryCsv(csvContent: String, defaultDomain: String = "scientific"): Int {
        val lines = csvContent.lines()
            .map { it.removePrefix("\uFEFF").trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }

        val entities = mutableListOf<GlossaryTermEntity>()
        for ((index, line) in lines.withIndex()) {
            val parts = parseCsvLine(line)
            if (parts.size >= 2) {
                val src = parts[0].trim().removeSurrounding("\"")
                val tgt = parts[1].trim().removeSurrounding("\"")
                if (index == 0 && (src.equals("source", true) || src.equals("kaynak", true))) {
                    continue
                }
                val dom = parts.getOrNull(2)?.trim()?.removeSurrounding("\"")?.ifBlank { defaultDomain } ?: defaultDomain
                val note = parts.getOrNull(3)?.trim()?.removeSurrounding("\"") ?: ""
                if (src.isNotBlank() && tgt.isNotBlank()) {
                    entities.add(
                        GlossaryTermEntity(
                            sourceTerm = src,
                            targetTerm = tgt,
                            domain = dom,
                            notes = note,
                            isActive = true
                        )
                    )
                }
            }
        }
        if (entities.isNotEmpty()) {
            glossaryDao.insertTerms(entities)
        }
        return entities.size
    }

    suspend fun exportGlossaryCsv(): String {
        val terms = glossaryDao.getAllTermsOnce()
        return buildString {
            appendLine("source,target,domain,notes")
            for (term in terms) {
                val s = escapeCsv(term.sourceTerm)
                val t = escapeCsv(term.targetTerm)
                val d = escapeCsv(term.domain)
                val n = escapeCsv(term.notes)
                appendLine("$s,$t,$d,$n")
            }
        }
    }

    suspend fun seedInitialGlossaryIfNeeded() {
        if (glossaryDao.countTerms() == 0) {
            val starterTerms = listOf(
                GlossaryTermEntity(
                    sourceTerm = "peer review",
                    targetTerm = "akran değerlendirmesi",
                    domain = "scientific",
                    notes = "Akademik yayın hakem süreci"
                ),
                GlossaryTermEntity(
                    sourceTerm = "double-blind study",
                    targetTerm = "çift kör çalışma",
                    domain = "scientific",
                    notes = "Klinik ve deneysel araştırma yöntemi"
                ),
                GlossaryTermEntity(
                    sourceTerm = "CRISPR-Cas9",
                    targetTerm = "CRISPR-Cas9 gen düzenleme sistemi",
                    domain = "scientific",
                    notes = "Moleküler biyoloji ve genetik"
                ),
                GlossaryTermEntity(
                    sourceTerm = "zero-trust architecture",
                    targetTerm = "sıfır güven mimarisi",
                    domain = "technical",
                    notes = "Siber güvenlik standardı"
                ),
                GlossaryTermEntity(
                    sourceTerm = "prompt injection",
                    targetTerm = "istem enjeksiyonu",
                    domain = "technical",
                    notes = "LLM güvenliği terimi"
                ),
                GlossaryTermEntity(
                    sourceTerm = "open-source license",
                    targetTerm = "açık kaynak lisansı",
                    domain = "legal",
                    notes = "Yazılım hukuku terimi"
                ),
                GlossaryTermEntity(
                    sourceTerm = "force majeure",
                    targetTerm = "mücbir sebep",
                    domain = "legal",
                    notes = "Sözleşme hukuku terimi"
                )
            )
            glossaryDao.insertTerms(starterTerms)
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        val delimiter = if (line.contains(';') && !line.contains(',')) ';' else ','

        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"$clean\""
        } else {
            clean
        }
    }
}
