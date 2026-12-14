package com.mas.alsalah

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The reader: one mushaf page at a time, in the chosen design. Type size is
 * chosen once for the whole mushaf from the densest pages, so nothing is ever
 * clipped and the size never jumps while paging; the reader can still enlarge
 * it, and a page that then runs long scrolls instead of cutting a line.
 */
@Composable
internal fun MushafReader(
    startPage: Int,
    back: () -> Unit,
    onOpenKhatma: () -> Unit,
    onOpenImagePages: (Int) -> Unit
) {
    val context = LocalContext.current
    PerfRecompose("MushafReader"); PerfFirstFrame("MUSHAF")
    val prefs = remember { context.getSharedPreferences("quran", Context.MODE_PRIVATE) }
    var bookmarks by remember { mutableStateOf(readPageBookmarks(prefs)) }
    var scale by remember { mutableStateOf(prefs.getFloat("text_scale", 1f).coerceIn(0.85f, 1.3f)) }
    var khatma by remember { mutableStateOf(KhatmaStore.load(context)) }
    val today = remember { java.time.LocalDate.now() }

    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(
        initialPage = (startPage - 1).coerceIn(0, QPage.PAGES - 1),
        pageCount = { QPage.PAGES }
    )
    val page = pager.currentPage + 1
    val marked = bookmarks.contains(page)
    val data = remember { runCatching { QuranRepo.data(context) }.getOrNull() }
    val surah = data?.surahOf(page)
    val juz = data?.juzOf(page)

    LaunchedEffect(page) { prefs.edit().putInt("last_page", page).apply() }
    if (Perf.enabled) {
        LaunchedEffect(pager) {
            androidx.compose.runtime.snapshotFlow { pager.currentPage }.collect { idx ->
                Perf.mark("turn")
                android.util.Log.i(Perf.TAG, "turn_begin|page=" + (idx + 1))
            }
        }
    }

    Column(Modifier.fillMaxSize().background(QPage.Paper)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable {
                    val next = if (marked) bookmarks - page else bookmarks + page
                    bookmarks = next
                    writePageBookmarks(prefs, next)
                },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    "حفظ الصفحة",
                    tint = if (marked) QPage.Teal else QPage.Ink.copy(alpha = 0.6f),
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(surah?.name ?: "", color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 17.sp)
                Text(
                    "صفحة " + arDigits(page) + " · الجزء " + arDigits(juz?.number ?: 1),
                    color = QPage.InkMute, fontSize = 10.sp, fontFamily = PlexArabic
                )
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(onClick = back),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.ArrowBack, "رجوع", tint = QPage.Ink.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(QPage.Rule))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Everything below reads the verse index, including the type-size
            // scan for the densest pages, so the gate has to wrap all of it. On a
            // cold deep link the index is built off the main thread and the page
            // is held for the length of that build instead of the whole Quran
            // being parsed inside a composition on the main thread.
            var textReady by remember { mutableStateOf(QPageText.isReady()) }
            LaunchedEffect(Unit) {
                if (!textReady) {
                    withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { QPageText.warm(context) } }
                    textReady = true
                }
            }
            if (!textReady) return@BoxWithConstraints
            val base = rememberPageTypeSize(maxWidth, maxHeight)
            // A one-shot, opt-in check of every page on this exact viewport, so a
            // page that cannot fit is found by the build rather than by a reader.
            val checkLayout = (context as? android.app.Activity)?.intent?.getStringExtra("checkLayout") == "1"
            val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 4)
            val density = LocalDensity.current
            LaunchedEffect(checkLayout, base) {
                if (!checkLayout) return@LaunchedEffect
                withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val widthPx = with(density) { maxWidth.roundToPx() }
                    val heightPx = with(density) { maxHeight.roundToPx() }
                    var overflow = 0
                    var worstPage = 0
                    var worst = Int.MIN_VALUE
                    var shrunk = 0
                    var smallest = Float.MAX_VALUE
                    for (p in 1..QPage.PAGES) {
                        val (size, excess) = fitSizeFor(measurer, context, p, base, widthPx, heightPx, density)
                        if (size < base) shrunk++
                        if (size < smallest) smallest = size
                        if (excess > 0) overflow++
                        if (excess > worst) { worst = excess; worstPage = p }
                    }
                    android.util.Log.i(
                        "QuranLayout",
                        "LAYOUT_CHECK pages=" + QPage.PAGES + " sizeSp=" + base + " overflow=" + overflow +
                            " worstPage=" + worstPage + " worstExcessPx=" + worst +
                            " shrunkPages=" + shrunk + " smallestSp=" + smallest +
                            " viewport=" + widthPx + "x" + heightPx
                    )
                }
            }
            // Warm the pages on both sides of the one being read, off the main
            // thread, so a swipe finds the fitted size already measured.
            val fitResolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
            val fitDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            LaunchedEffect(pager.currentPage, base, scale, maxWidth, maxHeight) {
                val widthPx = with(density) { maxWidth.roundToPx() }
                val heightPx = with(density) { maxHeight.roundToPx() }
                val sizeSp = (base * scale).coerceIn(13f, 40f)
                val shrink = scale <= 1.001f
                withContext(kotlinx.coroutines.Dispatchers.Default) {
                    for (offset in intArrayOf(1, 2, -1)) {
                        val target = pager.currentPage + 1 + offset
                        if (target in 1..QPage.PAGES) {
                            QPageFit.compute(context, target, sizeSp, widthPx, heightPx, density, shrink, fitResolver, fitDirection)
                        }
                    }
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                beyondViewportPageCount = 1
            ) { index ->
                QuranPageBody(index + 1, (base * scale).coerceIn(13f, 40f), shrink = scale <= 1.001f)
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(QPage.Rule))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ReaderIcon(Icons.Outlined.ChevronRight, "الصفحة السابقة") {
                    val target = (pager.currentPage - 1).coerceAtLeast(0)
                    scope.launch { pager.animateScrollToPage(target) }
                }
                ReaderIcon(Icons.Outlined.ChevronLeft, "الصفحة التالية") {
                    val target = (pager.currentPage + 1).coerceAtMost(QPage.PAGES - 1)
                    scope.launch { pager.animateScrollToPage(target) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "حجم الخط",
                    color = QPage.InkMute, fontSize = 9.sp, fontFamily = PlexArabic
                )
                StepButton("−") {
                    scale = (scale - 0.1f).coerceIn(0.85f, 1.3f)
                    prefs.edit().putFloat("text_scale", scale).apply()
                }
                StepButton("+") {
                    scale = (scale + 0.1f).coerceIn(0.85f, 1.3f)
                    prefs.edit().putFloat("text_scale", scale).apply()
                }
                Spacer(Modifier.width(6.dp))
                // The page-image mushaf is still here for anyone who prefers it.
                Text(
                    "صفحات",
                    color = QPage.InkMute,
                    fontSize = 10.sp,
                    fontFamily = PlexArabic,
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .clickable { onOpenImagePages(page) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                if (khatma.active) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier.height(30.dp).clip(RoundedCornerShape(2.dp))
                            .drawBehind {
                                drawRect(QPage.Teal.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                            }
                            .clickable { onOpenKhatma() }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "الختم " + arDigits(khatma.percent) + "٪",
                            color = QPage.Teal, fontSize = 10.sp, fontFamily = PlexArabic
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = QPage.Ink.copy(alpha = 0.75f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .drawBehind { drawRect(QPage.Ink.copy(alpha = 0.25f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = QPage.Ink, fontSize = 15.sp, fontFamily = PlexArabic)
    }
}

internal fun readPageBookmarks(prefs: android.content.SharedPreferences): Set<Int> =
    prefs.getStringSet("bookmarks", emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

internal fun writePageBookmarks(prefs: android.content.SharedPreferences, pages: Set<Int>) {
    prefs.edit().putStringSet("bookmarks", pages.map { it.toString() }.toSet()).apply()
}
