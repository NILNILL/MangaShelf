package com.mangashelf.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mangashelf.reader.ui.AppViewModel
import com.mangashelf.reader.ui.LibraryUiState
import com.mangashelf.reader.ui.library.LibraryScreen
import com.mangashelf.reader.ui.reader.NovelReaderScreen
import com.mangashelf.reader.ui.reader.ReaderScreen
import com.mangashelf.reader.ui.settings.SettingsScreen
import com.mangashelf.reader.ui.settings.UpdateDialog
import com.mangashelf.reader.ui.theme.MangaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            MangaTheme(theme = state.appTheme) {
                AppRoot(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun AppRoot(state: LibraryUiState, viewModel: AppViewModel) {
    var chromeVisible by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        viewModel.markPickerShown()
        if (uri != null) {
            viewModel.onFolderPicked(uri)
        }
    }

    LaunchedEffect(state.needsPicker) {
        if (state.needsPicker) {
            viewModel.markPickerShown()
            picker.launch(null)
        }
    }

    val session = state.reader
    val novel = state.novel
    LaunchedEffect(session == null && novel == null) {
        if (session == null && novel == null) chromeVisible = false
    }

    when {
        novel != null -> {
            BackHandler { viewModel.closeNovel() }
            key(novel.chapter.rootKey, novel.chapter.docId) {
                NovelReaderScreen(
                    session = novel,
                    chromeVisible = chromeVisible,
                    theme = state.novelTheme,
                    onThemeChange = viewModel::setNovelTheme,
                    onToggleChrome = { chromeVisible = !chromeVisible },
                    onProgress = { block, total ->
                        viewModel.onNovelProgress(novel.chapter, block, total)
                    },
                    onPreviousChapter = viewModel::openPreviousChapter,
                    onNextChapter = viewModel::openNextChapter,
                    onSelectChapter = viewModel::openChapterAt,
                    onBack = { viewModel.closeNovel() },
                )
            }
        }

        session != null -> {
            BackHandler { viewModel.closeReader() }
            key(session.chapter.rootKey, session.chapter.docId) {
                ReaderScreen(
                    session = session,
                    mode = state.readerMode,
                    dim = state.nightDim,
                    chromeVisible = chromeVisible,
                    onToggleChrome = { chromeVisible = !chromeVisible },
                    onModeChange = viewModel::setReaderMode,
                    onDimChange = viewModel::setNightDim,
                    onProgress = { page -> viewModel.onPageChanged(session.chapter, page) },
                    onPreviousChapter = viewModel::openPreviousChapter,
                    onNextChapter = viewModel::openNextChapter,
                    onSelectChapter = viewModel::openChapterAt,
                    onBack = { viewModel.closeReader() },
                )
            }
        }

        showSettings -> {
            BackHandler { showSettings = false }
            SettingsScreen(
                appTheme = state.appTheme,
                autoNomedia = state.autoNomedia,
                onThemeChange = viewModel::setAppTheme,
                onAutoNomediaChange = viewModel::setAutoNomedia,
                onCheckUpdate = { viewModel.checkForUpdates(manual = true) },
                updateChecking = state.updateChecking,
                skippedVersion = state.skippedVersion,
                onClearSkipped = viewModel::clearSkippedVersion,
                onBack = { showSettings = false },
            )
        }

        else -> {
            BackHandler(enabled = state.crumbs.size > 1 || state.flat != null) {
                viewModel.navigateUp()
            }
            LibraryScreen(
                state = state,
                onPickFolder = { picker.launch(null) },
                onFolderClick = viewModel::onFolderClicked,
                onOpenChapter = viewModel::openChapter,
                onOpenPdf = viewModel::openPdf,
                onOpenBookChapter = viewModel::openBookChapter,
                onOpenBook = viewModel::openBook,
                onOpenCurrent = viewModel::openCurrentFolder,
                onNavigateCrumb = viewModel::navigateToCrumb,
                onUp = { viewModel.navigateUp() },
                onToggleFlat = viewModel::toggleFlatMode,
                onRefresh = viewModel::refresh,
                onContinue = viewModel::continueReading,
                onSwitchRoot = viewModel::switchRoot,
                onRemoveRoot = viewModel::removeRoot,
                onSortChange = viewModel::setSortMode,
                onOpenSettings = { showSettings = true },
                onExtractArchives = viewModel::startExtraction,
                onCancelExtraction = viewModel::cancelExtraction,
                onDismissExtraction = viewModel::dismissExtraction,
                onSaveScroll = viewModel::saveScroll,
                scrollPosition = viewModel::scrollPosition,
            )
        }
    }

    if (state.readerLoading) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }

    val error = state.error
    if (error != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            confirmButton = {
                TextButton(onClick = viewModel::clearError) { Text("知道了") }
            },
            title = { Text("出错了") },
            text = { Text(error) },
        )
    }

    state.infoMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::clearInfoMessage,
            confirmButton = {
                TextButton(onClick = viewModel::clearInfoMessage) { Text("好") }
            },
            title = { Text("提示") },
            text = { Text(message) },
        )
    }

    state.updateInfo?.let { info ->
        UpdateDialog(
            info = info,
            currentVersion = BuildConfig.VERSION_NAME,
            onDownload = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)))
                }
                viewModel.dismissUpdate()
            },
            onSkip = { viewModel.skipUpdate(info.version) },
            onLater = { viewModel.dismissUpdate() },
        )
    }
}
