package com.example.ui.translate

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.GlossaryTermEntity
import com.example.domain.model.FormalityLevel
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationDomain
import com.example.domain.model.TranslationEngine
import com.example.domain.model.TranslationMode
import com.example.ui.StudioViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TranslateScreen(
    viewModel: StudioViewModel,
    onOpenInLineReader: (String) -> Unit,
    onNavigateToGlossary: () -> Unit
) {
    val state by viewModel.translateState.collectAsStateWithLifecycle()
    val glossaryTerms by viewModel.glossaryTerms.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.speechAndTtsManager.isSpeaking.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var showAdvancedPanel by rememberSaveable { mutableStateOf(false) }
    var showEngineSelector by rememberSaveable { mutableStateOf(false) }

    val activeGlossaryCount = remember(glossaryTerms) { glossaryTerms.count { it.isActive } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Üst Motor & Sözlük Durum Kartı
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showEngineSelector = !showEngineSelector }
                .testTag("engine_selector_banner")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Aktif Çeviri Motoru",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = state.engine.titleTr,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${state.engine.badgeTr} • $activeGlossaryCount aktif sözlük terimi",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showEngineSelector) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Motor Seçimini Aç"
                    )
                }

                AnimatedVisibility(visible = showEngineSelector) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider()
                        Text(
                            text = "Çeviri Motoru Seçin (Ücretsiz Açık Kaynak & Yapay Zeka):",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        TranslationEngine.entries.forEach { engineOption ->
                            val selected = state.engine == engineOption
                            OutlinedCard(
                                onClick = {
                                    viewModel.onEngineChanged(engineOption)
                                    showEngineSelector = false
                                },
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("engine_option_${engineOption.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.Translate,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = engineOption.titleTr,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = engineOption.descriptionTr,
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
        }

        // Kaynak ve Hedef Dil Seçici Satırı
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            LanguageDropdownPicker(
                selectedCode = state.source,
                label = stringResource(R.string.source_language_label),
                allowAuto = true,
                onSelect = viewModel::onSourceChanged,
                modifier = Modifier
                    .weight(1f)
                    .testTag("source_lang_picker")
            )

            IconButton(
                onClick = viewModel::swapLanguages,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .testTag("swap_languages_button")
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.swap_languages_cd),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            LanguageDropdownPicker(
                selectedCode = state.target,
                label = stringResource(R.string.target_language_label),
                allowAuto = false,
                onSelect = viewModel::onTargetChanged,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_lang_picker")
            )
        }

        // Hızlı Alan (Domain) ve Mod Seçici Şeridi
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = state.mode == TranslationMode.EXPLAIN,
                onClick = {
                    val next = if (state.mode == TranslationMode.EXPLAIN) {
                        TranslationMode.TRANSLATION_ONLY
                    } else {
                        TranslationMode.EXPLAIN
                    }
                    viewModel.onModeChanged(next)
                },
                label = { Text(if (state.mode == TranslationMode.EXPLAIN) "Mod: Açıklamalı" else "Mod: Sadece Çeviri") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("mode_toggle_chip")
            )

            TranslationDomain.entries.forEach { domain ->
                FilterChip(
                    selected = state.domain == domain,
                    onClick = { viewModel.onDomainChanged(domain) },
                    label = { Text(domain.labelTr) }
                )
            }
        }

        // Gelişmiş Bağlam ve Üslup Paneli (Açılır/Kapanır)
        OutlinedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvancedPanel = !showAdvancedPanel }
                        .testTag("toggle_advanced_context_panel"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.advanced_context_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${state.domain.labelTr} • ${state.formality.labelTr} • Locale: ${state.locale}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showAdvancedPanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Gelişmiş Ayarları Göster/Gizle"
                    )
                }

                AnimatedVisibility(visible = showAdvancedPanel) {
                    AdvancedContextControls(
                        formality = state.formality,
                        style = state.style,
                        locale = state.locale,
                        contextText = state.contextText,
                        customInstructions = state.customInstructions,
                        preserveFormatting = state.preserveFormatting,
                        glossaryTerms = glossaryTerms,
                        onFormalityChange = viewModel::onFormalityChanged,
                        onFieldsUpdate = viewModel::onAdvancedFieldsUpdated,
                        onNavigateToGlossary = onNavigateToGlossary
                    )
                }
            }
        }

        // Metin Giriş Kartı
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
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
                    Text(
                        text = stringResource(R.string.input_text_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text
                                if (!pasted.isNullOrBlank()) {
                                    viewModel.onInputChanged(pasted)
                                    viewModel.emitSnackbar("Panodan yapıştırıldı.")
                                } else {
                                    viewModel.emitSnackbar("Panoda yapıştırılacak metin yok.")
                                }
                            },
                            modifier = Modifier.testTag("paste_button")
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.paste_from_clipboard))
                        }
                        if (state.input.isNotEmpty()) {
                            IconButton(
                                onClick = viewModel::clearTranslateInput,
                                modifier = Modifier.testTag("clear_input_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.clear_text)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = state.input,
                    onValueChange = viewModel::onInputChanged,
                    placeholder = { Text(stringResource(R.string.input_text_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 135.dp)
                        .testTag("source_text_input"),
                    shape = MaterialTheme.shapes.medium
                )

                val wordCount = remember(state.input) {
                    state.input.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
                }
                val lineCount = remember(state.input) {
                    if (state.input.isBlank()) 0 else state.input.lines().size
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$wordCount kelime • ${state.input.length} karakter • $lineCount satır",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (state.input.isNotBlank()) {
                            AssistChip(
                                onClick = {
                                    val srcLang = if (state.source == "auto") {
                                        state.detectedLanguage ?: "en"
                                    } else state.source
                                    if (isSpeaking) {
                                        viewModel.speechAndTtsManager.stopSpeaking()
                                    } else {
                                        viewModel.speechAndTtsManager.speak(
                                            text = state.input,
                                            languageCode = srcLang,
                                            speechRate = settings.speechRate
                                        )
                                    }
                                },
                                label = { Text(if (isSpeaking) "Durdur" else "Dinle") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Kaynak metni seslendir",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )

                            AssistChip(
                                onClick = { onOpenInLineReader(state.input) },
                                label = { Text("Satır Satır Oku") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.FormatListNumbered,
                                        contentDescription = "Satır satır okuyucuya gönder",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("send_to_line_reader_chip")
                            )
                        }
                    }
                }

                Button(
                    onClick = viewModel::translate,
                    enabled = !state.loading && state.input.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("translate_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.translating_status))
                    } else {
                        Icon(Icons.Default.Translate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.translate_button),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        // Hata Durumu ve Yeniden Deneme
        state.error?.let { errMsg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("translation_error_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Çeviri Sırasında Sorun Oluştu",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = viewModel::translate,
                        modifier = Modifier.testTag("retry_translation_button")
                    ) {
                        Text("Yeniden Dene")
                    }
                }
            }
        }

        // Çeviri Sonuç Kartı
        if (state.output.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("translation_result_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val targetLangObj = SupportedLanguages.findByCode(state.target)
                        val detectedObj = state.detectedLanguage?.let { SupportedLanguages.findByCode(it) }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${targetLangObj.flagEmoji} ${targetLangObj.nameTr} Çevirisi",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val subtitleText = buildString {
                                if (detectedObj != null) {
                                    append("Algılanan kaynak: ${detectedObj.nameTr} • ")
                                }
                                append(state.engineUsedLabel.ifBlank { state.engine.titleTr })
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (state.lastHistoryId != null) {
                            IconButton(
                                onClick = viewModel::toggleCurrentTranslationFavorite,
                                modifier = Modifier.testTag("favorite_translation_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isCurrentFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = stringResource(R.string.favorite_action),
                                    tint = if (state.isCurrentFavorite) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    SelectionContainer {
                        Text(
                            text = state.output,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("translated_output_text")
                        )
                    }

                    // Uygulanan Terim Sözlüğü Rozetleri
                    if (state.appliedGlossary.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Uygulanan Terim Sözlüğü Eşleşmeleri:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.appliedGlossary.forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = "${entry.source} → ${entry.target}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Aksiyon Butonları: Kopyala, Paylaş, Seslendir
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.output))
                                viewModel.emitSnackbar("Çeviri panoya kopyalandı.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_translation_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.copy_action))
                        }

                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, state.output)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Çeviriyi Paylaş"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_translation_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.share_action))
                        }

                        Button(
                            onClick = {
                                if (isSpeaking) {
                                    viewModel.speechAndTtsManager.stopSpeaking()
                                } else {
                                    viewModel.speechAndTtsManager.speak(
                                        text = state.output,
                                        languageCode = state.target,
                                        speechRate = settings.speechRate
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("speak_translation_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (isSpeaking) stringResource(R.string.stop_speak_action)
                                else stringResource(R.string.speak_action)
                            )
                        }
                    }
                }
            }
        }

        // Açıklama / Notlar ve Alternatif Çeviriler Kartı ('explain' modu)
        if (!state.notes.isNullOrBlank() || state.alternatives.isNotEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explanation_notes_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = stringResource(R.string.notes_and_explanation_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    state.notes?.let { noteText ->
                        SelectionContainer {
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (state.alternatives.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "Alternatif Çeviri Önerileri (uygulamak için dokunun):",
                            style = MaterialTheme.typography.labelLarge
                        )
                        state.alternatives.forEachIndexed { idx, alt ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.applyAlternativeTranslation(alt) }
                                    .testTag("alternative_translation_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = alt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(alt))
                                            viewModel.emitSnackbar("Alternatif çeviri kopyalandı.")
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Alternatifi kopyala",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageDropdownPicker(
    selectedCode: String,
    label: String,
    allowAuto: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val items = if (allowAuto) SupportedLanguages.all else SupportedLanguages.targetLanguages
    val currentLang = SupportedLanguages.findByCode(selectedCode)

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = "${currentLang.flagEmoji} ${currentLang.nameTr}",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text("${lang.flagEmoji} ${lang.nameTr} (${lang.code.uppercase()})")
                    },
                    onClick = {
                        onSelect(lang.code)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedContextControls(
    formality: FormalityLevel,
    style: String,
    locale: String,
    contextText: String,
    customInstructions: String,
    preserveFormatting: Boolean,
    glossaryTerms: List<GlossaryTermEntity>,
    onFormalityChange: (FormalityLevel) -> Unit,
    onFieldsUpdate: (String, String, String, String, Boolean) -> Unit,
    onNavigateToGlossary: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .testTag("advanced_context_controls"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider()

        Text(
            text = stringResource(R.string.formality_label),
            style = MaterialTheme.typography.labelLarge
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormalityLevel.entries.forEach { level ->
                FilterChip(
                    selected = formality == level,
                    onClick = { onFormalityChange(level) },
                    label = { Text(level.labelTr) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = style,
                onValueChange = { onFieldsUpdate(it, locale, contextText, customInstructions, preserveFormatting) },
                label = { Text(stringResource(R.string.style_label)) },
                placeholder = { Text("Örn: Akademik, akıcı") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = locale,
                onValueChange = { onFieldsUpdate(style, it, contextText, customInstructions, preserveFormatting) },
                label = { Text(stringResource(R.string.locale_label)) },
                placeholder = { Text("tr-TR, en-GB") },
                singleLine = true,
                modifier = Modifier.weight(0.8f)
            )
        }

        OutlinedTextField(
            value = contextText,
            onValueChange = { onFieldsUpdate(style, locale, it, customInstructions, preserveFormatting) },
            label = { Text(stringResource(R.string.context_label)) },
            placeholder = { Text("Örn: Tıbbi cihaz kullanım kılavuzu 3. bölüm") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = customInstructions,
            onValueChange = { onFieldsUpdate(style, locale, contextText, it, preserveFormatting) },
            label = { Text(stringResource(R.string.custom_instructions_label)) },
            placeholder = { Text("Örn: Kısaltmaları parantez içinde açıkla") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.preserve_formatting_label),
                style = MaterialTheme.typography.bodyMedium
            )
            Switch(
                checked = preserveFormatting,
                onCheckedChange = {
                    onFieldsUpdate(style, locale, contextText, customInstructions, it)
                }
            )
        }

        val activeCount = glossaryTerms.count { it.isActive }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Otomatik Terim Sözlüğü ($activeCount/${glossaryTerms.size} terim aktif)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = onNavigateToGlossary) {
                Text("Sözlüğü Yönet")
            }
        }
    }
}
