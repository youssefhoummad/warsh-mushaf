package ma.warsh.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ma.warsh.mushaf.oldui.Palette

/**
 * الوضع الأفقي: قراءة مستمرة بالصفحة نفسها، ف ملف مستقل.
 *
 * ما كاينش شي رسم جديد هنا. كل صفحة كترسم بـ MushafPageView، بنفس الخط، بنفس السطور،
 * بنفس التقسيم ديال الصفحات، بنفس الزخرفة. الفرق الوحيد هو القياس: الصفحة كتقاس بعرض
 * 90% من عرض الشاشة، فكل شي داخلها (الخط، ميل السطور، الزخرفة) كيكبر معاها بنفس النسبة،
 * حيت الرسم كامل كيتحسب من عرض الصفحة.
 *
 * على 2340×1080: عرض الصفحة 2106 px (90%)، ميل السطر 232 px، و كيبانو 4 سطور و شوية.
 *
 * الصفحات كتتراص فوق بعضها ف لائحة مستمرة: ما كاينش pager، ما كاينش سحب بين صفحتين،
 * ما كاينش صفحة محضّرة قبل الوقت. التمرير حر فوق و تحت.
 */

/** نسبة علو الصفحة لعرضها، من الصفحة الأصلية: 1783 ÷ 1080. */
private const val PAGE_ASPECT = 1783f / 1080f

/** عرض الصفحة ف الأفقي: 90% من عرض الشاشة، كيما طلب المستخدم. */
private const val PAGE_WIDTH_FRAC = 0.90f

@Composable
internal fun LandscapeReader(
    pages: List<PageData>,
    surahs: List<SurahInfo>,
    pageMeta: List<PageMeta>,
    pal: Palette,
    startPage: Int,
    surahTitleNumbers: Map<String, Int>,
    onPageSelected: (Int) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current

    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val pageWidthPx = screenWidthPx * PAGE_WIDTH_FRAC
    val pageHeightPx = pageWidthPx * PAGE_ASPECT
    val pageWidth = with(density) { pageWidthPx.toDp() }
    val pageHeight = with(density) { pageHeightPx.toDp() }

    var barsVisible by remember { mutableStateOf(true) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (startPage - 1).coerceAtLeast(0))
    val currentPage = (listState.firstVisibleItemIndex + 1).coerceIn(1, pages.size)

    LaunchedEffect(currentPage) { onPageSelected(currentPage) }

    Box(
        Modifier
            .fillMaxSize()
            .background(pal.bg)
            // لمسة: الشرائط كتخبى و كترجع، بحال الوضع العمودي.
            .pointerInput(Unit) { detectTapGestures { barsVisible = !barsVisible } },
    ) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(pages.size) { i ->
                    val pd = pages[i]
                    AndroidView(
                        modifier = Modifier.width(pageWidth).height(pageHeight),
                        factory = { ctx ->
                            MushafPageView(ctx).also { v ->
                                // الصفحة كتربط ملي كتخلق، و كتربط مرة أخرى ملي كتاخد مقاسها:
                                // الرسم كيتحسب من المقاس، فبلا هاد الربط التاني أول إطار كيطلع ورق خالي.
                                v.addOnLayoutChangeListener { view, l, t, r, b, ol, ot, or_, ob ->
                                    if (r - l != or_ - ol || b - t != ob - ot) {
                                        bindPage(view as MushafPageView, pd, context, pal, surahs, surahTitleNumbers)
                                    }
                                }
                                bindPage(v, pd, context, pal, surahs, surahTitleNumbers)
                            }
                        },
                        update = { v -> bindPage(v, pd, context, pal, surahs, surahTitleNumbers) },
                    )
                }
            }
            if (barsVisible) {
                LandscapeBar(
                    surah = pageMeta.getOrNull(currentPage - 1)?.surahName.orEmpty(),
                    page = currentPage.toString(),
                    hizb = pageMeta.getOrNull(currentPage - 1)?.hizb?.toString().orEmpty(),
                    pal = pal,
                )
            }
        }
    }
}

/**
 * نفس الربط اللي كيديرو القارئ العمودي للصفحة: نفس الألوان، نفس زخارف السور، نفس خط
 * الأسماء، و نفس الصفحة. ما كاين حتى فرق ف الرسم — غير القياس اللي كيبدل.
 */
private fun bindPage(
    v: MushafPageView,
    pd: PageData,
    context: android.content.Context,
    pal: Palette,
    surahs: List<SurahInfo>,
    surahTitleNumbers: Map<String, Int>,
) {
    v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
    v.setSurahHeaders(headerLinesFor(pd, surahs), headerNamesFor(pd, surahs))
    v.setTitleNumbers(surahTitleNumbers)
    v.setMarkColor(pal.accent.copy(alpha = 0.34f).toArgb())
    v.clearMark()
    android.util.Log.i("LANDSCAPE", "bind page=${pd.number} w=${v.width} h=${v.height} lines=${pd.lines.size}")
    v.setPage(
        pd.number,
        pd.lines,
        pd.centeredLineIndices,
        MushafRepository.pageTypeface(context, pd.number),
        MushafRepository.basmalaTypeface(context, pd.number),
    )
}

/** الشريط السفلي: رقيق، نفس التقسيم (السورة، الصفحة، الحزب)، بلا أزرار. */
@Composable
private fun LandscapeBar(surah: String, page: String, hizb: String, pal: Palette) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(pal.bottomBar),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarCell(surah, "السورة", pal)
        BarCell(page, "الصفحة", pal)
        BarCell(hizb, "الحزب", pal)
    }
}

@Composable
private fun BarCell(value: String, label: String, pal: Palette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = pal.barMuted, fontSize = 10.sp)
        Box(Modifier.width(6.dp))
        Text(value, color = pal.ink, fontSize = 13.sp)
    }
}
