package com.temzit.quran

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.AyahPeekWindow
import com.temzit.quran.oldui.BarMetrics
import android.media.AudioManager
import com.temzit.quran.oldui.QuranSearch
import com.temzit.quran.oldui.SearchGlyph
import com.temzit.quran.oldui.SearchSheet
import com.temzit.quran.oldui.DarkPalette
import com.temzit.quran.oldui.Palette
import com.temzit.quran.oldui.GearGlyph
import com.temzit.quran.oldui.HizbPickerWindow
import com.temzit.quran.oldui.LightPalette
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.PagePickerWindow
import com.temzit.quran.oldui.SettingsWindow
import com.temzit.quran.oldui.SurahPickerWindow
import com.temzit.quran.oldui.THEME_DARK
import com.temzit.quran.oldui.THEME_KEY
import com.temzit.quran.oldui.THEME_LIGHT
import com.temzit.quran.oldui.TabCaption
import com.temzit.quran.oldui.TabValue
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface
import com.temzit.quran.oldui.hizbOrdinal
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxHeight

/**
 * الشاشة التي تجمع صفحاته (MushafPageView عبر AndroidView، بلا أي تغيير في رسمها)
 * مع نوافذ التطبيق السابق نفسها (سور، أحزاب، صفحة، إعدادات) وشريطه.
 *
 * النوافذ تُرسم داخل طبقة داخل مساحة الصفحة (WindowLayer كما في التطبيق السابق)،
 * لا في نافذة Dialog، فالشريط السفلي يبقى ظاهرا والنافذة تنتهي عند حدوده.
 */
