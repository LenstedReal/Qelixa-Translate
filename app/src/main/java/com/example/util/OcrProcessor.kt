package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrScanResult(
    val fullText: String,
    val lines: List<String>,
    val blockCount: Int
)

/**
 * Google ML Kit Text Recognition kullanarak kamera veya galeriden seçilen
 * görsellerdeki metinleri satır satır tanıyan ücretsiz ve cihaz içi OCR işlemcisi.
 */
object OcrProcessor {

    suspend fun recognizeFromUri(context: Context, uri: Uri): OcrScanResult =
        suspendCancellableCoroutine { continuation ->
            runCatching {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val extractedLines = visionText.textBlocks
                            .flatMap { block -> block.lines }
                            .map { line -> line.text.trim() }
                            .filter { it.isNotBlank() }

                        if (continuation.isActive) {
                            continuation.resume(
                                OcrScanResult(
                                    fullText = visionText.text.trim(),
                                    lines = extractedLines,
                                    blockCount = visionText.textBlocks.size
                                )
                            )
                        }
                    }
                    .addOnFailureListener { e ->
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }
            }.onFailure { e ->
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
        }

    suspend fun recognizeFromBitmap(bitmap: Bitmap): OcrScanResult =
        suspendCancellableCoroutine { continuation ->
            runCatching {
                val image = InputImage.fromBitmap(bitmap, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val extractedLines = visionText.textBlocks
                            .flatMap { block -> block.lines }
                            .map { line -> line.text.trim() }
                            .filter { it.isNotBlank() }

                        if (continuation.isActive) {
                            continuation.resume(
                                OcrScanResult(
                                    fullText = visionText.text.trim(),
                                    lines = extractedLines,
                                    blockCount = visionText.textBlocks.size
                                )
                            )
                        }
                    }
                    .addOnFailureListener { e ->
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }
            }.onFailure { e ->
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
        }
}
