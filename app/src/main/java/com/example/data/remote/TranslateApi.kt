package com.example.data.remote

import com.example.domain.model.TranslateRequest
import com.example.domain.model.TranslateResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 1. Özel Backend Uç Noktası (Bölüm 1 ve 3'teki POST /v1/translate şeması)
 */
interface TranslateApi {
    @POST("v1/translate")
    suspend fun translate(@Body request: TranslateRequest): TranslateResponse
}

/**
 * 2. Gemini 3.5 Flash REST API (Bağlam odaklı AI Çeviri ve Açıklama Motoru)
 */
@Serializable
data class GenerateContentRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null,
    val systemInstruction: GeminiContent? = null
)

@Serializable
data class GeminiContent(
    val parts: List<GeminiPart>
)

@Serializable
data class GeminiPart(
    val text: String? = null
)

@Serializable
data class GeminiGenerationConfig(
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null,
    val temperature: Float? = null
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<GeminiCandidate> = emptyList()
)

@Serializable
data class GeminiCandidate(
    val content: GeminiContent? = null
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

/**
 * 3. MyMemory Açık & Ücretsiz Çeviri Belleği API'si (Anahtarsız, yüksek kaliteli TM + MT)
 */
@Serializable
data class MyMemoryResponse(
    val responseData: MyMemoryData? = null,
    val responseStatus: Int? = null,
    val matches: List<MyMemoryMatch> = emptyList()
)

@Serializable
data class MyMemoryData(
    val translatedText: String? = null,
    val match: Double? = null
)

@Serializable
data class MyMemoryMatch(
    val segment: String? = null,
    val translation: String? = null,
    val quality: String? = null,
    @SerialName("created-by") val createdBy: String? = null,
    val match: Double? = null
)

interface MyMemoryApiService {
    @GET("get")
    suspend fun translate(
        @Query("q") text: String,
        @Query("langpair") langPair: String
    ): MyMemoryResponse
}

/**
 * 4. Lingva / LibreTranslate Açık Kaynak Çeviri API'si (Anahtarsız, açık kaynak)
 */
@Serializable
data class LingvaResponse(
    val translation: String? = null,
    val info: LingvaInfo? = null
)

@Serializable
data class LingvaInfo(
    val detectedSource: String? = null
)

interface LingvaApiService {
    @GET("api/v1/{source}/{target}/{query}")
    suspend fun translate(
        @Path("source") source: String,
        @Path("target") target: String,
        @Path(value = "query", encoded = false) query: String
    ): LingvaResponse
}
