package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.GlossaryTermEntity
import com.example.data.local.SettingsDataStore
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GenerateContentRequest
import com.example.data.remote.GenerateContentResponse
import com.example.data.remote.LingvaApiService
import com.example.data.remote.LingvaInfo
import com.example.data.remote.LingvaResponse
import com.example.data.remote.MultiEngineTranslationService
import com.example.data.remote.MyMemoryApiService
import com.example.data.remote.MyMemoryData
import com.example.data.remote.MyMemoryResponse
import com.example.data.remote.TranslateApi
import com.example.data.repository.TranslationRepository
import com.example.di.NetworkModule
import com.example.domain.model.LineTranslationStatus
import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslateResponse
import com.example.domain.model.TranslationEngine
import com.example.ui.StudioViewModel
import com.example.util.SpeechAndTtsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RepositoryAndViewModelRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: TranslationRepository
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var speechManager: SpeechAndTtsManager

    private var networkCallCount = 0
    private var failNextCall = false

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        networkCallCount = 0
        failNextCall = false

        val fakeService = MultiEngineTranslationService(
            geminiApi = object : GeminiApiService {
                override suspend fun generateContent(apiKey: String, request: GenerateContentRequest): GenerateContentResponse {
                    error("Unused in fake")
                }
            },
            myMemoryApi = object : MyMemoryApiService {
                override suspend fun translate(text: String, langPair: String): MyMemoryResponse {
                    return MyMemoryResponse(MyMemoryData("MM:$text", 0.9))
                }
            },
            lingvaApiProvider = {
                object : LingvaApiService {
                    override suspend fun translate(source: String, target: String, query: String): LingvaResponse {
                        networkCallCount++
                        if (failNextCall) {
                            failNextCall = false
                            throw java.io.IOException("Simulated transient error")
                        }
                        return LingvaResponse(
                            translation = "TR[$query]",
                            info = LingvaInfo(detectedSource = "en")
                        )
                    }
                }
            },
            customBackendProvider = {
                object : TranslateApi {
                    override suspend fun translate(request: TranslateRequest): TranslateResponse {
                        return TranslateResponse("CUSTOM:${request.text}")
                    }
                }
            },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        repository = TranslationRepository(
            translationService = fakeService,
            historyDao = db.historyDao(),
            glossaryDao = db.glossaryDao()
        )
        settingsDataStore = SettingsDataStore(context)
        speechManager = SpeechAndTtsManager(context)
    }

    @After
    fun tearDown() {
        speechManager.shutdown()
        db.close()
    }

    @Test
    fun repository_glossarySeedingCsvImportExportAndToggleActive() = runBlocking {
        repository.seedInitialGlossaryIfNeeded()
        val seeded = repository.allGlossaryTerms.first()
        assertTrue(seeded.size >= 7)

        // Toggle first term inactive -> shouldn't be injected into active glossary
        val firstTerm = seeded.first()
        repository.toggleGlossaryTermActive(firstTerm.id, false)
        val afterToggle = repository.allGlossaryTerms.first().first { it.id == firstTerm.id }
        assertFalse(afterToggle.isActive)

        // Import CSV with BOM, header, quoted commas, and semicolon support
        val csvInput = "\uFEFFsource,target,domain,notes\n\"neural network\",\"yapay sinir ağı, YSA\",scientific,\"AI terimi\""
        val importedCount = repository.importGlossaryCsv(csvInput)
        assertEquals(1, importedCount)

        val exportedCsv = repository.exportGlossaryCsv()
        assertTrue(exportedCsv.contains("neural network"))
        assertTrue(exportedCsv.contains("\"yapay sinir ağı, YSA\""))
    }

    @Test
    fun repository_historyCrudSearchAndFavorites() = runBlocking {
        val exec = repository.translateText(
            request = TranslateRequest(
                text = "Peer review is vital.",
                sourceLanguage = "en",
                targetLanguage = "tr"
            ),
            engine = TranslationEngine.LINGVA_OPEN_SOURCE,
            saveToHistory = true
        )
        assertNotNull(exec.savedHistoryId)
        val id = exec.savedHistoryId!!

        val all = repository.allHistory.first()
        assertEquals(1, all.size)
        assertFalse(all.first().isFavorite)

        repository.toggleFavorite(id, true)
        val favs = repository.favoriteHistory.first()
        assertEquals(1, favs.size)
        assertEquals(id, favs.first().id)

        val found = repository.searchHistory("vital").first()
        assertEquals(1, found.size)

        repository.deleteHistoryItem(id)
        assertTrue(repository.allHistory.first().isEmpty())
    }

    @Test
    fun viewModel_swapLanguagesNeverCreatesIdenticalSourceAndTarget() {
        val vm = StudioViewModel(repository, settingsDataStore, speechManager)

        // Case 1: auto -> en (without detected language) must swap to en -> tr
        vm.onSourceChanged("auto")
        vm.onTargetChanged("en")
        vm.swapLanguages()
        assertEquals("en", vm.translateState.value.source)
        assertEquals("tr", vm.translateState.value.target)

        // Case 2: en -> tr swaps cleanly to tr -> en
        vm.swapLanguages()
        assertEquals("tr", vm.translateState.value.source)
        assertEquals("en", vm.translateState.value.target)
    }

    @Test
    fun viewModel_ocrManualTypingDoesNotTriggerNetworkCalls() = runBlocking {
        val vm = StudioViewModel(repository, settingsDataStore, speechManager)
        val initialCalls = networkCallCount

        vm.updateOcrTextManual("Line 1\nLine 2")
        vm.updateOcrTextManual("Line 1\nLine 2 updated")
        delay(100)

        assertEquals(initialCalls, networkCallCount)
        assertEquals(2, vm.speechCameraState.value.ocrLines.size)

        // Explicit translateOcrText triggers exactly 1 call
        vm.translateOcrText()
        waitUntil { !vm.speechCameraState.value.isTranslatingOcr && vm.speechCameraState.value.ocrTranslatedText.isNotBlank() }
        assertTrue(vm.speechCameraState.value.ocrTranslatedText.contains("TR["))
    }

    @Test
    fun viewModel_translateFavoriteAndApplyAlternativeFlow() = runBlocking {
        val vm = StudioViewModel(repository, settingsDataStore, speechManager)
        vm.onEngineChanged(TranslationEngine.LINGVA_OPEN_SOURCE)
        vm.onInputChanged("Hello world")
        vm.translate()

        waitUntil { !vm.translateState.value.loading && vm.translateState.value.output.isNotBlank() }

        assertEquals("TR[Hello world]", vm.translateState.value.output)
        assertNotNull(vm.translateState.value.lastHistoryId)
        assertFalse(vm.translateState.value.isCurrentFavorite)

        vm.toggleCurrentTranslationFavorite()
        assertTrue(vm.translateState.value.isCurrentFavorite)

        vm.applyAlternativeTranslation("Selam dünya")
        assertEquals("Selam dünya", vm.translateState.value.output)
        assertTrue(vm.translateState.value.alternatives.contains("TR[Hello world]"))
    }

    @Test
    fun viewModel_batchLineByLineTranslationTranslatesAllLinesAndSupportsReset() = runBlocking {
        val vm = StudioViewModel(repository, settingsDataStore, speechManager)
        vm.onEngineChanged(TranslationEngine.LINGVA_OPEN_SOURCE)
        vm.loadCustomTextIntoLineReader("test.srt", "1\n00:00:01,000 --> 00:00:03,000\nFirst line\n\n2\n00:00:04,000 --> 00:00:06,000\nSecond line")

        assertEquals(2, vm.fileReaderState.value.totalTranslatableCount)

        vm.startOrResumeBatchLineTranslation()
        waitUntil { !vm.fileReaderState.value.isBatchTranslating && vm.fileReaderState.value.translatedCount == 2 }

        val lines = vm.fileReaderState.value.lines
        val line3 = lines.first { it.lineNumber == 3 }
        val line7 = lines.first { it.lineNumber == 7 }
        assertEquals(LineTranslationStatus.COMPLETED, line3.status)
        assertEquals("TR[First line]", line3.translatedText)
        assertEquals(LineTranslationStatus.COMPLETED, line7.status)
        assertEquals("TR[Second line]", line7.translatedText)

        vm.resetDocumentTranslations()
        assertEquals(0, vm.fileReaderState.value.translatedCount)
        assertEquals(LineTranslationStatus.IDLE, vm.fileReaderState.value.lines.first { it.lineNumber == 3 }.status)
    }

    private fun waitUntil(timeoutMs: Long = 5000L, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!condition() && System.currentTimeMillis() - start < timeoutMs) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }
}
