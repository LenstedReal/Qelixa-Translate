package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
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
import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslateResponse
import com.example.domain.model.TranslationEngine
import com.example.ui.StudioViewModel
import com.example.ui.theme.MyApplicationTheme
import com.example.util.SpeechAndTtsManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var speechManager: SpeechAndTtsManager
    private lateinit var viewModel: StudioViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        speechManager = SpeechAndTtsManager(context)

        val fakeService = MultiEngineTranslationService(
            geminiApi = object : GeminiApiService {
                override suspend fun generateContent(apiKey: String, request: GenerateContentRequest): GenerateContentResponse {
                    error("Unused")
                }
            },
            myMemoryApi = object : MyMemoryApiService {
                override suspend fun translate(text: String, langPair: String): MyMemoryResponse {
                    return MyMemoryResponse(MyMemoryData("Çeviri: $text", 0.95))
                }
            },
            lingvaApiProvider = {
                object : LingvaApiService {
                    override suspend fun translate(source: String, target: String, query: String): LingvaResponse {
                        return LingvaResponse(
                            translation = "Yapay Zeka Çevirisi: $query",
                            info = LingvaInfo(detectedSource = "en")
                        )
                    }
                }
            },
            customBackendProvider = {
                object : TranslateApi {
                    override suspend fun translate(request: TranslateRequest): TranslateResponse {
                        return TranslateResponse("Backend: ${request.text}")
                    }
                }
            },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        val repo = TranslationRepository(fakeService, db.historyDao(), db.glossaryDao())
        viewModel = StudioViewModel(repo, SettingsDataStore(context), speechManager)
        viewModel.onEngineChanged(TranslationEngine.LINGVA_OPEN_SOURCE)
    }

    @After
    fun tearDown() {
        speechManager.shutdown()
        db.close()
    }

    @Test
    fun verifyAppNameResource() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Bağlam Çeviri", appName)
    }

    @Test
    fun cuj_onboardingDialogDisplaysAcceptButton() {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                BaglamCeviriStudioApp(viewModel = viewModel, onboardingCompleted = false)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_accept_button").assertIsDisplayed()
    }

    @Test
    fun cuj_translateScreenAndNavigateAllTabs() {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                BaglamCeviriStudioApp(viewModel = viewModel, onboardingCompleted = true)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Translate screen: enter text, scroll & click translate
        composeTestRule.onNodeWithTag("source_text_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("source_text_input").performTextInput("Science illuminates the world")
        composeTestRule.onNodeWithTag("translate_button").performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.translateState.value.output.contains("Yapay Zeka Çevirisi")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translated_output_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("favorite_translation_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Toggle advanced context panel
        composeTestRule.onNodeWithTag("toggle_advanced_context_panel").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("advanced_context_controls").performScrollTo().assertIsDisplayed()

        // 2. Navigate to Line Reader tab
        composeTestRule.onNodeWithTag("nav_tab_file_reader").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_file_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("batch_translate_lines_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("line_card_1").assertIsDisplayed()

        // 3. Navigate to Speech & Camera OCR tab
        composeTestRule.onNodeWithTag("nav_tab_speech_camera").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_input_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pick_photo_ocr_button").performScrollTo().assertIsDisplayed()

        // 4. Navigate to Glossary tab and open inline editor, then add a term
        composeTestRule.onNodeWithTag("nav_tab_glossary").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_glossary_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("glossary_dialog_source_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("glossary_dialog_source_input").performTextInput("neural network")
        composeTestRule.onNodeWithTag("glossary_dialog_target_input").performScrollTo().performTextInput("yapay sinir ağı")
        composeTestRule.onNodeWithTag("glossary_dialog_save_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.glossaryTerms.value.any { it.sourceTerm == "neural network" }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("yapay sinir ağı").assertIsDisplayed()

        // 5. Navigate to History tab
        composeTestRule.onNodeWithTag("nav_tab_history").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_search_input").assertIsDisplayed()

        // 6. Navigate to Settings via top bar
        composeTestRule.onNodeWithTag("top_bar_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_default_source_lang").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_policy_button").performScrollTo().assertIsDisplayed()
    }
}
