package com.mangashelf.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mangashelf.reader.data.NovelBlock
import com.mangashelf.reader.data.NovelSession
import com.mangashelf.reader.data.NovelTheme
import com.mangashelf.reader.ui.components.ChapterSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private data class NovelPalette(
    val background: Color,
    val text: Color,
    val subtle: Color,
)

private fun paletteOf(theme: NovelTheme): NovelPalette = when (theme) {
    NovelTheme.PAPER -> NovelPalette(Color(0xFFF6F3EA), Color(0xFF2B2B28), Color(0xFF8A877C))
    NovelTheme.GREEN -> NovelPalette(Color(0xFFCBE3CC), Color(0xFF1E3324), Color(0xFF5F7A66))
    NovelTheme.YELLOW -> NovelPalette(Color(0xFFF3E4C3), Color(0xFF3B2E1C), Color(0xFF8B7A5E))
    NovelTheme.DARK -> NovelPalette(Color(0xFF101014), Color(0xFFE7E3DA), Color(0xFFBDB7A8))
}

/**
 * Text reader for epub/txt chapters: renders text paragraphs and inline images,
 * with a global background theme. Progress is the first visible block.
 */
@Composable
fun NovelReaderScreen(
    session: NovelSession,
    chromeVisible: Boolean,
    theme: NovelTheme,
    onThemeChange: (NovelTheme) -> Unit,
    onToggleChrome: () -> Unit,
    onProgress: (Int, Int) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val blocks = session.blocks
    val palette = paletteOf(theme)
    val lastIndex = (blocks.size - 1).coerceAtLeast(0)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = session.startBlock.coerceIn(0, lastIndex),
    )
    val scope = rememberCoroutineScope()
    var fontSize by rememberSaveable { mutableFloatStateOf(18f) }
    var showChapters by remember { mutableStateOf(false) }

    LaunchedEffect(session.chapter.docId) {
        listState.scrollToItem(session.startBlock.coerceIn(0, lastIndex))
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { onProgress(it, blocks.size) }
    }

    val currentIndex = listState.firstVisibleItemIndex.coerceIn(0, lastIndex)
    val percent = ((currentIndex + 1) * 100 / blocks.size.coerceAtLeast(1)).coerceIn(0, 100)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onToggleChrome() }
                },
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 32.dp, bottom = 32.dp),
        ) {
            itemsIndexed(blocks) { _, block ->
                when (block) {
                    is NovelBlock.Text -> {
                        val size = if (block.heading) fontSize + 4f else fontSize
                        Text(
                            text = block.text,
                            fontSize = size.sp,
                            lineHeight = (size * 1.75f).sp,
                            fontWeight = if (block.heading) FontWeight.SemiBold else FontWeight.Normal,
                            color = palette.text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                        )
                    }
                    is NovelBlock.Image -> NovelImageBlock(path = block.path)
                }
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            NovelTopBar(
                bookName = session.chapter.bookName.ifBlank { session.chapter.name },
                chapterName = session.chapter.name,
                percent = percent,
                palette = palette,
                showChapterList = session.chapters.size > 1,
                onBack = onBack,
                onOpenChapters = { showChapters = true },
                onFontSmaller = { fontSize = (fontSize - 1f).coerceAtLeast(14f) },
                onFontLarger = { fontSize = (fontSize + 1f).coerceAtMost(28f) },
            )
        }

        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            NovelBottomBar(
                index = currentIndex,
                total = blocks.size,
                percent = percent,
                theme = theme,
                palette = palette,
                previousName = session.prevChapter?.name,
                nextName = session.nextChapter?.name,
                onThemeChange = onThemeChange,
                onSeek = { target -> scope.launch { listState.scrollToItem(target) } },
                onPreviousChapter = onPreviousChapter,
                onNextChapter = onNextChapter,
            )
        }
    }

    if (showChapters) {
        ChapterSheet(
            chapters = session.chapters,
            currentIndex = session.chapterIndex,
            onSelect = {
                showChapters = false
                onSelectChapter(it)
            },
            onDismiss = { showChapters = false },
        )
    }
}

@Composable
private fun NovelImageBlock(path: String) {
    var aspect by remember(path) { mutableFloatStateOf(1.5f) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(8.dp)),
    ) {
        AsyncImage(
            model = File(path),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            onSuccess = { success ->
                val intrinsic = success.painter.intrinsicSize
                if (intrinsic.width > 0f && intrinsic.height > 0f) {
                    aspect = (intrinsic.width / intrinsic.height).coerceIn(0.2f, 8f)
                }
            },
        )
    }
}

@Composable
private fun NovelTopBar(
    bookName: String,
    chapterName: String,
    percent: Int,
    palette: NovelPalette,
    showChapterList: Boolean,
    onBack: () -> Unit,
    onOpenChapters: () -> Unit,
    onFontSmaller: () -> Unit,
    onFontLarger: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = palette.text,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = bookName,
                color = palette.text,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$chapterName · 小说 · $percent%",
                color = palette.subtle,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = onFontSmaller,
            colors = ButtonDefaults.textButtonColors(contentColor = palette.text),
        ) {
            Text("A-")
        }
        TextButton(
            onClick = onFontLarger,
            colors = ButtonDefaults.textButtonColors(contentColor = palette.text),
        ) {
            Text("A+")
        }
        if (showChapterList) {
            IconButton(onClick = onOpenChapters) {
                Icon(
                    Icons.AutoMirrored.Filled.List,
                    contentDescription = "选择章节",
                    tint = palette.text,
                )
            }
        }
    }
}

@Composable
private fun NovelBottomBar(
    index: Int,
    total: Int,
    percent: Int,
    theme: NovelTheme,
    palette: NovelPalette,
    previousName: String?,
    nextName: String?,
    onThemeChange: (NovelTheme) -> Unit,
    onSeek: (Int) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background.copy(alpha = 0.96f))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "背景",
                color = palette.subtle,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.width(6.dp))
            NovelTheme.entries.forEach { item ->
                ThemeSwatch(
                    theme = item,
                    selected = item == theme,
                    onClick = { onThemeChange(item) },
                )
                Spacer(Modifier.width(8.dp))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${index + 1}",
                color = palette.subtle,
                style = MaterialTheme.typography.labelSmall,
            )
            Slider(
                value = index.toFloat(),
                onValueChange = { onSeek(it.roundToInt()) },
                valueRange = 0f..((total - 1).coerceAtLeast(1)).toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            Text(
                text = "$total",
                color = palette.subtle,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                onClick = onPreviousChapter,
                enabled = previousName != null,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = palette.text,
                )
                Text(
                    text = previousName ?: "上一章",
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
            }

            Text(
                text = "第 ${index + 1} 段 / 共 $total 段 · $percent%",
                color = palette.subtle,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )

            TextButton(
                onClick = onNextChapter,
                enabled = nextName != null,
            ) {
                Text(
                    text = nextName ?: "下一章",
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = palette.text,
                )
            }
        }
    }
}

@Composable
private fun ThemeSwatch(theme: NovelTheme, selected: Boolean, onClick: () -> Unit) {
    val swatch = paletteOf(theme)
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(swatch.background)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else swatch.subtle.copy(alpha = 0.4f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(swatch.text.copy(alpha = 0.7f)),
            )
        }
    }
}
