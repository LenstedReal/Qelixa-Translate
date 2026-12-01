package com.example.util

/**
 * Uzun metinleri paragraf ve cümle sınırlarını koruyarak parçalara böler.
 * Böylece hem ücretsiz açık kaynak API'lerde hem de LLM isteklerinde biçimlendirme
 * ve bağlam kaybolmadan yüksek kaliteli çeviri yapılır.
 */
object TextChunker {

    fun splitPreservingParagraphs(text: String, maxChunkChars: Int = 450): List<String> {
        if (text.length <= maxChunkChars) return listOf(text)

        val paragraphs = text.split("\n\n")
        val result = mutableListOf<String>()
        val currentChunk = StringBuilder()

        for (paragraph in paragraphs) {
            if (paragraph.length > maxChunkChars) {
                if (currentChunk.isNotEmpty()) {
                    result.add(currentChunk.toString())
                    currentChunk.clear()
                }
                result.addAll(splitLongParagraph(paragraph, maxChunkChars))
            } else {
                val separator = if (currentChunk.isEmpty()) "" else "\n\n"
                if (currentChunk.length + separator.length + paragraph.length <= maxChunkChars) {
                    currentChunk.append(separator).append(paragraph)
                } else {
                    result.add(currentChunk.toString())
                    currentChunk.clear()
                    currentChunk.append(paragraph)
                }
            }
        }

        if (currentChunk.isNotEmpty()) {
            result.add(currentChunk.toString())
        }

        return result.ifEmpty { listOf(text) }
    }

    private fun splitLongParagraph(paragraph: String, maxChunkChars: Int): List<String> {
        val lines = paragraph.split("\n")
        if (lines.size > 1) {
            val chunks = mutableListOf<String>()
            val buffer = StringBuilder()
            for (line in lines) {
                if (line.length > maxChunkChars) {
                    if (buffer.isNotEmpty()) {
                        chunks.add(buffer.toString())
                        buffer.clear()
                    }
                    chunks.addAll(splitBySentences(line, maxChunkChars))
                } else {
                    val sep = if (buffer.isEmpty()) "" else "\n"
                    if (buffer.length + sep.length + line.length <= maxChunkChars) {
                        buffer.append(sep).append(line)
                    } else {
                        chunks.add(buffer.toString())
                        buffer.clear()
                        buffer.append(line)
                    }
                }
            }
            if (buffer.isNotEmpty()) chunks.add(buffer.toString())
            return chunks
        }
        return splitBySentences(paragraph, maxChunkChars)
    }

    private fun splitBySentences(text: String, maxChunkChars: Int): List<String> {
        val sentences = text.split(Regex("(?<=[.!?।。！？])\\s+"))
        val chunks = mutableListOf<String>()
        val buffer = StringBuilder()

        for (sentence in sentences) {
            if (sentence.length > maxChunkChars) {
                if (buffer.isNotEmpty()) {
                    chunks.add(buffer.toString())
                    buffer.clear()
                }
                var start = 0
                while (start < sentence.length) {
                    val end = (start + maxChunkChars).coerceAtMost(sentence.length)
                    chunks.add(sentence.substring(start, end))
                    start = end
                }
            } else {
                val sep = if (buffer.isEmpty()) "" else " "
                if (buffer.length + sep.length + sentence.length <= maxChunkChars) {
                    buffer.append(sep).append(sentence)
                } else {
                    chunks.add(buffer.toString())
                    buffer.clear()
                    buffer.append(sentence)
                }
            }
        }
        if (buffer.isNotEmpty()) chunks.add(buffer.toString())
        return chunks
    }
}