@Composable
fun ComposeMushaf(
    pages: List<PageData>,
    surahs: List<SurahInfo>,
    hizbs: List<HizbInfo>,
    pageMeta: List<PageMeta>,
    initialPage: Int,
    onPageSelected: (Int) -> Unit,
    // لمسة حقيقية على الشاشة، تُقرأ في النشاط قبل توزيعها (انظر ComposeMushafActivity).
    onRegisterPageTap: ((() -> Unit)?) -> Unit = {},
) {
    val context = LocalContext.current
    val rootView = LocalView.current
    val prefs = remember { context.getSharedPreferences("mushaf", Context.MODE_PRIVATE) }
    // المظهر: نفس مفتاح التطبيق السابق (quran_settings / theme_mode) ونفس القيم.
    var themeMode by remember { mutableStateOf(loadThemeMode(context)) }
    val dark = when (themeMode) {
        THEME_DARK -> true
        THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    val pal = if (dark) DarkPalette else LightPalette
    val landscapeNow = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // الصفحة اللي كنبداو منها: المحفوظة ف الإعدادات، ماشي اللي كانت فاش تحل التطبيق. هكذا
    // الدوران من الأفقي للعمودي (و العكس) كيرجع لنفس الصفحة، و حتى إلا تعاود خلق النشاط.
    val startPage = prefs.getInt("last_page", initialPage).coerceIn(1, pages.size)
    // خط الأسماء ف نافذتي السور و الصفحة: نفس خط نص التطبيق السابق (UthmanicWarsh) من الحزمة.
    val listFont = remember {
        val f = File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }
    var favorites by remember { mutableStateOf(loadFavorites(context)) }
    // فلتر المفضلة في نافذة السور، وعلامات الصفحات والحزب، وحالة إظهار الشريطين، وسجل العطل السابق.
    var favoriteOnly by remember { mutableStateOf(false) }
    // بطاقة الإرشاد ف نافذة السور: الحالة ف Compose باش تختفي ف الحين، و محفوظة ف التفضيلات
    // باش ما ترجعش لا ف التشغيل الجاي لا ف صفحة أخرى. (كانت كتقرا من التفضيلات بلا حالة،
    // فالضغط على × كان كيكتب و ما كيتبدلش والو ف الشاشة.)
    var surahHintDismissed by remember { mutableStateOf(prefs.getBoolean("surah_hint_dismissed", false)) }
    var bookmarkPages by remember { mutableStateOf(loadBookmarkedPages(context)) }
    var bookmarkHizb by remember { mutableIntStateOf(loadBookmarkHizb(context)) }
    var chromeVisible by remember { mutableStateOf(true) }
    // المقترح 3: بطاقة الإيماءات مرة وحدة ف أول فتح، و تلميح مرة وحدة عند أول إخفاء للشريطين.
    var gesturesOpen by remember { mutableStateOf(!prefs.getBoolean("gestures_seen", false)) }
    var barsHint by remember { mutableStateOf(false) }
    // المقترح 9: «إبقاء الشاشة مضاءة». الافتراضي مطفي، و كيتطبق دغيا على النافذة.
    var keepScreenOn by remember { mutableStateOf(prefs.getBoolean("keep_screen_on", false)) }
    // المقترح 8: قبل أول تشغيل لسورة غير محفوظة، سؤال بالحجم: «تنزيل وتشغيل» ولا «تشغيل بلا حفظ».
    var wifiOnly by remember { mutableStateOf(prefs.getBoolean("wifi_only", false)) }
    // سطر حزمة المصحف ف الإعدادات: الحالة و الحجم على الديسك.
    val packLine = remember {
        if (!MushafPack.isInstalled(context)) "غير مثبتة"
        else "مثبتة · " + formatSize(MushafPack.dir(context).walkTopDown().filter { it.isFile }.sumOf { it.length() })
    }
    androidx.compose.runtime.DisposableEffect(keepScreenOn) {
        val w = (context as? android.app.Activity)?.window
        if (keepScreenOn) w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { }
    }
    // الشريط السفلي عندو جوج وجوه: الوجه العادي (السورة/الصفحة/الحزب) و وجه السماع
    // (اللي كيتسمع، تشغيل/إيقاف، التكرار). السحب الأفقي على الشريط بوحدو كيبدل بيناتهم،
    // فالصفحة كتحافظ على لمساتها و سحبها كيف ما كان.
    var barSet by remember { mutableIntStateOf(0) }
    var barDrag by remember { mutableFloatStateOf(0f) }
    // اختيار السماع من الشريط: الصفحة (افتراضي)، السورة كاملة، ولا آيات محددة.
    var listenScope by remember { mutableStateOf("الصفحة") }
    // منين نرجعو من نافذة القراء: للإعدادات ولا لنافذة السماع.
    var reciterReturn by remember { mutableStateOf("") }
    var rangeFrom by remember { mutableIntStateOf(0) }
    var rangeTo by remember { mutableIntStateOf(0) }
    // ارتفاع الشريط السفلي المقيس: النافذة تتوقف عنده بالضبط، لا قبله و لا تحته.
    var barPx by remember { mutableFloatStateOf(0f) }
    // المقترح 4: العطل كيتقرا مرة وحدة و كيتمحى دغيا، فما كيبانش مرتين. النص كيبقى ف الذاكرة
    // باش «نسخ التفاصيل» و «عرض التفاصيل» يخدمو، و ما بقاش يتحل عند كل فتحة.
    var crashLog by remember { mutableStateOf(CrashLog.read(context)?.also { CrashLog.clear(context) }) }
    var crashDetails by remember { mutableStateOf(false) }
    // الاستماع: مشغل واحد للشاشة، شريط فوق الشريط السفلي، و قارئ محفوظ في الإعدادات.
    val player = remember { RecitationPlayer(context) }
    // «السورة التالية» كتحتاج اسم السورة من رقمها.
    SideEffect { player.surahNameOf = { n -> surahs.firstOrNull { it.number == n }?.name ?: "" } }
    var pendingPlay by remember { mutableStateOf<Triple<Reciter, Int, String>?>(null) }
    var pendingSize by remember { mutableStateOf(-1L) }
    val requestPlay: (Reciter, Int, String) -> Unit = { r, n, name ->
        if (player.isSaved(r, n)) {
            player.play(r, n, name)
        } else {
            pendingSize = -1L
            pendingPlay = Triple(r, n, name)
        }
    }
    var playing by remember { mutableStateOf(false) }
    var playerTitle by remember { mutableStateOf("") }
    var playerArtist by remember { mutableStateOf("") }
    var reciter by remember { mutableStateOf(reciterByKey(prefs.getString("reciter", null))) }
    var downloadsTick by remember { mutableIntStateOf(0) }
    val notifyPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    fun askNotifyOnce() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    DisposableEffect(Unit) {
        player.onState = { p, t, a ->
            playing = p; playerTitle = t; playerArtist = a
        }
        // فصل السماعات كيوقف التلاوة (كما في التطبيق السابق).
        val noisy = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, i: android.content.Intent?) {
                if (i?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) player.stop()
            }
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(context, noisy,
                android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        PlayerBridge.onToggle = { player.toggle() }
        PlayerBridge.onStop = { player.stop() }
        onDispose {
            runCatching { context.unregisterReceiver(noisy) }
            PlayerBridge.onToggle = null
            PlayerBridge.onStop = null
            player.stop()
        }
    }
    // الضغطة المطولة على اسم السورة: حالتها و إيماءتها و نافذتها ف SurahTitlePress.kt.
    val surahPress = rememberSurahTitlePress()
    // اسم السورة كما كيرسمه الخط → رقمها (خط الأسماء كيرسم بالرقم).
    val surahTitleNumbers = remember(surahs) {
        surahs.associate { MushafPageView.nameFontText(it.name) to it.number }
    }
    // الوضع الأفقي: شاشة مستقلة ف LandscapeReader.kt، بنفس الصفحة و نفس الرسم. القرار
    // كيتاخد هنا قبل أي سطر من القارئ العمودي؛ إلا كانت الشاشة عمودية كيدوز نفس المسار
    // كيما كان، بلا شي تبديل.
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // الهامش كيقرا اللون من LocalPalette: بلا هاد السطر كان كيرجع للوحة الفاتحة، فاسم
        // السورة و الرقم كانو كيتكتبو بالحبر الغامق فوق ورقة غامقة = ما كاينينش ف الوضع الداكن.
        CompositionLocalProvider(LocalPalette provides pal, LocalLayoutDirection provides LayoutDirection.Rtl) {
            LandscapeReader(
                pages = pages,
                surahs = surahs,
                pageMeta = pageMeta,
                pal = pal,
                startPage = startPage,
                startOffsetPx = prefs.getInt("landscape_offset", 0),
                onOffsetSaved = { px -> prefs.edit().putInt("landscape_offset", px).apply() },
                surahTitleNumbers = surahTitleNumbers,
                onPageSelected = onPageSelected,
            )
        }
        return
    }
    // مقاس مساحة الصفحة بالبكسل، للضغط المطوّل على سطر عنوان السورة.
    var pageBox by remember { mutableStateOf(IntSize.Zero) }
    val topPadPx = with(LocalDensity.current) { Dp(48f).toPx() }
    // البحث: حالته و زرّه و نتائجه ف SearchFeature.kt. شرح الكلمة: WordGloss.kt.
    // النقر على الآية لشرح كلماتها: AyahGloss.kt، ف الوضع العمودي وحده.
    val ayahGloss = rememberAyahGlossState(context)
    // حزمة التفسير: الحالة ف الواجهة فقط، و التنزيل ف خيط الخلفية (TafsirPack.kt).
    var tafsirPackBusyId by remember { mutableStateOf<String?>(null) }
    var tafsirPackProgress by remember { mutableIntStateOf(0) }
    var tafsirPackError by remember { mutableStateOf<String?>(null) }
    var tafsirPackErrorId by remember { mutableStateOf<String?>(null) }
    var tafsirPackTick by remember { mutableIntStateOf(0) }
    // التلاوة كتكمل فاش كتسد نافذة الشرح، و كتوقف فاش كتسد الشاشة.
    DisposableEffect(Unit) { onDispose { ayahGloss.audio?.stop() } }
    // نافذة الشرح كتحل فوق الشريط السفلي: الشريط كيبان معاها دايما، حتى إلا كان مخفي قبل.
    LaunchedEffect(ayahGloss.open) { if (ayahGloss.open) chromeVisible = true }
    // تشخيص للـdebug: نافذة الشرح على آية معينة من الـintent (الفحص ف CI).
    LaunchedEffect(AyahGlossProbe.token) {
        if (!com.temzit.quran.BuildConfig.DEBUG) return@LaunchedEffect
        val spec = AyahGlossProbe.spec ?: return@LaunchedEffect
        val parts = spec.split(":")
        val su = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return@LaunchedEffect
        val ay = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return@LaunchedEffect
        ayahGloss.forceOpen?.invoke(su, ay)
    }
    val portrait = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
    val search = rememberSearchState(context)
    val gloss = rememberGlossState()
    // لمسة على الصفحة: مسارين يوصلان لنفس التبديل، وأي واحد منهما يشتغل على الجهاز يكفي.
    // مسار Compose (pointerInput تحت) ومسار النشاط (onPageTap، يقرأ اللمسة قبل توزيعها).
    // تبديل واحد فقط كل 250 مللي ثانية، فلا تنقلب الحالة مرتين من لمسة واحدة.
    var lastToggleAt by remember { mutableLongStateOf(0L) }
    var page by remember { mutableIntStateOf(startPage) }
    // تشخيص للـdebug وحدو: طبع الأسطر اللي كانت كتوسط بقاعدة العرض، باش نعرفو بالضبط شنو
    // تبدّل ف الصفحات كاملة بعد ما ولّى كل سطر كيتمدّد.
    if (com.temzit.quran.BuildConfig.DEBUG && ReaderProbe.scanJustify) {
        LaunchedEffect(pages) {
            val hits = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                JustifyProbe.scan(pages, { n -> MushafRepository.pageTypeface(context, n) },
                    { n -> pages.getOrNull(n - 1)?.centeredLineIndices ?: emptySet() })
            }
            android.util.Log.i("JUSTIFY", "lines that change: ${hits.size} on ${hits.map { it.page }.distinct().size} pages")
            for (h in hits.take(200)) android.util.Log.i("JUSTIFY", "page=${h.page} line=${h.line} ratio=${"%.3f".format(h.ratio)}")
            ReaderProbe.scanJustify = false
        }
    }
    var tab by remember { mutableStateOf("الصفحة") }
    var window by remember { mutableStateOf("") }
    // نافذة وحدة فوق الصفحة: إلا كانت نبذة السورة محلولة (من الضغطة المطولة على اسم السورة
    // ولا من زر «موضوعات السورة» داخل نافذة السور) و تحلّات نافذة من الشريط، النبذة كتسد
    // قبل. بلا هاد السطر، الشريط كيبقى شغال فوق النافذة، فكيولّيو جوج نوافذ مرسومين واحد
    // فوق الآخر — و هو العطب اللي شافو المستخدم: نافذة السور تحت و النبذة فوقها.
    // النبذة اللي كتحل من داخل نافذة السور كتبقى فوقها و كترجع ليها فاش كتسد (window ما تبدلش).
    LaunchedEffect(window) {
        if (window.isNotEmpty() && surahPress.surah > 0) surahPress.close()
    }
    // الهدف المؤقت ديال النافذتين: الصفحة و الحزب اللي كيبينو دابا قبل «انتقال».
    // بلا هاد الحالة، onTarget كان فارغ و الهدف ما كيتبدلش، ف«انتقال» كيرجع لنفس الصفحة.
    var pageTarget by remember { mutableIntStateOf(startPage) }
    var hizbTarget by remember { mutableIntStateOf(pageMeta.getOrNull(startPage - 1)?.hizb ?: 1) }
    val pagerState = rememberPagerState(initialPage = page - 1) { pages.size }
    val scope = rememberCoroutineScope()

    // تبديل الشريطين: مسار واحد للحالة، يستدعيه مسار Compose ومسار النشاط.
    // التبديل يقع مرة واحدة كل 250 مللي ثانية، فلمسة واحدة لا تقلب الحالة مرتين.
    val toggleChrome: () -> Unit = {
        if (!search.open && window.isEmpty() && !ayahGloss.open) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastToggleAt > 250) {
                lastToggleAt = now
                chromeVisible = !chromeVisible
                // تلميح لمرة وحدة عند أول إخفاء: «لمسة أخرى تعيد الأشرطة».
                if (!chromeVisible && !prefs.getBoolean("bars_hint_seen", false)) {
                    prefs.edit().putBoolean("bars_hint_seen", true).apply()
                    barsHint = true
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onRegisterPageTap(toggleChrome)
        onDispose { onRegisterPageTap(null) }
    }
    // زر الرجوع: كل ميزة عندها زر الرجوع ديالها ف ملفها؛ هنا غير نافذة القارئ.
    BackHandler(enabled = window.isNotEmpty()) { window = "" }

    // شريطا النظام: نفس خلفية التطبيق، و المحتوى كيدوز تحتهم (قاعدة كل تطبيقاته).
    // كان شريط التنقل كياخد لون الشريط السفلي، فكان كيبان شريط بلون آخر تحت الصفحة.
    SideEffect {
        (rootView.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, rootView).apply {
                // أيقونات الشريطين: داكنة على الفاتح، فاتحة على الداكن.
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            // شريط الحالة: خلفية التطبيق ف الحالتين.
            @Suppress("DEPRECATION")
            w.statusBarColor = pal.bg.toArgb()
            // شريط التنقل: ف العمودي كياخد لون الشريط السفلي، حيت الشريط السفلي ملتصق بأسفل
            // الشاشة و مساحة الزر (الپيل) كتكمل بلونه. كان كياخد لون الخلفية، فكان كيبان
            // شريط أفتح تحت الشريط السفلي. ف الأفقي كيبقى لون الصفحة، حيت الصفحة كتمتد تحته.
            @Suppress("DEPRECATION")
            w.navigationBarColor =
                (if (landscapeNow) pal.bg else pal.bottomBar).toArgb()
            w.isNavigationBarContrastEnforced = false
        }
    }

    // تظليل الآية اللي جينا ليها من البحث: صفحة، سطر أول، glyph أول، سطر آخر، glyph آخر.
    // كيبقى حتى تبدل الصفحة أو تلمس، ماشي بمؤقت.
    var mark by remember { mutableStateOf<IntArray?>(null) }

    // الصفحة الحالية تُقرأ في تأثير، لا أثناء التركيب، حتى لا تُعاد النوافذ كل إطار.
    LaunchedEffect(pagerState.currentPage) {
        val current = pages.getOrNull(pagerState.currentPage)?.number ?: return@LaunchedEffect
        if (current != page) {
            page = current
            // تبديل الصفحة كيشيل التظليل: علامة آية ف صفحة أخرى ما كتبقاش معلقة.
            if (mark != null && mark!![0] != current) mark = null
            onPageSelected(current)
        }
    }

    // فتح آية من نتيجة بحث: نروح لصفحتها و نسد البحث.
    val openAyah: (Ayah) -> Unit = { ayah ->
        // التظليل كيتحسب من الخريطة اللي مع التطبيق: صفحة، سطر أول، glyph أول، سطر آخر، glyph آخر.
        mark = AyahLines.forAyah(context, ayah.surah, ayah.number)
        scope.launch { pagerState.scrollToPage((ayah.page - 1).coerceIn(0, pages.size - 1)) }
        search.close()
    }

    // القراءة هنا، ماشي داخل update ديال AndroidView: الحالة اللي كتقرا غير داخل update ما كتتبعش،
    // فالتغيير ديالها ما كيعاودش التركيب و الـ View ما كيوصلوهش التظليل (هاداش علاش ما بان والو ف 1.48).
    val markNow = mark

    CompositionLocalProvider(LocalPalette provides pal, LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = pal.bg,
            // الشريطان كيدوزو فوق المحتوى: بلا هاد السطر الـScaffold كيدفع الصفحة عليهم و كيرجع
            // الشريط بلون آخر تحت الصفحة.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                // الشريط السفلي يختفي مع لمسة على الصفحة، ويظهر بلمسة أخرى (كما في التطبيق السابق).
                // و فوقه شريط المشغل مادام كاين شي تلاوة مشغلة.
                // الشريط يُقاس هنا (BarMetrics) فتتوقف النوافذ عند حده العلوي، ويُرسم فوق طبقة النوافذ (zIndex)
                // فما كتغطيه حتى شي نافذة و ما كتظلمو: سطوعه المعتاد محفوظ.
                Column(Modifier.zIndex(2f).navigationBarsPadding().onGloballyPositioned {
                    val h = it.size.height.toFloat()
                    BarMetrics.heightPx = h
                    if (h != barPx) barPx = h
                }) {
                    if (playerTitle.isNotEmpty()) {
                        PlayerBar(playing = playing, title = playerTitle, artist = playerArtist, pal = pal,
                            onToggle = { player.toggle() }, onStop = { player.stop() },
                            positionMs = player.position, durationMs = player.duration,
                            onSeek = { player.seekTo(it) },
                            onPrev = { player.skip(-1) }, onNext = { player.skip(1) })
                    }
                // بلاصة الشريط السفلي كتبقى محفوظة حتى فاش كيتخبى: الارتفاع ما كيتبدلش،
                // فالتباعد بين السطور كيبقى هو هو، ظاهر الشريط أو مخفي.
                Box(Modifier.fillMaxWidth().height(Dp(81f)).pointerInput(Unit) {
                    // غير السحب اللي كيبدا ف الشريط. العتبة 48dp باش اللمسة ما تبدلش الوجه.
                    val th = 48.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { barDrag = 0f },
                        onDragCancel = { barDrag = 0f },
                        onDragEnd = {
                            if (kotlin.math.abs(barDrag) > th) barSet = if (barSet == 0) 1 else 0
                            barDrag = 0f
                        },
                        onHorizontalDrag = { change, dx -> barDrag += dx; change.consume() },
                    )
                }) {
                androidx.compose.animation.AnimatedVisibility(visible = chromeVisible,
                    enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                Column {
                    HorizontalDivider(color = pal.bottomBarLine, thickness = Dp(1f))
                    if (barSet == 0) NavigationBar(containerColor = pal.bottomBar, modifier = Modifier.height(Dp(80f))) {
                        listOf("الحزب", "الصفحة", "السورة").forEach { name ->
                            val selected = tab == name
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    tab = name
                                    WindowOpenTiming.tap(name)
                                    val next = if (window == name) "" else name
                                    // كل مرة كتحل النافذة كتبدا من الصفحة/الحزب اللي هو دابا.
                                    if (next == "الصفحة") pageTarget = page
                                    if (next == "الحزب") hizbTarget = pageMeta.getOrNull(page - 1)?.hizb ?: 1
                                    window = next
                                },
                                icon = { TabValue(value = tabValue(name, page, pageMeta), selected = selected, pal = pal) },
                                label = { TabCaption(caption = name, selected = selected, pal = pal) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = pal.accent, selectedTextColor = pal.accent,
                                    indicatorColor = pal.barIndicator,
                                    unselectedIconColor = pal.barMuted, unselectedTextColor = pal.barMuted,
                                ),
                            )
                        }
                    } else {
                        val curSurah = pageMeta.getOrNull(page - 1)?.surah ?: 0
                        val curName = surahs.firstOrNull { it.number == curSurah }?.name ?: ""
                        val curAyahs = surahs.firstOrNull { it.number == curSurah }?.ayahs ?: 0
                        // «تشغيل» كيبدا اللي مختار ف الشريط: الصفحة، السورة، ولا مدى الآيات.
                        val startListening: () -> Unit = {
                            when {
                                listenScope == "السورة" && curSurah > 0 ->
                                    requestPlay(reciter, curSurah, curName)
                                listenScope == "آيات محددة" && curSurah > 0 -> {
                                    var a = rangeFrom.coerceAtLeast(1)
                                    var b = rangeTo.coerceAtLeast(a)
                                    if (curAyahs > 0) { a = a.coerceAtMost(curAyahs); b = b.coerceAtMost(curAyahs) }
                                    if (b < a) b = a
                                    val tracks = (a..b).map { curSurah to it }
                                    if (tracks.isNotEmpty())
                                        ayahGloss.audio?.play(reciter.key, tracks, "سورة $curName، الآيات $a-$b")
                                }
                                else -> {
                                    val tracks = ayahGloss.resolver?.ayahsOnPage(page)
                                        ?.map { it.surah to it.number }.orEmpty()
                                    if (tracks.isNotEmpty())
                                        ayahGloss.audio?.play(reciter.key, tracks, "صفحة $page")
                                }
                            }
                        }
                        AudioBar(
                            pal = pal,
                            audio = ayahGloss.audio,
                            surahPlayer = player,
                            surahActive = playerTitle.isNotEmpty(),
                            surahPlaying = playing,
                            scopeLabel = listenScope,
                            onOpenScope = { window = "السماع" },
                            onStart = startListening,
                        )
                    }
                }
                }
                }
                }
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                // مساحة الصفحة وحدها: النافذة تصعد داخلها بارتفاع محتواها، والشريط يبقى ظاهرا تحتها.
                Box(Modifier.fillMaxSize()) {
                    // لمسة واحدة على الصفحة تبدّل الشريطين: تختفي في القراءة وترجع بلمسة أخرى، كما في التطبيق
                    // السابق. اللمسة على الشريط نفسه لا تصل إلى هنا، والسحب يبقى للسحب بين الصفحات.
                    // المساحة تعود للصفحة عندما يختفي الشريطان، والرسم نفسه ما يمسش.
                    Box(Modifier.fillMaxSize()
                        .onSizeChanged { pageBox = it }
                        // لمسة واحدة: الشريطين. ما كتستهلكش السحب، فالسحب بين الصفحات كيبقى
                        // للـpager كما كان.
                        .pointerInput(Unit) { detectTapGestures { mark = null; toggleChrome() } }
                        // نقرة على نص آية: نافذة شرح كلماتها (AyahGloss.kt). ما كتاخدش النقرة
                        // إلا إلا كان تحت الإصبع نص آية، فالشريطين كيتبدلو بالنقرة على الفراغ.
                        .ayahGlossTap(
                            state = ayahGloss,
                            context = context,
                            pages = pages,
                            pageIndex = { pagerState.currentPage },
                            box = { pageBox },
                            padTopPx = topPadPx,
                            enabled = portrait,
                        )
                        // الضغط المطوّل على اسم السورة: الإيماءة و حالتها ف SurahTitlePress.kt.
                        .surahTitleLongPress(
                            pages = pages,
                            surahs = surahs,
                            currentPage = { pagerState.currentPage },
                            box = { pageBox },
                            padTopPx = topPadPx,
                            state = surahPress,
                        )
                        // بلاصة الشريط العلوي (زر البحث و الإعدادات) كتبقى محفوظة دايما، حتى
                        // فاش كيتخبى الشريط: التباعد كيتحسب قبل، و هاد الشريط كيبقى هامش فارغ.
                        .padding(top = TOP_BAR_SLOT)) {
                    // بلا رسم مسبق للجار: الـpager كيرسم الصفحة الحية و اللي كتدخل كتتركب فاش كتبدا
                    // السحبة. (beyondViewportPageCount = 1 خرب الرسم كليا ف هاد النسخة، فتحيد.)
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
                        val pd = pages[index]
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            // الصفحة كتتعطى للـ View فاش كيتخلق، ماشي غير فـ update: هكذا أول إطار ديال
                            // الصفحة اللي كتجي مع السحبة كيكون فيه النص، ماشي سطح خاوي.
                            factory = { ctx ->
                                MushafPageView(ctx).also { v ->
                                    v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
                                    v.setPage(
                                        pd.number,
                                        pd.lines,
                                        pd.centeredLineIndices,
                                        MushafRepository.pageTypeface(context, pd.number),
                                        MushafRepository.basmalaTypeface(context, pd.number),
                                    )
                                }
                            },
                            update = { view ->
                                // اللونان فقط يتبعان المظهر؛ الرسم نفسه (الأسطر، القياسات، الخط) ما تبدلش.
                                view.setColors(pal.bg.toArgb(), pal.ink.toArgb())
                                // كل بداية سورة ف الصفحة كتاخد زخرفتها (سطر البسملة هو موضع البداية).
                                view.setSurahHeaders(headerLinesFor(pd, surahs), headerNamesFor(pd, surahs))
                                // خط الأسماء كيرسم بالرقم: كنعطيوه اسم السورة → رقمها.
                                view.setTitleNumbers(surahTitleNumbers)
                                view.setMarkColor(pal.accent.copy(alpha = 0.34f).toArgb())
                                val m = markNow
                                if (m != null && m[0] == pd.number) view.setMark(m[1], m[2], m[3], m[4]) else view.clearMark()
                                view.setPage(
                                    pd.number,
                                    pd.lines,
                                    pd.centeredLineIndices,
                                    MushafRepository.pageTypeface(context, pd.number),
                                    MushafRepository.basmalaTypeface(context, pd.number),
                                )
                            },
                        )
                    }
                    }
                    // جوج صفحات حقيقيتين (اللي قبل و اللي من بعد) فـViewGroup: كيقيسهم و كيplatzيهم
                    // بحدود صريحة و كيقصهم بـclipChildren ديال أندرويد. الجيران كيبانو غير فالبلاصة
                    // اللي كتخلاها الصفحة الحية.
                    // نفس الهامش العلوي ديال الـpager بالضبط: الصفحات المحضّرة كتقاس ف نفس
                    // المساحة، فميل السطور كيبقى هو هو وسط السحب (الفرق كان 132 px = 48 dp).
                    NeighbourHost(pagerState, pages, pal, surahs, surahTitleNumbers, markNow,
                        Modifier.fillMaxSize().padding(top = TOP_BAR_SLOT))
                    // البحث و نافذة النظرة: SearchFeature.kt.
                    SearchOverlay(
                        state = search,
                        onOpenAyah = openAyah,
                        onWordTap = { a, offset -> gloss.open(a, offset) },
                        // المقترح 6 (ج): نطاق «في السورة الحالية» كيحتاج السورة اللي كتقرا دابا.
                        currentSurah = pageMeta.getOrNull(pagerState.currentPage)?.surah ?: 0,
                        currentSurahName = pageMeta.getOrNull(pagerState.currentPage)?.surahName.orEmpty(),
                    )

                    // شرح كلمة من نافذة النظرة، فوق النص الموجود أصلاً (الصفحة ما كتتلمسش): WordGloss.kt.
                    GlossOverlay(gloss)
                    AyahGlossHost(ayahGloss, windowBottomPad(inner, barPx, LocalDensity.current), reciter.key,
                        onOpenTafsirSettings = { window = "الإعدادات" })
                    // تفسير الآية: كيحل فوق نافذة شرح الكلمة، و فاش كتسد كترجع الشرح كيف ما كان.
                    ayahGloss.tafsir?.let { t -> TafsirHost(t, windowBottomPad(inner, barPx, LocalDensity.current)) }

                    if (window.isNotEmpty()) {
                        WindowLayer(onDismiss = { window = "" }) { drag ->
                            // كل نافذة تُغلف بـ WindowSurface كما يفعل التطبيق السابق: هي التي ترسم سطحها
                            // المستدير من الأعلى بلون pal.surface وتحدد ارتفاعها بمحتواها.
                            WindowSurface(drag, heightFraction = if (window == "الإعدادات" || window == "التراخيص" || window == "القراء" || window == "التلاوات" || window == "السماع") null else 0.9f,
                                wrapContent = window == "الإعدادات" || window == "التراخيص" || window == "القراء" || window == "التلاوات" || window == "السماع",
                                // أين ينتهي الشريط بالضبط: ارتفاعه المقيس ناقص ما خصّصه الـ Scaffold أصلا للمحتوى،
                                // فلا تنزل النافذة مرتين و لا تبقى فجوة تبان فيها الصفحة.
                                bottomPad = windowBottomPad(inner, barPx, LocalDensity.current)) {
                                // نفس القشرة، المحتوى بوحدو كيتبدل: السورة ← الصفحة ← الحزب كيتعوضو
                                // بحركة داخل نافذة واحدة كت بقى ف بلاصتها (ماشي سد و حل).
                                val pickers = setOf("السورة", "الصفحة", "الحزب")
                                androidx.compose.animation.AnimatedContent(
                                    targetState = window,
                                    transitionSpec = {
                                        if (initialState in pickers && targetState in pickers) {
                                            val ease = androidx.compose.animation.core.FastOutSlowInEasing
                                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(190, easing = ease)) +
                                                androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(190, easing = ease)) { it / 10 })
                                                .let { enter -> enter.togetherWith(
                                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140, easing = ease)) +
                                                        androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(140, easing = ease)) { -it / 10 }
                                                ) }
                                        } else {
                                            androidx.compose.animation.EnterTransition.None.togetherWith(androidx.compose.animation.ExitTransition.None)
                                        }
                                    },
                                    label = "window-content",
                                ) { win ->
                                when (win) {
                                    "الإعدادات" -> {
                                        val saved = remember(downloadsTick) { player.downloads() }
                                        val packTick = tafsirPackTick
                                        val packs = remember(packTick) { TafsirPacks.installed(context) }
                                        SettingsWindow(
                                            themeMode = themeMode,
                                            onThemeMode = { mode ->
                                                themeMode = mode
                                                saveThemeMode(context, mode)
                                            },
                                            onOpenLicences = { window = "التراخيص" },
                                            reciterName = reciter.name,
                                            downloadsCount = saved.size,
                                            downloadsSize = formatSize(saved.sumOf { it.third }),
                                            // كل حزمة متوفرة بصف: مثبتة (بالسور و المدى) ولا للتنزيل.
                                            tafsirRows = TafsirPacks.offers.map { offer ->
                                                val have = packs.firstOrNull { it.scope == offer.scope }
                                                // حزمة قديمة: التطبيق كيعرض «تحديث» بدل ما يخلي المستخدم
                                                // عالق ف حزمة ما كتحددش مواضع الآيات (كان كيقول «مثبتة» و خلاص).
                                                val stale = have != null && offer.version > have.version
                                                Triple(
                                                    offer.title,
                                                    // التفسير حزمة وحدة: مثبّتة كتقول عدد السور و الحجم، و الباقي عرض واحد.
                                                    if (stale) "مثبتة (v${have!!.version}) · تحديث متوفر (v${offer.version})"
                                                    else if (have != null) "مثبّتة · ${have.surahs} سورة · ${formatSize(TafsirPacks.bytesOf(context, have.id))}"
                                                    // الخطأ كيبان ف صف الحزمة نفسها، ماشي تحت القسم (اللي يمكن يكون
                                                    // تحت الشاشة). إلا طاح التنزيل، المستخدم كيقرا السبب ف بلاصتو.
                                                    else if (tafsirPackErrorId == offer.id && tafsirPackError != null) tafsirPackError!!
                                                    else "غير مثبّتة · القرآن كامل",
                                                    if (stale) "تحديث" else if (have != null) "حذف" else "تنزيل",
                                                )
                                            },
                                            tafsirBusyTitle = TafsirPacks.offers.firstOrNull { it.id == tafsirPackBusyId }?.title,
                                            tafsirProgress = tafsirPackProgress,
                                            onOpenGestures = { gesturesOpen = true },
                                            bookmarksCount = bookmarkPages.size,
                                            onOpenBookmarks = { window = "العلامات" },
                                            packLine = packLine,
                                            onReinstallPack = {
                                                context.startActivity(android.content.Intent(context, MainActivity::class.java)
                                                    .putExtra("installer", true))
                                            },
                                            wifiOnly = wifiOnly,
                                            onWifiOnly = { on ->
                                                wifiOnly = on
                                                prefs.edit().putBoolean("wifi_only", on).apply()
                                            },
                                            keepScreenOn = keepScreenOn,
                                            onKeepScreenOn = { on ->
                                                keepScreenOn = on
                                                prefs.edit().putBoolean("keep_screen_on", on).apply()
                                            },
                                            onTafsirPack = { title ->
                                                if (tafsirPackBusyId != null) return@SettingsWindow
                                                val offer = TafsirPacks.offers.firstOrNull { it.title == title }
                                                if (offer == null) return@SettingsWindow
                                                val have = TafsirPacks.installed(context).firstOrNull { it.scope == offer.scope }
                                                val stale = have != null && offer.version > have.version
                                                if (have != null) {
                                                    // «تحديث» = نحيدو القديمة و من بعد ننزلو الجديدة؛ «حذف» = نحيدو و نسكتو.
                                                    TafsirPacks.remove(context, have.id)
                                                    tafsirPackError = null
                                                    tafsirPackTick++
                                                }
                                                if (have == null || stale) {
                                                    tafsirPackBusyId = offer.id
                                                    tafsirPackProgress = 0
                                                    tafsirPackError = null
                                                    tafsirPackErrorId = null
                                                    scope.launch {
                                                        // كلشي داخل try: ما كتبقاش الواجهة عالقة إلا طاح شي حاجة.
                                                        val err = try {
                                                            withContext(Dispatchers.IO) {
                                                                TafsirPacks.downloadAndInstall(context, offer) { done, total ->
                                                                    tafsirPackProgress =
                                                                        if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
                                                                }
                                                            }
                                                        } catch (e: Throwable) {
                                                            "تعذر تركيب الحزمة (${e.javaClass.simpleName})"
                                                        }
                                                        tafsirPackBusyId = null
                                                        tafsirPackProgress = 0
                                                        tafsirPackError = err
                                                        tafsirPackErrorId = if (err != null) offer.id else null
                                                        tafsirPackTick++
                                                    }
                                                }
                                            },
                                            onOpenReciters = { reciterReturn = ""; window = "القراء" },
                                            onOpenDownloads = { window = "التلاوات" },
                                            onClose = { window = "" },
                                        )
                                    }
                                    "السماع" -> ListenScopeWindow(
                                        scope = listenScope,
                                        from = rangeFrom,
                                        to = rangeTo,
                                        surahName = surahs.firstOrNull {
                                            it.number == (pageMeta.getOrNull(page - 1)?.surah ?: 0)
                                        }?.name ?: "",
                                        ayahCount = surahs.firstOrNull {
                                            it.number == (pageMeta.getOrNull(page - 1)?.surah ?: 0)
                                        }?.ayahs ?: 0,
                                        reciterName = reciter.name,
                                        ayahVoiceNote = if (AyahAudio.hasPerAyah(reciter.key)) null
                                            else "الآيات بصوت ${AyahAudio.perAyahName(reciter.key)}",
                                        onOpenReciters = { reciterReturn = "السماع"; window = "القراء" },
                                        onPick = { sc ->
                                            listenScope = sc
                                            // «آيات محددة» كتخلي النافذة محلولة باش يبان قسم المدى،
                                            // و الجوج الآخرين كيسدو و يرجعو للشريط.
                                            if (sc == "آيات محددة") {
                                                val n = ayahGloss.resolver?.ayahsOnPage(page)?.firstOrNull()?.number ?: 1
                                                if (rangeFrom <= 0) rangeFrom = n
                                                if (rangeTo <= 0) rangeTo = n + 4
                                            } else {
                                                window = ""
                                            }
                                        },
                                        onFrom = { rangeFrom = it },
                                        onTo = { rangeTo = it },
                                        onClose = { window = "" },
                                    )
                                    "القراء" -> RecitersWindow(
                                        current = reciter,
                                        onPick = { picked ->
                                            reciter = picked
                                            saveReciter(context, picked)
                                            window = reciterReturn
                                            reciterReturn = ""
                                        },
                                        onClose = { window = "" },
                                    )
                                    "التلاوات" -> DownloadsWindow(
                                        items = remember(downloadsTick) { player.downloads() },
                                        surahName = { n -> surahs.firstOrNull { it.number == n }?.name ?: n.toString() },
                                        onDelete = { r, n -> player.delete(r, n); downloadsTick++ },
                                        onClose = { window = "" },
                                    )
                                    "العلامات" -> {
                                        val entries = remember(bookmarkPages, pages) {
                                            bookmarkPages.sorted().map { pg ->
                                                val meta = pageMeta.getOrNull(pg - 1)
                                                BookmarkEntry(
                                                    page = pg,
                                                    surahName = meta?.surahName ?: surahs.lastOrNull { it.page <= pg }?.name ?: "السور",
                                                    preview = meta?.preview.orEmpty(),
                                                )
                                            }
                                        }
                                        BookmarksWindow(
                                            entries = entries,
                                            onOpen = { pg -> scope.launch { pagerState.scrollToPage((pg - 1).coerceIn(0, pages.size - 1)) }; window = "" },
                                            onDelete = { pg ->
                                                bookmarkPages = bookmarkPages - pg
                                                saveBookmarkedPages(context, bookmarkPages)
                                            },
                                            onClose = { window = "" },
                                        )
                                    }
                                    "التراخيص" -> LicencesWindow(onClose = { window = "" })
                                    "السورة" -> SurahPickerWindow(
                                        drag = drag,
                                        // فلتر المفضلة: نفس القلب في التطبيق السابق، يقتصر على السور المحفوظة.
                                        options = surahs.filter { !favoriteOnly || it.number in favorites }
                                            .map { it.number to it.name },
                                        favoriteOnly = favoriteOnly,
                                        showHint = !surahHintDismissed,
                                        selectedSurah = pageMeta.getOrNull(page - 1)?.surah ?: 1,
                                        favorites = favorites,
                                        font = listFont,
                                        onToggleFavorites = { favoriteOnly = !favoriteOnly },
                                        onDismissHint = {
                                            surahHintDismissed = true
                                            prefs.edit().putBoolean("surah_hint_dismissed", true).apply()
                                        },
                                        onPick = { number ->
                                            surahs.firstOrNull { it.number == number }?.let { s -> scope.launch { pagerState.scrollToPage(s.page - 1) } }
                                            window = ""
                                        },
                                        onToggleFavorite = { number ->
                                            favorites = if (number in favorites) favorites - number else favorites + number
                                            saveFavorites(context, favorites)
                                        },
                                        // الاستماع: زر التشغيل في نافذة السور كيشغل السورة كاملة، و الشريط تحت كيبان.
                                        onPlay = { number ->
                                            val s = surahs.firstOrNull { it.number == number }
                                            askNotifyOnce()
                                            requestPlay(reciter, number, s?.name ?: "")
                                            window = ""
                                        },
                                        // نبذة السورة كتحل من هنا: نافذة السور كتسد قبل، و كترجع
                                        // ليها فاش كتسد النبذة — نافذة وحدة مرئية ف كل مرة.
                                        onInfo = { n -> surahPress.show(n, from = "السورة"); window = "" },
                                        onClose = { window = "" },
                                    )
                                    "الحزب" -> {
                                        // النافذة كتملك الحزب المختار من بعد ما كتحل: هكذا الدولاب كيتحرك
                                        // بلا ما تتبدل حالة الشاشة كاملة مع كل خطوة.
                                        HizbPickerWindow(
                                            drag = drag,
                                            initial = hizbTarget,
                                            bookmark = bookmarkHizb,
                                            hizbs = hizbs,
                                            font = listFont,
                                            onToggleBookmark = { hizb ->
                                                // علامة واحدة للحزب، كما في التطبيق السابق: ضغطها مرة أخرى يرفعها.
                                                bookmarkHizb = if (bookmarkHizb == hizb) 0 else hizb
                                                prefs.edit().putInt("bookmark_hizb", bookmarkHizb).apply()
                                            },
                                            onGo = { ayah -> scope.launch { pagerState.scrollToPage(ayah.page - 1) }; window = "" },
                                            onClose = { window = "" },
                                        )
                                    }
                                    else -> {
                                    // رقم أول آية ف الصفحة اللي كنعرضوها، لسطر «الآية N - صفحة M» تحت النافذة.
                                    var pageFirstAyah by remember(pageTarget) { mutableIntStateOf(0) }
                                    LaunchedEffect(pageTarget) {
                                        pageFirstAyah = withContext(Dispatchers.Default) {
                                            runCatching { MushafRepository.firstAyahOfPage(context, pageTarget) }
                                                .getOrDefault(0)
                                        }
                                    }
                                    PagePickerWindow(
                                        drag = drag,
                                        target = pageTarget,
                                        // المقترح: معاينة الصفحة كانت مقطوعة ف وسط الكلمة من الحزمة
                                        // (553 صفحة من 604)، و فيها علامة ۞ ف 72 صفحة. كنقادوها بنفس
                                        // قاعدة الأحزاب باش الجوج يقراو بنفس الشكل.
                                        preview = PreviewText.of(pageMeta.getOrNull(pageTarget - 1)?.preview.orEmpty()),
                                        surahName = pageMeta.getOrNull(pageTarget - 1)?.surahName.orEmpty(),
                                        surahNumber = pageMeta.getOrNull(pageTarget - 1)?.surah ?: 0,
                                        firstAyah = pageFirstAyah,
                                        bookmarked = pageTarget in bookmarkPages,
                                        bookmarks = bookmarkPages,
                                        pageTotal = pages.size,
                                        font = listFont,
                                        onTarget = { pageTarget = it },
                                        onToggleBookmark = {
                                            // علامات صفحات متعددة، كما في التطبيق السابق: الرول يعرضها كلها.
                                            bookmarkPages = if (pageTarget in bookmarkPages) bookmarkPages - pageTarget
                                                else bookmarkPages + pageTarget
                                            saveBookmarkedPages(context, bookmarkPages)
                                        },
                                        onGo = { p -> scope.launch { pagerState.scrollToPage(p - 1) }; window = "" },
                                        onClose = { window = "" },
                                    )
                                    }
                                }
                                }
                            }
                        }
                    }
                    // نبذة السورة و موضوعاتها: نافذة SurahTitlePress.kt، فوق نافذة السور.
                    SurahTitlePressHost(surahPress, surahs,
                        onClosed = { back -> if (back.isNotEmpty()) window = back })
                // الشريط العلوي: طبقة فوق الصفحة (zIndex 2f) باش الـ AndroidView ما تغطيهش،
                // و الصفحة عندها padding علوي 48dp فالأسفل منو. يختفي مع الشريط السفلي بلمسة على الصفحة.
                // شريط علوي رفيع فيه زر الإعدادات في اليمين (في RTL المركز الأول هو اليمين)،
                // نفس مكان قائمة التطبيق السابق. زر البحث كيجي فاليسار فمرحلة البحث.
                AnimatedVisibility(visible = chromeVisible && !search.open, enter = fadeIn(), exit = fadeOut(),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).zIndex(2f)) {
                // بلا حشو ديال شريط الحالة: ف العمودي النافذة مرسومة تحت شريط الحالة من
                // الأصل (النظام كيدير الحساب)، فالحشو كان كيزيد المسافة مرة أخرى و يهبط
                // الأزرار على أول سطر من المصحف. علو الشريط = علو زر (48dp) و السلام.
                Box(Modifier.fillMaxWidth().height(Dp(48f))) {
                    Box(
                        Modifier.align(androidx.compose.ui.Alignment.CenterStart).size(Dp(48f)).clip(CircleShape)
                            .clickable { window = if (window == "الإعدادات") "" else "الإعدادات" }
                            .semantics { contentDescription = "الإعدادات" },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        GearGlyph(pal.accent, Modifier.size(Dp(22f)))
                    }
                    // زر البحث ف اليسار (ف RTL CenterEnd هو اليسار)، نفس مكان التطبيق السابق: SearchFeature.kt.
                    SearchButton(
                        state = search,
                        pal = pal,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd),
                    )
                }
                }
                }
            }
        }
        // المقترح 8: مربع صغير قبل أول تشغيل لسورة غير محفوظة.
        pendingPlay?.let { (r, n, name) ->
            LaunchedEffect(pendingPlay) {
                pendingSize = withContext(Dispatchers.IO) { player.remoteSize(r, n) }
            }
            val onWifi = remember(pendingPlay) { Connectivity.wifi(context) }
            val blockedByWifi = wifiOnly && !onWifi
            AlertDialog(
                onDismissRequest = { pendingPlay = null },
                containerColor = pal.surface,
                title = { Text("سورة $name", color = pal.strong, fontSize = 18.sp, fontFamily = AppType.ui) },
                text = {
                    Text(
                        if (pendingSize > 0) "لم تُحفظ هذه التلاوة بعد. حجمها نحو ${formatSize(pendingSize)}."
                        else "لم تُحفظ هذه التلاوة بعد.",
                        color = pal.muted, fontSize = 14.sp, lineHeight = 22.sp, fontFamily = AppType.ui)
                },
                confirmButton = {
                    if (blockedByWifi) {
                        Text("التنزيل على Wi-Fi فقط مفعّل", color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui,
                            modifier = Modifier.padding(horizontal = 8.dp))
                    } else {
                        TextButton(onClick = {
                            askNotifyOnce()
                            player.play(r, n, name, save = true)
                            pendingPlay = null
                        }) { Text("تنزيل وتشغيل", color = pal.accent) }
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            askNotifyOnce()
                            player.play(r, n, name, save = false)
                            pendingPlay = null
                        }) { Text("تشغيل بلا حفظ", color = pal.accent) }
                        TextButton(onClick = { pendingPlay = null }) { Text("إلغاء", color = pal.muted) }
                    }
                },
            )
        }
        // المقترح 3: بطاقة الإيماءات (مرة وحدة، و كتتخزن ملي كتسد) و التلميح القصير.
        if (gesturesOpen) {
            GesturesCard {
                prefs.edit().putBoolean("gestures_seen", true).apply()
                gesturesOpen = false
            }
        }
        if (barsHint) {
            BarsHint()
            LaunchedEffect(barsHint) {
                kotlinx.coroutines.delay(2200)
                barsHint = false
            }
        }
        // المقترح 4: سطر واحد بدل أثر برمجي بالإنجليزية فوق المصحف. النص التقني غير داخل
        // «عرض التفاصيل»، و النافذة كتتسد باللمسة من برا.
        crashLog?.let { log ->
            AlertDialog(
                onDismissRequest = { crashLog = null },
                containerColor = pal.surface,
                title = { Text("حدث خطأ في المرة السابقة", color = pal.strong, fontSize = 18.sp, fontFamily = AppType.ui) },
                text = {
                    if (crashDetails) {
                        Column(Modifier.heightIn(max = Dp(360f)).verticalScroll(rememberScrollState())) {
                            Text(log, fontSize = 11.sp, lineHeight = 15.sp, color = pal.ink)
                        }
                    } else {
                        Text("يمكنك نسخ التفاصيل وإرسالها، أو إخفاء هذا الإشعار.",
                            color = pal.muted, fontSize = 14.sp, fontFamily = AppType.ui)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("crash", log))
                        Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
                    }) { Text("نسخ التفاصيل", color = pal.accent) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { crashDetails = !crashDetails }) {
                            Text(if (crashDetails) "إخفاء التفاصيل" else "عرض التفاصيل", color = pal.accent)
                        }
                        TextButton(onClick = { crashLog = null }) {
                            Text("إخفاء", color = pal.accent)
                        }
                    }
                },
            )
        }
    }
}

