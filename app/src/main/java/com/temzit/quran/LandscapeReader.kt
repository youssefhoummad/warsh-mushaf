package com.temzit.quran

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.temzit.quran.oldui.Palette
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
    startOffsetPx: Int = 0,
    onOffsetSaved: (Int) -> Unit = {},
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
    // الدوزان الأوتوماتيكي ف الأفقي: النص كيزحف سطر بسطر، بلا حدود الصفحة.
    val autoScroll = rememberAutoScrollState()
    var stripRef by remember { mutableStateOf<LandscapeStripView?>(null) }
    // السورة اللي كتبان فوق الشاشة، ماشي غير السورة اللي كتبدا فيها الصفحة: الصفحة الأخيرة
    // فيها تلات سور (الإخلاص، الفلق، الناس)، و الاسم خاصو يتبدل مع الدوزان.
    // كل سورة كتاخد سطر زخرفة براسها (BANNER_OWN_ROW)، فكنحسبو رقم السطر ديال كل بداية.
    val surahRows: Map<Int, List<Pair<Int, String>>> = remember(pages, surahs) {
        pages.associate { pd ->
            val entries = headerEntries(pd, surahs)
            if (entries.isEmpty()) pd.number to emptyList<Pair<Int, String>>()
            else {
                val banners = entries.map { it.first }.toSet()
                val rowOf = HashMap<Int, Int>()
                var r = 0
                for (i in pd.lines.indices) {
                    if (MushafPageView.BANNER_OWN_ROW && i in banners) r++
                    rowOf[i] = r
                    r++
                }
                // سطر الزخرفة هو اللي قبل سطر البسملة (BANNER_OWN_ROW): الاسم كيتبدل ملي
                // توصل الزخرفة لفوق الشاشة، ماشي من بعد سطر كامل.
                pd.number to entries.map { (line, s) -> ((rowOf[line] ?: 1) - 1).coerceAtLeast(0) to s.name }
            }
        }
    }
    // خط اسم السورة ف الهامش = نفس خط الزخرفة ف الصفحة (surah-name.ttf).
    // كان كيتاخد غير من SurahNameFont.get() اللي كيتحمّل ف الخلفية: إلا ما كانش واجد ف
    // أول تركيب، كان كيبقى الخط العادي ديال التطبيق طول الجلسة، و هادا علاش ما كانش
    // كيبان بخط السور. دابا كيتحمّل من الـassets ف الحين إلا كان ناقص، و إلا ما لقيناهش
    // كيتاخد خط المصحف ديال الصفحة، ماشي خط الواجهة.
    val nameFamily = remember {
        val banner = SurahNameFont.get() ?: runCatching {
            android.graphics.Typeface.createFromAsset(context.assets, MushafPageView.SURAH_NAME_FONT)
        }.getOrNull()
        val tf = banner ?: runCatching { MushafRepository.pageTypeface(context, startPage) }.getOrNull()
        android.util.Log.d("MARGINNAME", "banner=" + (banner != null) + " page=" + startPage)
        tf?.let { runCatching { FontFamily(it) }.getOrNull() }
    }
    var topPage by remember { mutableIntStateOf(startPage.coerceIn(1, pages.size)) }
    var topRow by remember { mutableIntStateOf(0) }
    var atEnd by remember { mutableStateOf(false) }
    // الهوامش كيبانو و كيتخباو بلمسة على الصفحة، و الدوزان كيكمل.
    var controlsVisible by remember { mutableStateOf(true) }
    // آخر سورة بدات ف سطر فوق اللي كاينة فوق الشاشة؛ إلا ما كانتش، السورة اللي كتبدا فيها الصفحة.
    val shownName = remember(topPage, topRow, atEnd, surahRows, pageMeta) {
        // فوق الشاشة: آخر سورة بدات ف سطر فوق اللي كاينة. ف آخر المصحف (ما بقاتش بلاصة
        // للدوزان) السورة هي اللي كتبقى، حيت الزحف ما كيقدرش يوصل الزخرفة لفوق.
        val rows = surahRows[topPage].orEmpty()
        val pick = if (atEnd) rows.lastOrNull() else rows.lastOrNull { it.first <= topRow }
        pick?.second ?: pageMeta.getOrNull(topPage - 1)?.surahName.orEmpty()
    }
    LaunchedEffect(autoScroll.active, autoScroll.step) {
        android.util.Log.d("AUTOSCROLL", "evt=" + (if (autoScroll.active) "start" else "stop") +
            " step=" + autoScroll.step)
        if (!autoScroll.active) return@LaunchedEffect
        val speed = autoScroll.pxPerSecond()
        var last = 0L
        var logAt = 0L
        while (autoScroll.active) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1_000_000_000f
                    // الإصبع فوق الشاشة: الزحف كيتوقف حتال ما يتسنّد، و من بعد كيكمل من نفس الموضع.
                    if (!autoScroll.paused) {
                        val moved = stripRef?.scrollByPx(speed * dt) ?: true
                        if (!moved) autoScroll.stop()
                    }
                }
                last = now
                // تشخيص للـdebug: الفحص كيقرا الموضع من logcat و يتأكد بلي النص كيزحف فعلا.
                if (BuildConfig.DEBUG && now - logAt > 900_000_000L) {
                    logAt = now
                    android.util.Log.d("AUTOSCROLL", "off=" + (stripRef?.offsetPx() ?: -1) +
                        " step=" + autoScroll.step + " speed=" + speed +
                        " t=" + (now / 1_000_000L))
                }
            }
        }
    }

    LaunchedEffect(currentPage) { onPageSelected(currentPage) }

    Box(Modifier.fillMaxSize().background(pal.bg)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                LandscapeStripView(ctx).also { strip ->
                    stripRef = strip
                    // لمسة على الصفحة كتخبي/توري الهوامش، و الدوزان كيكمل. الإيقاف غير بزر
                    // الدوزان و آخر المصحف.
                    strip.onTap = { controlsVisible = !controlsVisible }
                    // الإصبع كيوقّف الزحف مؤقتا حتال ما يتسنّد، باش السحب ما يتخانقش مع الزحف.
                    strip.onUserMove = {
                        if (autoScroll.active && !autoScroll.paused) {
                            autoScroll.paused = true
                            android.util.Log.d("AUTOSCROLL", "evt=pause")
                        }
                    }
                    strip.onTouchEnd = {
                        if (autoScroll.paused) {
                            autoScroll.paused = false
                            android.util.Log.d("AUTOSCROLL", "evt=resume")
                        }
                    }
                    strip.onPageChanged = { p -> currentPage = p }
                    // الموضع فوق الشاشة (صفحة، سطر) باش اسم السورة يتبع اللي كيتقرا.
                    strip.onPosition = { p, row, end -> topPage = p; topRow = row; atEnd = end }
                    strip.onOffsetSaved = { px -> onOffsetSaved(px) }
                    strip.configure(
                        pageCount = pages.size,
                        pageWidthPx = pageWidthPx,
                        pageHeightPx = pageHeightPx,
                        startPage = currentPage,
                        startOffsetPx = startOffsetPx,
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
                    startOffsetPx = 0,
                ) { view, index ->
                    bindPage(view, pages[index], context, pal, surahs, surahTitleNumbers)
                }
            },
        )
        // هوامش الصفحة فوق الرسم: الاسم و الرقم ف اليمين، و سرعة الدوزان ف اليسار.
        ReaderMargins(
            surahName = shownName,
            pageNumber = currentPage,
            auto = autoScroll,
            showSpeed = true,
            visible = controlsVisible,
            nameFont = nameFamily,
            horizontal = true,
        )
    }
}

