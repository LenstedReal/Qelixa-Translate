package com.example.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.di.NetworkModule
import com.example.domain.model.AppThemeMode
import com.example.domain.model.FormalityLevel
import com.example.domain.model.TranslationDomain
import com.example.ui.StudioViewModel
import com.example.ui.translate.LanguageDropdownPicker

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndPrivacyScreen(
    viewModel: StudioViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var customBackendInput by remember(settings.customBackendUrl) {
        mutableStateOf(settings.customBackendUrl)
    }
    var libreUrlInput by remember(settings.libreTranslateUrl) {
        mutableStateOf(settings.libreTranslateUrl)
    }
    var urlError by remember { mutableStateOf<String?>(null) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDataDeletedConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Görünüm ve Tema Kartı
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Görünüm & Tema (Material 3)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateThemeMode(mode) },
                            label = { Text(mode.labelTr) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dinamik Renk (Material You)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Android 12+ duvar kağıdı renk paletini kullan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.dynamicColor,
                        onCheckedChange = viewModel::updateDynamicColor
                    )
                }
            }
        }

        // Varsayılan Diller, Alan, Resmiyet ve TTS Hızı
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Varsayılan Dil, Çeviri & Seslendirme Ayarları",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageDropdownPicker(
                        selectedCode = settings.defaultSourceLang,
                        label = "Varsayılan Kaynak",
                        allowAuto = true,
                        onSelect = { newSrc ->
                            viewModel.updateDefaultLanguages(newSrc, settings.defaultTargetLang)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_default_source_lang")
                    )
                    LanguageDropdownPicker(
                        selectedCode = settings.defaultTargetLang,
                        label = "Varsayılan Hedef",
                        allowAuto = false,
                        onSelect = { newTgt ->
                            viewModel.updateDefaultLanguages(settings.defaultSourceLang, newTgt)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_default_target_lang")
                    )
                }

                Text("Varsayılan Konu Alanı:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TranslationDomain.entries.forEach { dom ->
                        FilterChip(
                            selected = settings.defaultDomain == dom,
                            onClick = { viewModel.updateDefaultDomain(dom) },
                            label = { Text(dom.labelTr) }
                        )
                    }
                }

                Text("Varsayılan Resmiyet Düzeyi:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormalityLevel.entries.forEach { form ->
                        FilterChip(
                            selected = settings.defaultFormality == form,
                            onClick = { viewModel.updateDefaultFormality(form) },
                            label = { Text(form.labelTr) }
                        )
                    }
                }

                Text(
                    text = "Sesli Okuma (TTS) Hızı: ${"%.2f".format(settings.speechRate)}x",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = viewModel::updateSpeechRate,
                    valueRange = 0.6f..1.8f
                )
            }
        }

        // Açık Kaynak ve Özel Backend Uç Noktaları
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Açık Kaynak & Özel Sunucu Yapılandırması (HTTPS)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = customBackendInput,
                    onValueChange = {
                        customBackendInput = it
                        urlError = null
                    },
                    label = { Text("Özel Backend URL (POST /v1/translate)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = libreUrlInput,
                    onValueChange = {
                        libreUrlInput = it
                        urlError = null
                    },
                    label = { Text("Lingva / Açık Kaynak Sunucu URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                urlError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        val validBackend = NetworkModule.isValidHttpsBaseUrl(customBackendInput)
                        val validLibre = NetworkModule.isValidHttpsBaseUrl(libreUrlInput)
                        if (!validBackend || !validLibre) {
                            urlError = "Güvenlik politikası gereği tüm sunucu adresleri geçerli 'https://' ile başlamalıdır."
                        } else {
                            urlError = null
                            viewModel.updateBackendUrls(customBackendInput, libreUrlInput)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_backend_urls_button")
                ) {
                    Text("Sunucu Adreslerini Kaydet")
                }
            }
        }

        // Gizlilik, Güvenlik ve Veri Silme Kartı
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Gizlilik, Güvenlik ve Play Store Veri Güvenliği",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Text(
                    text = "• Yalnızca HTTPS (Cleartext kapalı)\n• Pano (Clipboard) arka plan takibi yok; yalnızca kullanıcı isteğiyle yapıştırılır\n• Çeviri geçmişi ve sözlükler yalnızca cihazda (Room SQLite) tutulur",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("privacy_policy_button")
                    ) {
                        Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gizlilik Politikası")
                    }

                    Button(
                        onClick = {
                            viewModel.clearAllHistory()
                            showDataDeletedConfirm = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("delete_all_data_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Geçmişi Sil")
                    }
                }

                HorizontalDivider()
                Text(
                    text = "Sürüm: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Paket: ${BuildConfig.APPLICATION_ID}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showDataDeletedConfirm) {
        AlertDialog(
            onDismissRequest = { showDataDeletedConfirm = false },
            title = { Text("Veriler Temizlendi") },
            text = { Text("Cihazdaki tüm çeviri geçmişi ve kayıtlar başarıyla silindi.") },
            confirmButton = {
                Button(onClick = { showDataDeletedConfirm = false }) {
                    Text("Tamam")
                }
            }
        )
    }
}

