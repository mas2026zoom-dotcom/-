package com.mas.alsalah

import android.content.Context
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The reader in the chosen «نص نقي» design: a cream page, dark Uthmani ink and
 * teal verse numbers, laid out as full mushaf pages on the 604-page division.
 *
 * Every page is built from the bundled Tanzil Uthmani text; nothing here
 * rewrites a letter, a diacritic, a stop mark or a verse number. The only work
 * this file does is typographic: choose a type size that fits the page, then
 * set the verses in justified lines with the verse numbers in rings.
 */

internal val AmiriQuran = FontFamily(Font(R.font.amiri_quran))

internal object QPage {
    val Paper = Color(0xFFF5F2EA)
    val PaperEdge = Color(0xFFEDE7D8)
    val Ink = Color(0xFF14181B)
    val InkSoft = Color(0xB314181B)
    val InkMute = Color(0x8A14181B)
    val InkFaint = Color(0x5214181B)
    val Teal = Color(0xFF1B7A72)
    val TealWash = Color(0x141B7A72)
    val Rule = Color(0x2414181B)
    const val PAGES = 604
    const val INLINE_ID = "verse-ring"
}

/** One surah segment of a page: optional title and bismillah, then its verses. */
internal data class QBlock(
    val surah: Int,
    val title: String?,
    val meta: String?,
    val bismillah: String?,
    val verses: List<QuranVerse>
)

internal object QPageText {
    private val cache = HashMap<Int, List<QBlock>>()
    private var index: Map<Int, QuranVerse>? = null
    private var bismillah: String = ""

    private fun index(context: Context): Map<Int, QuranVerse> {
        index?.let { return it }
        val map = HashMap<Int, QuranVerse>(7000)
        for (verse in QuranRepo.verses(context)) map[verse.surah * 1000 + verse.ayah] = verse
        val bism = map[1 * 1000 + 1]?.text?.trim().orEmpty()
        bismillah = bism
        index = map
        return map
    }

    fun bismillahText(context: Context): String {
        index(context)
        return bismillah
    }

    fun blocksFor(context: Context, page: Int): List<QBlock> {
        cache[page]?.let { return it }
        val data = runCatching { QuranRepo.data(context) }.getOrNull() ?: return emptyList()
        val map = index(context)
        val ordered = ArrayList<QuranVerse>(24)
        for ((surah, ayah) in data.versesOfPage(page)) {
            map[surah * 1000 + ayah]?.let { ordered.add(it) }
        }
        val blocks = ArrayList<QBlock>(2)
        var i = 0
        while (i < ordered.size) {
            val surah = ordered[i].surah
            val group = ArrayList<QuranVerse>(12)
            while (i < ordered.size && ordered[i].surah == surah) {
                group.add(ordered[i]); i++
            }
            val info = data.surahs.firstOrNull { it.number == surah }
            var firstText = group.first().text.trim()
            var bism: String? = null
            val startsSurah = group.first().ayah == 1
            if (startsSurah && surah != 1 && surah != 9) {
                val split = splitBismillah(firstText, bismillahText(context))
                if (split.first != null) {
                    bism = split.first
                    firstText = split.second
                    group[0] = group[0].copy(text = firstText)
                }
            }
            blocks.add(
                QBlock(
                    surah = surah,
                    title = if (startsSurah) info?.name else null,
                    meta = if (startsSurah) info?.let { it.type + " · " + arDigits(it.ayahs) + " آية" } else null,
                    bismillah = bism,
                    verses = group
                )
            )
        }
        cache[page] = blocks
        return blocks
    }
}

private const val BISM_END = "ٱلرَّحِيمِ"

/** The bismillah is written before the first verse of a surah, never inside it. */
internal fun splitBismillah(text: String, bismillah: String): Pair<String?, String> {
    if (!text.startsWith("ب") || bismillah.isEmpty()) return null to text
    val end = text.indexOf(BISM_END)
    if (end <= 0 || end > 60) return null to text
    val prefix = text.substring(0, end + BISM_END.length)
    val a = normalizeArabic(prefix).replace(" ", "")
    val b = normalizeArabic(bismillah).replace(" ", "")
    if (a != b) return null to text
    return prefix to text.substring(end + BISM_END.length).trim()
}

internal fun arDigits(value: Int): String {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    return value.toString().map { if (it in '0'..'9') digits[it - '0'] else it }.joinToString("")
}

/* ------------------------------ setting the page ------------------------------ */

private data class Flow(val text: AnnotatedString, val placeholders: List<AnnotatedString.Range<Placeholder>>)

/** The ring plus half an em of clearance each side, so no glyph can run into it. */
private fun ringSlot(ayah: Int, sizeSp: Float): Pair<TextUnit, TextUnit> {
    val diameter = sizeSp * if (ayah >= 100) 1.38f else 1.16f
    val width = diameter + sizeSp * 0.5f
    return width.sp to diameter.sp
}

