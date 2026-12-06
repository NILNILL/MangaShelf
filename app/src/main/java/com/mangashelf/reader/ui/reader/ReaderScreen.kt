package com.mangashelf.reader.ui.reader

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.mangashelf.reader.data.Page
import com.mangashelf.reader.data.PageKind
import com.mangashelf.reader.data.PdfPageRenderer
import com.mangashelf.reader.data.ReaderMode
import com.mangashelf.reader.data.ReaderSession
import com.mangashelf.reader.ui.components.ChapterSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/**
 * Reader for image/PDF chapters. Pinch zooms the whole canvas (all pages move
 * together), and zoom never goes below the normal 1x size.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    session: ReaderSession,
    mode: ReaderMode,
    dim: Float,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onModeChange: (ReaderMode) -> Unit,
    onDimChange: (Float) -> Unit,
    onProgress: (Int) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val chapter = session.chapter
    val pages = chapter.pages
    var showChapters by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = session.startPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
        pageCount = { pages.size },
    )
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = session.startPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
    )
    val scope = rememberCoroutineScope()

    // Canvas zoom shared by every page.
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    fun applyGesture(zoomChange: Float, pan: Offset, centroid: Offset) {
        if (viewport.width == 0 || viewport.height == 0) return
        val next = (scale * zoomChange).coerceIn(1f, 6f)
        if (next <= 1.001f) {
            scale = 1f
            offset = Offset.Zero
            return
        }
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        val focus = centroid - center
        val ratio = next / scale
        val maxX = viewport.width * (next - 1f) / 2f
        val maxY = viewport.height * (next - 1f) / 2f
        val nextX = ((offset.x - focus.x) * ratio + focus.x + pan.x).coerceIn(-maxX, maxX)
        val nextY = if (mode == ReaderMode.WEBTOON) {
            0f
        } else {
            ((offset.y - focus.y) * ratio + focus.y + pan.y).coerceIn(-maxY, maxY)
        }
        scale = next
        offset = Offset(nextX, nextY)
        if (mode == ReaderMode.WEBTOON) {
            // Two-finger drag still scrolls the strip vertically.
            listState.dispatchRawDelta(-pan.y)
        }
    }

    fun applyPan(pan: Offset) {
        if (viewport.width == 0 || viewport.height == 0) return
        val maxX = viewport.width * (scale - 1f) / 2f
        val maxY = viewport.height * (scale - 1f) / 2f
        if (mode == ReaderMode.WEBTOON) {
            offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), 0f)
            listState.dispatchRawDelta(-pan.y)
        } else {
            offset = Offset(
                (offset.x + pan.x).coerceIn(-maxX, maxX),
                (offset.y + pan.y).coerceIn(-maxY, maxY),
            )
        }
    }

    val currentIndex = if (mode == ReaderMode.PAGED) pagerState.currentPage else listState.firstVisibleItemIndex

    // Keep both readers at the same position when the mode is switched.
    LaunchedEffect(mode) {
        scale = 1f
        offset = Offset.Zero
        if (mode == ReaderMode.WEBTOON) {
            val target = pagerState.currentPage.coerceIn(0, pages.lastIndex)
            if (listState.firstVisibleItemIndex != target) listState.scrollToItem(target)
        } else {
            val target = listState.firstVisibleItemIndex.coerceIn(0, pages.lastIndex)
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(mode) {
        if (mode == ReaderMode.PAGED) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { onProgress(it) }
        } else {
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { onProgress(it) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewport = it },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
                .pointerInput(Unit) {
                    detectTapGestures { onToggleChrome() }
                }
                .pointerInput(mode) {
                    // Intercept in the Initial pass so a two-finger gesture never
                    // leaks into the pager / webtoon scroll.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var multiTouch = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            when {
                                pressed >= 2 -> {
                                    multiTouch = true
                                    applyGesture(
                                        zoomChange = event.calculateZoom(),
                                        pan = event.calculatePan(),
                                        centroid = event.calculateCentroid(useCurrent = true),
                                    )
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                                // Keep the last finger from scrolling after a pinch.
                                multiTouch -> event.changes.forEach { if (it.pressed) it.consume() }
                                scale > 1.001f -> {
                                    applyPan(event.calculatePan())
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                            }
                        }
                    }
                },
        ) {
            when (mode) {
                ReaderMode.PAGED -> HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = scale <= 1.001f,
                ) { index ->
                    PageImage(page = pages[index], modifier = Modifier.fillMaxSize())
                }

                ReaderMode.WEBTOON -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = scale <= 1.001f,
                ) {
                    itemsIndexed(pages, key = { _, page -> page.key }) { _, page ->
                        WebtoonPage(page = page)
                    }
                }
            }
        }

        // Night mode: a pure dim layer. It has no pointer handler, so gestures
        // still reach the pages underneath.
        if (dim > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f))),
            )
        }

        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ReaderTopBar(
                title = session.bookName.ifBlank { chapter.name },
                subtitle = buildString {
                    if (session.bookName.isNotBlank()) {
                        append(chapter.name)
                        append(" · ")
                    }
                    append("${(currentIndex + 1).coerceAtMost(pages.size)} / ${pages.size}")
                    append(if (mode == ReaderMode.PAGED) " · 翻页" else " · 条漫")
                    if (dim > 0.01f) append(" · 夜间")
                    if (scale > 1.001f) append(" · ${"%.1f".format(scale)}×")
                },
                mode = mode,
                dimActive = dim > 0.01f,
                showChapterList = session.chapters.size > 1,
                onBack = onBack,
                onOpenChapters = { showChapters = true },
                onToggleMode = {
                    onModeChange(if (mode == ReaderMode.PAGED) ReaderMode.WEBTOON else ReaderMode.PAGED)
                },
                onCycleDim = {
                    onDimChange(
                        when {
                            dim < 0.01f -> 0.3f
                            dim < 0.45f -> 0.6f
                            else -> 0f
                        },
                    )
                },
            )
        }

        AnimatedVisibility(
            visible = chromeVisible && pages.size > 1,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ReaderProgressBar(
                page = currentIndex,
                total = pages.size,
                previousName = session.prevChapter?.name,
                nextName = session.nextChapter?.name,
                onSeek = { target ->
                    val safe = target.coerceIn(0, pages.lastIndex)
                    scope.launch {
                        if (mode == ReaderMode.PAGED) {
                            pagerState.scrollToPage(safe)
                        } else {
                            listState.scrollToItem(safe)
                        }
                    }
                },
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
private fun ReaderTopBar(
    title: String,
    subtitle: String,
    mode: ReaderMode,
    dimActive: Boolean,
    showChapterList: Boolean,
    onBack: () -> Unit,
    onOpenChapters: () -> Unit,
    onToggleMode: () -> Unit,
    onCycleDim: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.82f))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = Color.White,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChapterList) {
            IconButton(onClick = onOpenChapters) {
                Icon(
                    Icons.AutoMirrored.Filled.List,
                    contentDescription = "选择章节",
                    tint = Color.White,
                )
            }
        }
        IconButton(onClick = onToggleMode) {
            Icon(
                imageVector = if (mode == ReaderMode.PAGED) Icons.Outlined.ViewStream else Icons.Outlined.MenuBook,
                contentDescription = if (mode == ReaderMode.PAGED) "切换到条漫模式" else "切换到翻页模式",
                tint = Color.White,
            )
        }
        IconButton(onClick = onCycleDim) {
            Icon(
                Icons.Outlined.Brightness4,
                contentDescription = "夜间调暗",
                tint = if (dimActive) Color.White else Color.White.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable
private fun ReaderProgressBar(
    page: Int,
    total: Int,
    previousName: String?,
    nextName: String?,
    onSeek: (Int) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.9f))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${page + 1}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
            Slider(
                value = page.toFloat(),
                onValueChange = { onSeek(it.roundToInt()) },
                valueRange = 0f..((total - 1).coerceAtLeast(1)).toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            Text(
                text = "$total",
                color = Color.White,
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
                    modifier = Modifier.padding(end = 4.dp),
                )
                Text(
                    text = previousName ?: "上一章",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
            }

            Text(
                text = "第 ${page + 1} 页 / 共 $total 页 · ${((page + 1) * 100 / total)}%",
                color = Color.White.copy(alpha = 0.62f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )

            TextButton(
                onClick = onNextChapter,
                enabled = nextName != null,
            ) {
                Text(
                    text = nextName ?: "下一章",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun WebtoonPage(page: Page) {
    var aspect by remember(page.key) { mutableFloatStateOf(1.4f) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(Color.Black),
    ) {
        PageImage(
            page = page,
            modifier = Modifier.fillMaxSize(),
            onAspectLoaded = { value ->
                if (value.isFinite() && value > 0.05f) aspect = value.coerceIn(0.2f, 8f)
            },
        )
    }
}

/** Renders one image or PDF page. Zooming is handled by the reader canvas. */
@Composable
fun PageImage(
    page: Page,
    modifier: Modifier = Modifier,
    onAspectLoaded: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    var pdfFile by remember(page.key) { mutableStateOf<File?>(null) }
    var pdfFailed by remember(page.key) { mutableStateOf(false) }

    // Decode well above the screen size so zooming and downscaling stay sharp.
    val screenWidth = context.resources.displayMetrics.widthPixels
    val decodeWidth = (screenWidth * DECODE_SCALE).toInt().coerceIn(1080, MAX_DECODE_WIDTH)

    LaunchedEffect(page.key) {
        if (page.kind == PageKind.PDF) {
            val file = PdfPageRenderer.get(context).render(page.uri, page.pdfPage, decodeWidth)
            if (file != null) pdfFile = file else pdfFailed = true
        }
    }

    val model: Any? = when (page.kind) {
        PageKind.IMAGE -> page.uri
        PageKind.PDF -> pdfFile?.let { Uri.fromFile(it) }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (model == null) {
            if (pdfFailed) {
                Text(
                    text = "PDF 页面渲染失败",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f))
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(model)
                    .size(decodeWidth, decodeWidth * 8)
                    .allowRgb565(false)
                    .crossfade(false)
                    .build(),
                contentDescription = page.name,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { success ->
                    val intrinsic = success.painter.intrinsicSize
                    if (intrinsic.width > 0f && intrinsic.height > 0f) {
                        onAspectLoaded(intrinsic.width / intrinsic.height)
                    }
                },
            )
        }
    }
}

private const val DECODE_SCALE = 1.5f
private const val MAX_DECODE_WIDTH = 1800
