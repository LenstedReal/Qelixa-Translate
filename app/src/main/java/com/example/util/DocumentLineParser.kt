package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.LineTranslationStatus
import java.io.BufferedReader
import java.io.InputStreamReader

data class SampleDocument(
    val id: String,
    val title: String,
    val fileName: String,
    val domain: String,
    val sourceLang: String,
    val targetLang: String,
    val content: String
)

/**
 * Dosyaları (TXT, MD, SRT, VTT, CSV, LOG) BufferedReader ile satır satır okuyan,
 * UTF-8 BOM, biçimlendirme önekleri, kod blokları ve altyazı zaman damgalarını koruyan ayrıştırıcı.
 */
object DocumentLineParser {

    private val srtTimestampRegex = Regex("^\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->\\s*\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}.*$")
    private val vttShortTimestampRegex = Regex("^\\d{2}:\\d{2}[,.]\\d{3}\\s*-->\\s*\\d{2}:\\d{2}[,.]\\d{3}.*$")
    private val pureNumberRegex = Regex("^\\d+$")
    private val markdownPrefixRegex = Regex("^(\\s*(?:#{1,6}\\s+|[-*+]\\s+|\\d+\\.\\s+|>\\s+))(.*)$")

    val sampleDocuments: List<SampleDocument> = listOf(
        SampleDocument(
            id = "science_article",
            title = "Bilimsel Makale: CRISPR & Gen Düzenleme",
            fileName = "crispr_neuroscience_study.txt",
            domain = "scientific",
            sourceLang = "en",
            targetLang = "tr",
            content = """
# Advances in CRISPR-Cas9 Gene Editing and Neurological Therapeutics
Peer review plays a foundational role in validating experimental genomic medicine.
In a recent double-blind study, researchers evaluated targeted RNA delivery across neural pathways.
Unlike conventional viral vectors, lipid nanoparticles reduce off-target mutations significantly.
Furthermore, ethical oversight requires transparent reporting of all clinical biomarkers.
These findings suggest that precision gene therapy can restore synaptic plasticity in neurodegenerative models.
Open collaboration and reproducible datasets accelerate scientific discovery worldwide.
""".trimIndent()
        ),
        SampleDocument(
            id = "open_source_readme",
            title = "Açık Kaynak Dokümantasyon (README.md)",
            fileName = "README_open_source.md",
            domain = "technical",
            sourceLang = "en",
            targetLang = "tr",
            content = """
# Context-Aware Open Translation Engine
- Built with a zero-trust architecture to protect user privacy on mobile devices.
- Defends against prompt injection by isolating system instructions from raw user input.
- Reads large documents line by line using buffered streaming without memory spikes.
- Automatically injects your custom terminology glossary into every translation request.
- Distributed under a permissive open-source license for community contributions.
""".trimIndent()
        ),
        SampleDocument(
            id = "subtitle_srt",
            title = "Bilim Belgeseli Altyazısı (.srt)",
            fileName = "cosmos_episode_01.srt",
            domain = "scientific",
            sourceLang = "en",
            targetLang = "tr",
            content = """
1
00:00:01,200 --> 00:00:04,800
Across the vast cosmic ocean, light carries the history of distant stars.

2
00:00:05,100 --> 00:00:09,400
Every atom in our bodies was forged inside the heart of an ancient supernova.

3
00:00:10,000 --> 00:00:14,500
Through rigorous peer review and observation, science decodes the laws of nature.

4
00:00:15,000 --> 00:00:19,200
When we read the universe line by line, we discover our own origins.
""".trimIndent()
        ),
        SampleDocument(
            id = "legal_contract",
            title = "Uluslararası Yazılım & Gizlilik Sözleşmesi",
            fileName = "software_license_agreement.txt",
            domain = "legal",
            sourceLang = "en",
            targetLang = "tr",
            content = """
1. All software modules are provided under an open-source license without hidden telemetry.
2. Neither party shall be held liable for delays caused by a force majeure event.
3. Personal data remains strictly on the user's device and is never sold to third parties.
4. Any modification to security protocols must comply with zero-trust architecture standards.
""".trimIndent()
        )
    )

