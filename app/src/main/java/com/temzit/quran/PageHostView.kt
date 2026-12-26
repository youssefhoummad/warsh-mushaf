package com.temzit.quran

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.graphics.toArgb
import com.temzit.quran.oldui.Palette

/**
 * حاضن حقيقي للصفحات: ViewGroup فيه جوج صفحات (اللي قبل و اللي من بعد) كيقيسهم و كيplatzيهم
 * بحدود صريحة، و كيقصهم بـclipChildren ديال أندرويد.
 *
 * علاش ViewGroup و ماشي Compose: `AndroidView` كيرسم راسو كـView حقيقي، فقصّ Compose
 * (`drawWithContent` + `clipRect`) ما كيمسّوش — كانو كيطلعو فوق الصفحة الحية بلا قص.
 * القص من عند الـView هو اللي كيخدم.
 *
 * الـshift هو موضع الحد اليسر ديال الصفحة الحية بالبكسل (shift = frac × العرض).
 */
class PageHostView(context: Context) : ViewGroup(context) {

    val previous = MushafPageView(context)
    /**
     * الصفحة اللي كيسحبها الـpager دابا (الـcurrentPage). كتبان غير فالوسط ديال السحبة:
     * ف الاتجاه لور، الصفحة اللي كتدخل كتولي هي currentPage، و الـpager كيرسمها خاوية
     * فأول إطار، فما كاينش شي حاجة كتعمّر البلاصة اللي كتخلا. هاد النسخة كتعمّرها.
     */
    val current = MushafPageView(context)
    val next = MushafPageView(context)

    private var shift = 0f
    private val boundKey = HashMap<View, Array<Any?>>()

    init {
        clipChildren = true
        clipToPadding = true
        current.visibility = View.INVISIBLE
        addView(previous)
        addView(current)
        addView(next)
    }

    fun setShift(px: Float) {
        if (px != shift) {
            shift = px
            // ف السكون الـpager كيرسم الصفحة بوحدو (و كيرسمها مزيان)، فالنسخة الزايدة كتخبى.
            val want = if (kotlin.math.abs(px) > 0.5f) View.VISIBLE else View.INVISIBLE
            if (current.visibility != want) current.visibility = want
            requestLayout()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val ew = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val eh = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        previous.measure(ew, eh)
        current.measure(ew, eh)
        next.measure(ew, eh)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        val xCur = shift.toInt()
        val xPrev = xCur + w
        val xNext = xCur - w
        previous.layout(xPrev, 0, xPrev + w, h)
        current.layout(xCur, 0, xCur + w, h)
        next.layout(xNext, 0, xNext + w, h)
    }

    /** كيتنادى فاش كتبدل الصفحة الحالية: الصفحة اللي قبل و اللي من بعد كيتبدلو. */
    internal fun bind(view: View, page: PageData?, context: Context, pal: Palette,
             surahs: List<SurahInfo>, surahTitleNumbers: Map<String, Int>, mark: IntArray?) {
        if (page == null) return
        val v = view as MushafPageView
        v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
        v.setSurahHeaders(headerLinesFor(page, surahs), headerNamesFor(page, surahs))
        v.setTitleNumbers(surahTitleNumbers)
        v.setMarkColor(pal.accent.copy(alpha = 0.34f).toArgb())
        if (mark != null && mark[0] == page.number) v.setMark(mark[1], mark[2], mark[3], mark[4]) else v.clearMark()
        // setPage كيعاود يبني السطور ف كل نداء، و النداء كيوقع ف كل إطار ديال السحبة.
        // كنعطيوه غير فاش الصفحة ولا الخط تبدلو.
        val pageTf = MushafRepository.pageTypeface(context, page.number)
        val bsmlTf = MushafRepository.basmalaTypeface(context, page.number)
        val key = arrayOf<Any?>(page.number, pageTf, bsmlTf)
        if (!key.contentEquals(boundKey[view])) {
            boundKey[view] = key
            v.setPage(page.number, page.lines, page.centeredLineIndices, pageTf, bsmlTf)
        }
    }
}