@Composable
fun OnboardingPrivacyDialog(
    onAccept: (Boolean) -> Unit
) {
    var analyticsConsent by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Bağlam Çeviri'ye Hoş Geldiniz")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_onboarding_hero_1791773043351),
                    contentDescription = "Bağlam Çeviri Tanıtım Görseli",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(MaterialTheme.shapes.medium)
                )

                Text(
                    text = "Yapay zeka ve açık kaynaklı ücretsiz çeviri motorlarıyla (Lingva, MyMemory, Gemini 3.5 Flash) metinlerinizi ve dosyalarınızı satır satır, bağlamdan ödün vermeden çevirin.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text(
                    text = "Gizlilik ve Veri Güvenliği Özeti:\n" +
                        "1. Çevirmek istediğiniz metinler yalnızca çeviri işlemi sırasında şifreli HTTPS üzerinden seçili çeviri servisine iletilir.\n" +
                        "2. Çeviri geçmişiniz ve terim sözlüğünüz yalnızca cihazınızda (Room veritabanında) saklanır ve istediğiniz an tek dokunuşla silinebilir.\n" +
                        "3. Uygulama panonuzu (clipboard) arka planda asla izlemez.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Anonim hata ve performans tanılamasına izin ver (İsteğe bağlı)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = analyticsConsent,
                        onCheckedChange = { analyticsConsent = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAccept(analyticsConsent) },
                modifier = Modifier.testTag("onboarding_accept_button")
            ) {
                Text(stringResource(R.string.onboarding_accept))
            }
        }
    )
}

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.privacy_policy_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "1. İşlenen Veriler ve Amaçları (Play Store Data Safety):",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "• Kullanıcı Metni ve Dosyalar: Yalnızca siz 'Çevir' veya 'Satır Satır Çevir' butonuna bastığınızda HTTPS üzerinden çeviri motoruna iletilir.\n" +
                        "• Ses Verisi (RECORD_AUDIO): Yalnızca mikrofon butonuna bastığınızda Android SpeechRecognizer aracılığıyla metne dönüştürmek için kullanılır; ses kaydı sunucularımızda depolanmaz.\n" +
                        "• Kamera ve Görseller (CAMERA / Photo Picker): Yalnızca seçtiğiniz görseldeki metni cihaz içi Google ML Kit Text Recognition ile okumak için işlenir.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "2. Yerel Depolama ve Silme Hakkı:",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Çeviri geçmişi, favoriler ve terim sözlüğü yalnızca cihazınızın yerel veritabanında tutulur. Ayarlar > Geçmişi Sil veya Geçmiş > Tüm Geçmişi Sil seçeneğiyle tüm verilerinizi anında silebilirsiniz.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )
}
