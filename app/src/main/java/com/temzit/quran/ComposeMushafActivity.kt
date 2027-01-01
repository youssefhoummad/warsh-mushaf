package com.temzit.quran

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * الشاشة الرئيسية: نوافذ التطبيق السابق نفسها + شريطه، وصفحات هذا المشروع كما هي.
 * إن لم تكن الحزمة مثبتة تُحوِّل إلى شاشة التثبيت في MainActivity.
 *
 * اللمسة تُقرأ هنا قبل توزيعها على الواجهة، لأن الصفحة View مرسومة على Canvas داخل Compose:
 * اللمسة التي تصل إلى ذلك الـ View قد لا تصل إلى معالج اللمس في Compose على بعض الأجهزة.
 * هنا نقرأ الإصبع ولا نستهلكه (dispatchTouchEvent يمرّر الحدث كما هو)، فالسحب بين الصفحات يبقى كما هو.
 * الشرط: ضغطة واحدة قصيرة بلا حركة، في وسط الشاشة، فلا تُحسب ضغطة على الشريطين.
 */
class ComposeMushafActivity : ComponentActivity() {

    private var onPageTap: (() -> Unit)? = null
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downAt = ev.eventTime
            }
            MotionEvent.ACTION_UP -> {
                val slop = ViewConfiguration.get(this).scaledTouchSlop
                val height = resources.displayMetrics.heightPixels
                val inMiddle = ev.y > height * 0.12f && ev.y < height * 0.88f
                if (ev.pointerCount == 1 && inMiddle &&
                    abs(ev.x - downX) <= slop && abs(ev.y - downY) <= slop &&
                    ev.eventTime - downAt <= 400
                ) {
                    // اللمسة كتتقرا هنا قبل ما توصل للواجهة، و النقر على آية كيتقرا ف الواجهة.
                    // كنأخرو التبديل إطار واحد باش الواجهة تعالج اللمسة أولا: إلا كانت على آية
                    // و حلات نافذة الشرح، التبديل كيلقى النافذة مفتوحة و ما كيديرش والو.
                    window.decorView.post { onPageTap?.invoke() }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** الشريطان: ف الأفقي المحتوى تحتهم، و ف العمودي النظام كيدير الحساب (كما كان قبل). */
    private fun applyWindowMode() {
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, !landscape)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyWindowMode()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readGlossProbe(intent)
        android.util.Log.i("ENTRY", "new reader shown")
    }

    /** تشخيص للـdebug: `am start ... --es gloss "2:44"` كيحل نافذة الشرح على ديك الآية. */
    private fun readGlossProbe(intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        val v = intent?.getStringExtra("gloss")
        if (!v.isNullOrBlank()) AyahGlossProbe.push(v)
        // تشخيص للـdebug: `--es page 590` كيحل المصحف ف ديك الصفحة، و `--es justifyscan 1`
        // كيطبع ف اللوغ الأسطر اللي كانت كتوسط بقاعدة العرض.
        intent?.getStringExtra("page")?.toIntOrNull()?.let { n ->
            getSharedPreferences("mushaf", MODE_PRIVATE).edit().putInt("last_page", n).apply()
        }
        ReaderProbe.scanJustify = intent?.getStringExtra("justifyscan") == "1"
        AyahGlossProbe.pushRepeat(intent?.getStringExtra("repeat"))
        intent?.getStringExtra("animslow")?.toIntOrNull()?.let { RepeatCardProbe.slow = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // خلفية النافذة بلون الورق: ف الوضع الأفقي كيبقى شريط ديال النظام (قصّة الكاميرا ولا
        // شريط التنقل) على الحافة، و كان كيبان أسود حدا الصفحة. دابا كيبان بحال الورق، و
        // الوضع الأفقي كيمتد تحت القصّة باش الصفحة تاخد العرض كامل.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(
            if (themeIsDark(this)) 0xFF1D1C1B.toInt() else 0xFFFDFBF7.toInt()))
        // ف الأفقي وحدو المحتوى كيدوز تحت شريطي النظام، باش الصفحة توصل لحافة الشاشة و
        // الهوامش ياخدو مكانهم. ف العمودي كنخليو النظام كيدير الحساب كما كان: الصفحة كتبدا
        // تحت شريط الحالة، و أزرار البحث و الإعدادات فبلاصتهم، بلا شي تراكب على النص.
        applyWindowMode()
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        readGlossProbe(intent)
        android.util.Log.i("ENTRY", "new reader shown")
        if (!MushafPack.isInstalled(this)) {
            // بلا حزمة: كنمشيو لشاشة التثبيت. ف الـdebug، `am start ... --es pack <file>` كيوصل
            // المسار لشاشة التثبيت باش الفحص يمشي من نفس اللي كيدير المستعمل بلا منتقي الملفات.
            val install = Intent(this, MainActivity::class.java)
            if (BuildConfig.DEBUG) {
                intent?.getStringExtra("pack")?.let { install.putExtra("pack", it) }
            }
            startActivity(install)
            finish()
            return
        }
        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val start = prefs.getInt("last_page", 1)
        // المقترح 17: الواجهة كتركّب دغيا بمؤشر «جارٍ فتح المصحف…»، و ملي تتقرا الحزمة
        // كيتبدل المؤشر بالقارئ ف نفس الشاشة. قبل كانت الشاشة كتبقى خاوية بلا أي خبر.
        val loaded = androidx.compose.runtime.mutableStateOf<Quad?>(null)
        val dark = themeIsDark(this)
        setContent {
            MaterialTheme {
                // لون الخلفية يتبع المظهر المحفوظ، حتى لا يظهر شريط فاتح تحت الواجهة الداكنة.
                Surface(color = if (dark) Color(0xFF1D1C1B) else Color(0xFFFDFBF7)) {
                    val q = loaded.value
                    if (q == null) {
                        OpeningIndicator(dark)
                    } else {
                        ComposeMushaf(
                            pages = q.pages,
                            surahs = q.surahs,
                            hizbs = q.hizbs,
                            pageMeta = q.meta,
                            initialPage = start,
                            onPageSelected = { p -> getSharedPreferences("mushaf", MODE_PRIVATE).edit().putInt("last_page", p).apply() },
                            onRegisterPageTap = { tap -> onPageTap = tap },
                        )
                    }
                }
            }
        }
        Thread {
            val pages = MushafRepository.loadPages(this)
            val surahs = MushafRepository.loadSurahs(this)
            val hizbs = MushafRepository.loadHizbs(this)
            val meta = MushafRepository.loadPageMeta(this)
            runOnUiThread { loaded.value = Quad(pages, surahs, hizbs, meta) }
        }.start()
    }

    /** الحزمة كاملة بعد ما تتقرا: كنخزنوها ف حالة وحدى باش الشاشة تبدل من المؤشر للقارئ. */
    private data class Quad(
        val pages: List<PageData>,
        val surahs: List<SurahInfo>,
        val hizbs: List<HizbInfo>,
        val meta: List<PageMeta>,
    )
}
