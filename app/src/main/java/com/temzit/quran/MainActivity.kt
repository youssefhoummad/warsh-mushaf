package com.temzit.quran

import android.app.Dialog
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class MainActivity : AppCompatActivity() {

    private lateinit var pager: ViewPager2
    private lateinit var tvHizb: TextView
    private lateinit var tvPageValue: TextView
    private lateinit var tvSurah: TextView
    private var pages: List<PageData> = emptyList()
    private var surahs: List<SurahInfo> = emptyList()
    private var hizbs: List<HizbInfo> = emptyList()
    private var pageMeta: List<PageMeta> = emptyList()
    private var selectedTabId: Int = R.id.tabPage
    private var activePicker: Dialog? = null

    private data class Sheet(val dialog: Dialog, val body: LinearLayout, val action: android.widget.ImageView)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pager = findViewById(R.id.pager)
        tvHizb = findViewById(R.id.tvHizb)
        tvPageValue = findViewById(R.id.tvPageValue)
        tvSurah = findViewById(R.id.tvSurah)

        // المقترح 9: «إعادة التثبيت» من الإعدادات كتفتح هاد الشاشة حتى و الحزمة مثبتة.
        val forceInstaller = intent?.getBooleanExtra("installer", false) == true
        if (!MushafPack.isInstalled(this) || forceInstaller) {
            showPackInstaller()
            // تشخيص للـdebug: `am start ... --es pack /sdcard/MushafPack.zip` كيدير نفس اللي
            // كيدير زر التثبيت (نفس installPack)، باش الفحص يقدر يمر من مسار التثبيت بلا منتقي الملفات.
            if (BuildConfig.DEBUG) {
                intent?.getStringExtra("pack")?.let { path ->
                    val f = java.io.File(path)
                    if (f.isFile) installPack(android.net.Uri.fromFile(f))
                }
            }
            return
        }
        // الحزمة مثبتة و هاد الشاشة ما بقاش عندها دور: كنحولو للقارئ الجديد. القارئ القديم
        // بقى ف الكود كما هو، و ما بقاش يوصل ليه حد.
        if (MushafPack.isInstalled(this)) {
            android.util.Log.i("ENTRY", "old reader asked for: going to the new reader")
            startActivity(Intent(this, ComposeMushafActivity::class.java))
            finish()
            return
        }
        android.util.Log.i("ENTRY", "old reader shown (pack already installed)")

        pages = MushafRepository.loadPages(this)
        surahs = MushafRepository.loadSurahs(this)
        hizbs = MushafRepository.loadHizbs(this)
        pageMeta = MushafRepository.loadPageMeta(this)

        pager.layoutDirection = View.LAYOUT_DIRECTION_RTL
        pager.offscreenPageLimit = 1
        pager.adapter = object : RecyclerView.Adapter<PageVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageVH {
                val v = MushafPageView(parent.context)
                v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                return PageVH(v)
            }

            override fun onBindViewHolder(holder: PageVH, position: Int) {
                val pd = pages[position]
                val ctx = holder.view.context
                holder.view.setPage(
                    pd.number,
                    pd.lines,
                    pd.centeredLineIndices,
                    MushafRepository.pageTypeface(ctx, pd.number),
                    MushafRepository.basmalaTypeface(ctx, pd.number)
                )
            }

            override fun getItemCount(): Int = pages.size
        }

        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val saved = prefs.getInt("last_page", 1).coerceIn(1, pages.size)
        selectedTabId = prefs.getInt("last_tab", R.id.tabPage)
            .takeIf { it == R.id.tabHizb || it == R.id.tabPage || it == R.id.tabSurah } ?: R.id.tabPage
        updateSelectedTab()
        updateBottomBar(saved)
        pager.setCurrentItem(saved - 1, false)

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val p = pages[position].number
                updateBottomBar(p)
                prefs.edit().putInt("last_page", p).apply()
            }
        })

        findViewById<View>(R.id.tabHizb).setOnClickListener { activePicker?.dismiss(); selectTab(R.id.tabHizb); showHizbPicker() }
        findViewById<View>(R.id.tabPage).setOnClickListener { activePicker?.dismiss(); selectTab(R.id.tabPage); showPagePicker() }
        findViewById<View>(R.id.tabSurah).setOnClickListener { activePicker?.dismiss(); selectTab(R.id.tabSurah); showSurahs() }
    }

    private fun selectTab(id: Int) {
        selectedTabId = id
        getSharedPreferences("mushaf", MODE_PRIVATE).edit().putInt("last_tab", id).apply()
        updateSelectedTab()
    }

    /** شريط الأسفل كما في التطبيق السابق: كبسولة 64x32 خلف الرقم، والرقم 16sp عريض، والتسمية 10sp. */
    private fun updateSelectedTab() {
        val tabs = listOf(
            Triple(R.id.tabHizb, R.id.pillHizb, R.id.tvHizb),
            Triple(R.id.tabPage, R.id.pillPage, R.id.tvPageValue),
            Triple(R.id.tabSurah, R.id.pillSurah, R.id.tvSurah),
        )
        val captions = mapOf(R.id.tabHizb to R.id.capHizb, R.id.tabPage to R.id.capPage, R.id.tabSurah to R.id.capSurah)
        val accent = getColor(R.color.app_accent)
        val muted = getColor(R.color.bar_muted)
        tabs.forEach { (tabId, pillId, valueId) ->
            val active = tabId == selectedTabId
            findViewById<View>(pillId).setBackgroundResource(if (active) R.drawable.bg_nav_pill else android.R.color.transparent)
            findViewById<TextView>(valueId).setTextColor(if (active) accent else muted)
            captions[tabId]?.let { findViewById<TextView>(it).setTextColor(if (active) accent else muted) }
        }
    }

    private fun updateBottomBar(page: Int) {
        tvPageValue.text = MushafPageView.arabicDigits(page)
        val meta = pageMeta.getOrNull(page - 1)
        tvSurah.text = meta?.surahName ?: surahs.lastOrNull { it.page <= page }?.name ?: "السور"
        val currentHizb = meta?.hizb ?: hizbs.lastOrNull { it.page <= page }?.number ?: 1
        tvHizb.text = MushafPageView.arabicDigits(currentHizb)
    }

    private val pickPack = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) installPack(uri)
    }

    /**
     * أول تشغيل: لا حزمة بعد.
     * المقترح 2: زر تنزيل داخل التطبيق (بالحجم و شريط تقدم)، و «تثبيت من ملف» خيار ثاني،
     * و رسالة فشل واحدة مفهومة مع «تفاصيل» للنص التقني.
     */
    private var packProgressBar: android.widget.ProgressBar? = null
    private var packProgressText: TextView? = null
    private var packStatusText: TextView? = null
    private var packDetailsButton: TextView? = null
    private var packTechnical: String? = null

    private fun showPackInstaller(status: String? = null, technical: String? = null) {
        packTechnical = technical
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(WarshPalette.bg)
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        root.addView(text("مصحف", 30f, WarshPalette.strong, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))
        root.addView(text("تُثبَّت حزمة المصحف (الخطوط والصفحات) مرة واحدة، ثم يُفتح المصحف مباشرة. تحديثات التطبيق لا تتطلب تنزيلها مرة أخرى.",
            17f, WarshPalette.muted).apply { gravity = Gravity.CENTER; setLineSpacing(dp(6).toFloat(), 1f) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)))

        // الزر الأول: التنزيل من داخل التطبيق، و الحجم مكتوب تحته.
        val download = text("تنزيل حزمة المصحف", 21f, WarshPalette.accent, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(WarshPalette.surahBadge)
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener { startPackDownload() }
        }
        root.addView(download, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
        root.addView(text("الحجم: ${PackDownload.sizeLabel()}", 14f, WarshPalette.muted).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)).apply { topMargin = dp(4) })

        // شريط التقدم و نصه: كيبانو غير أثناء التنزيل.
        val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0; visibility = View.GONE
        }
        packProgressBar = bar
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { topMargin = dp(10) })
        val progressText = text("", 14f, WarshPalette.muted).apply { gravity = Gravity.CENTER; visibility = View.GONE }
        packProgressText = progressText
        root.addView(progressText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)).apply { topMargin = dp(2) })

        // الزر الثاني: التثبيت من ملف (كما كان)، بلا ما يكون هو الطريق الوحيد.
        val fromFile = text("تثبيت من ملف", 17f, WarshPalette.strong, false).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x00000000)
                setStroke(dp(1), WarshPalette.muted)
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener { pickPack.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
        }
        root.addView(fromFile, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        // الحالة: جملة واحدة. التفصيل التقني وراء «تفاصيل».
        val statusText = text(status ?: "", 15f, WarshPalette.muted).apply { gravity = Gravity.CENTER; setLineSpacing(dp(4).toFloat(), 1f) }
        packStatusText = statusText
        root.addView(statusText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(12) })
        val details = text("تفاصيل", 13f, WarshPalette.accent, false).apply {
            gravity = Gravity.CENTER
            visibility = if (technical == null) View.GONE else View.VISIBLE
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("تفاصيل")
                    .setMessage(packTechnical ?: "")
                    .setPositiveButton("إغلاق", null)
                    .show()
            }
        }
        packDetailsButton = details
        root.addView(details, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)))
        setContentView(root)
    }

    /** التنزيل من داخل التطبيق: تقدم بالبايت، ثم نفس مسار التثبيت الصارم. */
    private fun startPackDownload() {
        packProgressBar?.visibility = View.VISIBLE
        packProgressText?.visibility = View.VISIBLE
        packStatusText?.text = "جارٍ التنزيل…"
        packDetailsButton?.visibility = View.GONE
        Thread {
            val outcome = PackDownload.downloadAndInstall(this) { done, total ->
                runOnUiThread {
                    if (total > 0) {
                        packProgressBar?.progress = ((done * 100) / total).toInt()
                        packProgressText?.text = "جارٍ التنزيل… ${done / (1024 * 1024)} من ${total / (1024 * 1024)} م.ب"
                    } else {
                        packProgressText?.text = "جارٍ التنزيل… ${done / (1024 * 1024)} م.ب"
                    }
                }
            }
            runOnUiThread {
                packProgressBar?.visibility = View.GONE
                packProgressText?.visibility = View.GONE
                if (outcome.ok) {
                    packStatusText?.text = "تم تثبيت حزمة المصحف."
                    startActivity(Intent(this, ComposeMushafActivity::class.java))
                    finish()
                } else {
                    packStatusText?.text = outcome.friendly
                    packTechnical = outcome.detail
                    packDetailsButton?.visibility = if (outcome.detail == null) View.GONE else View.VISIBLE
                }
            }
        }.start()
    }

    /** نوع الحزمة من بيانها: «tafsir» ولا حزمة مصحف. كنقرو البيان قبل أي تحقق. */
    private fun kindOf(uri: Uri): String = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            java.util.zip.ZipInputStream(input.buffered()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    if (!e.isDirectory && e.name.removePrefix("./") == TafsirPacks.MANIFEST) {
                        val txt = zip.readBytes().toString(Charsets.UTF_8)
                        return@use org.json.JSONObject(txt).optString("kind", "")
                    }
                    zip.closeEntry()
                    e = zip.nextEntry
                }
                ""
            }
        }
    }.getOrNull() ?: ""

    private fun installPack(uri: Uri) {
        showPackInstaller("جارٍ التحقق من الحزمة…")
        Thread {
            // حزمة التفسير كتمشي لتحققها هي، و حزمة المصحف كتبقى بتحققها الصارم (604 صفحة و 50 خط).
            if (kindOf(uri) == "tafsir") {
                val err = TafsirPacks.install(this, uri)
                runOnUiThread {
                    if (err == null) {
                        showPackInstaller("تم تثبيت حزمة التفسير.")
                        if (MushafPack.isInstalled(this)) startActivity(Intent(this, ComposeMushafActivity::class.java))
                    } else {
                        showPackInstaller("لم تُثبَّت الحزمة: $err")
                    }
                }
                return@Thread
            }
            val result = MushafPack.install(this, uri)
            runOnUiThread {
                when (result) {
                    // الحزمة ترَكبت: كنمشيو دغيا للقارئ الجديد، ماشي للقارئ القديم.
                    is MushafPack.InstallResult.Ok -> {
                        android.util.Log.i("ENTRY", "pack installed: going to the new reader")
                        startActivity(Intent(this, ComposeMushafActivity::class.java))
                        finish()
                    }
                    // المقترح 2: جملة واحدة مفهومة، و التفصيل التقني («ملف ناقص في الحزمة: …»)
                    // كيبان غير ف «تفاصيل».
                    is MushafPack.InstallResult.Failed -> showPackInstaller(
                        "الملف المختار ليس حزمة مصحف صالحة.", result.message)
                }
            }
        }.start()
    }

    /**
     * نافذة بشكل التصميم السابق نفسه: زوايا عليا 34dp، مقبض 44x5dp، رأس 56dp فيه
     * العنوان 22sp عريض في الوسط، دائرة إغلاق 46dp بلون surfaceHigh، وأيقونة على الطرف.
     */
    private fun createSheet(title: String, heightFraction: Float = 0.78f, bodyTop: Int = 8, closeAtStart: Boolean = false): Sheet {
        val shell = WindowShell(this, heightFraction)
        // أيقونة الطرف: قلب المفضلة في نافذة السور داخل دائرة، وإشارة مرجعية في نافذتي الصفحة والحزب.
        val action = android.widget.ImageView(this).apply {
            isClickable = true
            if (closeAtStart) {
                background = GradientDrawable().apply { setColor(WarshPalette.surface); shape = GradientDrawable.OVAL }
                val p = dp(9); setPadding(p, p, p, p)
            } else {
                val p = dp(7); setPadding(p, p, p, p)
            }
        }
        shell.header(title.ifBlank { null }, action, closeAtStart) { shell.closeAnimated() }
        shell.body.setPadding(shell.dp(14f), shell.dp(bodyTop.toFloat()), shell.dp(14f), shell.dp(10f))
        activePicker = shell.dialog
        return Sheet(shell.dialog, shell.body, action)
    }

    /**
     * نافذة السور بشكل التصميم السابق: عنوان في الرأس، بطاقة إرشاد،
     * والقائمة داخل سطح مستدير 31dp بصفوف 68dp بلا فواصل.
     */
    private fun showSurahs(favoriteOnly: Boolean = false) {
        val sheet = createSheet("السُّوَر", 0.95f, bodyTop = 18, closeAtStart = true)
        val favorites = favorites()
        setPickerIcon(sheet.action, if (favoriteOnly) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
        sheet.action.setOnClickListener {
            sheet.dialog.dismiss()
            showSurahs(!favoriteOnly)
        }

        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val hintKey = "surah_hint_dismissed"
        if (!prefs.getBoolean(hintKey, false)) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = GradientDrawable().apply { setColor(WarshPalette.surface); cornerRadius = dp(30).toFloat() }
                setPadding(dp(2), dp(2), dp(2), dp(2))
            }
            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = GradientDrawable().apply { setColor(WarshPalette.surfaceHigh); cornerRadius = dp(26).toFloat() }
                setPadding(dp(13), dp(12), dp(13), dp(12))
                minimumHeight = dp(108)
            }
            val bulb = android.widget.ImageView(this).apply { setImageResource(R.drawable.ic_bulb) }
            inner.addView(bulb, LinearLayout.LayoutParams(dp(38), dp(38)))
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.END
                setPadding(dp(8), 0, dp(8), 0)
            }
            texts.addView(text("وصول أسرع للسور", 18f, WarshPalette.ink, true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)))
            texts.addView(text("إذا كانت هناك سور تقرأها باستمرار، اضغط على رقم السورة لإضافتها إلى المفضلة.",
                14f, WarshPalette.muted).apply { gravity = Gravity.END; setLineSpacing(dp(4).toFloat(), 1f) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            inner.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val dismiss = text("×", 14f, WarshPalette.muted).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(WarshPalette.divider); shape = GradientDrawable.OVAL }
                setOnClickListener {
                    prefs.edit().putBoolean(hintKey, true).apply()
                    card.visibility = View.GONE
                }
            }
            inner.addView(dismiss, LinearLayout.LayoutParams(dp(27), dp(27)))
            card.addView(inner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            sheet.body.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(30)
            })
        }

        val surface = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(WarshPalette.surface); cornerRadius = dp(31).toFloat() }
            clipToOutline = true
        }
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(8), dp(10), dp(8), dp(8))
        }
        val shown = surahs.filter { !favoriteOnly || it.number in favorites }
        if (shown.isEmpty()) {
            list.addView(text("لا توجد سور مفضلة بعد", 16f, WarshPalette.muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(28), 0, dp(28))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val currentSurah = pageMeta.getOrNull(currentPage() - 1)?.surah
        var currentRow: View? = null
        shown.forEach { surah ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(9), 0, dp(9), 0)
                background = GradientDrawable().apply {
                    setColor(if (surah.number == currentSurah) WarshPalette.surfaceHigh else android.graphics.Color.TRANSPARENT)
                    cornerRadius = dp(11).toFloat()
                }
                setOnClickListener { goToPage(surah.page); sheet.dialog.dismiss() }
            }
            val badge = text(surah.number.toString(), 15f,
                if (surah.number in favorites) 0xFF4C351C.toInt() else WarshPalette.ink, bold = surah.number in favorites).apply {
                gravity = Gravity.CENTER
                background = if (surah.number in favorites) GradientDrawable().apply {
                    setColor(WarshPalette.favBadge); shape = GradientDrawable.OVAL
                } else GradientDrawable().apply {
                    setColor(android.graphics.Color.TRANSPARENT); setStroke(dp(1), WarshPalette.surahBadge); shape = GradientDrawable.OVAL
                }
                setOnClickListener {
                    val next = favorites().toMutableSet()
                    if (!next.add(surah.number)) next.remove(surah.number)
                    saveFavorites(next)
                    sheet.dialog.dismiss()
                    showSurahs(favoriteOnly)
                }
            }
            row.addView(badge, LinearLayout.LayoutParams(dp(44), dp(44)))
            row.addView(text("سورة ${surah.name}", 21f, WarshPalette.gold).apply {
                gravity = Gravity.CENTER
                maxLines = 1
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(8); marginEnd = dp(8)
            })
            row.addView(text(if (surah.number in madaniSurahs) "مدنية" else "مكية", 12f, WarshPalette.ink).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(WarshPalette.surahBadge); cornerRadius = dp(10).toFloat() }
                setPadding(dp(10), dp(6), dp(10), dp(6))
            })
            if (surah.number == currentSurah) currentRow = row
            list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)))
        }
        scroll.addView(list)
        surface.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        sheet.body.addView(surface, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val focus = currentRow
        if (focus != null) {
            scroll.post {
                val centre = (scroll.height - focus.height) / 2
                scroll.scrollTo(0, (focus.top - centre).coerceAtLeast(0))
            }
        }
    }

    private fun showPagePicker() {
        var target = currentPage()
        val sheet = createSheet("")
        sheet.body.setPadding(dp(22), dp(18), dp(22), dp(0))
        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val bookmarkKey = "bookmark_page"
        fun bookmarked() = prefs.getInt(bookmarkKey, 0) == target
        setPickerIcon(sheet.action, if (bookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)

        val preview = text("", 22f, WarshPalette.strong).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setLineSpacing(dp(8).toFloat(), 1f)
        }
        val ruler = PageRulerView(this, target, pages.size, setOf(prefs.getInt(bookmarkKey, 0))) { value ->
            target = value
            updatePagePreview(preview, sheet, target)
            setPickerIcon(sheet.action, if (bookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
        }
        sheet.action.setOnClickListener {
            prefs.edit().putInt(bookmarkKey, if (bookmarked()) 0 else target).apply()
            ruler.setBookmarks(if (bookmarked()) setOf(target) else emptySet())
            setPickerIcon(sheet.action, if (bookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
        }
        sheet.body.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)))
        sheet.body.addView(ruler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(108)).apply {
            topMargin = dp(8); bottomMargin = dp(12)
        })
        // «الصفحة 47»: الكلمة أولا ثم الرقم على نفس السطر، كما في التطبيق السابق.
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val titleWord = text("الصفحة", 24f, WarshPalette.accent).apply { gravity = Gravity.CENTER }
        val titleNumber = text("", 21f, WarshPalette.accent).apply { gravity = Gravity.CENTER }
        titleRow.addView(titleWord, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        titleRow.addView(titleNumber, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        val surah = text("", 17f, WarshPalette.muted).apply { gravity = Gravity.CENTER }
        sheet.body.addView(titleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)))
        sheet.body.addView(surah, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)))
        val spacer = View(this)
        sheet.body.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val previous = stepButton(R.drawable.ic_arrow_left, target < pages.size)
        val go = goButton()
        val next = stepButton(R.drawable.ic_arrow_right, target > 1)
        actions.addView(previous, LinearLayout.LayoutParams(dp(54), dp(54)))
        actions.addView(go, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(12); marginEnd = dp(12) })
        actions.addView(next, LinearLayout.LayoutParams(dp(54), dp(54)))
        previous.setOnClickListener {
            if (target < pages.size) {
                target++; ruler.setPage(target); updatePagePreview(preview, sheet, target)
                previous.alpha = 1f; next.alpha = if (target > 1) 1f else 0.45f
            }
        }
        next.setOnClickListener {
            if (target > 1) {
                target--; ruler.setPage(target); updatePagePreview(preview, sheet, target)
                next.alpha = 1f; previous.alpha = if (target < pages.size) 1f else 0.45f
            }
        }
        go.setOnClickListener { goToPage(target); sheet.dialog.dismiss() }
        sheet.body.addView(actions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(4) })
        updatePagePreview(preview, sheet, target)
    }

    private fun updatePagePreview(preview: TextView, sheet: Sheet, page: Int) {
        val meta = pageMeta.getOrNull(page - 1)
        preview.text = meta?.preview.orEmpty()
        // The page title and surah name use the same calm accent/muted pair as the reference picker.
        val titleRow = sheet.body.getChildAt(2) as? LinearLayout
        val titleNumber = titleRow?.getChildAt(1) as? TextView
        val surah = sheet.body.getChildAt(3) as? TextView
        titleNumber?.text = MushafPageView.arabicDigits(page)
        surah?.text = meta?.surahName.orEmpty()
    }

    private fun showHizbPicker() {
        var target = pageMeta.getOrNull(currentPage() - 1)?.hizb ?: 1
        val sheet = createSheet("", bodyTop = 4)
        sheet.body.setPadding(dp(22), dp(18), dp(22), dp(0))
        val prefs = getSharedPreferences("mushaf", MODE_PRIVATE)
        val bookmarkKey = "bookmark_hizb"
        fun isBookmarked() = prefs.getInt(bookmarkKey, 0) == target
        setPickerIcon(sheet.action, if (isBookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
        val ruler = HizbRulerView(this, target, hizbs.size) { value ->
            target = value
            updateHizbPreview(sheet, target)
            setPickerIcon(sheet.action, if (isBookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
        }
        ruler.setBookmarkedHizb(prefs.getInt(bookmarkKey, 0))
        sheet.action.setOnClickListener {
            prefs.edit().putInt(bookmarkKey, if (isBookmarked()) 0 else target).apply()
            ruler.setBookmarkedHizb(prefs.getInt(bookmarkKey, 0))
            setPickerIcon(sheet.action, if (isBookmarked()) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
        }
        // عجلة الأحزاب بعرض 60% من النافذة، كما في التطبيق السابق.
        val rulerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        rulerRow.addView(View(this), LinearLayout.LayoutParams(0, dp(320), 0.2f))
        rulerRow.addView(ruler, LinearLayout.LayoutParams(0, dp(320), 0.6f))
        rulerRow.addView(View(this), LinearLayout.LayoutParams(0, dp(320), 0.2f))
        sheet.body.addView(rulerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)))
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val titleWord = text("الحزب", 24f, WarshPalette.accent).apply { gravity = Gravity.CENTER }
        val titleNumber = text("", 21f, WarshPalette.accent).apply { gravity = Gravity.CENTER }
        titleRow.addView(titleWord, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        titleRow.addView(titleNumber, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        val info = text("", 15f, WarshPalette.muted).apply { gravity = Gravity.CENTER; setLineSpacing(dp(3).toFloat(), 1f) }
        sheet.body.addView(titleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply { topMargin = dp(10) })
        sheet.body.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
        val spacer = View(this)
        sheet.body.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val go = goButton()
        go.setOnClickListener { hizbs.getOrNull(target - 1)?.let { goToPage(it.page) }; sheet.dialog.dismiss() }
        sheet.body.addView(go, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(4) })
        updateHizbPreview(sheet, target)
    }

    private fun updateHizbPreview(sheet: Sheet, number: Int) {
        val info = hizbs.getOrNull(number - 1)
        ((sheet.body.getChildAt(1) as? LinearLayout)?.getChildAt(1) as? TextView)?.text = MushafPageView.arabicDigits(number)
        (sheet.body.getChildAt(2) as? TextView)?.text = info?.let {
            "سورة ${it.surahName} — الآية ${MushafPageView.arabicDigits(it.ayah)} — صفحة ${MushafPageView.arabicDigits(it.page)}"
        } ?: "غير متوفر"
    }

    /** زر خطوة دائري 54dp: خلفية accent عند الإتاحة وsurfaceHigh عند التعطيل، كما في التصميم السابق. */
    private fun stepButton(iconRes: Int, enabled: Boolean): android.widget.ImageView =
        android.widget.ImageView(this).apply {
            setImageResource(iconRes)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (enabled) WarshPalette.accent else WarshPalette.surfaceHigh)
            }
            if (!enabled) alpha = 0.45f
            setPadding(dp(15), dp(15), dp(15), dp(15))
        }

    private fun roundButton(label: String): TextView = text(label, 28f, Color.WHITE, bold = true).apply {
        gravity = Gravity.CENTER
        background = rounded(WarshPalette.accent, 50f)
    }

    private fun goButton(): TextView = text("انتقال", 21f, WarshPalette.accent, bold = true).apply {
        gravity = Gravity.CENTER
        background = rounded(WarshPalette.surahBadge, 50f)
    }

    private fun setPickerIcon(view: android.widget.ImageView, drawableId: Int) {
        view.setImageResource(drawableId)
        view.contentDescription = if (drawableId == R.drawable.ic_heart_filled || drawableId == R.drawable.ic_heart_outline) "تصفية المفضلة" else "الإشارة المرجعية"
    }

    private fun updatePageText(page: Int): String {
        val meta = pageMeta.getOrNull(page - 1)
        return "الصفحة ${MushafPageView.arabicDigits(page)} — ${meta?.surahName.orEmpty()}"
    }

    private fun favorites(): Set<Int> = getSharedPreferences("quran_settings", MODE_PRIVATE)
        .getStringSet("favorites", emptySet())?.mapNotNull(String::toIntOrNull)?.toSet() ?: emptySet()

    private fun saveFavorites(values: Set<Int>) {
        getSharedPreferences("quran_settings", MODE_PRIVATE).edit()
            .putStringSet("favorites", values.map(Int::toString).toSet()).apply()
    }

    private fun surahForPage(page: Int): SurahInfo? = surahs.lastOrNull { it.page <= page }
    private fun currentPage(): Int = pages.getOrNull(pager.currentItem)?.number ?: 1

    private fun goToPage(page: Int) {
        if (pages.isNotEmpty()) pager.setCurrentItem(page.coerceIn(1, pages.size) - 1, false)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun sheetBackground(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.rgb(253, 251, 247))
        cornerRadii = floatArrayOf(dp(34).toFloat(), dp(34).toFloat(), dp(34).toFloat(), dp(34).toFloat(), 0f, 0f, 0f, 0f)
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp.toInt()).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private val madaniSurahs = setOf(2, 3, 4, 5, 8, 9, 13, 22, 24, 33, 47, 48, 49, 55, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 76, 98, 99, 110)

    class PageVH(val view: MushafPageView) : RecyclerView.ViewHolder(view)
}