/**
 * هامش الشريط العلوي: بلاصة زر البحث و الإعدادات، كتبقى محفوظة حتى فاش كيتخبى الشريط.
 * الصفحة الحية و الصفحات المحضّرة كيتقاسو بيه بجوج، فميل السطور كيبقى هو هو وسط السحب.
 */
private val TOP_BAR_SLOT = 48.dp

/**
 * الوجه الثاني ديال الشريط السفلي: اللي كيتسمع (الآيات، الصفحة، السورة)، زر تشغيل/إيقاف
 * كيعرض الحالة الحقيقية ديال المشغل، و التكرار اللي كيبدل ف اللاعب نفسه: 1 ← 5 ← 10 ← مالانهاية.
 * كيوصل ليه المستخدم بسحب أفقي على الشريط، و السحب الآخر كيرجع الوجه العادي.
 */
@Composable
private fun AudioBar(
    pal: Palette,
    audio: AyahPlayer?,
    surahPlayer: RecitationPlayer?,
    surahActive: Boolean,
    surahPlaying: Boolean,
    scopeLabel: String,
    onOpenScope: () -> Unit,
    onStart: () -> Unit,
) {
    // تلاتة أزرار بوحدهم: التكرار (يسار)، التشغيل/الإيقاف (وسط)، اختيار السماع (يمين).
    // الترتيب ف Row ف RTL: أول عنصر كيجي على اليمين.
    val playing = if (surahActive) surahPlaying else audio?.isPlaying == true
    val repeat = if (surahActive) (surahPlayer?.repeatValue ?: 1) else (audio?.repeatValue ?: 1)
    val onToggle = {
        when {
            surahActive -> surahPlayer?.toggle()
            audio != null && (audio.isPlaying || audio.paused) -> audio.togglePause()
            else -> onStart()
        }
        Unit
    }
    val onRepeat = {
        if (surahActive) surahPlayer?.nextRepeat() else audio?.nextRepeat()
        Unit
    }
    NavigationBar(containerColor = pal.bottomBar, modifier = Modifier.height(Dp(80f))) {
        // يمين: اختيار السماع — الصفحة (افتراضي)، السورة، آيات محددة.
        Column(
            Modifier.weight(1f).fillMaxHeight().clickable { onOpenScope() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(scopeLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = pal.barMuted, maxLines = 1, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text("السماع", fontSize = 10.sp, color = pal.barMuted)
        }
        // وسط: تشغيل / إيقاف، من حالة المشغل الحقيقية.
        Column(
            Modifier.weight(1f).fillMaxHeight().clickable { onToggle() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            PlayPauseGlyph(playing = playing, color = if (playing) pal.accent else pal.barMuted)
            Spacer(Modifier.height(4.dp))
            Text(if (playing) "إيقاف" else "تشغيل", fontSize = 10.sp,
                color = if (playing) pal.accent else pal.barMuted)
        }
        // يسار: التكرار 1 ← 5 ← 10 ← مالانهاية، كيفعل ف المشغل اللي كيقرا دابا.
        Column(
            Modifier.weight(1f).fillMaxHeight().clickable { onRepeat() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(if (repeat == 0) "∞" else repeat.toString(), fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = pal.barMuted)
            Spacer(Modifier.height(4.dp))
            Text("تكرار", fontSize = 10.sp, color = pal.barMuted)
        }
    }
}

@Composable
private fun AudioCell(
    modifier: Modifier,
    value: String,
    caption: String,
    pal: Palette,
    enabled: Boolean,
    onClick: (() -> Unit)?,
) {
    Column(
        modifier.fillMaxHeight().then(if (enabled && onClick != null) Modifier.clickable { onClick() } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            color = if (enabled) pal.barMuted else pal.barMuted.copy(alpha = 0.45f),
            maxLines = 1, textAlign = TextAlign.Center)
        Text(caption, fontSize = 10.sp, color = pal.barMuted)
    }
}

/** مثلث (كيقرا) / جوج خطوط (مؤقت). مرسوم، ماشي صورة، باش ياخد لون الشريط. */
@Composable
private fun PlayPauseGlyph(playing: Boolean, color: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        if (playing) {
            drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(w * 0.22f, h * 0.12f),
                size = androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.76f))
            drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(w * 0.60f, h * 0.12f),
                size = androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.76f))
        } else {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.26f, h * 0.10f)
                lineTo(w * 0.86f, h * 0.50f)
                lineTo(w * 0.26f, h * 0.90f)
                close()
            }
            drawPath(path, color)
        }
    }
}

