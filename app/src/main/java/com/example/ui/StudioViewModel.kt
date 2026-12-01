package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GlossaryTermEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TranslationHistoryEntity
import com.example.data.repository.TranslationRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.FormalityLevel
import com.example.domain.model.GlossaryEntryDto
import com.example.domain.model.LineTranslationStatus
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslationDomain
import com.example.domain.model.TranslationEngine
import com.example.domain.model.TranslationMode
import com.example.util.DocumentLineParser
import com.example.util.OcrProcessor
import com.example.util.SampleDocument
import com.example.util.SpeechAndTtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class LineFilterMode(val labelTr: String) {
    ALL("Tümü"),
    PENDING("Bekleyen"),
    COMPLETED("Çevrilen"),
    ERRORS("Hatalı")
}

data class TranslateUiState(
    val input: String = "In a recent double-blind study, peer review confirmed that CRISPR-Cas9 gene editing and zero-trust architecture principles can transform modern scientific computing.",
    val output: String = "",
    val source: String = "auto",
    val target: String = "tr",
    val detectedLanguage: String? = null,
    val mode: TranslationMode = TranslationMode.EXPLAIN,
    val domain: TranslationDomain = TranslationDomain.SCIENTIFIC,
    val formality: FormalityLevel = FormalityLevel.FORMAL,
    val style: String = "",
    val locale: String = "tr-TR",
    val contextText: String = "",
    val customInstructions: String = "",
    val preserveFormatting: Boolean = true,
    val engine: TranslationEngine = TranslationEngine.HYBRID_SMART,
    val notes: String? = null,
    val alternatives: List<String> = emptyList(),
    val appliedGlossary: List<GlossaryEntryDto> = emptyList(),
    val engineUsedLabel: String = "",
    val lastHistoryId: Long? = null,
    val isCurrentFavorite: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null
)

data class FileReaderUiState(
    val fileName: String = "",
    val lines: List<DocumentLineItem> = emptyList(),
    val isBatchTranslating: Boolean = false,
    val isPaused: Boolean = false,
    val translatedCount: Int = 0,
    val totalTranslatableCount: Int = 0,
    val errorCount: Int = 0,
    val activeReadingLineNumber: Int? = null,
    val isAutoReadingTts: Boolean = false,
    val bilingualReadMode: Boolean = true,
    val selectedLineForDetail: DocumentLineItem? = null,
    val searchQuery: String = "",
    val filterMode: LineFilterMode = LineFilterMode.ALL,
    val statusBanner: String? = null
)

