package ma.warsh.mushaf

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.OverScroller
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ma.warsh.mushaf.oldui.Palette
import kotlin.math.abs

/**
 * الوضع الأفقي: قراءة مستمرة بالصفحة نفسها، ف ملف مستقل.
 *
 * ما كاينش شي رسم جديد هنا. كل صفحة كترسم بـ MushafPageView، بنفس الخط، بنفس السطور، بنفس
 * تقسيم الصفحات، بنفس الزخرفة. الفرق الوحيد هو القياس: الصفحة كتقاس بعرض 90% من عرض الشاشة،
 * فكل شي داخلها كيكبر معاها بنسبة، حيت الرسم كامل كيتحسب من عرض الصفحة.
 *
 * الجيران: الصفحة اللي فوق و الصفحة اللي تحت موجودين و مربوطين و مرسومين **قبل** ما يوصل
 * ليهم السحب. الحاضن (LandscapeStripView) فيه تلات صفحات دايما: اللي قبل، اللي كاينة، و اللي
 * من بعد. هكذا حد الصفحة كيبان كيما خاصو: آخر سطور صفحة و أول سطور اللي بعدها فنفس الشاشة.
 *
 * ما كاينش LazyColumn: هي كانت كتخلق الصفحة فاش كتوصل الشاشة، فتبان خاوية أول إطار.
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

    var barsVisible by remember { mutableStateOf(true) }
    var currentPage by remember { mutableIntStateOf(startPage.coerceIn(1, pages.size)) }

    LaunchedEffect(currentPage) { onPageSelected(currentPage) }

    Box(Modifier.fillMaxSize().background(pal.bg)) {
        Column(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    LandscapeStripView(ctx).also { strip ->
                        strip.onTap = { barsVisible = !barsVisible }
                        strip.onPageChanged = { p -> currentPage = p }
                        strip.configure(
                            pageCount = pages.size,
                            pageWidthPx = pageWidthPx,
                            pageHeightPx = pageHeightPx,
                            startPage = currentPage,
                        ) { view, index ->
                            bindPage(view, pages[index], context, pal, surahs, surahTitleNumbers)
                        }
                    }
                },
                update = { strip ->
                    strip.configure(
                        pageCount = pages.size,
                        pageWidthPx = pageWidthPx,
                        pageHeightPx = pageHeightPx,
                        startPage = null,
                    ) { view, index ->
                        bindPage(view, pages[index], context, pal, surahs, surahTitleNumbers)
                    }
                },
            )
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
 * حاضن التمرير: تلات صفحات (اللي قبل، اللي كاينة، اللي من بعد) كيتحركو مع السحب.
 * كل واحدة كتقاس بعرض 90% من الشاشة، و كتوضع ف موضعها من التمرير، و كتقص عند حدود الحاضن.
 * الصفحات اللي برا الشاشة كيبقاو مربوطين و مرسومين، فحد الصفحة ما كيبانش خاوي أبدا.
 */
internal class LandscapeStripView(context: Context) : ViewGroup(context) {

    private val slots = arrayOf(MushafPageView(context), MushafPageView(context), MushafPageView(context))
    private val boundIndex = intArrayOf(-1, -1, -1)

    private var binder: ((MushafPageView, Int) -> Unit)? = null
    private var pageCount = 0
    private var pageWidth = 0
    private var pageHeight = 0
    private var current = 0
    private var offsetY = 0f

    var onPageChanged: ((Int) -> Unit)? = null
    var onTap: (() -> Unit)? = null

    private val scroller = OverScroller(context)
    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            scrollBy(dy)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            // إشارة السرعة معكوسة: VelocityTracker كيعطي سرعة موجبة ملي الإصبع كيمشي لتحت،
            // و حنا كنزيدو ف التمرير ملي كيمشي لفوق. بلا القلب، السحبة لتحت كترجع للور.
            scroller.fling(0, offsetY.toInt(), 0, (-vy).toInt(), 0, 0, 0, maxOffset())
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTap?.invoke()
            return true
        }
    })

    init {
        clipChildren = true
        clipToPadding = true
        slots.forEach { addView(it) }
    }

    fun configure(
        pageCount: Int,
        pageWidthPx: Float,
        pageHeightPx: Float,
        startPage: Int?,
        binder: (MushafPageView, Int) -> Unit,
    ) {
        this.binder = binder
        val sizeChanged = this.pageCount != pageCount ||
            pageWidth != pageWidthPx.toInt() || pageHeight != pageHeightPx.toInt()
        this.pageCount = pageCount
        this.pageWidth = pageWidthPx.toInt()
        this.pageHeight = pageHeightPx.toInt()
        if (sizeChanged) {
            boundIndex.fill(-1)
            offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        }
        if (startPage != null) {
            current = (startPage - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            // قبل ما يتقاس الحاضن ما كاينش مدى، فما كنقصّوش التمرير هنا.
            offsetY = (current * pageHeight).toFloat()
        }
        if (height > 0) offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        bindSlots()
        requestLayout()
        invalidate()
    }

    private fun maxOffset(): Int =
        (pageCount * pageHeight - height).coerceAtLeast(0)

    /** الصفحة اللي ف وسط الشاشة هي اللي كتحكم ف التلاتة اللي محضّرين. */
    private fun centreIndex(): Int {
        if (pageHeight <= 0) return 0
        val middle = offsetY + height / 2f
        return (middle / pageHeight).toInt().coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    private fun bindSlots() {
        val b = binder ?: return
        for (s in slots.indices) {
            val index = current + (s - 1)
            if (index in 0 until pageCount) {
                slots[s].visibility = VISIBLE
                if (boundIndex[s] != index) {
                    boundIndex[s] = index
                    b(slots[s], index)
                }
            } else {
                slots[s].visibility = GONE
                boundIndex[s] = -1
            }
        }
    }

    private fun scrollBy(dy: Float) {
        val next = (offsetY + dy).coerceIn(0f, maxOffset().toFloat())
        if (next == offsetY) return
        offsetY = next
        val c = centreIndex()
        if (c != current) {
            current = c
            onPageChanged?.invoke(current + 1)
            bindSlots()
        }
        requestLayout()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        val c = centreIndex()
        if (c != current) current = c
        bindSlots()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollBy(scroller.currY - offsetY)
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) scroller.forceFinished(true)
        detector.onTouchEvent(event)
        return true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        if (pageWidth > 0 && pageHeight > 0) {
            val ew = MeasureSpec.makeMeasureSpec(pageWidth, MeasureSpec.EXACTLY)
            val eh = MeasureSpec.makeMeasureSpec(pageHeight, MeasureSpec.EXACTLY)
            slots.forEach { it.measure(ew, eh) }
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val x = ((w - pageWidth) / 2).coerceAtLeast(0)
        for (s in slots.indices) {
            val index = current + (s - 1)
            if (index !in 0 until pageCount) continue
            val y = (index * pageHeight - offsetY).toInt()
            slots[s].layout(x, y, x + pageWidth, y + pageHeight)
        }
    }
}

/**
 * نفس الربط اللي كيديرو القارئ العمودي للصفحة: نفس الألوان، نفس زخارف السور، نفس خط الأسماء،
 * و نفس الصفحة. ما كاين حتى فرق ف الرسم — غير القياس اللي كيبدل.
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
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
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