private fun tabValue(name: String, page: Int, meta: List<PageMeta>): String = when (name) {
    "الحزب" -> hizbOrdinal(meta.getOrNull(page - 1)?.hizb ?: 1)
    "الصفحة" -> page.toString()
    else -> meta.getOrNull(page - 1)?.surahName.orEmpty()
}

private fun loadFavorites(context: Context): Set<Int> =
    context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE)
        .getStringSet("favorites", emptySet())?.mapNotNull(String::toIntOrNull)?.toSet() ?: emptySet()

private fun saveFavorites(context: Context, values: Set<Int>) {
    context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE).edit()
        .putStringSet("favorites", values.map(Int::toString).toSet()).apply()
}

/**
 * المسافة التي تبقى أسفل النافذة حتى تصل إلى حد الشريط العلوي من الشريط السفلي.
 * المحتوى في الـ Scaffold مخصوم منه الشريط أحيانا (فلا حاجة لشي زيادة)، و أحيانا لا (فالحاجة هي ارتفاعه كله).
 * الطرح يعطي الصحيح في الحالتين: لا فجوة تبان فيها الصفحة، و لا نزول تحت الشريط.
 */
private fun windowBottomPad(inner: PaddingValues, barPx: Float, density: Density): Dp {
    val inset = with(density) { inner.calculateBottomPadding() }
    val bar = with(density) { barPx.toDp() }
    return (bar - inset).coerceAtLeast(0.dp)
}

