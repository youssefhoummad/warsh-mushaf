package com.temzit.quran

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.roundToInt

private fun wheelFeedback(view: View) {
    runCatching { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    runCatching {
        val vibrator = view.context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(9L, 55))
    }
    runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 12)
        view.postDelayed({ runCatching { tone.release() } }, 90L)
    }
}

private val hizbOrdinalNames = listOf(
    "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر",
    "الحادي عشر", "الثاني عشر", "الثالث عشر", "الرابع عشر", "الخامس عشر", "السادس عشر", "السابع عشر", "الثامن عشر", "التاسع عشر", "العشرون",
    "الحادي والعشرون", "الثاني والعشرون", "الثالث والعشرون", "الرابع والعشرون", "الخامس والعشرون", "السادس والعشرون", "السابع والعشرون", "الثامن والعشرون", "التاسع والعشرون", "الثلاثون",
    "الحادي والثلاثون", "الثاني والثلاثون", "الثالث والثلاثون", "الرابع والثلاثون", "الخامس والثلاثون", "السادس والثلاثون", "السابع والثلاثون", "الثامن والثلاثون", "التاسع والثلاثون", "الأربعون",
    "الحادي والأربعون", "الثاني والأربعون", "الثالث والأربعون", "الرابع والأربعون", "الخامس والأربعون", "السادس والأربعون", "السابع والأربعون", "الثامن والأربعون", "التاسع والأربعون", "الخمسون",
    "الحادي والخمسون", "الثاني والخمسون", "الثالث والخمسون", "الرابع والخمسون", "الخامس والخمسون", "السادس والخمسون", "السابع والخمسون", "الثامن والخمسون", "التاسع والخمسون", "الستون"
)