private fun flowOf(verses: List<QuranVerse>, sizeSp: Float): Flow {
    val builder = AnnotatedString.Builder()
    val placeholders = ArrayList<AnnotatedString.Range<Placeholder>>(verses.size)
    verses.forEachIndexed { position, verse ->
        builder.append(verse.text.trim())
        // NBSP keeps the verse ending and its number on the same line.
        builder.append("\u00A0")
        val start = builder.length
        builder.append(arDigits(verse.ayah))
        val end = builder.length
        builder.addStringAnnotation("androidx.compose.foundation.text.inlineContent", QPage.INLINE_ID + verse.ayah, start, end)
        val (width, height) = ringSlot(verse.ayah, sizeSp)
        placeholders.add(
            AnnotatedString.Range(
                Placeholder(width, height, PlaceholderVerticalAlign.TextCenter), start, end
            )
        )
        if (position != verses.lastIndex) builder.append(" ")
    }
    return Flow(builder.toAnnotatedString(), placeholders)
}

private fun pageStyle(sizeSp: Float, color: Color = QPage.Ink) = TextStyle(
    fontFamily = AmiriQuran,
    fontWeight = FontWeight.Normal,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * 2.2f).sp,
    color = color,
    textAlign = TextAlign.Justify,
    textDirection = TextDirection.Rtl
)

/**
 * Everything on the page that is not verse text: the meta line, its rule, the
 * spacers and the page padding. The fit must subtract it, or the last line is
 * measured as fitting and then clipped by the bottom of the page.
 */
private fun chromePx(density: androidx.compose.ui.unit.Density): Float =
    with(density) { (18 + 1 + 10 + 10 + 8 + 18).dp.toPx() }

private fun blocksHeight(
    measurer: TextMeasurer,
    blocks: List<QBlock>,
    sizeSp: Float,
    widthPx: Int,
    headerPx: Float,
    bismPx: Float,
    gapPx: Float
): Int {
    var total = 0f
    blocks.forEachIndexed { position, block ->
        if (block.title != null) total += headerPx
        if (block.bismillah != null) total += bismPx
        val flow = flowOf(block.verses, sizeSp)
        val layout = measurer.measure(
            text = flow.text,
            style = pageStyle(sizeSp),
            placeholders = flow.placeholders,
            constraints = Constraints(maxWidth = widthPx),
            layoutDirection = LayoutDirection.Rtl
        )
        total += layout.size.height
        if (position != blocks.lastIndex) total += gapPx
    }
    return total.toInt()
}

/**
 * One type size for the whole mushaf, taken from the densest pages so no page
 * is ever clipped and the type never jumps between pages. Height is the page
 * body the caller measured, so it adapts to the device instead of guessing.
 */
private val mushafSizeCache = HashMap<String, Float>()

@Composable
internal fun rememberPageTypeSize(width: Dp, height: Dp): Float {
    val context = LocalContext.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 6)
    val key = width.value.toInt().toString() + "x" + height.value.toInt().toString()
    return remember(width, height) {
        mushafSizeCache[key]?.let { return@remember it }
        val result = run {
        val widthPx = with(density) { width.roundToPx() }
        val heightPx = with(density) { height.roundToPx() } * 0.98f - chromePx(density)
        val headerPx = with(density) { 40.dp.toPx() }
        val bismPx = with(density) { 34.dp.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }
        val candidates = intArrayOf(552, 550, 117, 30, 508, 501, 6, 188, 293)
        val pages = candidates.toList().mapNotNull { page ->
            val blocks = runCatching { QPageText.blocksFor(context, page) }.getOrNull()
            if (blocks.isNullOrEmpty()) null else blocks
        }
        var size = 28f
        var chosen = 15f
        while (size >= 14.5f) {
            val fits = pages.all { blocks ->
                blocksHeight(measurer, blocks, size, widthPx, headerPx, bismPx, gapPx) <= heightPx
            }
            if (fits) { chosen = size; break }
            size -= 1f
        }
        chosen
        }
        mushafSizeCache[key] = result
        result
    }
}

/* ------------------------------ drawing the page ------------------------------ */

/**
 * The mushaf size is the floor; a short page may set its text a little larger
 * so it does not sit half empty, but never larger than a third above the mushaf
 * size, and never so large that the page has to clip.
 */