private fun loadBookmarkedPages(context: Context): Set<Int> =
    context.getSharedPreferences("mushaf", Context.MODE_PRIVATE)
        .getStringSet("bookmarked_pages", emptySet())?.mapNotNull(String::toIntOrNull)?.toSet() ?: emptySet()

private fun saveBookmarkedPages(context: Context, values: Set<Int>) {
    context.getSharedPreferences("mushaf", Context.MODE_PRIVATE).edit()
        .putStringSet("bookmarked_pages", values.map(Int::toString).toSet()).apply()
}

private fun loadBookmarkHizb(context: Context): Int =
    context.getSharedPreferences("mushaf", Context.MODE_PRIVATE).getInt("bookmark_hizb", 0)

internal fun loadThemeMode(context: Context): String =
    context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE).getString(THEME_KEY, "system") ?: "system"

private fun saveThemeMode(context: Context, mode: String) {
    context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE).edit().putString(THEME_KEY, mode).apply()
}

/** هل التطبيق داكن؟ يُستعمل في الشاشة قبل تركيب الواجهة، فما يمكنش نصيب isSystemInDarkTheme. */
internal fun themeIsDark(context: Context): Boolean = when (loadThemeMode(context)) {
    THEME_DARK -> true
    THEME_LIGHT -> false
    else -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
}