    fun readFileName(context: Context, uri: Uri): String {
        var name = "belge.txt"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex) ?: name
                }
            }
        }
        return name
    }

    /**
     * Uri'den dosyayı BufferedReader.useLines ile satır satır okur.
     */
    fun parseUriLineByLine(context: Context, uri: Uri): List<DocumentLineItem> {
        val rawLines = mutableListOf<String>()
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).useLines { sequence ->
                sequence.forEach { line ->
                    rawLines.add(line)
                }
            }
        }
        return parseLines(rawLines)
    }

    /**
     * Ham metni satır satır ayrıştırır; BOM, SRT/VTT zaman damgaları, kod blokları ve Markdown öneklerini korur.
     */
    fun parseTextLineByLine(content: String): List<DocumentLineItem> {
        if (content.isEmpty()) return emptyList()
        return parseLines(content.lines())
    }

    fun parseLines(rawLines: List<String>): List<DocumentLineItem> {
        val items = mutableListOf<DocumentLineItem>()
        var insideCodeBlock = false

        for ((index, rawOriginal) in rawLines.withIndex()) {
            val lineNum = index + 1
            // İlk satırdaki UTF-8 BOM karakterini temizle
            val raw = if (index == 0) rawOriginal.removePrefix("\uFEFF") else rawOriginal
            val trimmed = raw.trim()

            if (trimmed.startsWith("```")) {
                insideCodeBlock = !insideCodeBlock
                items.add(
                    DocumentLineItem(
                        lineNumber = lineNum,
                        rawLine = raw,
                        isTranslatable = false,
                        timestampOrPrefix = "KOD BLOĞU",
                        sourceText = raw,
                        translatedText = raw,
                        status = LineTranslationStatus.SKIPPED_NON_TEXT
                    )
                )
                continue
            }

            if (insideCodeBlock) {
                items.add(
                    DocumentLineItem(
                        lineNumber = lineNum,
                        rawLine = raw,
                        isTranslatable = false,
                        timestampOrPrefix = "KOD SATIRI",
                        sourceText = raw,
                        translatedText = raw,
                        status = LineTranslationStatus.SKIPPED_NON_TEXT
                    )
                )
                continue
            }

            when {
                trimmed.isEmpty() -> {
                    items.add(
                        DocumentLineItem(
                            lineNumber = lineNum,
                            rawLine = raw,
                            isTranslatable = false,
                            timestampOrPrefix = "BOŞ SATIR",
                            sourceText = "",
                            translatedText = "",
                            status = LineTranslationStatus.SKIPPED_NON_TEXT
                        )
                    )
                }
                trimmed.equals("WEBVTT", ignoreCase = true) -> {
                    items.add(
                        DocumentLineItem(
                            lineNumber = lineNum,
                            rawLine = raw,
                            isTranslatable = false,
                            timestampOrPrefix = "VTT BAŞLIK",
                            sourceText = trimmed,
                            translatedText = trimmed,
                            status = LineTranslationStatus.SKIPPED_NON_TEXT
                        )
                    )
                }
                srtTimestampRegex.matches(trimmed) || vttShortTimestampRegex.matches(trimmed) -> {
                    items.add(
                        DocumentLineItem(
                            lineNumber = lineNum,
                            rawLine = raw,
                            isTranslatable = false,
                            timestampOrPrefix = "SRT ZAMAN DAMGASI",
                            sourceText = trimmed,
                            translatedText = trimmed,
                            status = LineTranslationStatus.SKIPPED_NON_TEXT
                        )
                    )
                }
                pureNumberRegex.matches(trimmed) -> {
                    items.add(
                        DocumentLineItem(
                            lineNumber = lineNum,
                            rawLine = raw,
                            isTranslatable = false,
                            timestampOrPrefix = "SIRA NO",
                            sourceText = trimmed,
                            translatedText = trimmed,
                            status = LineTranslationStatus.SKIPPED_NON_TEXT
                        )
                    )
                }
                else -> {
                    val mdMatch = markdownPrefixRegex.find(raw)
                    if (mdMatch != null) {
                        val prefix = mdMatch.groupValues[1]
                        val body = mdMatch.groupValues[2].trim()
                        items.add(
                            DocumentLineItem(
                                lineNumber = lineNum,
                                rawLine = raw,
                                isTranslatable = body.isNotBlank(),
                                timestampOrPrefix = prefix,
                                sourceText = body.ifBlank { raw }
                            )
                        )
                    } else {
                        items.add(
                            DocumentLineItem(
                                lineNumber = lineNum,
                                rawLine = raw,
                                isTranslatable = true,
                                timestampOrPrefix = null,
                                sourceText = trimmed
                            )
                        )
                    }
                }
            }
        }
        return items
    }

    /**
     * Satırları orijinal dosya formatını (SRT zaman damgaları, Markdown başlıkları, kod blokları, satır sonları)
     * koruyarak hedef dilde veya çift dilli olarak dışa aktarır.
     */
    fun buildExportContent(lines: List<DocumentLineItem>, bilingual: Boolean): String {
        return buildString {
            for (item in lines) {
                if (!item.isTranslatable) {
                    appendLine(item.rawLine)
                } else {
                    val prefix = item.timestampOrPrefix ?: ""
                    val translated = item.translatedText.ifBlank { item.sourceText }
                    if (bilingual) {
                        appendLine("[#${item.lineNumber}] $prefix${item.sourceText}")
                        appendLine("   → $prefix$translated")
                        if (!item.notes.isNullOrBlank()) {
                            appendLine("   ℹ ${item.notes}")
                        }
                        appendLine()
                    } else {
                        appendLine("$prefix$translated")
                    }
                }
            }
        }.trimEnd()
    }
}