@Composable
private fun rememberPageSize(page: Int, baseSp: Float, width: Dp, height: Dp): Pair<Float, Boolean> {
    val context = LocalContext.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 6)
    return remember(page, baseSp, width, height) {
        val blocks = runCatching { QPageText.blocksFor(context, page) }.getOrNull()
        if (blocks.isNullOrEmpty()) return@remember baseSp to true
        val widthPx = with(density) { width.roundToPx() }
        val heightPx = with(density) { height.roundToPx() } * 0.98f - chromePx(density)
        val headerPx = with(density) { 40.dp.toPx() }
        val bismPx = with(density) { 34.dp.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }
        var size = baseSp * 1.7f
        while (size > baseSp) {
            if (blocksHeight(measurer, blocks, size, widthPx, headerPx, bismPx, gapPx) <= heightPx) return@remember size to true
            size -= 0.5f
        }
        val fitsAtBase = blocksHeight(measurer, blocks, baseSp, widthPx, headerPx, bismPx, gapPx) <= heightPx
        baseSp to fitsAtBase
    }
}

@Composable
internal fun QuranPageBody(
    page: Int,
    sizeSp: Float,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val (fitted, fits) = rememberPageSize(page, sizeSp, maxWidth, maxHeight)
        PageColumn(page, fitted, fits, Modifier.fillMaxSize())
    }
}

@Composable
private fun PageColumn(
    page: Int,
    sizeSp: Float,
    fits: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val data = remember { runCatching { QuranRepo.data(context) }.getOrNull() }
    val blocks = remember(page) { runCatching { QPageText.blocksFor(context, page) }.getOrDefault(emptyList()) }
    val surah = data?.surahOf(page)
    val juz = data?.juzOf(page)
    val density = LocalDensity.current
    fun numeralFor(ayah: Int): Float = sizeSp * if (ayah >= 100) 0.44f else if (ayah >= 10) 0.56f else 0.62f

    val inline = remember(sizeSp, page) {
        val map = HashMap<String, InlineTextContent>()
        for (block in blocks) {
            for (verse in block.verses) {
                val id = QPage.INLINE_ID + verse.ayah
                val (slotWidth, slotHeight) = ringSlot(verse.ayah, sizeSp)
                val slotWidthDp = with(density) { slotWidth.toDp() }
                val slotHeightDp = with(density) { slotHeight.toDp() }
                map[id] = InlineTextContent(
                    Placeholder(slotWidth, slotHeight, PlaceholderVerticalAlign.TextCenter)
                ) {
                    Box(
                        Modifier.size(slotWidthDp, slotHeightDp).drawBehind {
                            drawCircle(
                                QPage.Teal.copy(alpha = 0.92f),
                                radius = size.height / 2f - 0.7.dp.toPx(),
                                center = Offset(size.width / 2f, size.height / 2f),
                                style = Stroke(1.15.dp.toPx())
                            )
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = arDigits(verse.ayah),
                            color = QPage.Teal,
                            fontSize = numeralFor(verse.ayah).sp,
                            fontFamily = PlexArabic,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        map
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val base = if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())
        Column(
            modifier
                .fillMaxSize()
                .then(base)
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.Top
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = (surah?.name ?: "") + " · الجزء " + arDigits(juz?.number ?: 1),
                    color = QPage.InkMute,
                    fontSize = 9.sp,
                    fontFamily = PlexArabic,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "صفحة " + arDigits(page),
                    color = QPage.InkMute,
                    fontSize = 9.sp,
                    fontFamily = PlexArabic,
                    letterSpacing = 0.8.sp
                )
            }
            Box(
                Modifier.fillMaxWidth().height(1.dp).drawBehind {
                    drawLine(QPage.Rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                }
            )
            Spacer(Modifier.height(10.dp))
            blocks.forEachIndexed { position, block ->
                if (block.title != null) {
                    Column(Modifier.fillMaxWidth().padding(top = if (position == 0) 0.dp else 6.dp, bottom = 2.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(Modifier.weight(1f).height(1.dp).drawBehind {
                                drawLine(QPage.Rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                            })
                            Text(
                                text = block.title,
                                color = QPage.Ink,
                                fontFamily = AmiriQuran,
                                fontSize = 17.sp,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Box(Modifier.weight(1f).height(1.dp).drawBehind {
                                drawLine(QPage.Rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                            })
                        }
                        block.meta?.let {
                            Text(
                                text = it,
                                color = QPage.InkFaint,
                                fontSize = 8.5.sp,
                                fontFamily = PlexArabic,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                            )
                        }
                    }
                }
                block.bismillah?.let {
                    Text(
                        text = it,
                        color = QPage.Teal,
                        fontFamily = AmiriQuran,
                        fontSize = (sizeSp * 0.82f).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    )
                }
                val flow = remember(block, sizeSp) { flowOf(block.verses, sizeSp) }
                Text(
                    text = flow.text,
                    style = pageStyle(sizeSp),
                    inlineContent = inline,
                    modifier = Modifier.fillMaxWidth()
                )
                if (position != blocks.lastIndex) Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
