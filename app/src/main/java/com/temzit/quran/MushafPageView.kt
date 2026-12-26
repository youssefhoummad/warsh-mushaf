package com.temzit.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * رسم صفحة من مصحف ورش بخط الصفحة الخاص بها (خطوط وحي).
 * الأسطر تأتي من pages.json معكوسة أصلا (ترتيب بصري من اليمين إلى اليسار)
 * لذلك ترسم مباشرة بـ drawText مع محاذاة إلى اليمين.
 */
class MushafPageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // اللونان الافتراضيان هما نفس لوني المشروع الأصلي (FDFBF7 / 2E2A24). setColors كيبدلهما مع المظهر
    // (فاتح/داكن) بلا ما يمس أي حاجة ف الرسم: نفس الأسطر، نفس القياسات، نفس الخط.
    private var bgColor = Color.parseColor("#FFFDFBF7")
    private var inkColor = Color.parseColor("#FF2E2A24")
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkColor
        textAlign = Paint.Align.RIGHT
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkColor
        textAlign = Paint.Align.CENTER
    }
    // تظليل آية: الأسطر و الـ glyph اللي كتحتلهم. كيترسم تحت الحروف، و الأسطر نفسها ما كتبدلش:
    // نفس المواضع، نفس الحجم، نفس الخط. ملي ما كاينش تظليل ما كيترسم والو.
    private var mark: IntArray? = null
    private var markColor: Int = Color.argb(46, 140, 110, 40)
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun setMarkColor(color: Int) {
        if (markColor != color) { markColor = color; invalidate() }
    }

    /** (السطر الأول، الـ glyph الأول، السطر الأخير، الـ glyph الأخير). */
    fun setMark(line0: Int, glyph0: Int, line1: Int, glyph1: Int) {
        mark = intArrayOf(line0, glyph0, line1, glyph1)
        invalidate()
    }

    fun clearMark() {
        if (mark != null) { mark = null; invalidate() }
    }

    // زخرفة عنوان السورة: صورة من عنده (كما هي، بلا إعادة رسم و بلا تبديل لون)، كتترسم غير فـ الهامش
    // الفوقاني ديال الصفحة اللي كتبدا فيها السورة. الأسطر و القياسات و الخط ما كيتحركش والو.
    private var headerLines: IntArray = IntArray(0)
    private var headerNames: Array<String> = emptyArray()
    // اسم السورة (كما كيرسمه الخط) → رقمها، باش نرسمو الرقم اللي الخط كيطلبُ.
    private var titleNumbers: Map<String, Int> = emptyMap()
    private var banner: android.graphics.Bitmap? = null
    private var bannerField: Int = 0
    // نسخة من الزخرفة بلا الحقل الفاتح (شفاف)، للوضع الداكن: الذهب كيبقى كما هو و كيتحط
    // مباشرة على خلفية الصفحة، بلا ما يبقى مستطيل فاتح حدا صفحة غامقة.
    private var bannerKeyed: Bitmap? = null
    private var bannerInk: Int = 0xFF2A2118.toInt()
    private val bannerPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    /**
     * الزخرفة كتتحمل مع أول إنشاء للصفحة، ماشي ملي كيوصل اسم السورة: باش الصفحة ما ترسمش
     * حتى إطار بلا زخرفة و من بعد تبان الزخرفة "مقحمة" فوق المتن.
     */
    init {
        ensureBanner()
    }

    private fun ensureBanner() {
        if (banner != null) return
        val b = runCatching {
            context.assets.open(SURAH_BANNER).use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return
        banner = b
        val px = b.getPixel(2, b.height / 2)
        bannerField = android.graphics.Color.argb(255, android.graphics.Color.red(px),
            android.graphics.Color.green(px), android.graphics.Color.blue(px))
        var darkest = 0xFF2A2118.toInt()
        var best = Int.MAX_VALUE
        var x = b.width / 2
        while (x < b.width) {
            var y = 0
            while (y < b.height) {
                val c = b.getPixel(x, y)
                val lum = android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)
                if (lum < best) { best = lum; darkest = c }
                y += 3
            }
            x += 3
        }
        bannerInk = android.graphics.Color.argb(255, android.graphics.Color.red(darkest),
            android.graphics.Color.green(darkest), android.graphics.Color.blue(darkest))
    }

    // خط أسماء السور اللي عطاه المستعمل (Elgharib QCF4 Warsh SName)، من assets. إلا ما تحملش، كيبقى الخط العادي.
    private var nameTypeface: Typeface? = null
    private fun surahNameTypeface(): Typeface {
        nameTypeface?.let { return it }
        val tf = runCatching {
            Typeface.createFromAsset(context.assets, SURAH_NAME_FONT)
        }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
        nameTypeface = tf
        return tf
    }

    /**
     * الاسم كيفما كيرسمه خط أسماء السور. هاد الخط عندو رسمة مزخرفة لكل اسم، و لكن كيطلب
     * الإملاء القياسي (أ / ى / إنْـ). خمسة أسماء ف بيانات المصحف مكتوبين بشكل آخر،
     * فبلا هاد التصحيح كيطلعو عاديين بلا زخرفة: سبإ، الشوري، النبإ، الانفطار، الانشقاق.
     */
    private fun bannerName(n: String): String = nameFontText(n)

    /** الاسم بلا حركات: الخط اللي عطانا المستعمل ما فيهش الحركات، و هو كيرسمها ف تصميمو. */
    private fun bareName(n: String): String = stripMarks(n)

    /**
     * بدايات السور ف هاد الصفحة: رقم السطر (سطر البسملة) و اسم السورة، بالترتيب.
     */
    fun setTitleNumbers(map: Map<String, Int>) {
        if (titleNumbers == map) return
        titleNumbers = map
        invalidate()
    }

    fun setSurahHeaders(lines: IntArray, names: Array<String>) {
        if (headerLines.contentEquals(lines) && headerNames.contentEquals(names)) return
        headerLines = lines
        headerNames = names
        if (names.isNotEmpty()) ensureBanner()
        rebuildRows()
        invalidate()
    }

    // نموذج سطور الصفحة: كيتبنى مرة واحدة ملي كتتعطى الصفحة أو بدايات السور، و الرسم كيدور عليه.
    private var rowKind: IntArray = IntArray(0)
    private var rowLine: IntArray = IntArray(0)
    private var rowLabel: Array<String> = emptyArray()

    /**
     * سطور الصفحة كيفما هي ف الملف: التطبيق ما كيعرفش لا السور لا بداياتها. السطر اللي كيبدا
     * بـ TITLE_MARK هو سطر عنوان سورة، و اللي بعدو الاسم كيفما هو مكتوب ف بيانات الصفحة.
     */
    private fun rebuildRows() {
        val kinds = ArrayList<Int>()
        val lineIdx = ArrayList<Int>()
        val labels = ArrayList<String>()
        for (i in lines.indices) {
            val ln = lines[i]
            if (ln.startsWith(TITLE_MARK)) {
                kinds.add(ROW_TITLE); lineIdx.add(-1); labels.add(ln.substring(TITLE_MARK.length))
                continue
            }
            kinds.add(if (ln == BASMALA) ROW_BASMALA else ROW_TEXT)
            lineIdx.add(i); labels.add("")
        }
        rowKind = kinds.toIntArray()
        rowLine = lineIdx.toIntArray()
        rowLabel = labels.toTypedArray()
    }

    private var pageNumber: Int = 0
    private var lines: List<String> = emptyList()
    private var centeredLineIndices: Set<Int> = emptySet()
    private var pageTypeface: Typeface? = null
    private var basmalaTypeface: Typeface? = null

    /** صفحة داكنة: خلفية غامقة، فالشريط كياخد لون الصفحة ماشي الحقل الفاتح ديال الصورة. */
    private var darkPage = false

    fun setColors(background: Int, ink: Int) {
        val lum = 0.299f * android.graphics.Color.red(background) +
            0.587f * android.graphics.Color.green(background) +
            0.114f * android.graphics.Color.blue(background)
        darkPage = lum < 128f
        if (bgColor != background) bgColor = background
        if (inkColor != ink) {
            inkColor = ink
            textPaint.color = ink
            centerPaint.color = ink
        }
        invalidate()
    }

    fun setPage(page: Int, lines: List<String>, centeredLineIndices: Set<Int>, pageTf: Typeface, bsmlTf: Typeface) {
        this.pageNumber = page
        this.lines = lines
        this.centeredLineIndices = centeredLineIndices
        this.pageTypeface = pageTf
        this.basmalaTypeface = bsmlTf
        rebuildRows()
        invalidate()
    }

    /**
     * الزخرفة للوضع الداكن: الحقل المسطح (الكريمي 200,190,155 و الفاتح 239,239,239) كيتبدل
     * بلون خلفية الصفحة، و الذهب و الوردات و الدوائر الفاتحة كيبقاو بألوانهم. ما كنقلبوش
     * و ما كنبدلوش لون الذهب؛ كنبدلو غير الحقل.
     */
    private var artBg: Int = 0
    private var bannerDark: Bitmap? = null

    private fun darkArt(src: Bitmap, bg: Int): Bitmap {
        bannerDark?.let { if (artBg == bg && it.width == src.width && it.height == src.height) return it }
        val wpx = src.width
        val hpx = src.height
        val px = IntArray(wpx * hpx)
        src.getPixels(px, 0, wpx, 0, 0, wpx, hpx)
        val br = android.graphics.Color.red(bg)
        val bgc = android.graphics.Color.green(bg)
        val bb = android.graphics.Color.blue(bg)
        val split = (wpx * BANNER_PANEL_SRC).toInt()
        for (y in 0 until hpx) {
            for (x in split until wpx) {
                val i = y * wpx + x
                val c = px[i]
                val r = android.graphics.Color.red(c)
                val g = android.graphics.Color.green(c)
                val b = android.graphics.Color.blue(c)
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                // الحقل: فاتح و فيه صفرة (الكريمي)، أو الرمادي الفاتح الموحد.
                val cream = lum >= 150f && (r - b) >= 25
                val pale = kotlin.math.abs(r - 239) <= 6 && kotlin.math.abs(g - 239) <= 6 && kotlin.math.abs(b - 239) <= 6
                if (cream || pale) px[i] = (0xFF shl 24) or (br shl 16) or (bgc shl 8) or bb
            }
        }
        val out = Bitmap.createBitmap(wpx, hpx, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, wpx, 0, 0, wpx, hpx)
        bannerDark = out
        artBg = bg
        return out
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(bgColor)

        if (pageNumber == 0 || pageTypeface == null || lines.isEmpty()) return

        val mx = w * 0.05f
        val maxW = w - 2f * mx
        // مساحة الأسطر: كانت 88% من ارتفاع الصفحة (هامش 5.5% فوق و 6.5% تحت)، زادت 5% ف 1.37
        // (تباعد أوسع شوية) والهوامش تقاسمو بنفس النسبة: 3.5% فوق و 4.1% تحت.
        val top = h * 0.035f
        val bottom = h * 0.959f
        val n = max(lines.size, 1)

        // الصفحتان 1 و 2 وحدهما: خط أصغر من المعياري، بلا تمديد أفقي، السطر ف الوسط،
        // وبسملة كاملة. باقي الصفحات ما تبدلش فيها والو.
        val narrowPage = pageNumber == 1 || pageNumber == 2

        // حجم الخط: واحد لكل المصحف، محسوب على عدد الأسطر المعتاد (15) ماشي على عدد أسطر
        // الصفحة. الصفحات اللي فيها أسطر قليلة (1 و 2، سبعة أسطر) كان الخط فيها كبير بزاف.
        val REF_ROWS = 15f
        val baseSize = (bottom - top) / REF_ROWS * 0.95f

        // التباعد بين الأسطر: صفحات المصحف الممتلئة كتقسم مساحة الصفحة على عدد أسطرها.
        // الصفحتان 1 و 2 كياخدو تباعد الكتاب (15 سطر) والكتلة ديالهم كتوسط ف الصفحة،
        // فما بقاتش الفراغات الكبار بين السطور.
        // تجربة: كل زخرفة سورة كتاخد سطر براسها قبل البسملة، باش تجي فاسحة كما ف المرجعية.
        // عدد الأسطر و النص ما كيتبدلوش؛ اللي كيتبدل هو التباعد ف الصفحات اللي فيها بداية سورة.
        val bannerAt = if (BANNER_OWN_ROW) headerLines.filter { it in lines.indices }.toSet() else emptySet<Int>()
        val totalRows = n + bannerAt.size
        val rowOf = IntArray(lines.size)
        run {
            var r = 0
            for (i in lines.indices) {
                if (i in bannerAt) { rowOf[i] = r; r++ }   // سطر الزخرفة
                rowOf[i] = r; r++                          // سطر البسملة/الآية
            }
        }
        // التباعد: علو مساحة الصفحة مقسوم على 15، فكل صفحة نفس السطر. كيتبع علو الشاشة
        // (ماشي العرض)، و الكتلة كتعمر مساحة الصفحة كاملة من فوق لتحت.
        val rowH = h / REF_ROWS
        val blockH = REF_ROWS * rowH
        val blockTop = (h - blockH) / 2f

        // سقف الحجم: الخط المعياري ديال الكتاب، هو الحجم اللي كيعمر فيه أطول سطر ف الصفحات
        // الممتلئة العرض كامل (BOOK_LINE_EM). بلا هاد السقف كل صفحة كتصغر الخط حتى يدخل
        // أطول سطر ديالها، فالصفحات الخفيفة كتاخد الحجم الكبير ديال السقف.
        val standardSize = min(baseSize, maxW / BOOK_LINE_EM)

        // 90% من الحجم المعياري ف الصفحتين 1 و 2 (كانت 85% ف 1.35-1.37)
        val pageSize = if (narrowPage) standardSize * NARROW_SCALE else standardSize

        // حجم الخط: أكبر حجم تجي فيه أطول سطر داخل العرض المتاح، ولكن ما كيتعداش السقف
        textPaint.typeface = pageTypeface
        var size = pageSize
        textPaint.textSize = size
        var guard = 0
        while (guard < 300) {
            var fits = true
            for (ln in lines) {
                if (ln != BASMALA && textPaint.measureText(ln) > maxW) {
                    fits = false
                    break
                }
            }
            if (fits) break
            size *= 0.97f
            textPaint.textSize = size
            guard++
        }

        // الصفحة كتترسم من نموذج سطور واحد: كل سطر عندو نوعو (نص / بسملة / عنوان سورة)،
        // و الدورة وحدة كترسم كلشي ف نفس المرور. عنوان السورة ماشي حاجة كتزاد فوق المتن من بعد:
        // هو سطر من سطور الصفحة، بحال أي سطر آخر.
        val bmp = banner
        // فالوضع الداكن الحقل الأوسط كياخد لون الصفحة (ماشي الفاتح ديال الصورة)، و الاسم
        // كياخد حبر الصفحة. الزخرفة الذهبية ف الطرفين كتبقى كما هي، بلا قلب و بلا تبديل لون.
        val bandPaint = Paint().apply { color = if (darkPage) bgColor else bannerField }
        for (r in rowKind.indices) {
            val cy = blockTop + r * rowH + rowH / 2f
            if (rowKind[r] == ROW_TITLE) {
                if (bmp == null) continue
                // سطر الزخرفة هو اللي قبل سطر البسملة
                val bandH = rowH * BAND_ROW_RATIO
                val bandCy = cy
                if (bandH < h * 0.016f) continue
                val bandTop = bandCy - bandH / 2f
                // الهندسة من الصورة المرجعية: الشريط كيعمر عرض النص كامل، الزخرفتين ف الطرفين
                // كل واحدة 25% من العرض، و الحقل الفاتح ف الوسط 50%، و الاسم كيتوسط فيه.
                val bandLeft = w * BAND_INSET_FRAC
                val bandRight = w - w * BAND_INSET_FRAC
                val bandW = bandRight - bandLeft
                val endW = bandW * BAND_END_FRAC
                val panelW = bandW - 2f * endW
                val panelLeft = bandLeft + endW
                val panelRight = bandRight - endW
                canvas.drawRect(bandLeft, bandTop, bandRight, bandTop + bandH, bandPaint)
                // الحقل الفاتح: الجزء الأملس من الزخرفة، ممدود على 50% من العرض.
                val art = if (darkPage) darkArt(bmp, bgColor) else bmp
                val split = (bmp.width * BANNER_PANEL_SRC).toInt()
                val panelSrc = android.graphics.Rect(0, 0, split, bmp.height)
                val ornSrc = android.graphics.Rect(split, 0, bmp.width, bmp.height)
                // فالنور: الحقل الفاتح من الصورة. فالداكن: ما كنرسمهش، باش يبقى لون الصفحة.
                if (!darkPage) {
                    canvas.drawBitmap(bmp, panelSrc, android.graphics.RectF(panelLeft, bandTop, panelRight, bandTop + bandH), bannerPaint)
                }
                // الطرف الأيمن: الزخرفة كما هي. الطرف الأيسر: نفسها معكوسة (مرآة).
                canvas.drawBitmap(art, ornSrc, android.graphics.RectF(bandRight - endW, bandTop, bandRight, bandTop + bandH), bannerPaint)
                canvas.save()
                canvas.translate(bandLeft + endW, 0f)
                canvas.scale(-1f, 1f)
                canvas.drawBitmap(art, ornSrc, android.graphics.RectF(0f, bandTop, endW, bandTop + bandH), bannerPaint)
                canvas.restore()
                namePaint.color = if (darkPage) inkColor else bannerInk
                namePaint.typeface = surahNameTypeface()
                // الخط ديال أسماء السور كيرسم «سُورَةُ» براسو قبل الاسم، فكنمررو غير الاسم.
                // الخط كيطلب رقم السورة (ثلاثة أرقام هندية) ماشي إملاء الاسم؛ هكذا كل
                // الـ114 كيطلعو مزخرفين، و منها آل عمران اللي كانت كترجع للخط العادي.
                // الاسم كما هو مكتوب ف بيانات الصفحة: خط الأسماء كيرسمه مزخرف و كيزيد
                // «سُّورَةُ» براسو. (الرقم ما خدامش: أندرويد كيشكّل الأرقام كـ Common script
                // ف قاعدة ligature ديال الخط ما كتتطبّقش، و كتبان غير ٠٠٣.)
                // الاسم كيدوز من نفس الخريطة ديال خط الأسماء (nameFontText): هي اللي كتعطي
                // المفتاح اللي كيشعل الرسمة المزخرفة. آل عمران هي الوحيدة اللي فيها فراغ،
                // و إملاؤها ما كيشعلش الـligature، فالمفتاح ديالها «3» (بحال اللائحة و الزخرفة).
                val label = nameFontText(rowLabel[r])
                // الاسم كيتصغّر حتى يدخل ف الحقل الفاتح كامل، بهامش 2dp من كل جهة.
                // الهامش 2 بكسل ف صفحة عرضها 576، نسبة من عرض الصفحة: كيكبر مع الشاشة
                // بحال باقي الهندسة، ماشي 2dp ثابتة.
                val pad = w * PAD_RATIO
                val maxNameW = panelW - 2f * pad
                val maxNameH = bandH - 2f * pad
                // حجم الاسم نسبة من عرض الصفحة، ماشي من علو السطر: 37.2 بكسل ف عرض 576
                // = 6.46% من العرض. الشريط وحدو كيبقى نسبة من السطر.
                var nameSize = w * NAME_WIDTH_RATIO
                val tb = android.graphics.Rect()
                namePaint.textSize = nameSize
                namePaint.getTextBounds(label, 0, label.length, tb)
                var guard = 0
                while ((tb.width() > maxNameW || tb.height() > maxNameH) && nameSize > bandH * 0.20f && guard < 40) {
                    nameSize *= 0.96f
                    namePaint.textSize = nameSize
                    namePaint.getTextBounds(label, 0, label.length, tb)
                    guard++
                }
                // التوسيط على علو الحروف المرسومة بالضبط، باش الاسم ما يمسش حافة الحقل.
                val ty = bandTop + bandH / 2f - tb.exactCenterY()
                canvas.drawText(label, w / 2f, ty, namePaint)
                continue
            }
            val i = rowLine[r]
            if (i < 0 || i >= lines.size) continue
            val ln = lines[i]
            // التظليل: مستطيل خفيف على الأسطر اللي كتحتلهم الآية، قبل الحروف، بلا ما يتبدل أي شيء آخر.
            val m = mark
            if (m != null && i in m[0]..m[2] && ln != BASMALA) {
                val k0 = if (i == m[0]) m[1] else 0
                val k1 = if (i == m[2]) m[3] else ln.length
                if (k1 > k0 && k0 >= 0 && k1 <= ln.length) {
                    val p0 = textPaint
                    p0.typeface = pageTypeface
                    p0.textSize = size
                    val centred = narrowPage || i in centeredLineIndices ||
                        p0.measureText(ln) < maxW * SHORT_LINE_RATIO
                    val p = if (centred) centerPaint else textPaint
                    p.typeface = pageTypeface
                    p.textSize = size
                    val full = p.measureText(ln)
                    val stretch = if (centred || full <= 0f) 1f else maxW / full
                    val rightX = if (centred) w / 2f + full * 0.5f else w - mx
                    val x1 = rightX - p.measureText(ln.substring(0, k1)) * stretch
                    val x0 = rightX - p.measureText(ln.substring(0, k0)) * stretch
                    markPaint.color = markColor
                    val top = cy - rowH * 0.40f
                    val bottom = top + rowH * 0.80f
                    canvas.drawRoundRect(min(x0, x1), top, max(x0, x1), bottom, rowH * 0.16f, rowH * 0.16f, markPaint)
                }
            }
            if (ln == BASMALA) {
                centerPaint.typeface = basmalaTypeface
                // حبر البسملة 0.70 من السطر: الحجم = 0.70 × السطر ÷ معامل الحبر (1.39).
                var bs = rowH * BASMALA_INK_RATIO / BASMALA_INK_FACTOR
                centerPaint.textSize = bs
                var g2 = 0
                while (centerPaint.measureText(BASMALA_GLYPH) > maxW * 0.92f && g2 < 200) {
                    bs *= 0.96f
                    centerPaint.textSize = bs
                    g2++
                }
                canvas.drawText(BASMALA_GLYPH, w / 2f, cy + bs * 0.30f, centerPaint)
            } else {
                val baseline = cy + size * 0.32f
                if (narrowPage || i in centeredLineIndices) {
                    centerPaint.typeface = pageTypeface
                    centerPaint.textSize = size
                    centerPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ln, w / 2f, baseline, centerPaint)
                } else {
                    val lineWidth = textPaint.measureText(ln)
                    if (lineWidth > 0f) {
                        if (lineWidth < maxW * SHORT_LINE_RATIO) {
                            // سطر قصير (آخر سطر ف صفحة، ولا آخر سطر ف سورة): كيتوسط كما ف المصحف
                            // المطبوع، ما كيتمدّدش على العرض كامل.
                            centerPaint.typeface = pageTypeface
                            centerPaint.textSize = size
                            centerPaint.textAlign = Paint.Align.CENTER
                            canvas.drawText(ln, w / 2f, baseline, centerPaint)
                        } else {
                            val stretchX = maxW / lineWidth
                            canvas.save()
                            canvas.scale(stretchX, 1f, w - mx, baseline)
                            canvas.drawText(ln, w - mx, baseline, textPaint)
                            canvas.restore()
                        }
                    }
                }
            }
        }

    }

    companion object {
        /** الزخرفة المستعملة: بدّل هاد السطر باش تولي الخضراء أو الوردية. */
        const val SURAH_BANNER = "surah-banner-gold.png"
        const val SURAH_NAME_FONT = "surah-name.ttf"
        // هندسة الشريط، مأخوذة من الصورة المرجعية (576x1280): عرض الشريط 95.7% من الصفحة،
        // علوه 5.2% من علو الصفحة، الزخرفة 25% من كل طرف، و الحقل الفاتح 50% ف الوسط.
        const val BAND_INSET_FRAC = 0.0215f
        const val BAND_END_FRAC = 0.25f
        const val BAND_H_FRAC = 0.052f
        // نسبة الجزء الأملس (الحقل) ف صورة الزخرفة: من 0 حتى 29.5%، و الباقي زخرفة.
        const val BANNER_PANEL_SRC = 0.295f
        // تجربة (قابلة للرجوع): الزخرفة كتاخد سطر براسها، و علوها 90% من السطر كما ف المرجعية.
        const val BANNER_OWN_ROW = true
        // القياسات من المرجعية: الشريط 0.94 من السطر، البسملة 0.70 من السطر.
        const val BAND_ROW_RATIO = 0.94f
        // (مهجورة) كان السطر 72/576 من عرض الصفحة؛ دابا السطر = علو مساحة الصفحة ÷ 15.
        const val ROW_RATIO = 72f / 576f
        // الاسم شوية أصغر من الحقل (كان 0.95 من علو الشريط).
        const val NAME_START_RATIO = 0.55f
        // حجم الاسم = 6.46% من عرض الصفحة (37.2 ف 576).
        const val NAME_WIDTH_RATIO = 37.2f / 576f
        // هامش الاسم داخل الحقل: 2 بكسل ف صفحة عرضها 576، نسبة من العرض.
        const val PAD_RATIO = 2f / 576f

        /**
         * السطر اللي عرضو الطبيعي أقل من هاد النسبة من عرض الصفحة كيتوسط بلا تمديد.
         * مقيس على 604 صفحة: 24 سطر ف المصحف كامل تحت 0.93، و هوما آخر سطر ف صفحة ولا ف سورة.
         */
        const val SHORT_LINE_RATIO = 0.93f

        /** علامة سطر عنوان السورة ف بيانات الصفحة: U+0002 + الاسم. */
        const val TITLE_MARK = "\u0002"
        const val ROW_TEXT = 0
        const val ROW_BASMALA = 1
        const val ROW_TITLE = 2
        const val BASMALA = "b"

        /**
         * رمز البسملة ف خطوط الصفحات: U+F8DD هو البسملة كاملة «بسم الله الرحمن الرحيم»،
         * وهو موجود ف الـ50 خط كاملين. الرمز U+F8DC اللي كان مستعمل قبل 1.37 هو غير
         * «الرحمن الرحيم» (نص البسملة)، ولذلك كانت كتبان ناقصة ف المصحف كله.
         */
        const val BASMALA_GLYPH = "\uF8DD"

        /**
         * حجم البسملة نسبة لحجم خط الكتاب المعياري، واحد ف المصحف كله: 116% (1.40).
         * كان 0.618 ف 1.36، و 0.68 ف 1.37-1.39، و السلايدر المؤقت تحيد ف 1.40 بعد ما
         * اختار هاد الحجم.
         */
        // البسملة: حبرها 0.70 من السطر. معامل الحبر (علو الحبر ÷ الحجم) مقيس على إطار
        // الجهاز: 82 بكسل حبر ف سطر 123 = 0.667، و الحجم كان 56.9 → المعامل 1.39.
        const val BASMALA_INK_RATIO = 0.70f
        const val BASMALA_INK_FACTOR = 1.39f
        const val BASMALA_RATIO = 0.965f

        /**
         * عرض أطول سطر ف الصفحات الممتلئة بوحدة الـ em، مقيس على 604 صفحة ديال الحزمة v2
         * بخطوطها: الوسيط 16.497 (أطول سطر ف الكتاب كله 17.683 ف الصفحة 576، وهو شاذ).
         * على هاد القياس كيتحسب حجم خط واحد لكل المصحف: maxW / BOOK_LINE_EM.
         */
        const val BOOK_LINE_EM = 16.497f

        /** الصفحتان 1 و 2: حجم خط أصغر من المعياري، بلا تمديد أفقي (0.85 ف 1.35-1.37، 0.90 ف 1.38). */
        const val NARROW_SCALE = 0.90f

        /**
         * الاسم كيفما كيرسمه خط أسماء السور: بلا حركات، و خمسة أسماء مصححين باش يطلعو
         * مزخرفين. هاد الخط كيرسم «سُورَةُ» براسو، فكتمرر غير الاسم.
         */
        /**
         * أسماء ما كتخدمش بالحروف ف الخط، و عندها مفتاح خاص كيرسمها مزخرفة.
         * آل عمران: قاعدتها بالحروف مبنية على أشكال موضعية ما كيطابقهاش تشكيل أندرويد،
         * و لكن الرقم باللاتينية («3») كيشعل نفس الرسمة المزخرفة — مجرّب على الجهاز.
         */
        private val NAME_GLYPH_OVERRIDE = mapOf("آل عمران" to "3")

        fun nameFontText(n: String): String = NAME_GLYPH_OVERRIDE[stripMarks(n)] ?: when (val b = stripMarks(n)) {
            "سبإ" -> "سبأ"
            "الشوري" -> "الشورى"
            "النبإ" -> "النبأ"
            "الانفطار" -> "الإنفطار"
            "الانشقاق" -> "الإنشقاق"
            else -> b
        }

        /** الاسم بلا حركات و لا علامات: الخط ما فيهمش، و كيرسمهم هو ف تصميمو. */
        fun stripMarks(n: String): String {
            val sb = StringBuilder(n.length)
            for (ch in n) {
                val c = ch.code
                if (c in 0x064B..0x065F || c == 0x0670 || c == 0x0653 || c == 0x0654 || c == 0x0655) continue
                sb.append(ch)
            }
            return sb.toString()
        }

        /**
         * الاسم كما كيرسمه خط أسماء السور: الخط كيطلب رقم السورة بثلاثة أرقام هندية
         * (٠٠١ … ١١٤) و كيبدلهم كاملين برسمة الاسم المزخرفة، «سُورَةُ» داخلة فيها.
         * هكذا كل الـ114 كيطلعو مزخرفين، بلا ما نعوّل على إملاء الاسم.
         */
        fun surahNumberGlyph(n: Int): String {
            val d = n.coerceIn(0, 999).toString().padStart(3, '0')
            val sb = StringBuilder(3)
            for (c in d) sb.append(if (c in '0'..'9') (0x0660 + (c - '0')).toChar() else c)
            return sb.toString()
        }

        fun arabicDigits(n: Int): String {
            // Western Arabic numerals are the convention used in the Moroccan reference UI.
            return n.toString()
        }
    }
}