/**
 * حاضن التمرير: تلات صفحات (اللي قبل، اللي كاينة، اللي من بعد) كيتحركو مع السحب.
 * كل واحدة كتقاس بعرض 90% من الشاشة، و كتوضع ف موضعها من التمرير، و كتقص عند حدود الحاضن.
 * الصفحات اللي برا الشاشة كيبقاو مربوطين و مرسومين، فحد الصفحة ما كيبانش خاوي أبدا.
 */
internal class LandscapeStripView(context: Context) : ViewGroup(context) {

    private val slots = arrayOf(MushafPageView(context), MushafPageView(context), MushafPageView(context))
    /** الصفحة اللي مربوطة ف كل خانة (رقم الصفحة - 1)، ولا -1 إلا كانت خاوية. */
    private val slotPage = intArrayOf(-1, -1, -1)

    private var binder: ((MushafPageView, Int) -> Unit)? = null
    private var pageCount = 0
    private var pageWidth = 0
    private var pageHeight = 0
    private var current = 0
    private var offsetY = 0f

    var onPageChanged: ((Int) -> Unit)? = null
    /** (رقم الصفحة, رقم السطر فوق الشاشة): كيتنادى غير ملي كيتبدل واحد منهم. */
    var onPosition: ((Int, Int, Boolean) -> Unit)? = null
    private var lastPosPage = -1
    private var lastPosRow = -1
    private var lastPosEnd = false
    var onOffsetSaved: ((Int) -> Unit)? = null
    var onTap: (() -> Unit)? = null
    var onUserMove: (() -> Unit)? = null
    var onTouchEnd: (() -> Unit)? = null
    private var savedOffset = -1
    // الحفظ ف التفضيلات كان كيوقع مع كل إطار ديال الدوزان (60 مرة ف الثانية): كتابة على
    // الديسك ف كل إطار، و التطبيق كيتخنق. دابا كل 700 مللي ثانية، و فورا فاش كيتسنّد
    // الإصبع ولا كيتبدل الصفحة.
    private var lastSaveAt = 0L

