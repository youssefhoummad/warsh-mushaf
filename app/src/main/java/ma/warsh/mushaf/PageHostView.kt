package ma.warsh.mushaf

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.graphics.toArgb
import ma.warsh.mushaf.oldui.Palette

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
    val next = MushafPageView(context)

    private var shift = 0f

    init {
        clipChildren = true
        clipToPadding = true
        addView(previous)
        addView(next)
    }

    fun setShift(px: Float) {
        if (px != shift) {
            shift = px
            requestLayout()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val ew = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val eh = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        previous.measure(ew, eh)
        next.measure(ew, eh)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        val xPrev = (shift + w).toInt()
        val xNext = (shift - w).toInt()
        previous.layout(xPrev, 0, xPrev + w, h)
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
        v.setPage(
            page.number,
            page.lines,
            page.centeredLineIndices,
            MushafRepository.pageTypeface(context, page.number),
            MushafRepository.basmalaTypeface(context, page.number),
        )
    }
}
