package com.example

import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiCandidate
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiPart
import com.example.data.remote.GenerateContentRequest
import com.example.data.remote.GenerateContentResponse
import com.example.data.remote.LingvaApiService
import com.example.data.remote.LingvaInfo
import com.example.data.remote.LingvaResponse
import com.example.data.remote.MultiEngineTranslationService
import com.example.data.remote.MyMemoryApiService
import com.example.data.remote.MyMemoryData
import com.example.data.remote.MyMemoryMatch
import com.example.data.remote.MyMemoryResponse
import com.example.data.remote.TranslateApi
import com.example.di.NetworkModule
import com.example.domain.model.GlossaryEntryDto
import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslateResponse
import com.example.domain.model.TranslationEngine
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class MultiEngineTranslationServiceTest {

    private class FakeGeminiApi(
        private val handler: suspend (String, GenerateContentRequest) -> GenerateContentResponse
    ) : GeminiApiService {
        override suspend fun generateContent(apiKey: String, request: GenerateContentRequest): GenerateContentResponse =
            handler(apiKey, request)
    }

    private class FakeLingvaApi(
        private val handler: suspend (String, String, String) -> LingvaResponse
    ) : LingvaApiService {
        override suspend fun translate(source: String, target: String, query: String): LingvaResponse =
            handler(source, target, query)
    }

    private class FakeMyMemoryApi(
        private val handler: suspend (String, String) -> MyMemoryResponse
    ) : MyMemoryApiService {
        override suspend fun translate(text: String, langPair: String): MyMemoryResponse =
            handler(text, langPair)
    }

    private class FakeCustomBackend(
        private val handler: suspend (TranslateRequest) -> TranslateResponse
    ) : TranslateApi {
        override suspend fun translate(request: TranslateRequest): TranslateResponse =
            handler(request)
    }

    @Test
    fun hybridEngine_usesGeminiStructuredJsonWhenKeyConfigured() = runTest {
        val geminiJson = """
            {
              "translation": "Akran değerlendirmesi bilimsel güvenilirliği artırır.",
              "detected_language": "en",
              "notes": "peer review terimi akademik karşılığıyla çevrildi.",
              "alternatives": ["Hakem değerlendirmesi bilimsel güvenilirliği güçlendirir."]
            }
        """.trimIndent()

        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ ->
                GenerateContentResponse(
                    candidates = listOf(
                        GeminiCandidate(GeminiContent(listOf(GeminiPart(text = geminiJson))))
                    )
                )
            },
            myMemoryApi = FakeMyMemoryApi { _, _ -> error("Should not call MyMemory") },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> error("Should not call Lingva") } },
            customBackendProvider = { FakeCustomBackend { error("Should not call Custom") } },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "AIzaSyTestValidKeyForUnitTest12345" }
        )

        val response = service.translate(
            request = TranslateRequest(
                text = "Peer review improves scientific reliability.",
                sourceLanguage = "auto",
                targetLanguage = "tr",
                mode = "explain",
                glossary = listOf(GlossaryEntryDto("peer review", "akran değerlendirmesi"))
            ),
            engine = TranslationEngine.HYBRID_SMART
        )

        assertEquals("Akran değerlendirmesi bilimsel güvenilirliği artırır.", response.translation)
        assertEquals("en", response.detectedLanguage)
        assertEquals("Gemini 3.5 Flash AI", response.engineName)
        assertEquals(1, response.appliedGlossary.size)
        assertEquals(1, response.alternatives.size)
        assertTrue(response.notes!!.contains("peer review"))
    }

    @Test
    fun lingvaEngine_rotatesMirrorsAndAppliesGlossaryAndAlternatives() = runTest {
        val calledUrls = mutableListOf<String>()

        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Unused") },
            myMemoryApi = FakeMyMemoryApi { _, _ ->
                MyMemoryResponse(
                    responseData = MyMemoryData("alternatif", 0.9),
                    matches = listOf(MyMemoryMatch(translation = "Sıfır güven mimarisi zorunludur."))
                )
            },
            lingvaApiProvider = { url ->
                calledUrls.add(url)
                if (url.contains("broken")) {
                    FakeLingvaApi { _, _, _ -> throw SocketTimeoutException("timeout") }
                } else {
                    FakeLingvaApi { _, _, _ ->
                        LingvaResponse(
                            translation = "zero-trust architecture gereklidir.",
                            info = LingvaInfo(detectedSource = "en")
                        )
                    }
                }
            },
            customBackendProvider = { FakeCustomBackend { error("Unused") } },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        val response = service.translate(
            request = TranslateRequest(
                text = "Zero-trust architecture is required.",
                sourceLanguage = "auto",
                targetLanguage = "tr",
                mode = "explain",
                glossary = listOf(GlossaryEntryDto("zero-trust architecture", "sıfır güven mimarisi"))
            ),
            engine = TranslationEngine.LINGVA_OPEN_SOURCE,
            lingvaBaseUrl = "https://broken.lingva.test/"
        )

        assertTrue(calledUrls.first().contains("broken"))
        assertTrue(calledUrls.size >= 2)
        // Glossary replacement must substitute untranslated term
        assertEquals("sıfır güven mimarisi gereklidir.", response.translation)
        assertEquals("en", response.detectedLanguage)
        assertTrue(response.alternatives.contains("Sıfır güven mimarisi zorunludur."))
        assertNotNull(response.notes)
    }

    @Test
    fun hybridEngine_fallsBackToMyMemoryWhenLingvaFails() = runTest {
        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Unused") },
            myMemoryApi = FakeMyMemoryApi { _, pair ->
                assertEquals("en|tr", pair)
                MyMemoryResponse(
                    responseData = MyMemoryData("Merhaba bilim dünyası", 1.0),
                    matches = listOf(MyMemoryMatch(translation = "Selam bilim dünyası"))
                )
            },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> throw IOException("Lingva down") } },
            customBackendProvider = { FakeCustomBackend { error("Unused") } },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        val result = service.translate(
            request = TranslateRequest(text = "Hello science world", sourceLanguage = "auto", targetLanguage = "tr"),
            engine = TranslationEngine.HYBRID_SMART
        )

        assertEquals("Merhaba bilim dünyası", result.translation)
        assertEquals("MyMemory Ücretsiz API", result.engineName)
        assertEquals(listOf("Selam bilim dünyası"), result.alternatives)
    }

    @Test
    fun customBackendEngine_invokesV1TranslateEndpoint() = runTest {
        var receivedRequest: TranslateRequest? = null
        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Unused") },
            myMemoryApi = FakeMyMemoryApi { _, _ -> error("Unused") },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> error("Unused") } },
            customBackendProvider = {
                FakeCustomBackend { req ->
                    receivedRequest = req
                    TranslateResponse(
                        translation = "Özel sunucu çevirisi",
                        detectedLanguage = "en",
                        notes = "Sunucu notu"
                    )
                }
            },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        val res = service.translate(
            request = TranslateRequest(text = "Hello", sourceLanguage = "en", targetLanguage = "tr"),
            engine = TranslationEngine.CUSTOM_BACKEND,
            customBackendUrl = "https://translate.mycompany.com/"
        )

        assertEquals("Özel sunucu çevirisi", res.translation)
        assertEquals("Özel Backend (/v1/translate)", res.engineName)
        assertEquals("tr-TR", receivedRequest?.locale)
    }

    @Test
    fun offlineError_mapsToClearTurkishOfflineMessage() = runTest {
        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Unused") },
            myMemoryApi = FakeMyMemoryApi { _, _ -> throw UnknownHostException("api.mymemory.translated.net") },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> throw UnknownHostException("lingva.ml") } },
            customBackendProvider = { FakeCustomBackend { error("Unused") } },
            json = NetworkModule.json,
            geminiApiKeyProvider = { "MY_GEMINI_API_KEY" }
        )

        try {
            service.translate(
                request = TranslateRequest(text = "Hello offline test", sourceLanguage = "en", targetLanguage = "tr"),
                engine = TranslationEngine.HYBRID_SMART
            )
            fail("Expected IOException with offline message")
        } catch (e: IOException) {
            assertTrue("Actual message: ${e.message}", e.message!!.contains("Çevrimdışı", ignoreCase = true))
        }
    }

    @Test
    fun http429Error_mapsToRateLimitMessage() {
        val response = Response.error<String>(429, "Too Many Requests".toResponseBody("text/plain".toMediaType()))
        val msg = MultiEngineTranslationService.mapUserFriendlyError(HttpException(response))
        assertTrue(msg.contains("sınırına", ignoreCase = true))
    }

    @Test
    fun sameSourceAndTargetLanguage_returnsWithoutNetworkCall() = runTest {
        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Should not call network") },
            myMemoryApi = FakeMyMemoryApi { _, _ -> error("Should not call network") },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> error("Should not call network") } },
            customBackendProvider = { FakeCustomBackend { error("Should not call network") } },
            json = NetworkModule.json
        )

        val res = service.translate(
            request = TranslateRequest(
                text = "Merhaba dünya",
                sourceLanguage = "tr",
                targetLanguage = "tr",
                mode = "explain"
            ),
            engine = TranslationEngine.HYBRID_SMART
        )

        assertEquals("Merhaba dünya", res.translation)
        assertEquals("Doğrudan Eşleşme", res.engineName)
        assertTrue(res.notes!!.contains("aynı"))
    }

    @Test
    fun guessLanguageCode_detectsMultipleScriptsAndEuropeanLanguages() {
        val service = MultiEngineTranslationService(
            geminiApi = FakeGeminiApi { _, _ -> error("Unused") },
            myMemoryApi = FakeMyMemoryApi { _, _ -> error("Unused") },
            lingvaApiProvider = { FakeLingvaApi { _, _, _ -> error("Unused") } },
            customBackendProvider = { FakeCustomBackend { error("Unused") } },
            json = NetworkModule.json
        )

        assertEquals("tr", service.guessLanguageCode("Bugün hava çok güzel ve güneşli."))
        assertEquals("en", service.guessLanguageCode("Quantum computing enables fast simulations."))
        assertEquals("de", service.guessLanguageCode("Das ist nicht mit der Straße verbunden."))
        assertEquals("fr", service.guessLanguageCode("Les chercheurs dans une université pour les études."))
        assertEquals("es", service.guessLanguageCode("¿Cómo está usted? Los libros para estudiar."))
        assertEquals("ar", service.guessLanguageCode("مرحبا بالعالم"))
        assertEquals("ru", service.guessLanguageCode("Привет научный мир"))
        assertEquals("ja", service.guessLanguageCode("こんにちは世界"))
        assertEquals("ko", service.guessLanguageCode("안녕하세요 세계"))
        assertEquals("zh", service.guessLanguageCode("你好世界"))
    }
}