    private val scroller = OverScroller(context)
    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            setOffset(offsetY + dy)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            // إشارة السرعة معكوسة: VelocityTracker كيعطي سرعة موجبة ملي الإصبع كيمشي لتحت،
            // و حنا كنزيدو ف التمرير ملي كيمشي لفوق. بلا القلب، السحبة لتحت كترجع للور.
            // بلا سقف على السرعة: نفس احتكاك OverScroller ديال أندرويد.
            scroller.fling(0, offsetY.toInt(), 0, (-vy).toInt(), 0, 0, 0, maxOffset())
            // بلا هاد النداء ما كيتطلبش رسم جديد، فـcomputeScroll ما كيتنادىش و القذف كيتوقف
            // دغيا فاش كيتفع الإصبع. بها كيبدا التباطؤ التدريجي ديال OverScroller.
            postInvalidateOnAnimation()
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
        startOffsetPx: Int = 0,
        binder: (MushafPageView, Int) -> Unit,
    ) {
        this.binder = binder
        val sizeChanged = this.pageCount != pageCount ||
            pageWidth != pageWidthPx.toInt() || pageHeight != pageHeightPx.toInt()
        this.pageCount = pageCount
        this.pageWidth = pageWidthPx.toInt()
        this.pageHeight = pageHeightPx.toInt()
        if (sizeChanged) {
            slotPage.fill(-1)
            if (startPage == null) offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        }
        if (startPage != null) {
            current = (startPage - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            // الموضع ف الصفحة كيتحفظ مع الدوران: نفس السطر ماشي غير نفس الصفحة.
            offsetY = current * pageHeight + startOffsetPx.coerceIn(0, (pageHeight - 1).coerceAtLeast(0)).toFloat()
            if (height > 0) offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        }
        ensureWindow()
        scrollTo(0, offsetY.toInt())
        reportPosition()
        requestLayout()
        invalidate()
    }

    private fun maxOffset(): Int = (pageCount * pageHeight - height).coerceAtLeast(0)

    private fun centreIndex(): Int {
        if (pageHeight <= 0) return 0
        val middle = offsetY + height / 2f
        return (middle / pageHeight).toInt().coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    /**
     * الخانات كتحافظ على صفحاتها: ملي كيتبدل وسط الشاشة، غير الخانة اللي خرجات من المدى
     * كتاخد الصفحة الجديدة. الجوج لخرين ما كيتبدلوش، فما كاين حتى وميض ف حد الصفحة.
     */
    private fun ensureWindow() {
        val b = binder ?: return
        val want = intArrayOf(current - 1, current, current + 1).filter { it in 0 until pageCount }
        // الخانات اللي صفحتها ما بقاتش مطلوبة كتبقى حرّة.
        val free = ArrayList<Int>()
        for (s in slots.indices) {
            if (slotPage[s] == -1 || slotPage[s] !in want) free.add(s)
        }
        for (index in want) {
            if (slotPage.contains(index)) continue
            if (free.isEmpty()) break
            val slot = free.removeAt(0)
            slotPage[slot] = index
            slots[slot].visibility = VISIBLE
            b(slots[slot], index)
        }
        for (s in slots.indices) {
            if (slotPage[s] == -1) slots[s].visibility = GONE
        }
    }

    /** الموضع الحالي بالبكسل (تشخيص الفحص ف الـdebug). */
    fun offsetPx(): Int = offsetY.toInt()

    /** الدوزان الأوتوماتيكي: كيزيد الموضع بشوية، و كيرجع false فاش كنوصلو لآخر المصحف. */
    fun scrollByPx(delta: Float): Boolean {
        val max = maxOffset().toFloat()
        if (offsetY >= max) return false
        setOffset(offsetY + delta)
        return offsetY < max
    }

    /** رقم السطر (0..14) اللي كاين فوق الشاشة، من الموضع ف الصفحة. الصفحة 15 سطر دايما. */
    private fun reportPosition() {
        if (pageHeight <= 0) return
        val page = (offsetY / pageHeight).toInt().coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val within = offsetY - page * pageHeight
        val row = (within / (pageHeight / 15f)).toInt().coerceIn(0, 14)
        // آخر المصحف: الصفحة ما كتزيدش تتحرك، و السورة اللي كيتقرا هي اللي كتبقى ف التالي.
        val atEnd = offsetY >= maxOffset().toFloat() - 1f
        if (page != lastPosPage || row != lastPosRow || atEnd != lastPosEnd) {
            lastPosPage = page
            lastPosRow = row
            lastPosEnd = atEnd
            onPosition?.invoke(page + 1, row, atEnd)
        }
    }

    private fun setOffset(px: Float) {
        val next = px.coerceIn(0f, maxOffset().toFloat())
        if (next == offsetY) return
        saveOffset()
        offsetY = next
        // scrollTo كيحرك الرسم بلا ما يعاود يقيس و لا يرتّب شي حاجة: التمرير ما كيلمسش الصفحات.
        scrollTo(0, offsetY.toInt())
        reportPosition()
        val c = centreIndex()
        if (c != current) {
            current = c
            saveOffset(true)
            onPageChanged?.invoke(current + 1)
            ensureWindow()
            requestLayout()
        }
    }

    /** الموضع داخل الصفحة، محفوظ باش الدوران يرجع لنفس السطر (الصفحة هي الأصل). */
    private fun saveOffset(force: Boolean = false) {
        if (pageHeight <= 0) return
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && now - lastSaveAt < 700) return
        val within = (offsetY - current * pageHeight).toInt().coerceIn(0, pageHeight - 1)
        if (within == savedOffset) return
        savedOffset = within
        lastSaveAt = now
        onOffsetSaved?.invoke(within)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        offsetY = offsetY.coerceIn(0f, maxOffset().toFloat())
        scrollTo(0, offsetY.toInt())
        val c = centreIndex()
        if (c != current) current = c
        ensureWindow()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            setOffset(scroller.currY.toFloat())
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            scroller.forceFinished(true)
            onUserMove?.invoke()
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            saveOffset(true)
            onTouchEnd?.invoke()
        }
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
            val index = slotPage[s]
            if (index < 0 || index >= pageCount) continue
            // البلاصة ف المحتوى الكامل؛ التمرير كيتدار بـscrollTo، فما كاينش ترتيب ف كل إطار.
            val y = index * pageHeight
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
