package ma.warsh.mushaf

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.warsh.mushaf.oldui.Ayah
import ma.warsh.mushaf.oldui.Palette
import java.io.File

/**
 * الوضع الأفقي: قراءة مستمرة، ميزة مستقلة ف ملفها.
 *
 * ما كتستعملش لا الـpager لا MushafPageView لا الهندسة ديال الصفحة (15 سطر). كتقرا نفس
 * النص من الحزمة (quran_text.json عبر MushafRepository.loadAyahs) و كترسمو بخط
 * UthmanicWarsh-v-3.0.ttf ف عمود عرضو 90% من عرض الشاشة، و كتمرّر مستمر.
 *
 * الوضع العمودي ما كيتلمسش: هاد الشاشة كتتنادى غير ملي تكون الشاشة أفقية، من نقطة وحدة
 * ف ComposeMushaf. كل شي هنا مستقل: الخط، التخطيط، الشريط السفلي، الحالة.
 */

/** عنصر ف التدفق: شريط سورة، بسملة، ولا آية. */
internal sealed interface FlowItem {
    val page: Int
    val surah: Int
    val surahName: String

    data class Banner(override val surah: Int, override val surahName: String, override val page: Int) : FlowItem
    data class Basmala(override val surah: Int, override val surahName: String, override val page: Int) : FlowItem
    data class Verse(
        override val surah: Int,
        override val surahName: String,
        override val page: Int,
        val hizb: Int,
        val number: Int,
        val text: String,
    ) : FlowItem
}

/** نفس البسملة اللي كترسمها الصفحات، كتبان هنا سطر مستقل فوق أول آية ف السورة. */
private const val BASMALA_TEXT = "بِسْمِ ࡴ۬للَّهِ ࡴ۬لرَّحْمَٰنِ ࡴ۬لرَّحِيمِ"

/** عمود النص: 90% من عرض الشاشة، كيما طلب المستخدم. */
private const val COLUMN_FRAC = 0.90f

/**
 * اختيار حجم الخط: كنقيس عرض الآيات بخط الحزمة، و كناخد الوسيط، و كنخلي الآية المعتادة
 * تعمّر 85% من العمود. النتيجة: غالب السطور طوال كياخدو عرض الشاشة (اللي طلب المستخدم)،
 * و الآية الطويلة كتلوّى على جوج ولا تلاتة ديال السطور، و ما كاينش شي كلمة مقطوعة.
 */
private const val LINE_FILL = 0.85f
private const val LINE_HEIGHT_FACTOR = 1.95f
private const val MIN_TEXT_PX = 34f
private const val MAX_TEXT_PX = 120f

