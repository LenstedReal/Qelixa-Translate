package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppThemeMode
import com.example.ui.StudioViewModel
import com.example.ui.filereader.FileReaderScreen
import com.example.ui.glossary.GlossaryScreen
import com.example.ui.history.HistoryScreen
import com.example.ui.settings.OnboardingPrivacyDialog
import com.example.ui.settings.SettingsAndPrivacyScreen
import com.example.ui.speechcamera.SpeechCameraScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.translate.TranslateScreen

enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TRANSLATE("translate", R.string.nav_translate, Icons.Filled.Translate, Icons.Outlined.Translate),
    FILE_READER("file_reader", R.string.nav_file_reader, Icons.Filled.FormatListNumbered, Icons.Outlined.FormatListNumbered),
    SPEECH_CAMERA("speech_camera", R.string.nav_speech_camera, Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner),
    GLOSSARY("glossary", R.string.nav_glossary, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels {
        val app = application as BaglamCeviriApp
        StudioViewModel.provideFactory(
            repository = app.container.translationRepository,
            settingsDataStore = app.container.settingsDataStore,
            speechAndTtsManager = app.container.speechAndTtsManager
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleExternalIntent(intent)

        setContent {
            val settings by studioViewModel.settings.collectAsStateWithLifecycle()
            val isDark = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            MyApplicationTheme(
                darkTheme = isDark,
                dynamicColor = settings.dynamicColor
            ) {
                BaglamCeviriStudioApp(
                    viewModel = studioViewModel,
                    onboardingCompleted = settings.onboardingCompleted
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                    if (!selectedText.isNullOrBlank()) {
                        studioViewModel.onIncomingExternalText(selectedText)
                    }
                }
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        studioViewModel.onIncomingExternalText(sharedText)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaglamCeviriStudioApp(
    viewModel: StudioViewModel,
    onboardingCompleted: Boolean
) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.TRANSLATE) }
    var showAddGlossaryDialog by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.navigateToTranslateEvents.collect {
            currentDestination = AppDestination.TRANSLATE
        }
    }

    // İkincil ekranlarda Geri tuşu ana Çeviri ekranına döner
    BackHandler(enabled = currentDestination != AppDestination.TRANSLATE) {
        currentDestination = AppDestination.TRANSLATE
    }

    val bottomNavDestinations = listOf(
        AppDestination.TRANSLATE,
        AppDestination.FILE_READER,
        AppDestination.SPEECH_CAMERA,
        AppDestination.GLOSSARY,
        AppDestination.HISTORY
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentDestination == AppDestination.GLOSSARY && !showAddGlossaryDialog) {
                    FloatingActionButton(
                        onClick = { showAddGlossaryDialog = true },
                        modifier = Modifier.testTag("add_glossary_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.add_glossary_term)
                        )
                    }
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { currentDestination = AppDestination.FILE_READER },
                            modifier = Modifier.testTag("top_bar_file_reader_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FormatListNumbered,
                                contentDescription = stringResource(R.string.nav_file_reader),
                                tint = if (currentDestination == AppDestination.FILE_READER) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        IconButton(
                            onClick = { currentDestination = AppDestination.SETTINGS },
                            modifier = Modifier.testTag("top_bar_settings_button")
                        ) {
                            Icon(
                                imageVector = if (currentDestination == AppDestination.SETTINGS) {
                                    Icons.Filled.Settings
                                } else {
                                    Icons.Outlined.Settings
                                },
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = if (currentDestination == AppDestination.SETTINGS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        modifier = Modifier.testTag("bottom_navigation_bar")
                    ) {
                        bottomNavDestinations.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_tab_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .testTag("side_navigation_rail")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("rail_tab_${dest.route}")
                                )
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (currentDestination) {
                            AppDestination.TRANSLATE -> {
                                TranslateScreen(
                                    viewModel = viewModel,
                                    onOpenInLineReader = { rawText ->
                                        viewModel.loadCustomTextIntoLineReader("metin_belgesi.txt", rawText)
                                        currentDestination = AppDestination.FILE_READER
                                    },
                                    onNavigateToGlossary = {
                                        currentDestination = AppDestination.GLOSSARY
                                    }
                                )
                            }
                            AppDestination.FILE_READER -> {
                                FileReaderScreen(viewModel = viewModel)
                            }
                            AppDestination.SPEECH_CAMERA -> {
                                SpeechCameraScreen(
                                    viewModel = viewModel,
                                    onSendOcrToLineReader = { title, content ->
                                        viewModel.loadCustomTextIntoLineReader(title, content)
                                        currentDestination = AppDestination.FILE_READER
                                    }
                                )
                            }
                            AppDestination.GLOSSARY -> {
                                GlossaryScreen(
                                    viewModel = viewModel,
                                    showAddDialog = showAddGlossaryDialog,
                                    onDismissAddDialog = { showAddGlossaryDialog = false }
                                )
                            }
                            AppDestination.HISTORY -> {
                                HistoryScreen(
                                    viewModel = viewModel,
                                    onSelectHistoryItem = { historyItem ->
                                        viewModel.restoreHistoryItemToTranslate(historyItem)
                                        currentDestination = AppDestination.TRANSLATE
                                    }
                                )
                            }
                            AppDestination.SETTINGS -> {
                                SettingsAndPrivacyScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        }
    }

    if (!onboardingCompleted) {
        OnboardingPrivacyDialog(
            onAccept = { analyticsConsent ->
                viewModel.completeOnboarding(analyticsConsent)
            }
        )
    }
}
