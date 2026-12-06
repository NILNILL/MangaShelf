package com.mangashelf.reader.ui.library

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mangashelf.reader.data.ArchiveFile
import com.mangashelf.reader.data.ChapterRef
import com.mangashelf.reader.data.ChapterType
import com.mangashelf.reader.data.DirectoryListing
import com.mangashelf.reader.data.ExtractionState
import com.mangashelf.reader.data.FlatSection
import com.mangashelf.reader.data.MangaFolder
import com.mangashelf.reader.data.PdfFile
import com.mangashelf.reader.data.ReadingProgress
import com.mangashelf.reader.data.RootFolder
import com.mangashelf.reader.data.ScrollPos
import com.mangashelf.reader.data.SortMode
import com.mangashelf.reader.ui.LibraryUiState
import com.mangashelf.reader.ui.latestProgressFor
import com.mangashelf.reader.ui.progressFor
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onPickFolder: () -> Unit,
    onFolderClick: (MangaFolder) -> Unit,
    onOpenChapter: (MangaFolder, RootFolder?) -> Unit,
    onOpenPdf: (PdfFile, List<PdfFile>) -> Unit,
    onOpenBookChapter: (ChapterRef) -> Unit,
    onOpenBook: (MangaFolder, RootFolder) -> Unit,
    onOpenCurrent: () -> Unit,
    onNavigateCrumb: (Int) -> Unit,
    onUp: () -> Unit,
    onToggleFlat: () -> Unit,
    onRefresh: () -> Unit,
    onContinue: (String, ReadingProgress) -> Unit,
    onSwitchRoot: (RootFolder) -> Unit,
    onRemoveRoot: (RootFolder) -> Unit,
    onSortChange: (SortMode) -> Unit,
    onOpenSettings: () -> Unit,
    onExtractArchives: (List<ArchiveFile>) -> Unit,
    onCancelExtraction: () -> Unit,
    onDismissExtraction: () -> Unit,
    onSaveScroll: (String, Int, Int) -> Unit,
    scrollPosition: (String) -> ScrollPos?,
) {
    var showRoots by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var archivePicker by remember { mutableStateOf<List<ArchiveFile>?>(null) }
    var showBookChapters by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            state.flat != null -> "全部章节"
                            else -> state.currentCrumb?.name ?: "漫画架"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showRoots = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                },
                navigationIcon = {
                    if (state.flat != null || state.crumbs.size > 1) {
                        IconButton(onClick = onUp) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showRoots = true }) {
                        Icon(Icons.Outlined.Folder, contentDescription = "文件夹 / 添加文件夹")
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            if (state.flat == null && state.crumbs.size > 1) {
                Breadcrumbs(state, onNavigateCrumb)
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    state.roots.isEmpty() -> EmptyRoot(onPickFolder)
                    state.flatLoading -> LoadingBlock("正在扫描全部章节…")
                    state.flat != null -> FlatChapterList(
                        sections = state.flat,
                        progress = state.progress,
                        onOpenChapter = { folder, root -> onOpenChapter(folder, root) },
                        onOpenBook = onOpenBook,
                        onSaveScroll = onSaveScroll,
                        scrollPosition = scrollPosition,
                    )
                    state.loading && state.listing == null -> LoadingBlock("正在读取…")
                    state.listing != null -> {
                        val listing = state.listing
                        val isBook = (listing.pdfFiles.isNotEmpty() || listing.novelFiles.isNotEmpty()) &&
                            listing.pageCount == 0
                        if (isBook) {
                            BookPage(
                                listing = listing,
                                state = state,
                                onOpenChapterRef = onOpenBookChapter,
                                onFolderClick = onFolderClick,
                                onOpenChapterSheet = { showBookChapters = true },
                            )
                        } else {
                            BrowseContent(
                                listing = listing,
                                state = state,
                                onFolderClick = onFolderClick,
                                onOpenChapter = onOpenChapter,
                                onOpenPdf = onOpenPdf,
                                onOpenCurrent = onOpenCurrent,
                                onContinue = onContinue,
                                onPickArchives = { archivePicker = listing.archives },
                                onSaveScroll = onSaveScroll,
                                scrollPosition = scrollPosition,
                            )
                        }
                    }
                    else -> LoadingBlock("准备中…")
                }

                LibraryFab(
                    expanded = fabExpanded,
                    flatActive = state.flat != null,
                    onToggle = { fabExpanded = !fabExpanded },
                    onToggleChapters = {
                        fabExpanded = false
                        onToggleFlat()
                    },
                    onOpenSort = {
                        fabExpanded = false
                        showSort = true
                    },
                    onOpenSettings = {
                        fabExpanded = false
                        onOpenSettings()
                    },
                )
            }
        }
    }

    if (showSort) {
        SortSheet(
            current = state.sortMode,
            onSelect = {
                showSort = false
                onSortChange(it)
            },
            onDismiss = { showSort = false },
        )
    }

    if (showRoots) {
        ModalBottomSheet(
            onDismissRequest = { showRoots = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RootsSheet(
                state = state,
                onSwitchRoot = {
                    showRoots = false
                    onSwitchRoot(it)
                },
                onRemoveRoot = onRemoveRoot,
                onAddFolder = {
                    showRoots = false
                    onPickFolder()
                },
            )
        }
    }

    archivePicker?.let { archives ->
        ArchiveSelectionDialog(
            archives = archives,
            onDismiss = { archivePicker = null },
            onConfirm = { selected ->
                archivePicker = null
                onExtractArchives(selected)
            },
        )
    }

    if (showBookChapters) {
        val listing = state.listing
        if (listing != null && (listing.pdfFiles.isNotEmpty() || listing.novelFiles.isNotEmpty())) {
            val rootKey = state.currentRoot?.key.orEmpty()
            val chapters = buildBookChapters(
                listing = listing,
                rootKey = rootKey,
                bookName = listing.crumb.name,
                bookPath = listing.crumb.relativePath,
            )
            BookChapterSheet(
                chapters = chapters,
                progress = state.progress,
                rootKey = rootKey,
                onSelect = { chapter ->
                    showBookChapters = false
                    onOpenBookChapter(chapter)
                },
                onDismiss = { showBookChapters = false },
            )
        }
    }

    state.extraction?.let { extraction ->
        ExtractionDialog(
            extraction = extraction,
            onCancel = onCancelExtraction,
            onDismiss = onDismissExtraction,
        )
    }
}

