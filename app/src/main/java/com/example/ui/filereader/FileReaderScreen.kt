package com.example.ui.filereader

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.LineTranslationStatus
import com.example.domain.model.SupportedLanguages
import com.example.ui.LineFilterMode
import com.example.ui.StudioViewModel
import com.example.util.DocumentLineParser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileReaderScreen(
    viewModel: StudioViewModel
) {
    val readerState by viewModel.fileReaderState.collectAsStateWithLifecycle()
    val translateState by viewModel.translateState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var pendingExportBilingual by remember { mutableStateOf(false) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadDocumentFromUri(context, uri)
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val content = DocumentLineParser.buildExportContent(
                    lines = readerState.lines,
                    bilingual = pendingExportBilingual
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                viewModel.emitSnackbar("Çevrilen dosya başarıyla kaydedildi.")
            }.onFailure { e ->
                viewModel.emitSnackbar("Kaydetme hatası: ${e.localizedMessage}")
            }
        }
    }

    val filteredLines = remember(readerState.lines, readerState.searchQuery, readerState.filterMode) {
        val q = readerState.searchQuery.trim()
        readerState.lines.filter { item ->
            val matchesFilter = when (readerState.filterMode) {
                LineFilterMode.ALL -> true
                LineFilterMode.PENDING -> item.isTranslatable && (item.status == LineTranslationStatus.IDLE || item.status == LineTranslationStatus.TRANSLATING)
                LineFilterMode.COMPLETED -> item.isTranslatable && item.status == LineTranslationStatus.COMPLETED
                LineFilterMode.ERRORS -> item.isTranslatable && item.status == LineTranslationStatus.ERROR
            }
            val matchesQuery = q.isEmpty() ||
                item.sourceText.contains(q, ignoreCase = true) ||
                item.translatedText.contains(q, ignoreCase = true) ||
                item.lineNumber.toString() == q
            matchesFilter && matchesQuery
        }
    }

    // Sesli satır satır okuma sırasında aktif satıra otomatik kaydır
    LaunchedEffect(readerState.activeReadingLineNumber, filteredLines) {
        val activeLine = readerState.activeReadingLineNumber ?: return@LaunchedEffect
        val index = filteredLines.indexOfFirst { it.lineNumber == activeLine }
        if (index >= 0) {
            listState.animateScrollToItem(index)
        }
    }

    val progressFraction = if (readerState.totalTranslatableCount > 0) {
        readerState.translatedCount.toFloat() / readerState.totalTranslatableCount.toFloat()
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Üst Dosya Seçici ve Örnek Belgeler Kartı
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.file_reader_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Aktif Dosya: ${readerState.fileName} (${SupportedLanguages.findByCode(translateState.source).nameTr} → ${SupportedLanguages.findByCode(translateState.target).nameTr})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            openDocumentLauncher.launch(
                                arrayOf("text/*", "application/x-subrip", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier.testTag("open_file_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dosya Aç")
                    }
                }

                // Hazır Örnek Dosyalar Şeridi
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DocumentLineParser.sampleDocuments.forEach { sample ->
                        val isSelected = readerState.fileName == sample.fileName
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.loadSampleDocument(sample) },
                            label = { Text(sample.title) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                // İlerleme Çubuğu ve Durum Bilgisi
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = readerState.statusBanner ?: "Satır satır okumaya hazır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${readerState.translatedCount}/${readerState.totalTranslatableCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }

                // Satır Satır Çeviri & Sesli Okuma Kontrol Butonları
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (readerState.isBatchTranslating) {
                        Button(
                            onClick = viewModel::pauseBatchTranslation,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pause_batch_translate_button")
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.pause_translation))
                        }
                    } else {
                        Button(
                            onClick = { viewModel.startOrResumeBatchLineTranslation(onlyFailedLines = false) },
                            enabled = readerState.totalTranslatableCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_translate_lines_button")
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (readerState.isPaused && readerState.translatedCount > 0)
                                    stringResource(R.string.resume_translation)
                                else
                                    stringResource(R.string.translate_all_lines)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (readerState.isAutoReadingTts) {
                                viewModel.stopLineByLineTtsReading()
                            } else {
                                viewModel.startLineByLineTtsReading(1)
                            }
                        },
                        enabled = readerState.totalTranslatableCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_read_lines_button")
                    ) {
                        Icon(
                            imageVector = if (readerState.isAutoReadingTts) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (readerState.isAutoReadingTts) "Durdur" else "Satır Satır Oku")
                    }
                }

                // Ek Kontroller: Hatalıları Yeniden Dene, Çift Dilli Okuma, Dışa Aktar, Paylaş, Sıfırla
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (readerState.errorCount > 0 && !readerState.isBatchTranslating) {
                        AssistChip(
                            onClick = { viewModel.startOrResumeBatchLineTranslation(onlyFailedLines = true) },
                            label = { Text("Hatalıları Yeniden Dene (${readerState.errorCount})") },
                            leadingIcon = {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("retry_failed_lines_chip")
                        )
                    }

                    FilterChip(
                        selected = readerState.bilingualReadMode,
                        onClick = { viewModel.toggleBilingualReadMode(!readerState.bilingualReadMode) },
                        label = {
                            Text(
                                if (readerState.bilingualReadMode) "Sesli Okuma: Kaynak + Çeviri"
                                else "Sesli Okuma: Sadece Çeviri"
                            )
                        }
                    )

                    AssistChip(
                        onClick = {
                            pendingExportBilingual = false
                            saveDocumentLauncher.launch("ceviri_${readerState.fileName}")
                        },
                        label = { Text("Hedef Dosya Kaydet") },
                        leadingIcon = {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )

                    AssistChip(
                        onClick = {
                            val exported = DocumentLineParser.buildExportContent(
                                lines = readerState.lines,
                                bilingual = true
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Satır Satır Çeviri: ${readerState.fileName}")
                                putExtra(Intent.EXTRA_TEXT, exported)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Çift Dilli Çeviriyi Paylaş"))
                        },
                        label = { Text("Çift Dilli Paylaş") },
                        leadingIcon = {
                            Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )

                    AssistChip(
                        onClick = viewModel::resetDocumentTranslations,
                        label = { Text("Sıfırla") },
                        leadingIcon = {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        // Satır Arama ve Durum Filtre Çubuğu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = readerState.searchQuery,
                onValueChange = viewModel::onFileLineSearchChanged,
                placeholder = { Text("Satır no veya kelime ara…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("file_line_search_input"),
                shape = MaterialTheme.shapes.medium
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LineFilterMode.entries.forEach { mode ->
                val badgeCount = when (mode) {
                    LineFilterMode.ALL -> readerState.totalTranslatableCount
                    LineFilterMode.PENDING -> readerState.lines.count { it.isTranslatable && it.status == LineTranslationStatus.IDLE }
                    LineFilterMode.COMPLETED -> readerState.translatedCount
                    LineFilterMode.ERRORS -> readerState.errorCount
                }
                FilterChip(
                    selected = readerState.filterMode == mode,
                    onClick = { viewModel.onFileLineFilterChanged(mode) },
                    label = { Text("${mode.labelTr} ($badgeCount)") },
                    modifier = Modifier.testTag("line_filter_${mode.name.lowercase()}")
                )
            }
        }

        // Satır Satır Liste veya Boş Durum Kartı
        if (filteredLines.isEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (readerState.totalTranslatableCount == 0) {
                            "Bu dosyada çevrilecek metin satırı bulunamadı."
                        } else {
                            "Seçili filtre veya arama kriterine uyan satır yok."
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("file_lines_lazy_column"),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = filteredLines,
                    key = { _, item -> item.lineNumber }
                ) { _, lineItem ->
                    val isCurrentlyReading = readerState.activeReadingLineNumber == lineItem.lineNumber
                    LineItemCard(
                        item = lineItem,
                        isCurrentlyReading = isCurrentlyReading,
                        onTranslateLine = { viewModel.translateSingleLine(lineItem.lineNumber, explainMode = false) },
                        onExplainLine = {
                            viewModel.translateSingleLine(lineItem.lineNumber, explainMode = true)
                            viewModel.selectLineForDetail(lineItem)
                        },
                        onReadLineAloud = {
                            val textToSpeak = lineItem.translatedText.ifBlank { lineItem.sourceText }
                            val lang = if (lineItem.translatedText.isNotBlank()) translateState.target else {
                                if (translateState.source == "auto") "en" else translateState.source
                            }
                            viewModel.speechAndTtsManager.speak(
                                text = textToSpeak,
                                languageCode = lang,
                                speechRate = settings.speechRate,
                                utteranceId = "single_line_${lineItem.lineNumber}"
                            )
                        },
                        onCopyLine = {
                            val content = if (lineItem.translatedText.isNotBlank()) {
                                "${lineItem.sourceText}\n${lineItem.translatedText}"
                            } else lineItem.sourceText
                            clipboard.setText(AnnotatedString(content))
                            viewModel.emitSnackbar("Satır #${lineItem.lineNumber} panoya kopyalandı.")
                        },
                        onOpenDetail = { viewModel.selectLineForDetail(lineItem) }
                    )
                }
            }
        }
    }

    // Satır Detay, Düzenleme ve Sözlüğe Terim Ekleme Diyaloğu
    readerState.selectedLineForDetail?.let { selectedLine ->
        LineDetailDialog(
            item = selectedLine,
            onDismiss = { viewModel.selectLineForDetail(null) },
            onSaveEditedTranslation = { newText ->
                viewModel.updateManualLineTranslation(selectedLine.lineNumber, newText)
                viewModel.emitSnackbar("Satır #${selectedLine.lineNumber} güncellendi.")
            },
            onReTranslateWithExplanation = {
                viewModel.translateSingleLine(selectedLine.lineNumber, explainMode = true)
            },
            onQuickAddGlossaryTerm = { src, tgt ->
                viewModel.addOrUpdateGlossaryTerm(
                    sourceTerm = src,
                    targetTerm = tgt,
                    domain = translateState.domain.apiValue,
                    notes = "${readerState.fileName} Satır #${selectedLine.lineNumber}"
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineItemCard(
    item: DocumentLineItem,
    isCurrentlyReading: Boolean,
    onTranslateLine: () -> Unit,
    onExplainLine: () -> Unit,
    onReadLineAloud: () -> Unit,
    onCopyLine: () -> Unit,
    onOpenDetail: () -> Unit
) {
    if (!item.isTranslatable) {
        if (item.rawLine.isBlank()) return
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "#${item.lineNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                item.timestampOrPrefix?.let { badge ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = item.sourceText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val borderStroke = when {
        isCurrentlyReading -> BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary)
        item.status == LineTranslationStatus.TRANSLATING -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        item.status == LineTranslationStatus.COMPLETED -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        item.status == LineTranslationStatus.ERROR -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    }

    OutlinedCard(
        border = borderStroke,
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (isCurrentlyReading) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetail() }
            .testTag("line_card_${item.lineNumber}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "SATIR #${item.lineNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    item.timestampOrPrefix?.let { prefix ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = prefix.trim(),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    when (item.status) {
                        LineTranslationStatus.TRANSLATING -> {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        }
                        LineTranslationStatus.COMPLETED -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Çevrildi",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        LineTranslationStatus.ERROR -> {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Hata",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        else -> {}
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onReadLineAloud, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Satırı seslendir",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onTranslateLine, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = "Bu satırı çevir",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onExplainLine, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Bu satırı analiz et ve açıkla",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onCopyLine, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Satırı kopyala",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Text(
                text = item.sourceText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (item.status == LineTranslationStatus.ERROR && !item.notes.isNullOrBlank()) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (item.translatedText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.translatedText,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (item.appliedGlossaryTerms.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.appliedGlossaryTerms.forEach { termBadge ->
                                    Text(
                                        text = "📘 $termBadge",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (!item.notes.isNullOrBlank() && item.status != LineTranslationStatus.ERROR) {
                            Text(
                                text = item.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LineDetailDialog(
    item: DocumentLineItem,
    onDismiss: () -> Unit,
    onSaveEditedTranslation: (String) -> Unit,
    onReTranslateWithExplanation: () -> Unit,
    onQuickAddGlossaryTerm: (String, String) -> Unit
) {
    var editedTranslation by remember(item.translatedText) { mutableStateOf(item.translatedText) }
    var newGlossarySource by remember { mutableStateOf("") }
    var newGlossaryTarget by remember { mutableStateOf("") }
    var showGlossaryQuickAdd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Satır #${item.lineNumber} İnceleme & Düzenleme")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Kaynak Satır:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.sourceText,
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = editedTranslation,
                    onValueChange = { editedTranslation = it },
                    label = { Text("Satır Çevirisi (Düzenlenebilir)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onReTranslateWithExplanation,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Detaylı Analiz")
                    }
                    OutlinedButton(
                        onClick = { showGlossaryQuickAdd = !showGlossaryQuickAdd },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Terim Ekle")
                    }
                }

                AnimatedVisibility(visible = showGlossaryQuickAdd) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newGlossarySource,
                            onValueChange = { newGlossarySource = it },
                            label = { Text("Kaynak Terim") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newGlossaryTarget,
                            onValueChange = { newGlossaryTarget = it },
                            label = { Text("Hedef Terim Karşılığı") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (newGlossarySource.isNotBlank() && newGlossaryTarget.isNotBlank()) {
                                    onQuickAddGlossaryTerm(newGlossarySource, newGlossaryTarget)
                                    newGlossarySource = ""
                                    newGlossaryTarget = ""
                                    showGlossaryQuickAdd = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sözlüğe Kaydet")
                        }
                    }
                }

                if (!item.notes.isNullOrBlank()) {
                    HorizontalDivider()
                    Text(
                        text = "Dilbilimsel Notlar:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveEditedTranslation(editedTranslation)
                    onDismiss()
                }
            ) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )
}
