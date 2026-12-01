package com.example

import com.example.di.NetworkModule
import com.example.domain.model.LineTranslationStatus
import com.example.util.DocumentLineParser
import com.example.util.TextChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun textChunker_returnsSingleChunkWhenUnderLimit() {
        val text = "Short scientific abstract."
        val chunks = TextChunker.splitPreservingParagraphs(text, maxChunkChars = 100)
        assertEquals(listOf(text), chunks)
    }

    @Test
    fun textChunker_preservesParagraphBoundaries() {
        val p1 = "First paragraph with scientific terminology and peer review."
        val p2 = "Second paragraph discussing zero-trust architecture and open-source software."
        val combined = "$p1\n\n$p2"

        val chunks = TextChunker.splitPreservingParagraphs(combined, maxChunkChars = 80)
        assertEquals(2, chunks.size)
        assertEquals(p1, chunks[0])
        assertEquals(p2, chunks[1])
    }

    @Test
    fun textChunker_splitsVeryLongParagraphBySentences() {
        val longParagraph = "Sentence one explains CRISPR. Sentence two explains neural delivery. Sentence three describes biomarkers."
        val chunks = TextChunker.splitPreservingParagraphs(longParagraph, maxChunkChars = 45)
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.length <= 45 })
    }

    @Test
    fun documentLineParser_stripsUtf8BomAndPreservesSrtAndVtt() {
        val sampleWithBom = "\uFEFF1\n00:00:01,200 --> 00:00:04,800\nAcross the cosmic ocean.\n\nWEBVTT\n00:05.000 --> 00:09.000\nStarlight reaches Earth."

        val parsed = DocumentLineParser.parseTextLineByLine(sampleWithBom)
        assertEquals(7, parsed.size)

        // Line 1: BOM stripped -> recognized as SIRA NO (non-translatable)
        assertFalse(parsed[0].isTranslatable)
        assertEquals("SIRA NO", parsed[0].timestampOrPrefix)
        assertEquals("1", parsed[0].sourceText)

        // Line 2: SRT timestamp
        assertFalse(parsed[1].isTranslatable)
        assertEquals("SRT ZAMAN DAMGASI", parsed[1].timestampOrPrefix)

        // Line 3: Subtitle dialogue
        assertTrue(parsed[2].isTranslatable)
        assertEquals("Across the cosmic ocean.", parsed[2].sourceText)

        // Line 5: WEBVTT header
        assertFalse(parsed[4].isTranslatable)
        assertEquals("VTT BAŞLIK", parsed[4].timestampOrPrefix)

        // Line 6: Short VTT timestamp
        assertFalse(parsed[5].isTranslatable)
        assertEquals("SRT ZAMAN DAMGASI", parsed[5].timestampOrPrefix)

        // Line 7: Dialogue
        assertTrue(parsed[6].isTranslatable)
        assertEquals("Starlight reaches Earth.", parsed[6].sourceText)
    }

    @Test
    fun documentLineParser_skipsFencedCodeBlocksAndPreservesMarkdownPrefixes() {
        val md = """
            # Heading Line
            - Bullet item
            ```kotlin
            val x = 42
            ```
            Regular paragraph line.
        """.trimIndent()

        val parsed = DocumentLineParser.parseTextLineByLine(md)
        assertEquals(6, parsed.size)

        assertTrue(parsed[0].isTranslatable)
        assertEquals("# ", parsed[0].timestampOrPrefix)
        assertEquals("Heading Line", parsed[0].sourceText)

        assertTrue(parsed[1].isTranslatable)
        assertEquals("- ", parsed[1].timestampOrPrefix)
        assertEquals("Bullet item", parsed[1].sourceText)

        // Code block fence + inside code + closing fence are non-translatable
        assertFalse(parsed[2].isTranslatable)
        assertFalse(parsed[3].isTranslatable)
        assertEquals("KOD SATIRI", parsed[3].timestampOrPrefix)
        assertFalse(parsed[4].isTranslatable)

        // Back to normal paragraph
        assertTrue(parsed[5].isTranslatable)
        assertEquals("Regular paragraph line.", parsed[5].sourceText)
    }

    @Test
    fun documentLineParser_exportsTargetOnlyAndBilingualFormats() {
        val parsed = DocumentLineParser.parseTextLineByLine("# Title\nHello world")
            .map { item ->
                when (item.lineNumber) {
                    1 -> item.copy(translatedText = "Başlık", status = LineTranslationStatus.COMPLETED)
                    2 -> item.copy(translatedText = "Merhaba dünya", status = LineTranslationStatus.COMPLETED)
                    else -> item
                }
            }

        val targetOnly = DocumentLineParser.buildExportContent(parsed, bilingual = false)
        assertEquals("# Başlık\nMerhaba dünya", targetOnly)

        val bilingual = DocumentLineParser.buildExportContent(parsed, bilingual = true)
        assertTrue(bilingual.contains("[#1] # Title"))
        assertTrue(bilingual.contains("→ # Başlık"))
        assertTrue(bilingual.contains("[#2] Hello world"))
        assertTrue(bilingual.contains("→ Merhaba dünya"))
    }

    @Test
    fun networkModule_validatesHttpsUrlsStrictly() {
        assertTrue(NetworkModule.isValidHttpsBaseUrl("https://lingva.ml"))
        assertTrue(NetworkModule.isValidHttpsBaseUrl("https://api.example.com/v1/"))
        assertFalse(NetworkModule.isValidHttpsBaseUrl("http://insecure.example.com/"))
        assertFalse(NetworkModule.isValidHttpsBaseUrl("not-a-url"))
        assertFalse(NetworkModule.isValidHttpsBaseUrl(""))
        assertEquals(
            "https://lingva.ml/",
            NetworkModule.normalizeHttpsBaseUrl("http://bad.url", "https://lingva.ml/")
        )
        assertEquals(
            "https://lingva.lunar.icu/",
            NetworkModule.normalizeHttpsBaseUrl("https://lingva.lunar.icu", "https://lingva.ml/")
        )
    }
}