/** Smooth horizontal page ruler: continuous drag, fling, and a soft snap to the nearest page. */
class PageRulerView(
    context: Context,
    initialPage: Int,
    private val pageTotal: Int,
    bookmarks: Set<Int>,
    private val onPageChanged: (Int) -> Unit
) : View(context) {
    private var bookmarks: Set<Int> = bookmarks
    private var page = initialPage.coerceIn(1, pageTotal)
    private var offset = 0f
    private var lastX = 0f
    private var velocity: VelocityTracker? = null
    private val scroller = OverScroller(context)
    private var lastScrollerX = 0
    private var snapping = false
    private val spacing = dp(12f)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(170, 210, 172) }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(130, 155, 129); strokeWidth = dp(1.2f); strokeCap = Paint.Cap.ROUND }
    // مؤشر المنتصف في التطبيق السابق: ذهبي 4dp من 0.22 إلى 0.72 من الارتفاع.
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(163, 129, 88); strokeWidth = dp(4f); strokeCap = Paint.Cap.ROUND }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(46, 42, 36); textSize = dp(8f); textAlign = Paint.Align.CENTER }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(163, 129, 88) }

    fun setPage(value: Int) {
        val target = value.coerceIn(1, pageTotal)
        val delta = target - page
        if (delta == 0) return
        scroller.abortAnimation(); snapping = false; lastScrollerX = 0
        scroller.startScroll(0, 0, (delta * spacing).roundToInt(), 0, 210)
        postInvalidateOnAnimation()
    }

    fun setBookmarks(values: Set<Int>) { bookmarks = values; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(24f), dp(24f), backgroundPaint)
        val count = (width / spacing).toInt() + 5
        val middle = count / 2
        val centerX = width / 2f
        val fraction = offset / spacing
        for (i in 0 until count) {
            val k = i - middle
            val x = centerX + k * spacing - fraction * spacing
            if (x < -spacing || x > width + spacing) continue
            val tickPage = page + k
            if (tickPage !in 1..pageTotal) continue
            val major = tickPage == 1 || tickPage % 5 == 0
            val bottom = if (major) height * .62f else height * .52f
            // كل الشرطات بلون واحد (rulerTick)، والكبرى 2dp، كما في التطبيق السابق.
            tickPaint.strokeWidth = if (major) dp(2f) else dp(1.2f)
            canvas.drawLine(x, height * .25f, x, bottom, tickPaint)
            if (tickPage in bookmarks) {
                // قلب ذهبي صغير على الشرطة، كما في التطبيق السابق (Lucide heart مملوء).
                val cy = height * .62f
                val r = dp(3.4f)
                val heart = android.graphics.Path().apply {
                    moveTo(x, cy + r * 0.9f)
                    cubicTo(x - r * 1.4f, cy - r * 0.4f, x - r * 0.6f, cy - r * 1.3f, x, cy - r * 0.45f)
                    cubicTo(x + r * 0.6f, cy - r * 1.3f, x + r * 1.4f, cy - r * 0.4f, x, cy + r * 0.9f)
                    close()
                }
                canvas.drawPath(heart, markPaint)
            }
            if (major) canvas.drawText(tickPage.toString(), x, height - dp(5f), textPaint)
        }
        canvas.drawLine(centerX, height * .22f, centerX, height * .72f, markerPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                snapping = false; lastX = event.x
                velocity?.recycle(); velocity = VelocityTracker.obtain().also { it.addMovement(event) }
                parent?.requestDisallowInterceptTouchEvent(true); return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val dx = event.x - lastX; lastX = event.x
                moveBy(dx); invalidate(); return true
            }
            MotionEvent.ACTION_UP -> {
                velocity?.addMovement(event); velocity?.computeCurrentVelocity(1000)
                val vx = (velocity?.xVelocity ?: 0f).coerceIn(-dp(6500f), dp(6500f))
                velocity?.recycle(); velocity = null
                if (abs(vx) > dp(250f)) {
                    lastScrollerX = 0; snapping = false
                    scroller.fling(0, 0, vx.roundToInt(), 0, -dp(3000f).toInt(), dp(3000f).toInt(), 0, 0)
                    postInvalidateOnAnimation()
                } else snapToNearest()
                parent?.requestDisallowInterceptTouchEvent(false); performClick(); return true
            }
            MotionEvent.ACTION_CANCEL -> { velocity?.recycle(); velocity = null; snapToNearest(); parent?.requestDisallowInterceptTouchEvent(false); return true }
        }
        return true
    }

    private fun moveBy(dx: Float) {
        offset += dx
        while (offset >= spacing && page < pageTotal) { offset -= spacing; page++; onPageChanged(page); wheelFeedback(this) }
        while (offset <= -spacing && page > 1) { offset += spacing; page--; onPageChanged(page); wheelFeedback(this) }
        if ((page == 1 && offset < 0f) || (page == pageTotal && offset > 0f)) offset *= .28f
    }

    private fun snapToNearest() {
        if (abs(offset) < dp(1f)) { offset = 0f; invalidate(); return }
        val step = if (offset > spacing / 2f && page < pageTotal) 1 else if (offset < -spacing / 2f && page > 1) -1 else 0
        if (step != 0) { page += step; offset -= step * spacing; onPageChanged(page); wheelFeedback(this) }
        lastScrollerX = 0; snapping = true
        scroller.startScroll(0, offset.roundToInt(), 0, (-offset).roundToInt(), 190)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            if (snapping) offset = scroller.currY.toFloat() else {
                val x = scroller.currX; moveBy((x - lastScrollerX).toFloat()); lastScrollerX = x
            }
            invalidate(); postInvalidateOnAnimation()
        } else if (snapping) { snapping = false; offset = 0f; invalidate() }
        else if (abs(offset) > dp(1f)) snapToNearest()
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    private fun dp(v: Float) = v * resources.displayMetrics.density
}