@Composable
private fun ArchiveSelectionDialog(
    archives: List<ArchiveFile>,
    onDismiss: () -> Unit,
    onConfirm: (List<ArchiveFile>) -> Unit,
) {
    var selected by remember(archives) { mutableStateOf(archives.map { it.docId }.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解压压缩包") },
        text = {
            Column {
                Text(
                    "解压到当前文件夹，每个压缩包生成一个同名子文件夹，只保留图片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(archives, key = { it.docId }) { archive ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (archive.docId in selected) {
                                        selected - archive.docId
                                    } else {
                                        selected + archive.docId
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = archive.docId in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) {
                                        selected + archive.docId
                                    } else {
                                        selected - archive.docId
                                    }
                                },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = archive.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${archive.kind.label} · ${formatSize(archive.size)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty(),
                onClick = { onConfirm(archives.filter { it.docId in selected }) },
            ) {
                Text("开始解压（${selected.size}）")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun ExtractionDialog(
    extraction: ExtractionState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (extraction.finished) onDismiss() },
        title = { Text(if (extraction.finished) "解压完成" else "正在解压") },
        text = {
            Column {
                if (!extraction.finished) {
                    Text(
                        text = "${extraction.index}/${extraction.total}  ${extraction.archiveName}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (extraction.total <= 0) 0f
                            else (extraction.index.toFloat() / extraction.total).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = extraction.detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = extraction.message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            if (extraction.finished) {
                TextButton(onClick = onDismiss) { Text("好") }
            }
        },
        dismissButton = {
            if (!extraction.finished) {
                TextButton(onClick = onCancel) { Text("取消") }
            }
        },
    )
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun RootsSheet(
    state: LibraryUiState,
    onSwitchRoot: (RootFolder) -> Unit,
    onRemoveRoot: (RootFolder) -> Unit,
    onAddFolder: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
    ) {
        Text(
            text = "漫画文件夹",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Text(
            text = "可以添加多个文件夹。点击切换当前读取的文件夹。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        state.roots.forEach { root ->
            val isCurrent = state.currentRoot?.key == root.key
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSwitchRoot(root) }
                    .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = root.name.ifBlank { "未命名文件夹" },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isCurrent) "当前读取中" else "点击读取",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isCurrent) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { onRemoveRoot(root) }) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "移除文件夹",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onAddFolder)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(
                text = "添加文件夹",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = "新添加的文件夹会自动读取一次；之后目录里有新增内容，点右上角刷新即可。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
    }
}

private fun sortLabel(mode: SortMode): String = when (mode) {
    SortMode.NAME -> "按名称（自然排序）"
    SortMode.PAGES -> "按页数（多到少）"
    SortMode.RECENT -> "按最近阅读"
}

/** Small floating ball in the bottom-right corner that expands upward. */
@Composable
private fun BoxScope.LibraryFab(
    expanded: Boolean,
    flatActive: Boolean,
    onToggle: () -> Unit,
    onToggleChapters: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                FabAction(Icons.Outlined.Settings, "设置", onOpenSettings)
                FabAction(Icons.Outlined.Sort, "排序方式", onOpenSort)
                FabAction(
                    icon = if (flatActive) Icons.Outlined.FolderOpen else Icons.Outlined.LibraryBooks,
                    label = if (flatActive) "退出全部章节" else "全部章节",
                    onClick = onToggleChapters,
                )
            }
        }
        SmallFloatingActionButton(
            onClick = onToggle,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Menu,
                contentDescription = "菜单",
            )
        }
    }
}

