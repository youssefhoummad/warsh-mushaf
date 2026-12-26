package com.temzit.quran

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * ألوان التصميم السابق (LightPalette في تطبيق القرآن) كما هي، بلا تغيير:
 * نفس الأسطح والحدود والحبر والذهبي وشريط الأسفل.
 */
object WarshPalette {
    val bg = 0xFFFDFBF7.toInt()
    val surface = 0xFFFDFBF7.toInt()
    val surfaceHigh = 0xFFF1ECE1.toInt()
    val divider = 0xFFE3D7C4.toInt()
    val ink = 0xFF2E2A24.toInt()
    val strong = 0xFF0B0905.toInt()
    val muted = 0xFFADA9A1.toInt()
    val accent = 0xFF81592A.toInt()
    val onAccent = 0xFFFDFBF7.toInt()
    val gold = 0xFFA38158.toInt()
    val favBadge = 0xFFEDCFAA.toInt()
    val surahBadge = 0xFFC7A880.toInt()
    val scrim = 0x99000000.toInt()
    const val WINDOW_CORNER_DP = 34f
    const val HEADER_DP = 56
    const val CLOSE_DP = 46
}

/**
 * نافذة واحدة بشكل واحد لكل نوافذ التطبيق، مطابقة للتصميم السابق:
 * عرض كامل، زوايا عليا مستديرة 34dp فقط، مربعة من الأسفل، مقبض 44x5dp،
 * تعتيم 0x99000000، وارتفاعها ينتهي عند شريط الأسفل.
 */
class WindowShell(
    private val activity: AppCompatActivity,
    heightFraction: Float,
    private val bottomBarDp: Int = 80
) {
    val dialog = Dialog(activity)
    val body = LinearLayout(activity)
    private val header = FrameLayout(activity)

    /** حركة النافذة كما في التطبيق السابق: 240 مللي ثانية، صعود من أسفل الشاشة وهبوط إليها. */
    private var baseY = 0
    private var offsetY = 0f
    private var heightPx = 0
    private var animator: ValueAnimator? = null

    init {
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(WarshPalette.surface)
                val r = dpf(WarshPalette.WINDOW_CORNER_DP)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            clipToOutline = true
        }
        // المقبض: 44x5dp بلون الفاصل، داخل شريط 18dp.
        val handleBox = FrameLayout(activity)
        val handle = View(activity).apply {
            background = GradientDrawable().apply { setColor(WarshPalette.divider); cornerRadius = dpf(3f) }
        }
        handleBox.addView(handle, FrameLayout.LayoutParams(dp(44f), dp(5f), Gravity.CENTER))
        root.addView(handleBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18f)))
        attachDrag(handleBox)
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(WarshPalette.HEADER_DP.toFloat())))
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dialog.setContentView(root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(0.60f)
            heightPx = (activity.resources.displayMetrics.heightPixels * heightFraction).toInt()
            baseY = dp(bottomBarDp.toFloat())
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
            w.setGravity(Gravity.BOTTOM)
            // تبدأ أسفل الشاشة ثم تصعد إلى مكانها.
            offsetY = heightPx.toFloat()
            applyOffset()
            root.post { animateTo(0f, WINDOW_MOTION_MS) { } }
        }
    }

    /** رأس النافذة: عنوان 22sp عريض في الوسط، دائرة إغلاق 46dp من البداية، وأيقونة على الطرف. */
    fun header(title: String?, action: ImageView? = null, closeAtStart: Boolean = false, onClose: () -> Unit) {
        if (title != null) {
            header.addView(label(title, 22f, WarshPalette.strong, true).apply { gravity = Gravity.CENTER },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        // أيقونة الإغلاق من التطبيق السابق نفسها (Lucide x)، داخل دائرة 46dp بلون surfaceHigh.
        val close = ImageView(activity).apply {
            setImageResource(R.drawable.ic_close)
            background = GradientDrawable().apply { setColor(WarshPalette.surfaceHigh); shape = GradientDrawable.OVAL }
            val p = dp(13f)
            setPadding(p, p, p, p)
            setOnClickListener { onClose() }
        }
        val closeSide = if (closeAtStart) Gravity.START else Gravity.END
        val actionSide = if (closeAtStart) Gravity.END else Gravity.START
        header.addView(close, FrameLayout.LayoutParams(dp(WarshPalette.CLOSE_DP.toFloat()), dp(WarshPalette.CLOSE_DP.toFloat()),
            closeSide or Gravity.CENTER_VERTICAL))
        if (action != null) {
            header.addView(action, FrameLayout.LayoutParams(dp(48f), dp(48f), actionSide or Gravity.CENTER_VERTICAL))
        }
    }

    fun label(value: String, size: Float, color: Int, bold: Boolean = false): TextView = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
    }

    fun pill(text: String, container: Int, content: Int, onClick: () -> Unit): TextView = label(text, 21f, content, true).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { setColor(container); shape = GradientDrawable.OVAL }
        setOnClickListener { onClick() }
    }

    fun circle(sizeDp: Float, container: Int, content: Int, glyph: String, onClick: (() -> Unit)?): TextView =
        label(glyph, 22f, content, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(container); shape = GradientDrawable.OVAL }
            if (onClick != null) setOnClickListener { onClick() }
        }

    private fun applyOffset() {
        dialog.window?.let { w -> w.attributes = w.attributes.apply { y = baseY + offsetY.toInt() } }
    }

    private fun animateTo(target: Float, duration: Long, then: () -> Unit) {
        animator?.cancel()
        val from = offsetY
        animator = ValueAnimator.ofFloat(from, target).apply {
            this.duration = duration
            // fast_out_slow_in نفسها المستعملة في التطبيق السابق للصعود والهبوط، وارتداد خفيف عند الرجوع.
            interpolator = if (target == 0f && from > 0f && from < heightPx * 0.34f) OvershootInterpolator(1.2f)
            else android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { offsetY = it.animatedValue as Float; applyOffset() }
            start()
        }
        if (duration > 0) header.postDelayed(then, duration) else then()
    }

    /** إغلاق بحركة الهبوط نفسها. */
    fun closeAnimated() {
        animateTo(heightPx.toFloat(), WINDOW_MOTION_MS) { dialog.dismiss() }
    }

    /** سحب الإصبع يتبع النافذة، ويغلقها إذا تجاوز ثلث ارتفاعها، وإلا يرجعها. */
    fun attachDrag(handle: View) {
        handle.setOnTouchListener(object : View.OnTouchListener {
            private var startY = 0f
            private var dragging = false
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        animator?.cancel()
                        startY = event.rawY
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = event.rawY - startY
                        if (!dragging && kotlin.math.abs(dy) > dp(8f)) dragging = true
                        if (dragging) {
                            offsetY = dy.coerceAtLeast(0f)
                            applyOffset()
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) {
                            if (offsetY > heightPx / 3f) animateTo(heightPx.toFloat(), WINDOW_MOTION_MS) { dialog.dismiss() }
                            else animateTo(0f, WINDOW_MOTION_MS) { }
                        }
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (dragging) animateTo(0f, WINDOW_MOTION_MS) { }
                        return true
                    }
                }
                return false
            }
        })
    }

    companion object {
        /** نفس مدة حركة النوافذ في التطبيق السابق. */
        const val WINDOW_MOTION_MS = 240L
    }

    fun dp(value: Float): Int = (value * activity.resources.displayMetrics.density).toInt()
    fun dpf(value: Float): Float = value * activity.resources.displayMetrics.density
}