/** Smooth vertical hizb wheel with perspective fade, snapping and audible/tactile ticks. */
class HizbRulerView(
    context: Context,
    initialHizb: Int,
    private val count: Int,
    private val onHizbChanged: (Int) -> Unit
) : View(context) {
    private var bookmarkedHizb: Int = 0
    private var hizb = initialHizb.coerceIn(1, count)
    private var offset = 0f
    private var lastY = 0f
    private var velocity: VelocityTracker? = null
    private val scroller = OverScroller(context)
    private var lastScrollerY = 0
    private var snapping = false
    private val spacing = dp(52f)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(170, 210, 172) }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38A38158 }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(130, 155, 129); strokeWidth = dp(1.2f); strokeCap = Paint.Cap.ROUND }
    private val strongTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(129, 89, 42); strokeWidth = dp(2.2f); strokeCap = Paint.Cap.ROUND }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(46, 42, 36); textSize = dp(18f); textAlign = Paint.Align.CENTER }
    private val selectedTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(129, 89, 42); textSize = dp(20f); textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(163, 129, 88) }

    fun setHizb(value: Int) {
        val target = value.coerceIn(1, count)
        val delta = target - hizb
        if (delta == 0) return
        scroller.abortAnimation(); snapping = false; lastScrollerY = 0
        scroller.startScroll(0, 0, 0, (-delta * spacing).roundToInt(), 210)
        postInvalidateOnAnimation()
    }

    fun setBookmarkedHizb(value: Int) { bookmarkedHizb = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(24f), dp(24f), backgroundPaint)
        // لا إطار حول القيمة المختارة (كما في التصميم السابق): الاختيار يُقرأ من لون الاسم وسماكته فقط.
        val centerY = height / 2f
        val middle = (height / spacing).toInt() / 2 + 1
        for (i in -middle..middle) {
            val value = hizb + i
            if (value !in 1..count) continue
            val y = centerY + i * spacing + offset
            if (y < -spacing || y > height + spacing) continue
            val distance = abs(y - centerY) / (height / 2f)
            val selected = abs(y - centerY) < spacing / 2f
            val tickLen = when {
                selected -> dp(16f)
                value % 5 == 0 -> dp(11f)
                else -> dp(7f)
            }
            tickPaint.alpha = (175f * (1f - distance).coerceIn(.35f, 1f)).toInt()
            val tickStroke = if (selected) dp(2.4f) else dp(1.2f)
            tickPaint.strokeWidth = tickStroke
            strongTickPaint.strokeWidth = tickStroke
            canvas.drawLine(width - dp(16f) - tickLen, y, width - dp(16f), y, if (selected) strongTickPaint else tickPaint)
            val paint = if (selected) selectedTextPaint else textPaint
            paint.alpha = if (selected) 255 else (175f * (1f - distance).coerceIn(.35f, 1f)).toInt()
            val label = hizbOrdinalNames.getOrElse(value - 1) { value.toString() }
            canvas.drawText(label, width / 2f, y + dp(6f), paint)
            if (value == bookmarkedHizb) {
                val r = dp(4.2f); val x = width / 2f + paint.measureText(label) / 2f + dp(9f)
                val mark = android.graphics.Path().apply {
                    moveTo(x - r, y - r); lineTo(x + r, y - r); lineTo(x + r, y + r)
                    lineTo(x, y + r * .45f); lineTo(x - r, y + r); close()
                }
                canvas.drawPath(mark, markPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                snapping = false; lastY = event.y
                velocity?.recycle(); velocity = VelocityTracker.obtain().also { it.addMovement(event) }
                parent?.requestDisallowInterceptTouchEvent(true); return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val dy = lastY - event.y; lastY = event.y
                moveBy(dy); invalidate(); return true
            }
            MotionEvent.ACTION_UP -> {
                velocity?.addMovement(event); velocity?.computeCurrentVelocity(1000)
                val vy = (velocity?.yVelocity ?: 0f).coerceIn(-dp(6500f), dp(6500f))
                velocity?.recycle(); velocity = null
                if (abs(vy) > dp(250f)) {
                    lastScrollerY = 0; snapping = false
                    scroller.fling(0, 0, 0, vy.roundToInt(), 0, 0, -dp(2400f).toInt(), dp(2400f).toInt())
                    postInvalidateOnAnimation()
                } else snapToNearest()
                parent?.requestDisallowInterceptTouchEvent(false); performClick(); return true
            }
            MotionEvent.ACTION_CANCEL -> { velocity?.recycle(); velocity = null; snapToNearest(); parent?.requestDisallowInterceptTouchEvent(false); return true }
        }
        return true
    }

    private fun moveBy(dy: Float) {
        offset += dy
        while (offset <= -spacing && hizb < count) { offset += spacing; hizb++; onHizbChanged(hizb); wheelFeedback(this) }
        while (offset >= spacing && hizb > 1) { offset -= spacing; hizb--; onHizbChanged(hizb); wheelFeedback(this) }
        if ((hizb == 1 && offset > 0f) || (hizb == count && offset < 0f)) offset *= .28f
    }

    private fun snapToNearest() {
        if (abs(offset) < dp(1f)) { offset = 0f; invalidate(); return }
        val step = if (offset < -spacing / 2f && hizb < count) 1 else if (offset > spacing / 2f && hizb > 1) -1 else 0
        if (step != 0) { hizb += step; offset += step * spacing; onHizbChanged(hizb); wheelFeedback(this) }
        lastScrollerY = 0; snapping = true
        scroller.startScroll(0, offset.roundToInt(), 0, (-offset).roundToInt(), 190)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            if (snapping) offset = scroller.currY.toFloat() else {
                val y = scroller.currY; moveBy((y - lastScrollerY).toFloat()); lastScrollerY = y
            }
            invalidate(); postInvalidateOnAnimation()
        } else if (snapping) { snapping = false; offset = 0f; invalidate() }
        else if (abs(offset) > dp(1f)) snapToNearest()
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    private fun dp(v: Float) = v * resources.displayMetrics.density
}