@Composable
internal fun LandscapeReader(pal: Palette, startPage: Int, onPageSelected: (Int) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current

    // النص كيتقرا مرة واحدة ف الخلفية: 6214 آية. قبل ما يوصل، الشاشة كتبين خاوية بلون الورق.
    val ayahs by produceState<List<Ayah>?>(initialValue = null) {
        value = withContext(Dispatchers.Default) {
            if (MushafRepository.hasText(context)) MushafRepository.loadAyahs(context) else emptyList()
        }
    }
    val textFont = remember(context) {
        runCatching { FontFamily(Font(File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf"))) }.getOrNull()
    }
    val nameFont = remember(context) {
        runCatching {
            val f = File(context.cacheDir, "surah-name.ttf")
            if (!f.exists()) context.assets.open(MushafPageView.SURAH_NAME_FONT).use { input ->
                f.outputStream().use { out -> input.copyTo(out) }
            }
            FontFamily(Font(f))
        }.getOrNull()
    }
    val bannerBitmap = remember(context) {
        runCatching {
            context.assets.open(MushafPageView.SURAH_BANNER).use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    var barsVisible by remember { mutableStateOf(true) }

    val flow = remember(ayahs) { buildFlow(ayahs.orEmpty()) }
    val startIndex = remember(flow, startPage) {
        flow.indexOfFirst { it.page >= startPage }.let { if (it < 0) 0 else it }
    }
    val listState = rememberLazyListState()
    // النص كيوصل من بعد أول تركيبة، فحالة القائمة كتخلق قبلو. كنقفو على الصفحة اللي كان
    // فيها القارئ العمودي مرة وحدة، من بعد ما يتحمّل التدفق.
    var jumped by remember { mutableStateOf(false) }
    LaunchedEffect(flow.size, startIndex) {
        if (!jumped && flow.isNotEmpty()) {
            listState.scrollToItem(startIndex)
            jumped = true
        }
    }

    // الصفحة اللي فوق الشاشة: كتتبع الشريط السفلي، و كتتسجل باش الدوران للعمودي يرجع لنفس البلاصة.
    val current = flow.getOrNull(listState.firstVisibleItemIndex)
    LaunchedEffect(current?.page, jumped) {
        if (jumped) current?.page?.let { onPageSelected(it) }
    }

    // عرض العمود بالبكسل، و منو حجم الخط.
    val density = LocalDensity.current
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val columnPx = screenWidthPx * COLUMN_FRAC
    val textPx = remember(ayahs, columnPx, context) {
        chooseTextSize(context, ayahs.orEmpty(), columnPx)
    }
    val textSize = with(density) { textPx.toSp() }
    val lineHeight = with(density) { (textPx * LINE_HEIGHT_FACTOR).toSp() }

    Box(
        Modifier
            .fillMaxSize()
            .background(pal.bg)
            // لمسة على النص: الشرائط كتخبى و كترجع، بحال الوضع العمودي.
            .pointerInput(Unit) { detectTapGestures { barsVisible = !barsVisible } },
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (flow.isEmpty()) {
                    Text(
                        text = if (ayahs == null) "" else "حزمة النص غير مثبتة",
                        color = pal.muted,
                        fontSize = 15.sp,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = with(density) { (screenWidthPx * (1f - COLUMN_FRAC) / 2f).toDp() }),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(flow.size) { i ->
                            when (val item = flow[i]) {
                                is FlowItem.Banner -> SurahBannerRow(item, pal, nameFont, bannerBitmap, textPx, density)
                                is FlowItem.Basmala -> Text(
                                    text = BASMALA_TEXT,
                                    color = pal.ink,
                                    fontFamily = textFont,
                                    fontSize = textSize,
                                    lineHeight = lineHeight,
                                    textAlign = TextAlign.Center,
                                    style = TextStyle(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = with(density) { (textPx * 0.35f).toDp() }),
                                )
                                is FlowItem.Verse -> Text(
                                    text = item.text,
                                    color = pal.ink,
                                    fontFamily = textFont,
                                    fontSize = textSize,
                                    lineHeight = lineHeight,
                                    textAlign = TextAlign.Start,
                                    style = TextStyle(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
            if (barsVisible) {
                LandscapeBar(current, pal)
            }
        }
    }
}

/**
 * شريط السورة: نفس زخرفة الصفحات و نفس خط الأسماء. الزخرفة كتتمدّد على عمود النص كامل
 * (بحال الصفحة اللي كتمدّدها على عرضها)، و علو الشريط نسبة من سطر النص.
 */
@Composable
private fun SurahBannerRow(
    item: FlowItem.Banner,
    pal: Palette,
    nameFont: FontFamily?,
    banner: android.graphics.Bitmap?,
    textPx: Float,
    density: androidx.compose.ui.unit.Density,
) {
    val bandPx = textPx * 1.15f
    val bandHeight = with(density) { bandPx.toDp() }
    val nameSize = with(density) { (bandPx * 0.62f).toSp() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(bandHeight)
            .padding(vertical = with(density) { (textPx * 0.30f).toDp() }),
        contentAlignment = Alignment.Center,
    ) {
        if (banner != null) {
            Image(
                bitmap = banner.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = MushafPageView.nameFontText(item.surahName),
            color = pal.ornamentText,
            fontFamily = nameFont,
            fontSize = nameSize,
            textAlign = TextAlign.Center,
            style = TextStyle(textDirection = TextDirection.Rtl),
        )
    }
}

/** الشريط السفلي: نفس التقسيم ديال العمودي (السورة، الصفحة، الحزب) بلا أزرار. */
@Composable
private fun LandscapeBar(item: FlowItem?, pal: Palette) {
    val surah = item?.surahName.orEmpty()
    val page = item?.page?.toString().orEmpty()
    val hizb = (item as? FlowItem.Verse)?.hizb?.toString().orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .background(pal.bottomBar)
            .padding(vertical = 4.dp),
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = pal.ink, fontSize = 14.sp)
        Text(label, color = pal.barMuted, fontSize = 10.sp)
    }
}

/** ترتيب التدفق: شريط السورة، البسملة، و من بعد الآيات. */
internal fun buildFlow(ayahs: List<Ayah>): List<FlowItem> {
    val out = ArrayList<FlowItem>(ayahs.size + 240)
    var lastSurah = -1
    for (a in ayahs) {
        if (a.surah != lastSurah) {
            lastSurah = a.surah
            out.add(FlowItem.Banner(a.surah, a.surahName, a.page))
            // الفاتحة: البسملة هي الآية رقم 0 عندها، فكتجي من النص نفسو.
            // التوبة ما عندهاش بسملة.
            if (a.surah != 1 && a.surah != 9) {
                out.add(FlowItem.Basmala(a.surah, a.surahName, a.page))
            }
        }
        if (a.surah == 1 && a.number == 0) {
            out.add(FlowItem.Basmala(a.surah, a.surahName, a.page))
        } else {
            out.add(FlowItem.Verse(a.surah, a.surahName, a.page, a.hizb, a.number, a.text))
        }
    }
    return out
}

/**
 * حجم الخط: كتقيس عرض الآيات بخط الحزمة على حجم مرجعي، كتاخد الوسيط، و كتختار
 * الحجم اللي كيخلي هاد المستوى يعمّر العمود. الحدود كتمنع الحجم من يطلع صغير بزاف ولا
 * كبير بزاف على شاشة غير معتادة.
 */
internal fun chooseTextSize(context: android.content.Context, ayahs: List<Ayah>, columnPx: Float): Float {
    if (ayahs.isEmpty() || columnPx <= 0f) return 56f
    val tf = runCatching {
        Typeface.createFromFile(File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf"))
    }.getOrNull() ?: return 56f
    val paint = Paint().apply {
        typeface = tf
        textSize = 100f
        isAntiAlias = true
    }
    val widths = ayahs.asSequence()
        .filter { it.number > 0 && it.text.length > 20 }
        .map { paint.measureText(it.text) / 100f }
        .sorted()
        .toList()
    if (widths.isEmpty()) return 56f
    val median = widths[widths.size / 2]
    if (median <= 0f) return 56f
    return (columnPx * LINE_FILL / median).coerceIn(MIN_TEXT_PX, MAX_TEXT_PX)
}