data class SpeechCameraUiState(
    val voiceTranscript: String = "",
    val voiceTranslation: String = "",
    val isTranslatingVoice: Boolean = false,
    val ocrFullText: String = "",
    val ocrLines: List<String> = emptyList(),
    val ocrTranslatedText: String = "",
    val isProcessingOcr: Boolean = false,
    val isTranslatingOcr: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: TranslationRepository,
    private val settingsDataStore: SettingsDataStore,
    val speechAndTtsManager: SpeechAndTtsManager
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _translateState = MutableStateFlow(TranslateUiState())
    val translateState: StateFlow<TranslateUiState> = _translateState.asStateFlow()

    private val _fileReaderState = MutableStateFlow(FileReaderUiState())
    val fileReaderState: StateFlow<FileReaderUiState> = _fileReaderState.asStateFlow()

    private val _speechCameraState = MutableStateFlow(SpeechCameraUiState())
    val speechCameraState: StateFlow<SpeechCameraUiState> = _speechCameraState.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val _onlyFavoritesFilter = MutableStateFlow(false)
    val onlyFavoritesFilter: StateFlow<Boolean> = _onlyFavoritesFilter.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _navigateToTranslateEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val navigateToTranslateEvents: SharedFlow<Unit> = _navigateToTranslateEvents.asSharedFlow()

    val historyItems: StateFlow<List<TranslationHistoryEntity>> = combine(
        _historySearchQuery,
        _onlyFavoritesFilter
    ) { query, favOnly -> query.trim() to favOnly }
        .flatMapLatest { (query, favOnly) ->
            when {
                query.isNotEmpty() -> repository.searchHistory(query)
                favOnly -> repository.favoriteHistory
                else -> repository.allHistory
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val glossaryTerms: StateFlow<List<GlossaryTermEntity>> = repository.allGlossaryTerms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isGeminiConfigured: Boolean
        get() = repository.isGeminiKeyConfigured()

    private var translateJob: Job? = null
    private var batchFileJob: Job? = null
    private var autoReadJob: Job? = null
    private var voiceTranslateJob: Job? = null
    private var ocrTranslateJob: Job? = null

    init {
        // İlk örnek bilimsel makaleyi Satır Satır Okuyucu'ya yükle (çeviri ekranı ayarlarını ezmeden)
        loadSampleDocument(DocumentLineParser.sampleDocuments.first(), syncTranslateLanguages = false)

        // Kullanıcı ayarları yüklendiğinde varsayılan tercihleri bir kez eşitle
        viewModelScope.launch {
            val initialSettings = settingsDataStore.settingsFlow.first()
            _translateState.update {
                it.copy(
                    source = initialSettings.defaultSourceLang,
                    target = initialSettings.defaultTargetLang,
                    domain = initialSettings.defaultDomain,
                    formality = initialSettings.defaultFormality,
                    engine = initialSettings.preferredEngine,
                    locale = SupportedLanguages.findByCode(initialSettings.defaultTargetLang).localeTag
                )
            }
        }
    }

    fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    // --- Çeviri Ekranı Aksiyonları ---

    fun onInputChanged(text: String) {
        _translateState.update { it.copy(input = text, error = null) }
    }

    fun onSourceChanged(code: String) {
        _translateState.update { it.copy(source = code, error = null) }
    }

    fun onTargetChanged(code: String) {
        val localeTag = SupportedLanguages.findByCode(code).localeTag
        _translateState.update { it.copy(target = code, locale = localeTag, error = null) }
    }

    fun swapLanguages() {
        _translateState.update { s ->
            val candidateTarget = if (s.source == "auto") {
                s.detectedLanguage?.takeIf { it != "auto" && !it.equals(s.target, ignoreCase = true) }
                    ?: if (s.target == "tr") "en" else "tr"
            } else {
                s.source
            }
            val newSource = s.target
            val newTarget = if (candidateTarget.equals(newSource, ignoreCase = true)) {
                if (newSource == "tr") "en" else "tr"
            } else {
                candidateTarget
            }
            s.copy(
                source = newSource,
                target = newTarget,
                locale = SupportedLanguages.findByCode(newTarget).localeTag,
                input = s.output.ifBlank { s.input },
                output = if (s.output.isNotBlank()) s.input else "",
                lastHistoryId = null,
                isCurrentFavorite = false,
                error = null
            )
        }
    }

    fun onModeChanged(mode: TranslationMode) {
        _translateState.update { it.copy(mode = mode) }
    }

    fun onDomainChanged(domain: TranslationDomain) {
        _translateState.update { it.copy(domain = domain) }
    }

    fun onFormalityChanged(formality: FormalityLevel) {
        _translateState.update { it.copy(formality = formality) }
    }

    fun onEngineChanged(engine: TranslationEngine) {
        _translateState.update { it.copy(engine = engine) }
        viewModelScope.launch { settingsDataStore.updatePreferredEngine(engine) }
    }

    fun onAdvancedFieldsUpdated(
        style: String,
        locale: String,
        contextText: String,
        customInstructions: String,
        preserveFormatting: Boolean
    ) {
        _translateState.update {
            it.copy(
                style = style,
                locale = locale,
                contextText = contextText,
                customInstructions = customInstructions,
                preserveFormatting = preserveFormatting
            )
        }
    }

    fun clearTranslateInput() {
        translateJob?.cancel()
        _translateState.update {
            it.copy(
                input = "",
                output = "",
                notes = null,
                alternatives = emptyList(),
                appliedGlossary = emptyList(),
                lastHistoryId = null,
                isCurrentFavorite = false,
                loading = false,
                error = null
            )
        }
    }

    fun applyAlternativeTranslation(alternativeText: String) {
        if (alternativeText.isBlank()) return
        _translateState.update { state ->
            val updatedAlternatives = state.alternatives.toMutableList().apply {
                remove(alternativeText)
                if (state.output.isNotBlank() && !contains(state.output)) {
                    add(0, state.output)
                }
            }
            state.copy(
                output = alternativeText,
                alternatives = updatedAlternatives
            )
        }
        emitSnackbar("Alternatif çeviri uygulandı.")
    }

    fun toggleCurrentTranslationFavorite() {
        val state = _translateState.value
        val historyId = state.lastHistoryId ?: return
        val nextFav = !state.isCurrentFavorite
        _translateState.update { it.copy(isCurrentFavorite = nextFav) }
        viewModelScope.launch {
            repository.toggleFavorite(historyId, nextFav)
            emitSnackbar(if (nextFav) "Favorilere eklendi." else "Favorilerden çıkarıldı.")
        }
    }

    fun translate() {
        val s = _translateState.value
        if (s.input.isBlank()) return
        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            _translateState.update { it.copy(loading = true, error = null) }
            val currentSettings = settings.value
            try {
                val execution = repository.translateText(
                    request = TranslateRequest(
                        text = s.input.trim(),
                        sourceLanguage = s.source,
                        targetLanguage = s.target,
                        mode = s.mode.apiValue,
                        domain = s.domain.apiValue,
                        style = s.style,
                        formality = s.formality.apiValue,
                        locale = s.locale,
                        context = s.contextText,
                        preserveFormatting = s.preserveFormatting,
                        customInstructions = s.customInstructions
                    ),
                    engine = s.engine,
                    customBackendUrl = currentSettings.customBackendUrl,
                    lingvaBaseUrl = currentSettings.libreTranslateUrl,
                    saveToHistory = true
                )
                val response = execution.response
                _translateState.update {
                    it.copy(
                        output = response.translation,
                        detectedLanguage = response.detectedLanguage,
                        notes = response.notes,
                        alternatives = response.alternatives,
                        appliedGlossary = response.appliedGlossary,
                        engineUsedLabel = response.engineName,
                        lastHistoryId = execution.savedHistoryId,
                        isCurrentFavorite = false,
                        loading = false,
                        error = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                _translateState.update {
                    it.copy(
                        loading = false,
                        error = e.message ?: "Çeviri tamamlanamadı. Ağ bağlantınızı kontrol edin."
                    )
                }
            }
        }
    }

    fun onIncomingExternalText(sharedText: String) {
        if (sharedText.isBlank()) return
        _translateState.update { it.copy(input = sharedText.trim()) }
        _navigateToTranslateEvents.tryEmit(Unit)
        translate()
    }

    // --- Satır Satır Dosya Okuyucu & Çevirici Aksiyonları ---

    fun loadSampleDocument(sample: SampleDocument, syncTranslateLanguages: Boolean = true) {
        stopBatchTranslation()
        stopLineByLineTtsReading()
        val parsed = DocumentLineParser.parseTextLineByLine(sample.content)
        val translatableTotal = parsed.count { it.isTranslatable }
        _fileReaderState.update {
            FileReaderUiState(
                fileName = sample.fileName,
                lines = parsed,
                totalTranslatableCount = translatableTotal,
                statusBanner = "\"${sample.title}\" satır satır ayrıştırıldı ($translatableTotal çevrilebilir satır)."
            )
        }
        if (syncTranslateLanguages) {
            _translateState.update {
                it.copy(
                    domain = TranslationDomain.fromApiValue(sample.domain),
                    source = sample.sourceLang,
                    target = sample.targetLang,
                    locale = SupportedLanguages.findByCode(sample.targetLang).localeTag
                )
            }
        }
    }

    fun loadDocumentFromUri(context: Context, uri: Uri) {
        stopBatchTranslation()
        stopLineByLineTtsReading()
        viewModelScope.launch {
            runCatching {
                val name = DocumentLineParser.readFileName(context, uri)
                val parsed = DocumentLineParser.parseUriLineByLine(context, uri)
                val translatableTotal = parsed.count { it.isTranslatable }
                _fileReaderState.update {
                    FileReaderUiState(
                        fileName = name,
                        lines = parsed,
                        totalTranslatableCount = translatableTotal,
                        statusBanner = "$name başarıyla yüklendi (${parsed.size} toplam satır, $translatableTotal çevrilebilir satır)."
                    )
                }
            }.onFailure { e ->
                _fileReaderState.update {
                    it.copy(statusBanner = "Dosya okunamadı: ${e.localizedMessage}")
                }
            }
        }
    }

    fun loadCustomTextIntoLineReader(title: String, rawContent: String) {
        stopBatchTranslation()
        stopLineByLineTtsReading()
        val parsed = DocumentLineParser.parseTextLineByLine(rawContent)
        val translatableTotal = parsed.count { it.isTranslatable }
        _fileReaderState.update {
            FileReaderUiState(
                fileName = title,
                lines = parsed,
                totalTranslatableCount = translatableTotal,
                statusBanner = "$title satır satır okumaya hazır ($translatableTotal satır)."
            )
        }
    }

    fun onFileLineSearchChanged(query: String) {
        _fileReaderState.update { it.copy(searchQuery = query) }
    }

    fun onFileLineFilterChanged(filterMode: LineFilterMode) {
        _fileReaderState.update { it.copy(filterMode = filterMode) }
    }

    fun startOrResumeBatchLineTranslation(onlyFailedLines: Boolean = false) {
        val currentReader = _fileReaderState.value
        if (currentReader.lines.isEmpty()) return

        batchFileJob?.cancel()
        _fileReaderState.update {
            it.copy(
                isBatchTranslating = true,
                isPaused = false,
                statusBanner = if (onlyFailedLines) {
                    "Hatalı satırlar yeniden çevriliyor…"
                } else {
                    "Satır satır bağlam korumalı çeviri devam ediyor…"
                }
            )
        }

        batchFileJob = viewModelScope.launch {
            val s = _translateState.value
            val currentSettings = settings.value
            val rollingContext = ArrayDeque<String>(2)

            try {
                for (item in _fileReaderState.value.lines) {
                    if (!_fileReaderState.value.isBatchTranslating || _fileReaderState.value.isPaused) {
                        break
                    }
                    if (!item.isTranslatable) continue

                    val shouldSkip = if (onlyFailedLines) {
                        item.status != LineTranslationStatus.ERROR
                    } else {
                        item.status == LineTranslationStatus.COMPLETED && item.translatedText.isNotBlank()
                    }

                    if (shouldSkip) {
                        if (item.translatedText.isNotBlank()) {
                            rollingContext.addLast("${item.sourceText} -> ${item.translatedText}")
                            if (rollingContext.size > 2) rollingContext.removeFirst()
                        }
                        continue
                    }

                    updateLineItem(item.lineNumber) {
                        it.copy(status = LineTranslationStatus.TRANSLATING)
                    }

                    val contextWindow = rollingContext.joinToString(" | ")
                    try {
                        val execution = repository.translateText(
                            request = TranslateRequest(
                                text = item.sourceText,
                                sourceLanguage = s.source,
                                targetLanguage = s.target,
                                mode = s.mode.apiValue,
                                domain = s.domain.apiValue,
                                style = s.style,
                                formality = s.formality.apiValue,
                                locale = s.locale,
                                context = contextWindow,
                                preserveFormatting = true,
                                customInstructions = s.customInstructions
                            ),
                            engine = s.engine,
                            customBackendUrl = currentSettings.customBackendUrl,
                            lingvaBaseUrl = currentSettings.libreTranslateUrl,
                            saveToHistory = false
                        )
                        val translated = execution.response
                        rollingContext.addLast("${item.sourceText} -> ${translated.translation}")
                        if (rollingContext.size > 2) rollingContext.removeFirst()

                        updateLineItem(item.lineNumber) {
                            it.copy(
                                translatedText = translated.translation,
                                notes = translated.notes,
                                engineUsed = translated.engineName,
                                status = LineTranslationStatus.COMPLETED,
                                appliedGlossaryTerms = translated.appliedGlossary.map { g -> "${g.source} → ${g.target}" }
                            )
                        }
                    } catch (ce: CancellationException) {
                        updateLineItem(item.lineNumber) {
                            if (it.status == LineTranslationStatus.TRANSLATING) {
                                it.copy(status = LineTranslationStatus.IDLE)
                            } else it
                        }
                        throw ce
                    } catch (err: Throwable) {
                        updateLineItem(item.lineNumber) {
                            it.copy(
                                status = LineTranslationStatus.ERROR,
                                notes = err.message ?: "Satır çevrilemedi"
                            )
                        }
                    }
                }
            } finally {
                resetStuckTranslatingLines()
                val updatedLines = _fileReaderState.value.lines
                val completedCount = updatedLines.count { it.isTranslatable && it.status == LineTranslationStatus.COMPLETED }
                val errCount = updatedLines.count { it.isTranslatable && it.status == LineTranslationStatus.ERROR }
                val totalCount = updatedLines.count { it.isTranslatable }
                val isAllDone = completedCount >= totalCount && totalCount > 0

                _fileReaderState.update {
                    it.copy(
                        isBatchTranslating = false,
                        translatedCount = completedCount,
                        errorCount = errCount,
                        statusBanner = when {
                            it.isPaused -> "Duraklatıldı ($completedCount/$totalCount satır tamamlandı)."
                            isAllDone -> "Tüm dosya satır satır çevrildi ($completedCount/$totalCount satır)."
                            errCount > 0 -> "$completedCount/$totalCount satır çevrildi, $errCount satırda hata oluştu."
                            else -> "$completedCount/$totalCount satır tamamlandı."
                        }
                    )
                }
            }
        }
    }

    fun pauseBatchTranslation() {
        _fileReaderState.update {
            it.copy(
                isBatchTranslating = false,
                isPaused = true,
                statusBanner = "Satır satır çeviri duraklatıldı. İstediğiniz an devam edebilirsiniz."
            )
        }
        batchFileJob?.cancel()
        resetStuckTranslatingLines()
    }

    fun stopBatchTranslation() {
        batchFileJob?.cancel()
        resetStuckTranslatingLines()
        _fileReaderState.update {
            it.copy(isBatchTranslating = false, isPaused = false)
        }
    }

    private fun resetStuckTranslatingLines() {
        _fileReaderState.update { state ->
            val cleaned = state.lines.map { line ->
                if (line.status == LineTranslationStatus.TRANSLATING) {
                    line.copy(status = LineTranslationStatus.IDLE)
                } else line
            }
            state.copy(lines = cleaned)
        }
    }

    fun resetDocumentTranslations() {
        stopBatchTranslation()
        stopLineByLineTtsReading()
        _fileReaderState.update { state ->
            state.copy(
                translatedCount = 0,
                errorCount = 0,
                statusBanner = "Çeviriler sıfırlandı. Yeniden satır satır çevirmeye hazır.",
                lines = state.lines.map { line ->
                    if (line.isTranslatable) {
                        line.copy(
                            translatedText = "",
                            notes = null,
                            status = LineTranslationStatus.IDLE,
                            appliedGlossaryTerms = emptyList()
                        )
                    } else line
                }
            )
        }
    }

    fun translateSingleLine(lineNumber: Int, explainMode: Boolean = false) {
        val targetLine = _fileReaderState.value.lines.firstOrNull { it.lineNumber == lineNumber } ?: return
        if (!targetLine.isTranslatable) return

        viewModelScope.launch {
            updateLineItem(lineNumber) { it.copy(status = LineTranslationStatus.TRANSLATING) }
            val s = _translateState.value
            val currentSettings = settings.value

            val prevContext = _fileReaderState.value.lines
                .filter { it.isTranslatable && it.lineNumber < lineNumber }
                .takeLast(2)
                .joinToString(" | ") { "${it.sourceText} -> ${it.translatedText}" }

            try {
                val execution = repository.translateText(
                    request = TranslateRequest(
                        text = targetLine.sourceText,
                        sourceLanguage = s.source,
                        targetLanguage = s.target,
                        mode = if (explainMode) TranslationMode.EXPLAIN.apiValue else s.mode.apiValue,
                        domain = s.domain.apiValue,
                        style = s.style,
                        formality = s.formality.apiValue,
                        locale = s.locale,
                        context = prevContext,
                        preserveFormatting = true,
                        customInstructions = s.customInstructions
                    ),
                    engine = s.engine,
                    customBackendUrl = currentSettings.customBackendUrl,
                    lingvaBaseUrl = currentSettings.libreTranslateUrl,
                    saveToHistory = false
                )
                val res = execution.response
                updateLineItem(lineNumber) {
                    val updated = it.copy(
                        translatedText = res.translation,
                        notes = res.notes,
                        engineUsed = res.engineName,
                        status = LineTranslationStatus.COMPLETED,
                        appliedGlossaryTerms = res.appliedGlossary.map { g -> "${g.source} → ${g.target}" }
                    )
                    if (_fileReaderState.value.selectedLineForDetail?.lineNumber == lineNumber) {
                        _fileReaderState.update { st -> st.copy(selectedLineForDetail = updated) }
                    }
                    updated
                }
            } catch (ce: CancellationException) {
                updateLineItem(lineNumber) { it.copy(status = LineTranslationStatus.IDLE) }
                throw ce
            } catch (err: Throwable) {
                updateLineItem(lineNumber) {
                    it.copy(
                        status = LineTranslationStatus.ERROR,
                        notes = err.message ?: "Satır çevrilemedi"
                    )
                }
            }
        }
    }

    fun selectLineForDetail(item: DocumentLineItem?) {
        _fileReaderState.update { it.copy(selectedLineForDetail = item) }
    }

    fun updateManualLineTranslation(lineNumber: Int, newText: String) {
        updateLineItem(lineNumber) {
            val updated = it.copy(
                translatedText = newText,
                status = if (newText.isNotBlank()) LineTranslationStatus.COMPLETED else LineTranslationStatus.IDLE
            )
            if (_fileReaderState.value.selectedLineForDetail?.lineNumber == lineNumber) {
                _fileReaderState.update { st -> st.copy(selectedLineForDetail = updated) }
            }
            updated
        }
    }

    fun toggleBilingualReadMode(bilingual: Boolean) {
        _fileReaderState.update { it.copy(bilingualReadMode = bilingual) }
    }

    /**
     * Dosyayı satır satır sesli okur (TTS) ve okunan satırı gerçek zamanlı vurgular.
     */
    fun startLineByLineTtsReading(startFromLine: Int = 1) {
        autoReadJob?.cancel()
        val translatableLines = _fileReaderState.value.lines.filter {
            it.isTranslatable && it.lineNumber >= startFromLine
        }
        if (translatableLines.isEmpty()) return

        _fileReaderState.update {
            it.copy(
                isAutoReadingTts = true,
                activeReadingLineNumber = translatableLines.first().lineNumber
            )
        }

        autoReadJob = viewModelScope.launch {
            val s = _translateState.value
            val rate = settings.value.speechRate
            try {
                for (line in translatableLines) {
                    if (!_fileReaderState.value.isAutoReadingTts) break
                    _fileReaderState.update { it.copy(activeReadingLineNumber = line.lineNumber) }

                    val bilingual = _fileReaderState.value.bilingualReadMode
                    if (bilingual || line.translatedText.isBlank()) {
                        val srcLang = if (s.source == "auto") (s.detectedLanguage ?: "en") else s.source
                        speakAndWait(line.sourceText, srcLang, rate, "line_src_${line.lineNumber}")
                    }
                    if (!_fileReaderState.value.isAutoReadingTts) break

                    if (line.translatedText.isNotBlank()) {
                        speakAndWait(line.translatedText, s.target, rate, "line_tgt_${line.lineNumber}")
                    }
                    delay(250)
                }
            } finally {
                _fileReaderState.update {
                    it.copy(isAutoReadingTts = false, activeReadingLineNumber = null)
                }
            }
        }
    }

    fun stopLineByLineTtsReading() {
        autoReadJob?.cancel()
        speechAndTtsManager.stopSpeaking()
        _fileReaderState.update {
            it.copy(isAutoReadingTts = false, activeReadingLineNumber = null)
        }
    }

    private suspend fun speakAndWait(text: String, langCode: String, rate: Float, utteranceId: String) {
        if (text.isBlank()) return
        val doneSignal = CompletableDeferred<Unit>()
        speechAndTtsManager.speak(text, langCode, rate, utteranceId) {
            doneSignal.complete(Unit)
        }
        val maxWaitMs = (text.length * 95L).coerceIn(1800L, 18000L)
        withTimeoutOrNull(maxWaitMs) {
            doneSignal.await()
        }
    }

    private fun updateLineItem(lineNumber: Int, transform: (DocumentLineItem) -> DocumentLineItem) {
        _fileReaderState.update { state ->
            val updated = state.lines.map {
                if (it.lineNumber == lineNumber) transform(it) else it
            }
            val completed = updated.count { it.isTranslatable && it.status == LineTranslationStatus.COMPLETED }
            val errCount = updated.count { it.isTranslatable && it.status == LineTranslationStatus.ERROR }
            state.copy(
                lines = updated,
                translatedCount = completed,
                errorCount = errCount
            )
        }
    }

    // --- Konuşma ve Kamera OCR Aksiyonları ---

    fun onVoiceResultReceived(spokenText: String) {
        val trimmed = spokenText.trim()
        if (trimmed.isBlank()) return
        voiceTranslateJob?.cancel()
        _speechCameraState.update {
            it.copy(voiceTranscript = trimmed, isTranslatingVoice = true, error = null)
        }
        voiceTranslateJob = viewModelScope.launch {
            val s = _translateState.value
            val currentSettings = settings.value
            try {
                val execution = repository.translateText(
                    request = TranslateRequest(
                        text = trimmed,
                        sourceLanguage = s.source,
                        targetLanguage = s.target,
                        mode = TranslationMode.TRANSLATION_ONLY.apiValue,
                        domain = s.domain.apiValue,
                        formality = s.formality.apiValue
                    ),
                    engine = s.engine,
                    customBackendUrl = currentSettings.customBackendUrl,
                    lingvaBaseUrl = currentSettings.libreTranslateUrl,
                    saveToHistory = true
                )
                _speechCameraState.update {
                    it.copy(voiceTranslation = execution.response.translation, isTranslatingVoice = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _speechCameraState.update {
                    it.copy(isTranslatingVoice = false, error = err.message ?: "Sesli çeviri başarısız oldu.")
                }
            }
        }
    }

    fun updateVoiceTranscriptManual(text: String) {
        _speechCameraState.update { it.copy(voiceTranscript = text, error = null) }
    }

    fun updateOcrTextManual(text: String) {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        _speechCameraState.update {
            it.copy(ocrFullText = text, ocrLines = lines, error = null)
        }
    }

    fun clearOcrState() {
        ocrTranslateJob?.cancel()
        _speechCameraState.update {
            it.copy(
                ocrFullText = "",
                ocrLines = emptyList(),
                ocrTranslatedText = "",
                isProcessingOcr = false,
                isTranslatingOcr = false,
                error = null
            )
        }
    }

    fun processImageUriForOcr(context: Context, uri: Uri) {
        _speechCameraState.update { it.copy(isProcessingOcr = true, error = null) }
        viewModelScope.launch {
            runCatching {
                OcrProcessor.recognizeFromUri(context, uri)
            }.onSuccess { result ->
                if (result.fullText.isBlank()) {
                    _speechCameraState.update {
                        it.copy(
                            isProcessingOcr = false,
                            error = "Görselde okunabilir metin bulunamadı. Daha net bir görsel deneyin."
                        )
                    }
                } else {
                    _speechCameraState.update {
                        it.copy(
                            ocrFullText = result.fullText,
                            ocrLines = result.lines,
                            isProcessingOcr = false
                        )
                    }
                    translateOcrText(result.fullText)
                }
            }.onFailure { err ->
                _speechCameraState.update {
                    it.copy(
                        isProcessingOcr = false,
                        error = "OCR işlemi başarısız: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun processBitmapForOcr(bitmap: Bitmap) {
        _speechCameraState.update { it.copy(isProcessingOcr = true, error = null) }
        viewModelScope.launch {
            runCatching {
                OcrProcessor.recognizeFromBitmap(bitmap)
            }.onSuccess { result ->
                if (result.fullText.isBlank()) {
                    _speechCameraState.update {
                        it.copy(
                            isProcessingOcr = false,
                            error = "Kamera görüntüsünde metin algılanamadı."
                        )
                    }
                } else {
                    _speechCameraState.update {
                        it.copy(
                            ocrFullText = result.fullText,
                            ocrLines = result.lines,
                            isProcessingOcr = false
                        )
                    }
                    translateOcrText(result.fullText)
                }
            }.onFailure { err ->
                _speechCameraState.update {
                    it.copy(isProcessingOcr = false, error = err.localizedMessage)
                }
            }
        }
    }

    fun translateOcrText(textToTranslate: String = _speechCameraState.value.ocrFullText) {
        val trimmed = textToTranslate.trim()
        if (trimmed.isBlank()) return
        ocrTranslateJob?.cancel()
        _speechCameraState.update {
            it.copy(ocrFullText = textToTranslate, isTranslatingOcr = true, error = null)
        }
        ocrTranslateJob = viewModelScope.launch {
            val s = _translateState.value
            val currentSettings = settings.value
            try {
                val execution = repository.translateText(
                    request = TranslateRequest(
                        text = trimmed,
                        sourceLanguage = s.source,
                        targetLanguage = s.target,
                        mode = TranslationMode.TRANSLATION_ONLY.apiValue,
                        domain = s.domain.apiValue,
                        formality = s.formality.apiValue
                    ),
                    engine = s.engine,
                    customBackendUrl = currentSettings.customBackendUrl,
                    lingvaBaseUrl = currentSettings.libreTranslateUrl,
                    saveToHistory = true
                )
                _speechCameraState.update {
                    it.copy(ocrTranslatedText = execution.response.translation, isTranslatingOcr = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _speechCameraState.update {
                    it.copy(isTranslatingOcr = false, error = err.message ?: "OCR çevirisi başarısız oldu.")
                }
            }
        }
    }

    // --- Sözlük (Glossary) Aksiyonları ---

    fun addOrUpdateGlossaryTerm(
        id: Long = 0,
        sourceTerm: String,
        targetTerm: String,
        domain: String,
        notes: String
    ) {
        if (sourceTerm.isBlank() || targetTerm.isBlank()) return
        viewModelScope.launch {
            repository.addOrUpdateGlossaryTerm(
                GlossaryTermEntity(
                    id = id,
                    sourceTerm = sourceTerm.trim(),
                    targetTerm = targetTerm.trim(),
                    domain = domain,
                    notes = notes.trim(),
                    isActive = true
                )
            )
            emitSnackbar("Sözlük terimi kaydedildi.")
        }
    }

    fun toggleGlossaryTermActive(term: GlossaryTermEntity) {
        viewModelScope.launch {
            repository.toggleGlossaryTermActive(term.id, !term.isActive)
        }
    }

    fun deleteGlossaryTerm(id: Long) {
        viewModelScope.launch {
            repository.deleteGlossaryTerm(id)
            emitSnackbar("Terim sözlükten silindi.")
        }
    }

    fun importGlossaryFromCsv(csvText: String, onImported: (Int) -> Unit) {
        viewModelScope.launch {
            val count = repository.importGlossaryCsv(csvText, _translateState.value.domain.apiValue)
            onImported(count)
            emitSnackbar("$count terim sözlüğe aktarıldı.")
        }
    }

    suspend fun exportGlossaryToCsv(): String {
        return repository.exportGlossaryCsv()
    }

    // --- Geçmiş ve Favoriler Aksiyonları ---

    fun onHistorySearchQueryChanged(query: String) {
        _historySearchQuery.value = query
    }

    fun onToggleFavoritesFilter(onlyFavorites: Boolean) {
        _onlyFavoritesFilter.value = onlyFavorites
    }

    fun toggleHistoryFavorite(item: TranslationHistoryEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(item.id, !item.isFavorite)
            if (_translateState.value.lastHistoryId == item.id) {
                _translateState.update { it.copy(isCurrentFavorite = !item.isFavorite) }
            }
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
            _translateState.update { it.copy(lastHistoryId = null, isCurrentFavorite = false) }
            emitSnackbar("Tüm çeviri geçmişi temizlendi.")
        }
    }

    fun restoreHistoryItemToTranslate(item: TranslationHistoryEntity) {
        _translateState.update {
            it.copy(
                input = item.sourceText,
                output = item.translatedText,
                source = item.sourceLanguage,
                target = item.targetLanguage,
                detectedLanguage = item.detectedLanguage,
                domain = TranslationDomain.fromApiValue(item.domain),
                formality = FormalityLevel.fromApiValue(item.formality),
                mode = TranslationMode.fromApiValue(item.mode),
                notes = item.notes,
                engineUsedLabel = item.engineUsed,
                lastHistoryId = item.id,
                isCurrentFavorite = item.isFavorite,
                error = null
            )
        }
    }

    // --- Ayarlar ve İlk Açılış Aksiyonları ---

    fun updateThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsDataStore.updateThemeMode(mode) }
    }

    fun updateDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateDynamicColor(enabled) }
    }

    fun updateDefaultLanguages(source: String, target: String) {
        viewModelScope.launch {
            settingsDataStore.updateDefaultLanguages(source, target)
            _translateState.update {
                it.copy(
                    source = source,
                    target = target,
                    locale = SupportedLanguages.findByCode(target).localeTag
                )
            }
            emitSnackbar("Varsayılan dil çifti güncellendi.")
        }
    }

    fun updateDefaultDomain(domain: TranslationDomain) {
        viewModelScope.launch {
            settingsDataStore.updateDefaultDomain(domain)
            _translateState.update { it.copy(domain = domain) }
        }
    }

    fun updateDefaultFormality(formality: FormalityLevel) {
        viewModelScope.launch {
            settingsDataStore.updateDefaultFormality(formality)
            _translateState.update { it.copy(formality = formality) }
        }
    }

    fun updateBackendUrls(customBackendUrl: String, libreTranslateUrl: String) {
        viewModelScope.launch {
            settingsDataStore.updateBackendUrls(customBackendUrl, libreTranslateUrl)
            emitSnackbar("HTTPS sunucu adresleri kaydedildi.")
        }
    }

    fun updateSpeechRate(rate: Float) {
        viewModelScope.launch { settingsDataStore.updateSpeechRate(rate) }
    }

    fun completeOnboarding(analyticsConsent: Boolean) {
        viewModelScope.launch { settingsDataStore.completeOnboarding(analyticsConsent) }
    }

    fun updateAnalyticsConsent(consent: Boolean) {
        viewModelScope.launch { settingsDataStore.updateAnalyticsConsent(consent) }
    }

    override fun onCleared() {
        super.onCleared()
        speechAndTtsManager.shutdown()
    }

    companion object {
        fun provideFactory(
            repository: TranslationRepository,
            settingsDataStore: SettingsDataStore,
            speechAndTtsManager: SpeechAndTtsManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StudioViewModel(repository, settingsDataStore, speechAndTtsManager) as T
            }
        }
    }
}
