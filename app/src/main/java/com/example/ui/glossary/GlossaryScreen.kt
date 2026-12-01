package com.example.ui.glossary

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.GlossaryTermEntity
import com.example.domain.model.TranslationDomain
import com.example.ui.StudioViewModel
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun GlossaryScreen(
    viewModel: StudioViewModel,
    showAddDialog: Boolean = false,
    onDismissAddDialog: () -> Unit = {}
) {
    val terms by viewModel.glossaryTerms.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var editingTerm by remember { mutableStateOf<GlossaryTermEntity?>(null) }
    var showCsvPasteDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val filteredTerms = remember(terms, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) terms
        else terms.filter {
            it.sourceTerm.contains(q, ignoreCase = true) ||
                it.targetTerm.contains(q, ignoreCase = true) ||
                it.notes.contains(q, ignoreCase = true)
        }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csvContent = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }.orEmpty()
                viewModel.importGlossaryFromCsv(csvContent) { count ->
                    statusMessage = "$count terim CSV dosyasından sözlüğe aktarıldı."
                }
            }.onFailure { e ->
                statusMessage = "CSV içe aktarma hatası: ${e.localizedMessage}"
            }
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csvContent = viewModel.exportGlossaryToCsv()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csvContent.toByteArray(Charsets.UTF_8))
                    }
                    statusMessage = "Terim sözlüğü CSV olarak dışa aktarıldı."
                    viewModel.emitSnackbar("Terim sözlüğü CSV olarak kaydedildi.")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeCount = terms.count { it.isActive }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "${stringResource(R.string.glossary_title)} ($activeCount/${terms.size} aktif)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.glossary_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openCsvLauncher.launch(arrayOf("text/*", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_csv_button")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.import_csv))
                        }

                        OutlinedButton(
                            onClick = { showCsvPasteDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("CSV Metni Yapıştır")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { createCsvLauncher.launch("baglam_ceviri_sozluk.csv") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_csv_button")
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.export_csv))
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val csv = viewModel.exportGlossaryToCsv()
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "Bağlam Çeviri Terim Sözlüğü (CSV)")
                                        putExtra(Intent.EXTRA_TEXT, csv)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "CSV Paylaş"))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV Paylaş")
                        }
                    }

                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Terimlerde ara…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_search_input"),
                shape = MaterialTheme.shapes.medium
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("glossary_lazy_column"),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showAddDialog || editingTerm != null) {
                    item(key = "glossary_term_editor") {
                        GlossaryTermEditorCard(
                            initial = editingTerm,
                            onDismiss = {
                                editingTerm = null
                                onDismissAddDialog()
                            },
                            onSave = { id, src, tgt, dom, notes ->
                                viewModel.addOrUpdateGlossaryTerm(id, src, tgt, dom, notes)
                                editingTerm = null
                                onDismissAddDialog()
                            }
                        )
                    }
                }
                items(items = filteredTerms, key = { it.id }) { term ->
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = term.sourceTerm,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (term.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "→",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = term.targetTerm,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (term.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = TranslationDomain.fromApiValue(term.domain).labelTr,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (term.notes.isNotBlank()) {
                                        Text(
                                            text = term.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = term.isActive,
                                    onCheckedChange = { viewModel.toggleGlossaryTermActive(term) }
                                )
                                IconButton(
                                    onClick = {
                                        editingTerm = term
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Terimi düzenle")
                                }
                                IconButton(
                                    onClick = { viewModel.deleteGlossaryTerm(term.id) }
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Terimi sil",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

    BackHandler(enabled = showAddDialog || editingTerm != null) {
        editingTerm = null
        onDismissAddDialog()
    }

    if (showCsvPasteDialog) {
        var csvText by remember {
            mutableStateOf("source,target,domain,notes\nquantum entanglement,kuantum dolanıklığı,scientific,Fizik terimi\ninformed consent,aydınlatılmış onam,legal,Tıp ve hukuk terimi")
        }
        AlertDialog(
            onDismissRequest = { showCsvPasteDialog = false },
            title = { Text("CSV Terim Listesi Yapıştır") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Her satırı 'kaynak,hedef,alan,not' biçiminde girin:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importGlossaryFromCsv(csvText) { count ->
                            statusMessage = "$count terim CSV metninden eklendi."
                        }
                        showCsvPasteDialog = false
                    }
                ) {
                    Text("İçe Aktar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCsvPasteDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }
}

@Composable
private fun GlossaryTermEditorCard(
    initial: GlossaryTermEntity?,
    onDismiss: () -> Unit,
    onSave: (Long, String, String, String, String) -> Unit
) {
    var source by remember(initial) { mutableStateOf(initial?.sourceTerm.orEmpty()) }
    var target by remember(initial) { mutableStateOf(initial?.targetTerm.orEmpty()) }
    var selectedDomain by remember(initial) {
        mutableStateOf(TranslationDomain.fromApiValue(initial?.domain ?: TranslationDomain.SCIENTIFIC.apiValue))
    }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("glossary_editor_card"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (initial == null) "Yeni Sözlük Terimi Ekle" else "Terimi Düzenle",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = source,
                onValueChange = { source = it },
                label = { Text("Kaynak Terim (Örn: peer review)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_dialog_source_input")
            )
            OutlinedTextField(
                value = target,
                onValueChange = { target = it },
                label = { Text("Hedef Karşılık (Örn: akran değerlendirmesi)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_dialog_target_input")
            )
            Text("Konu Alanı:", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TranslationDomain.entries.forEach { domain ->
                    FilterChip(
                        selected = selectedDomain == domain,
                        onClick = { selectedDomain = domain },
                        label = { Text(domain.labelTr) }
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Açıklama / Not") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("İptal")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (source.isNotBlank() && target.isNotBlank()) {
                            onSave(initial?.id ?: 0L, source, target, selectedDomain.apiValue, notes)
                        }
                    },
                    enabled = source.isNotBlank() && target.isNotBlank(),
                    modifier = Modifier.testTag("glossary_dialog_save_button")
                ) {
                    Text("Kaydet")
                }
            }
        }
    }
}