/**
 * صفحة الجار قبل ما تبدا السحبة: كترسم الصفحة اللي على اليمين واللي على اليسار فـ bitmap،
 * وكتلصقهم فوق الـ pager مقصوصين على البلاصة اللي خلاها الصفحة الظاهرة. هكذا ما كايناش
 * صفحة تانية مركبة حداها، والبلاصة الخاوية كتلقى فيها صفحة الجار من أول إطار.
 * جوج bitmaps بوحدهم، ما كيكبروش مع الكتاب.
 */
@Composable
private fun NeighbourHost(pagerState: PagerState, pages: List<PageData>, pal: Palette,
                          surahs: List<SurahInfo>, surahTitleNumbers: Map<String, Int>, mark: IntArray?,
                          modifier: Modifier = Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val cur = pagerState.currentPage
    val frac = pagerState.currentPageOffsetFraction
    AndroidView(
        modifier = modifier,
        factory = { ctx -> PageHostView(ctx) },
        update = { host ->
            host.setShift(frac * host.width)
            host.bind(host.previous, pages.getOrNull(cur - 1), context, pal, surahs, surahTitleNumbers, mark)
            host.bind(host.current, pages.getOrNull(cur), context, pal, surahs, surahTitleNumbers, mark)
            host.bind(host.next, pages.getOrNull(cur + 1), context, pal, surahs, surahTitleNumbers, mark)
        },
    )
}

/** بدايات السور ف الصفحة، بالترتيب: أسطر البسملة اللي كتوافق كل سورة كتبدا فيها. */
internal fun headerEntries(pd: PageData, surahs: List<SurahInfo>): List<Pair<Int, SurahInfo>> {
    val starts = surahs.filter { it.page == pd.number }
    if (starts.isEmpty()) return emptyList()
    val basmalas = pd.lines.indices.filter { pd.lines[it] == MushafPageView.BASMALA }
    // سورة بلا بسملة (التوبة) ما كتاخدش شريط، فكنطابقو بالترتيب غير قد ما كاين.
    return starts.zip(basmalas).map { (s, line) -> line to s }
}

private fun headersOnPage(pd: PageData, surahs: List<SurahInfo>): List<Pair<Int, String>> =
    headerEntries(pd, surahs).map { (line, s) -> line to s.name }

internal fun headerLinesFor(pd: PageData, surahs: List<SurahInfo>): IntArray =
    headersOnPage(pd, surahs).map { it.first }.toIntArray()

internal fun headerNamesFor(pd: PageData, surahs: List<SurahInfo>): Array<String> =
    headersOnPage(pd, surahs).map { it.second }.toTypedArray()