@Composable
private fun FabAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
            modifier = Modifier.size(44.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    current: SortMode,
    onSelect: (SortMode) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            Text(
                text = "排序方式",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            SortMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sortLabel(mode),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (mode == current) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (mode == current) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Breadcrumbs(state: LibraryUiState, onNavigateCrumb: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.crumbs.forEachIndexed { index, crumb ->
            if (index > 0) {
                Text(
                    text = "›",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            Text(
                text = crumb.name.ifBlank { "根目录" },
                style = MaterialTheme.typography.labelLarge,
                color = if (index == state.crumbs.lastIndex) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onNavigateCrumb(index) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun BrowseContent(
    listing: DirectoryListing,
    state: LibraryUiState,
    onFolderClick: (MangaFolder) -> Unit,
    onOpenChapter: (MangaFolder, RootFolder?) -> Unit,
    onOpenPdf: (PdfFile, List<PdfFile>) -> Unit,
    onOpenCurrent: () -> Unit,
    onContinue: (String, ReadingProgress) -> Unit,
    onPickArchives: () -> Unit,
    onSaveScroll: (String, Int, Int) -> Unit,
    scrollPosition: (String) -> ScrollPos?,
) {
    val rootKey = state.currentRoot?.key.orEmpty()
    val pathKey = "$rootKey|${listing.crumb.relativePath}"
    val start = scrollPosition(pathKey)

    key(pathKey) {
        val gridState = rememberLazyGridState(
            initialFirstVisibleItemIndex = start?.index ?: 0,
            initialFirstVisibleItemScrollOffset = start?.offset ?: 0,
        )
        LaunchedEffect(gridState) {
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> onSaveScroll(pathKey, index, offset) }
        }

        val latest = state.latestProgress
        val latestKey = state.progress.entries.maxByOrNull { it.value.updatedAt }?.key.orEmpty()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.crumbs.size == 1 && latest != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ContinueCard(
                        title = latest.title,
                        progress = latest,
                        onClick = { onContinue(latestKey, latest) },
                    )
                }
            }
            if (listing.archives.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ArchiveBanner(archives = listing.archives, onClick = onPickArchives)
                }
            }
            if (listing.pageCount > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CurrentFolderCard(
                        pageCount = listing.pageCount,
                        pdfCount = listing.pdfCount,
                        onClick = onOpenCurrent,
                    )
                }
            }
            if (listing.pdfFiles.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "pdf-header") {
                    PdfSectionHeader(count = listing.pdfFiles.size)
                }
                listing.pdfFiles.forEachIndexed { index, pdf ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "pdf-${pdf.docId}") {
                        val pdfPath = if (listing.crumb.relativePath.isBlank()) {
                            pdf.name
                        } else {
                            "${listing.crumb.relativePath}/${pdf.name}"
                        }
                        PdfChapterRow(
                            index = index,
                            pdf = pdf,
                            progress = progressFor(state.progress, rootKey, pdfPath),
                            isLast = index == listing.pdfFiles.lastIndex,
                            onClick = { onOpenPdf(pdf, listing.pdfFiles) },
                        )
                    }
                }
            }
            items(listing.folders, key = { it.docId }) { folder ->
                FolderCard(
                    folder = folder,
                    progress = progressFor(state.progress, rootKey, folder.relativePath),
                    onClick = { onFolderClick(folder) },
                )
            }
            if (listing.folders.isEmpty() && listing.pageCount == 0 && listing.pdfCount == 0) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyHint(
                        title = if (listing.archives.isEmpty()) "这里什么都没有" else "这个文件夹只有压缩包",
                        body = if (listing.archives.isEmpty()) {
                            "这个文件夹里既没有子文件夹，也没有 jpg / png / webp 图片。"
                        } else {
                            "点上面的「解压」把这些压缩包展开成图片文件夹。"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchiveBanner(archives: List<ArchiveFile>, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("发现 ${archives.size} 个压缩包", style = MaterialTheme.typography.titleSmall)
                Text(
                    "勾选后可解压到当前文件夹（ZIP / RAR4 / 7Z）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onClick) { Text("解压") }
        }
    }
}

@Composable
private fun ContinueCard(title: String, progress: ReadingProgress, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "继续阅读",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
                Text(
                    text = title.ifBlank { "上次阅读" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${progress.page + 1}/${progress.total}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun CurrentFolderCard(pageCount: Int, pdfCount: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("本文件夹可以直接阅读", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "$pageCount 张图片",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onClick) { Text("开始阅读") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    folder: MangaFolder,
    progress: ReadingProgress?,
    onClick: () -> Unit,
) {
    var showFullName by remember(folder.docId) { mutableStateOf(false) }
    LaunchedEffect(showFullName) {
        if (showFullName) {
            delay(4000)
            showFullName = false
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showFullName = !showFullName },
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(118.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    val thumb = folder.thumbnail
                    if (thumb != null) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = folder.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(40.dp),
                        )
                    }
                    if (progress != null && progress.total > 0) {
                        LinearProgressIndicator(
                            progress = { ((progress.page + 1).toFloat() / progress.total).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                    val typeBadge = folderTypeBadge(folder)
                    if (typeBadge != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = typeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
                Column(Modifier.padding(start = 10.dp, end = 32.dp, top = 8.dp, bottom = 8.dp)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = if (showFullName) Int.MAX_VALUE else 2,
                        overflow = if (showFullName) TextOverflow.Clip else TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = folderSubtitle(folder, progress),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { showFullName = !showFullName },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.MoreHoriz,
                    contentDescription = "显示全名",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Library card badge: an image/PDF folder is comic, a novel-only folder is novel. */
private fun folderTypeBadge(folder: MangaFolder): String? = when {
    folder.imageCount > 0 || folder.pdfCount > 0 -> "漫画"
    folder.novelCount > 0 -> "小说"
    else -> null
}

private fun folderSubtitle(folder: MangaFolder, progress: ReadingProgress?): String {
    val parts = mutableListOf<String>()
    if (folder.imageCount > 0) parts += "${folder.imageCount} 页"
    if (folder.pdfCount > 0) parts += "${folder.pdfCount} 话"
    if (folder.novelCount > 0) parts += "${folder.novelCount} 章"
    if (folder.subfolderCount > 0) parts += "${folder.subfolderCount} 个文件夹"
    if (folder.archiveCount > 0) parts += "${folder.archiveCount} 个压缩包"
    if (parts.isEmpty()) parts += "空文件夹"
    if (progress != null && progress.total > 0) {
        parts += "读到 ${(progress.page + 1).coerceAtMost(progress.total)}/${progress.total}"
    }
    return parts.joinToString(" · ")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlatChapterList(
    sections: List<FlatSection>,
    progress: Map<String, ReadingProgress>,
    onOpenChapter: (MangaFolder, RootFolder) -> Unit,
    onOpenBook: (MangaFolder, RootFolder) -> Unit,
    onSaveScroll: (String, Int, Int) -> Unit,
    scrollPosition: (String) -> ScrollPos?,
) {
    if (sections.all { it.folders.isEmpty() }) {
        EmptyHint("没有找到内容", "这些文件夹下面没有可阅读的漫画或小说。")
        return
    }
    val start = scrollPosition("flat")
    key("flat") {
        val gridState = rememberLazyGridState(
            initialFirstVisibleItemIndex = start?.index ?: 0,
            initialFirstVisibleItemScrollOffset = start?.offset ?: 0,
        )
        LaunchedEffect(gridState) {
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> onSaveScroll("flat", index, offset) }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sections.forEach { section ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "root-${section.root.key}") {
                    RootSectionHeader(section)
                }
                items(
                    items = section.folders,
                    key = { folder -> "${section.root.key}|${folder.docId}" },
                ) { folder ->
                    CompactFolderCard(
                        folder = folder,
                        progress = progressFor(progress, section.root.key, folder.relativePath),
                        onClick = {
                            if (folder.pdfCount > 0 || folder.novelCount > 0) {
                                onOpenBook(folder, section.root)
                            } else {
                                onOpenChapter(folder, section.root)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RootSectionHeader(section: FlatSection) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = section.root.name.ifBlank { "文件夹" },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${section.folders.size} 部",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactFolderCard(
    folder: MangaFolder,
    progress: ReadingProgress?,
    onClick: () -> Unit,
) {
    var showFullName by remember(folder.docId) { mutableStateOf(false) }
    LaunchedEffect(showFullName) {
        if (showFullName) {
            delay(4000)
            showFullName = false
        }
    }
    val type = folderTypeBadge(folder)
    val unit = when {
        folder.imageCount > 0 -> "${folder.imageCount} 页"
        folder.pdfCount > 0 -> "${folder.pdfCount} 话"
        folder.novelCount > 0 -> "${folder.novelCount} 章"
        else -> ""
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showFullName = !showFullName },
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            val thumb = folder.thumbnail
            if (thumb != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (progress != null && progress.total > 0) {
                        LinearProgressIndicator(
                            progress = { ((progress.page + 1).toFloat() / progress.total).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = if (showFullName) Int.MAX_VALUE else 2,
                        overflow = if (showFullName) TextOverflow.Clip else TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = listOfNotNull(type, unit.ifBlank { null }).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { showFullName = !showFullName },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.MoreHoriz,
                        contentDescription = "显示全名",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfSectionHeader(count: Int) {
    Column(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
        Text(
            text = "话",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "$count 话 · 每话一个 PDF",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PdfChapterRow(
    index: Int,
    pdf: PdfFile,
    progress: ReadingProgress?,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = pdf.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(if (pdf.pageCount > 0) "${pdf.pageCount} 页" else "PDF")
                        if (progress != null && progress.total > 0) {
                            append(" · 读到 ${(progress.page + 1).coerceAtMost(progress.total)}/${progress.total}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (progress == null) {
                Text(
                    text = "未读",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "${progress.page + 1}/${progress.total}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Second-level page for a book: PDF comics (话) or epub/txt novels (章). */
@Composable
private fun BookPage(
    listing: DirectoryListing,
    state: LibraryUiState,
    onOpenChapterRef: (ChapterRef) -> Unit,
    onFolderClick: (MangaFolder) -> Unit,
    onOpenChapterSheet: () -> Unit,
) {
    val rootKey = state.currentRoot?.key.orEmpty()
    val isNovelBook = listing.novelFiles.isNotEmpty() && listing.pdfFiles.isEmpty()
    val chapters = buildBookChapters(listing, rootKey, listing.crumb.name, listing.crumb.relativePath)
    val unit = if (isNovelBook) "章" else "话"
    var expanded by remember { mutableStateOf(false) }
    val latest = latestProgressFor(chapters.map { it.docId }, state.progress)
    val target = latest?.let { saved -> chapters.firstOrNull { it.docId == saved.docId } } ?: chapters.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "cover") {
            BookCover(
                cover = listing.thumbnail,
                title = listing.crumb.name,
                subtitle = buildString {
                    append("${chapters.size} $unit")
                    if (listing.folders.isNotEmpty()) append(" · ${listing.folders.size} 个文件夹")
                },
                badge = if (isNovelBook) "小说" else "漫画",
                blankWhenMissing = isNovelBook,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillParentMaxHeight(0.45f),
            )
        }
        item(key = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenChapterSheet,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("目录")
                }
                Button(
                    onClick = { target?.let { onOpenChapterRef(it) } },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (latest != null) "继续阅读" else "开始阅读")
                }
            }
        }
        item(key = "expand") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${chapters.size} $unit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起章节" else "展开章节",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (expanded) {
            items(chapters, key = { it.docId }) { chapter ->
                val saved = progressFor(state.progress, rootKey, chapter.path)
                Text(
                    text = chapter.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (saved != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (saved != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChapterRef(chapter) }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                )
            }
        }
        if (listing.folders.isNotEmpty()) {
            item(key = "folders") {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "文件夹",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                BookFolderBox(
                    folders = listing.folders,
                    rootKey = rootKey,
                    progress = state.progress,
                    onFolderClick = onFolderClick,
                )
            }
        }
    }
}

@Composable
private fun BookCover(
    cover: Uri?,
    title: String,
    subtitle: String,
    badge: String,
    blankWhenMissing: Boolean,
    modifier: Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp, vertical = 18.dp),
            )
        } else if (!blankWhenMissing) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
            ) {
                Icon(
                    Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun BookFolderBox(
    folders: List<MangaFolder>,
    rootKey: String,
    progress: Map<String, ReadingProgress>,
    onFolderClick: (MangaFolder) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            folders.forEachIndexed { index, folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onFolderClick(folder) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = folderSubtitle(
                                folder,
                                progressFor(progress, rootKey, folder.relativePath),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index != folders.lastIndex) HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookChapterSheet(
    chapters: List<ChapterRef>,
    progress: Map<String, ReadingProgress>,
    rootKey: String,
    onSelect: (ChapterRef) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            Text(
                text = "目录 · 共 ${chapters.size} 章",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                itemsIndexed(chapters, key = { _, chapter -> chapter.docId }) { _, chapter ->
                    val saved = progressFor(progress, rootKey, chapter.path)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(chapter) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = chapter.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (saved != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (saved != null) "${saved.page + 1}/${saved.total}" else "未读",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (saved != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

/** PDF and novel chapters of one book folder, in display order. */
private fun buildBookChapters(
    listing: DirectoryListing,
    rootKey: String,
    bookName: String,
    bookPath: String,
): List<ChapterRef> {
    val pdfs = listing.pdfFiles.map { pdf ->
        ChapterRef(
            rootKey = rootKey,
            docId = pdf.docId,
            name = pdf.title,
            path = bookFilePath(bookPath, pdf.name),
            type = ChapterType.PDF,
            bookName = bookName,
            uri = pdf.uri,
        )
    }
    val novels = listing.novelFiles.map { novel ->
        ChapterRef(
            rootKey = rootKey,
            docId = novel.docId,
            name = novel.title,
            path = bookFilePath(bookPath, novel.name),
            type = ChapterType.NOVEL,
            bookName = bookName,
            uri = novel.uri,
        )
    }
    return pdfs + novels
}

private fun bookFilePath(bookPath: String, fileName: String): String =
    if (bookPath.isBlank()) fileName else "$bookPath/$fileName"

@Composable
private fun SectionHeader(section: FlatSection) {
    Column(Modifier.padding(top = 10.dp, bottom = 2.dp)) {
        Text(
            text = section.root.name.ifBlank { "文件夹" },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "${section.folders.size} 个章节",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChapterRow(folder: MangaFolder, progress: ReadingProgress?, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (folder.thumbnail != null) {
                    AsyncImage(
                        model = folder.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = folder.relativePath.ifBlank { folder.name },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        folder.imageCount > 0 -> "${folder.imageCount} 页"
                        folder.pdfCount > 0 -> "${folder.pdfCount} 话"
                        folder.novelCount > 0 -> "${folder.novelCount} 章"
                        else -> "空"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (progress != null && progress.total > 0) {
                    Text(
                        text = "${progress.page + 1}/${progress.total}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRoot(onPickFolder: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Outlined.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("选择漫画文件夹", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "可以添加多个文件夹，添加后会自动读取一次。\n里面的子文件夹按名字自然排序（001、002…）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPickFolder) { Text("选择文件夹") }
    }
}

@Composable
private fun EmptyHint(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun LoadingBlock(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
