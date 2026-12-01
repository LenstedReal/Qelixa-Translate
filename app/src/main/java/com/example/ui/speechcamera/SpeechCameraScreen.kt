package com.example.ui.speechcamera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.SupportedLanguages
import com.example.ui.StudioViewModel

@Composable
fun SpeechCameraScreen(
    viewModel: StudioViewModel,
    onSendOcrToLineReader: (String, String) -> Unit
) {
    val scState by viewModel.speechCameraState.collectAsStateWithLifecycle()
    val translateState by viewModel.translateState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isListening by viewModel.speechAndTtsManager.isListening.collectAsStateWithLifecycle()
    val partialSpeech by viewModel.speechAndTtsManager.partialSpeechText.collectAsStateWithLifecycle()
    val speechError by viewModel.speechAndTtsManager.speechError.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.speechAndTtsManager.isSpeaking.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val speechIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            if (best.isNotBlank()) {
                viewModel.onVoiceResultReceived(best)
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.speechAndTtsManager.startListening(translateState.source) { spoken ->
                viewModel.onVoiceResultReceived(spoken)
            }
        } else {
            viewModel.emitSnackbar("Mikrofon izni verilmedi.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.processImageUriForOcr(context, uri)
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.processBitmapForOcr(bitmap)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPreviewLauncher.launch(null)
        } else {
            viewModel.emitSnackbar("Kamera izni verilmedi.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Sesli Giriş (SpeechRecognizer) ve TextToSpeech Kartı
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Sesli Giriş ve Konuşma Çevirisi",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${SupportedLanguages.findByCode(translateState.source).nameTr} → ${SupportedLanguages.findByCode(translateState.target).nameTr}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isListening) {
                                viewModel.speechAndTtsManager.stopListening()
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    viewModel.speechAndTtsManager.startListening(translateState.source) { spoken ->
                                        viewModel.onVoiceResultReceived(spoken)
                                    }
                                } else {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_input_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening) "Dinlemeyi Durdur" else stringResource(R.string.start_voice_input))
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val localeTag = if (translateState.source == "auto") "en-US"
                                else SupportedLanguages.findByCode(translateState.source).localeTag
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                    )
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Çevrilecek cümleyi söyleyin…")
                                }
                                speechIntentLauncher.launch(intent)
                            }.onFailure {
                                viewModel.emitSnackbar("Sistem ses tanıma penceresi açılamadı.")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sistem Mikrofonu")
                    }
                }

                if (isListening || partialSpeech.isNotBlank()) {
                    Text(
                        text = if (isListening) "Canlı algılanan: $partialSpeech…" else "Son algılanan: $partialSpeech",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                speechError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = scState.voiceTranscript,
                    onValueChange = viewModel::updateVoiceTranscriptManual,
                    label = { Text("Sesli Metin (Düzenlenebilir)") },
                    placeholder = { Text("Mikrofonla konuşun veya buraya yazıp sesli çevirin…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_transcript_input")
                )

                Button(
                    onClick = { viewModel.onVoiceResultReceived(scState.voiceTranscript) },
                    enabled = scState.voiceTranscript.isNotBlank() && !scState.isTranslatingVoice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translate_voice_button")
                ) {
                    if (scState.isTranslatingVoice) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Çevriliyor…")
                    } else {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Konuşmayı Çevir")
                    }
                }

                if (scState.voiceTranslation.isNotBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_translation_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = scState.voiceTranslation,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (isSpeaking) {
                                            viewModel.speechAndTtsManager.stopSpeaking()
                                        } else {
                                            viewModel.speechAndTtsManager.speak(
                                                text = scState.voiceTranslation,
                                                languageCode = translateState.target,
                                                speechRate = settings.speechRate
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isSpeaking) "Durdur" else "Sesli Oku (TTS)")
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(scState.voiceTranslation))
                                        viewModel.emitSnackbar("Sesli çeviri kopyalandı.")
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Kopyala")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Kamera ve Görselden Metin Tanıma (Google ML Kit Text Recognition OCR)
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column {
                            Text(
                                text = "Kamera & Fotoğraf OCR (ML Kit)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Kitap sayfası, makale veya tabela fotoğrafındaki satırları cihaz içinde ücretsiz tarayın.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (scState.ocrFullText.isNotBlank()) {
                        IconButton(onClick = viewModel::clearOcrState) {
                            Icon(Icons.Default.Clear, contentDescription = "OCR metnini temizle")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photo_ocr_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeriden Seç")
                    }

                    OutlinedButton(
                        onClick = {
                            val hasCamPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCamPerm) {
                                cameraPreviewLauncher.launch(null)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("camera_ocr_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kamera ile Çek")
                    }
                }

                if (scState.isProcessingOcr) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("ML Kit görseldeki satırları ayrıştırıyor…")
                    }
                }

                scState.error?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = scState.ocrFullText,
                    onValueChange = viewModel::updateOcrTextManual,
                    label = { Text("Taranan Metin (${scState.ocrLines.size} satır)") },
                    placeholder = { Text("Görsel seçin veya taranan metni burada düzenleyin…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .testTag("ocr_text_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.translateOcrText() },
                        enabled = scState.ocrFullText.isNotBlank() && !scState.isTranslatingOcr,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("translate_ocr_button")
                    ) {
                        if (scState.isTranslatingOcr) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Çevriliyor…")
                        } else {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Metni Çevir")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (scState.ocrFullText.isNotBlank()) {
                                onSendOcrToLineReader("ocr_taranan_belge.txt", scState.ocrFullText)
                            }
                        },
                        enabled = scState.ocrFullText.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FormatListNumbered, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Satır Satır Oku")
                    }
                }

                if (scState.ocrTranslatedText.isNotBlank()) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OCR Çeviri Sonucu:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(scState.ocrTranslatedText))
                                viewModel.emitSnackbar("OCR çevirisi panoya kopyalandı.")
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "OCR çevirisini kopyala")
                        }
                    }
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr_translation_result")
                    ) {
                        SelectionContainer {
                            Text(
                                text = scState.ocrTranslatedText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
