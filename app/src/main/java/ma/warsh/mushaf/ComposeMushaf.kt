package ma.warsh.mushaf

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import ma.warsh.mushaf.oldui.AppType
import ma.warsh.mushaf.oldui.Ayah
import ma.warsh.mushaf.oldui.AyahPeekWindow
import ma.warsh.mushaf.oldui.BarMetrics
import android.media.AudioManager
import ma.warsh.mushaf.oldui.QuranSearch
import ma.warsh.mushaf.oldui.SearchGlyph
import ma.warsh.mushaf.oldui.SearchSheet
import ma.warsh.mushaf.oldui.DarkPalette
import ma.warsh.mushaf.oldui.Palette
import ma.warsh.mushaf.oldui.GearGlyph
import ma.warsh.mushaf.oldui.HizbPickerWindow
import ma.warsh.mushaf.oldui.LightPalette
import ma.warsh.mushaf.oldui.LocalPalette
import ma.warsh.mushaf.oldui.PagePickerWindow
import ma.warsh.mushaf.oldui.SettingsWindow
import ma.warsh.mushaf.oldui.SurahPickerWindow
import ma.warsh.mushaf.oldui.THEME_DARK
import ma.warsh.mushaf.oldui.THEME_KEY
import ma.warsh.mushaf.oldui.THEME_LIGHT
import ma.warsh.mushaf.oldui.TabCaption
import ma.warsh.mushaf.oldui.TabValue
import ma.warsh.mushaf.oldui.WindowLayer
import ma.warsh.mushaf.oldui.WindowSurface
import ma.warsh.mushaf.oldui.hizbOrdinal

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
    var favorites by remember { mutableStateOf(loadFavorites(context)) }
    // فلتر المفضلة في نافذة السور، وعلامات الصفحات والحزب، وحالة إظهار الشريطين، وسجل العطل السابق.
    var favoriteOnly by remember { mutableStateOf(false) }
    var bookmarkPages by remember { mutableStateOf(loadBookmarkedPages(context)) }
    var bookmarkHizb by remember { mutableIntStateOf(loadBookmarkHizb(context)) }
    var chromeVisible by remember { mutableStateOf(true) }
    // ارتفاع الشريط السفلي المقيس: النافذة تتوقف عنده بالضبط، لا قبله و لا تحته.
    var barPx by remember { mutableFloatStateOf(0f) }
    var crashLog by remember { mutableStateOf(CrashLog.read(context)) }
    // الاستماع: مشغل واحد للشاشة، شريط فوق الشريط السفلي، و قارئ محفوظ في الإعدادات.
    val player = remember { RecitationPlayer(context) }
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
    // موضوعات السورة، و شرح كلمة من نافذة النظرة.
    var themesFor by remember { mutableIntStateOf(0) }
    // اسم السورة كما كيرسمه الخط → رقمها (خط الأسماء كيرسم بالرقم).
    val surahTitleNumbers = remember(surahs) {
        surahs.associate { MushafPageView.nameFontText(it.name) to it.number }
    }
    // مقاس مساحة الصفحة بالبكسل، للضغط المطوّل على سطر عنوان السورة.
    var pageBox by remember { mutableStateOf(IntSize.Zero) }
    val topPadPx = with(LocalDensity.current) { Dp(48f).toPx() }
    var glossFor by remember { mutableStateOf<Triple<Ayah, Int, String>?>(null) }
    // لمسة على الصفحة: مسارين يوصلان لنفس التبديل، وأي واحد منهما يشتغل على الجهاز يكفي.
    // مسار Compose (pointerInput تحت) ومسار النشاط (onPageTap، يقرأ اللمسة قبل توزيعها).
    // تبديل واحد فقط كل 250 مللي ثانية، فلا تنقلب الحالة مرتين من لمسة واحدة.
    var lastToggleAt by remember { mutableLongStateOf(0L) }
    var page by remember { mutableIntStateOf(initialPage.coerceIn(1, pages.size)) }
    var tab by remember { mutableStateOf("الصفحة") }
    var window by remember { mutableStateOf("") }
    // الهدف المؤقت ديال النافذتين: الصفحة و الحزب اللي كيبينو دابا قبل «انتقال».
    // بلا هاد الحالة، onTarget كان فارغ و الهدف ما كيتبدلش، ف«انتقال» كيرجع لنفس الصفحة.
    var pageTarget by remember { mutableIntStateOf(initialPage.coerceIn(1, pages.size)) }
    var hizbTarget by remember { mutableIntStateOf(pageMeta.getOrNull(initialPage - 1)?.hizb ?: 1) }
    // البحث: نفس حالة التطبيق السابق (خانة، نتيجة، نظرة عند الضغط المطول).
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var ayahs by remember { mutableStateOf<List<Ayah>>(emptyList()) }
    var searchOutcome by remember { mutableStateOf<QuranSearch.Outcome?>(null) }
    var textError by remember { mutableStateOf("") }
    var peekAyah by remember { mutableStateOf<Ayah?>(null) }
    // خط نص البحث: نفس خط التطبيق السابق (UthmanicWarsh) اللي كيرسم الرسم كيما هو، من الحزمة.
    val searchFont = remember {
        val f = File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }
    val pagerState = rememberPagerState(initialPage = page - 1) { pages.size }
    val scope = rememberCoroutineScope()

    // تبديل الشريطين: مسار واحد للحالة، يستدعيه مسار Compose ومسار النشاط.
    // التبديل يقع مرة واحدة كل 250 مللي ثانية، فلمسة واحدة لا تقلب الحالة مرتين.
    val toggleChrome: () -> Unit = {
        if (!searchOpen && window.isEmpty()) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastToggleAt > 250) {
                lastToggleAt = now
                chromeVisible = !chromeVisible
            }
        }
    }
    DisposableEffect(Unit) {
        onRegisterPageTap(toggleChrome)
        onDispose { onRegisterPageTap(null) }
    }
    // زر الرجوع: يسدّ النافذة أو البحث المفتوح، ولا يخرج من التطبيق وفوقه نافذة.
    BackHandler(enabled = peekAyah != null || searchOpen || window.isNotEmpty() || glossFor != null || themesFor > 0) {
        when {
            glossFor != null -> glossFor = null
            themesFor > 0 -> themesFor = 0
            peekAyah != null -> peekAyah = null
            searchOpen -> { searchOpen = false; query = ""; searchOutcome = null }
            else -> window = ""
        }
    }

    // أيقونات شريطي الحالة والتنقل تتبع المظهر، وشريط التنقل يأخذ لون الشريط السفلي (كما في التطبيق السابق).
    SideEffect {
        (rootView.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, rootView).apply {
                // أيقونات شريط الحالة: داكنة على الفاتح، فاتحة على الداكن.
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            // شريط الحالة كياخد لون خلفية التطبيق (قاعدة كل تطبيقاته)، و شريط التنقل لون الشريط السفلي.
            // هاد السطرين ضروريين حيت الثيم فـ themes.xml كيثبت statusBarColor على الفاتح.
            @Suppress("DEPRECATION")
            w.statusBarColor = pal.bg.toArgb()
            @Suppress("DEPRECATION")
            w.navigationBarColor = pal.bottomBar.toArgb()
            w.isNavigationBarContrastEnforced = false
        }
    }

    // نص البحث كيتقرا مرة واحدة من الحزمة، و فهرس البحث كيتجهز ف الخلفية قبل أول حرف.
    LaunchedEffect(searchOpen) {
        if (!searchOpen || ayahs.isNotEmpty() || textError.isNotEmpty()) return@LaunchedEffect
        if (!MushafRepository.hasText(context)) {
            textError = "حزمة النص الجديدة (الإصدار 2) غير مثبتة. ثبِّت الحزمة الجديدة ليعمل البحث."
            return@LaunchedEffect
        }
        ayahs = withContext(Dispatchers.Default) { MushafRepository.loadAyahs(context) }
        withContext(Dispatchers.Default) { QuranSearch.warmUp(ayahs) }
    }
    LaunchedEffect(query, searchOpen) {
        if (!searchOpen || query.isBlank() || ayahs.isEmpty()) { searchOutcome = null; return@LaunchedEffect }
        val q = query
        searchOutcome = withContext(Dispatchers.Default) { QuranSearch.search(ayahs, q) }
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
        peekAyah = null
        searchOpen = false
        query = ""
        searchOutcome = null
    }

    // القراءة هنا، ماشي داخل update ديال AndroidView: الحالة اللي كتقرا غير داخل update ما كتتبعش،
    // فالتغيير ديالها ما كيعاودش التركيب و الـ View ما كيوصلوهش التظليل (هاداش علاش ما بان والو ف 1.48).
    val markNow = mark

    CompositionLocalProvider(LocalPalette provides pal, LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = pal.bg,
            bottomBar = {
                // الشريط السفلي يختفي مع لمسة على الصفحة، ويظهر بلمسة أخرى (كما في التطبيق السابق).
                // و فوقه شريط المشغل مادام كاين شي تلاوة مشغلة.
                // الشريط يُقاس هنا (BarMetrics) فتتوقف النوافذ عند حده العلوي، ويُرسم فوق طبقة النوافذ (zIndex)
                // فما كتغطيه حتى شي نافذة و ما كتظلمو: سطوعه المعتاد محفوظ.
                Column(Modifier.zIndex(2f).onGloballyPositioned {
                    val h = it.size.height.toFloat()
                    BarMetrics.heightPx = h
                    if (h != barPx) barPx = h
                }) {
                    if (playerTitle.isNotEmpty()) {
                        PlayerBar(playing = playing, title = playerTitle, artist = playerArtist, pal = pal,
                            onToggle = { player.toggle() }, onStop = { player.stop() })
                    }
                // بلاصة الشريط السفلي كتبقى محفوظة حتى فاش كيتخبى: الارتفاع ما كيتبدلش،
                // فالتباعد بين السطور كيبقى هو هو، ظاهر الشريط أو مخفي.
                Box(Modifier.fillMaxWidth().height(Dp(81f))) {
                androidx.compose.animation.AnimatedVisibility(visible = chromeVisible,
                    enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                Column {
                    HorizontalDivider(color = pal.bottomBarLine, thickness = Dp(1f))
                    NavigationBar(containerColor = pal.bottomBar, modifier = Modifier.height(Dp(80f))) {
                        listOf("الحزب", "الصفحة", "السورة").forEach { name ->
                            val selected = tab == name
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    tab = name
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
                        // الضغط المطوّل: كيتفعّل غير إلا كان الضغط على سطر عنوان سورة، و ما
                        // كيستهلكش الحدث (awaitLongPressOrCancellation بلا consume)، فالسحب
                        // بين الصفحات ما كيتأثرش بيه — هادا اللي كان كيكسّر التمرير.
                        .pointerInput(pages, surahs, chromeVisible) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val pd = pages.getOrNull(pagerState.currentPage) ?: return@awaitEachGesture
                                val padTop = if (chromeVisible) topPadPx else 0f
                                val n = surahAtPoint(
                                    pd, surahs,
                                    w = pageBox.width.toFloat(),
                                    h = pageBox.height - padTop,
                                    x = down.position.x, y = down.position.y - padTop,
                                )
                                if (n <= 0) return@awaitEachGesture
                                val longPress = awaitLongPressOrCancellation(down.id)
                                if (longPress != null) {
                                    longPress.consume()
                                    themesFor = n
                                }
                            }
                        }
                        // بلاصة الشريط العلوي (زر البحث و الإعدادات) كتبقى محفوظة دايما، حتى
                        // فاش كيتخبى الشريط: التباعد كيتحسب قبل، و هاد الشريط كيبقى هامش فارغ.
                        .padding(top = Dp(48f))) {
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
                    // صفحة الجار فوق الصفحة الحية، مقصوصة على البلاصة اللي خلاها الحي:
                    // هي اللي كتبان فالسحبة، ماشي الـView ديال الصفحة اللي كتدخل. هكذا الصفحة
                    // اللي كتدخل ما كتبانش خاوية، و الصفحة اللي كتخرج ما كتتغطاش (البلاصة اللي
                    // كتغطي هي غير اللي خلاها هو).
                    PageMotionLayer(pagerState, pages, pal, surahs)

                    // صفحة البحث كتغطي مساحة الصفحة، والشريط السفلي كيبقى ظاهر.
                    if (searchOpen) {
                        SearchSheet(
                            query = query,
                            onQuery = { query = it },
                            outcome = searchOutcome,
                            loaded = ayahs.isNotEmpty(),
                            loadError = textError,
                            font = searchFont,
                            onPeek = { peekAyah = it },
                            onOpen = { ayah -> openAyah(ayah) },
                            onClose = { searchOpen = false; query = ""; searchOutcome = null },
                        )
                    }

                    // نافذة النظرة: الآية و اللي قبلها و اللي بعدها (الضغط المطول على نتيجة).
                    peekAyah?.let { target ->
                        AyahPeekWindow(ayahs, target, searchFont,
                            onDismiss = { peekAyah = null },
                            onOpen = { openAyah(target) },
                            onWordTap = { a, offset ->
                                // الكلمة الملموسة و رقمها: مفتاح شرح الغريب.
                                val word = wordAt(a.text, offset)
                                if (word.isNotEmpty()) {
                                    glossFor = Triple(a, wordNumberAt(a.text, offset), word)
                                }
                            })
                    }

                    // شرح كلمة من نافذة النظرة، فوق النص الموجود أصلاً (الصفحة ما كتتلمسش).
                    glossFor?.let { (a, wordNumber, word) ->
                        val meaning = remember(a, wordNumber) {
                            LocalExtras.gloss(context, a.surah, a.number, wordNumber)
                        }
                        GlossWindow(word = word, surahName = a.surahName, ayahNumber = a.number, meaning = meaning,
                            onDismiss = { glossFor = null })
                    }

                    if (window.isNotEmpty()) {
                        WindowLayer(onDismiss = { window = "" }) { drag ->
                            // كل نافذة تُغلف بـ WindowSurface كما يفعل التطبيق السابق: هي التي ترسم سطحها
                            // المستدير من الأعلى بلون pal.surface وتحدد ارتفاعها بمحتواها.
                            WindowSurface(drag, heightFraction = if (window == "الإعدادات" || window == "التراخيص" || window == "القراء" || window == "التلاوات") null else 0.9f,
                                wrapContent = window == "الإعدادات" || window == "التراخيص" || window == "القراء" || window == "التلاوات",
                                // أين ينتهي الشريط بالضبط: ارتفاعه المقيس ناقص ما خصّصه الـ Scaffold أصلا للمحتوى،
                                // فلا تنزل النافذة مرتين و لا تبقى فجوة تبان فيها الصفحة.
                                bottomPad = windowBottomPad(inner, barPx, LocalDensity.current)) {
                                when (window) {
                                    "الإعدادات" -> {
                                        val saved = remember(downloadsTick) { player.downloads() }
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
                                            onOpenReciters = { window = "القراء" },
                                            onOpenDownloads = { window = "التلاوات" },
                                            onClose = { window = "" },
                                        )
                                    }
                                    "القراء" -> RecitersWindow(
                                        current = reciter,
                                        onPick = { picked ->
                                            reciter = picked
                                            saveReciter(context, picked)
                                            window = ""
                                        },
                                        onClose = { window = "" },
                                    )
                                    "التلاوات" -> DownloadsWindow(
                                        items = remember(downloadsTick) { player.downloads() },
                                        surahName = { n -> surahs.firstOrNull { it.number == n }?.name ?: n.toString() },
                                        onDelete = { r, n -> player.delete(r, n); downloadsTick++ },
                                        onClose = { window = "" },
                                    )
                                    "التراخيص" -> LicencesWindow(onClose = { window = "" })
                                    "السورة" -> SurahPickerWindow(
                                        drag = drag,
                                        // فلتر المفضلة: نفس القلب في التطبيق السابق، يقتصر على السور المحفوظة.
                                        options = surahs.filter { !favoriteOnly || it.number in favorites }
                                            .map { it.number to it.name },
                                        favoriteOnly = favoriteOnly,
                                        showHint = !prefs.getBoolean("surah_hint_dismissed", false),
                                        selectedSurah = pageMeta.getOrNull(page - 1)?.surah ?: 1,
                                        favorites = favorites,
                                        font = searchFont,
                                        onToggleFavorites = { favoriteOnly = !favoriteOnly },
                                        onDismissHint = { prefs.edit().putBoolean("surah_hint_dismissed", true).apply() },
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
                                            player.play(reciter, number, s?.name ?: "")
                                            window = ""
                                        },
                                        onInfo = { themesFor = it },
                                        onClose = { window = "" },
                                    )
                                    "الحزب" -> {
                                        val target = hizbTarget
                                        HizbPickerWindow(
                                            drag = drag,
                                            target = target,
                                            bookmark = bookmarkHizb,
                                            start = hizbs.getOrNull(target - 1)?.let { h ->
                                                // أول حزب كيبدا من البسملة (آية 0 فالنص)، و العرض كيبدا من الآية 1.
                                                Ayah(h.surah, h.surahName, maxOf(1, h.ayah), "", h.page, h.number)
                                            },
                                            onTarget = { hizbTarget = it },
                                            onToggleBookmark = {
                                                // علامة واحدة للحزب، كما في التطبيق السابق: ضغطها مرة أخرى يرفعها.
                                                bookmarkHizb = if (bookmarkHizb == target) 0 else target
                                                prefs.edit().putInt("bookmark_hizb", bookmarkHizb).apply()
                                            },
                                            onGo = { ayah -> scope.launch { pagerState.scrollToPage(ayah.page - 1) }; window = "" },
                                            onClose = { window = "" },
                                        )
                                    }
                                    else -> PagePickerWindow(
                                        drag = drag,
                                        target = pageTarget,
                                        preview = pageMeta.getOrNull(pageTarget - 1)?.preview.orEmpty(),
                                        surahName = pageMeta.getOrNull(pageTarget - 1)?.surahName.orEmpty(),
                                        bookmarked = pageTarget in bookmarkPages,
                                        bookmarks = bookmarkPages,
                                        pageTotal = pages.size,
                                        font = searchFont,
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
                    // موضوعات السورة كتترسم من بعد نافذة السور، و إلا كانت تحتها و ما كتبانش
                    // (هادشي علاش ما كانتش كتبان ف 1.47: الـ WindowLayer كان كيغطيها).
                    if (themesFor > 0) {
                        val s = surahs.firstOrNull { it.number == themesFor }
                        SurahThemesWindow(surahName = s?.name ?: "", surahNumber = themesFor,
                            onDismiss = { themesFor = 0 })
                    }
                // الشريط العلوي: طبقة فوق الصفحة (zIndex 2f) باش الـ AndroidView ما تغطيهش،
                // و الصفحة عندها padding علوي 48dp فالأسفل منو. يختفي مع الشريط السفلي بلمسة على الصفحة.
                // شريط علوي رفيع فيه زر الإعدادات في اليمين (في RTL المركز الأول هو اليمين)،
                // نفس مكان قائمة التطبيق السابق. زر البحث كيجي فاليسار فمرحلة البحث.
                AnimatedVisibility(visible = chromeVisible && !searchOpen, enter = fadeIn(), exit = fadeOut(),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).zIndex(2f)) {
                Box(Modifier.fillMaxWidth().height(Dp(48f))) {
                    Box(
                        Modifier.align(androidx.compose.ui.Alignment.CenterStart).size(Dp(48f)).clip(CircleShape)
                            .clickable { window = if (window == "الإعدادات") "" else "الإعدادات" }
                            .semantics { contentDescription = "الإعدادات" },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        GearGlyph(pal.accent, Modifier.size(Dp(22f)))
                    }
                    // زر البحث ف اليسار (ف RTL CenterEnd هو اليسار)، نفس مكان التطبيق السابق.
                    Box(
                        Modifier.align(androidx.compose.ui.Alignment.CenterEnd).size(Dp(48f)).clip(CircleShape)
                            .clickable {
                                searchOpen = !searchOpen
                                if (!searchOpen) { query = ""; searchOutcome = null }
                            }
                            .semantics { contentDescription = "بحث" },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        SearchGlyph(pal.accent, Modifier.size(Dp(22f)))
                    }
                }
                }
                }
            }
        }
        // سجل العطل السابق: نافذة واحدة عند الفتح، بنص كامل يُنسخ.
        crashLog?.let { log ->
            AlertDialog(
                onDismissRequest = {},
                containerColor = pal.surface,
                title = { Text("حصل خطأ في المرة السابقة", color = pal.strong, fontSize = 19.sp, fontFamily = AppType.ui) },
                text = {
                    Column(Modifier.heightIn(max = Dp(360f)).verticalScroll(rememberScrollState())) {
                        Text(log, fontSize = 11.sp, lineHeight = 15.sp, color = pal.ink)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("crash", log))
                        Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
                    }) { Text("نسخ", color = pal.accent) }
                },
                dismissButton = {
                    TextButton(onClick = { CrashLog.clear(context); crashLog = null }) {
                        Text("إغلاق", color = pal.accent)
                    }
                },
            )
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
private fun PageMotionLayer(pagerState: PagerState, pages: List<PageData>, pal: Palette, surahs: List<SurahInfo>) {
    val context = LocalContext.current
    var area by remember { mutableStateOf(IntSize.Zero) }
    // كاش بمفتاح **فهرس** الصفحة ف اللائحة (0-based) — نفس المفتاح اللي كيتقرا بيه ف الرسم.
    // قبل كان كيتخزن برقم الصفحة (1-based) و كيتقرا بالفهرس، فكان الجار كيتلقى صفحة أخرى
    // و ف اتجاه واحد ما كانش يلقى حتى حاجة → البلاصة كتبان خاوية.
    val cache = remember(area, pal) { mutableStateMapOf<Int, ImageBitmap>() }
    val titleNumbers = remember(surahs) { surahs.associate { MushafPageView.nameFontText(it.name) to it.number } }
    val frac = pagerState.currentPageOffsetFraction
    val cur = pagerState.currentPage
    var lastDir by remember { mutableStateOf(-1) }
    var prevCur by remember { mutableStateOf(cur) }
    LaunchedEffect(cur) {
        if (cur != prevCur) { lastDir = if (cur < prevCur) -1 else 1; prevCur = cur }
    }

    LaunchedEffect(cur, area, pal, pages.size) {
        val w = area.width
        val h = area.height
        if (w <= 0 || h <= 0) return@LaunchedEffect
        // تلات صفحات، و الرسم بالترتيب: الجار اللي ف اتجاه آخر حركة أولا (هو اللي غالبا غادي
        // يطلب من بعد)، من بعد الآخر. باش ما يكونش الجار ناقص فاش كتبدا السحبة.
        // الصفحة الحالية حتى هي كتترسم: ملي الـpager كيقلب currentPage ف وسط السحبة،
        // الصفحة اللي كنا فيها كتولي هي الجار المطلوب — و إلا كانت ف الكاش، ما كايناش miss.
        val order = if (lastDir < 0) intArrayOf(cur, cur - 1, cur + 1) else intArrayOf(cur, cur + 1, cur - 1)
        for (i in order) {
            if (i !in pages.indices) continue
            if (cache.containsKey(i)) continue
            val pd = pages[i]
            val bmp = withContext(Dispatchers.IO) {
                renderPageBitmap(context, pd, w, h, pal, surahs, titleNumbers)
            }
            cache[i] = bmp.asImageBitmap()
            android.util.Log.d("MushafMotion", "render idx=$i page=${pd.number} " +
                "size=${bmp.width}x${bmp.height} ink=${inkCount(bmp)}")
        }
        val keep = setOf(cur - 1, cur, cur + 1)
        cache.keys.filter { it !in keep }.forEach { cache.remove(it) }
    }

    Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }) {
        val w = size.width
        val h = size.height
        // فـ RTL: اللي من بعد (index + 1) على اليسار، واللي قبل (index - 1) على اليمين.
        val shift = frac * w
        if (shift < -1f) {
            val bandLeft = w + shift
            logMotion("right", cur, frac, cache[cur - 1] != null)
            cache[cur - 1]?.let { bmp ->
                clipRect(left = bandLeft, top = 0f, right = w, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset(bandLeft.roundToInt(), 0))
                }
            }
        } else if (shift > 1f) {
            // ف RTL الصفحة اللي كتدخل كتجي من اليمين ف الجوج اتجاهات: بداية الشريط هي shift
            // (ماشي shift - w، و ماشي [0..shift] — هادوك كانو كيرسمو فوق الصفحة الحية).
            logMotion("left", cur, frac, cache[cur + 1] != null)
            cache[cur + 1]?.let { bmp ->
                clipRect(left = shift, top = 0f, right = w, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset(shift.roundToInt(), 0))
                }
            }
        }
    }
}

/** نفس مسار الرسم ديال الصفحة الظاهرة، ولكن فـ bitmap بالقياس اللي غادي ياخدو بلاصتها. */
private fun renderPageBitmap(context: Context, pd: PageData, w: Int, h: Int, pal: Palette,
                             surahs: List<SurahInfo>, titleNumbers: Map<String, Int>): Bitmap {
    val v = MushafPageView(context)
    v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
    // نفس الزخرفة ديال الصفحة الحقيقية: بلاها الصفحة اللي كتدخل فالسحبة كتبان بلا عنوان.
    v.setSurahHeaders(headerLinesFor(pd, surahs), headerNamesFor(pd, surahs))
    v.setTitleNumbers(titleNumbers)
    v.setPage(
        pd.number,
        pd.lines,
        pd.centeredLineIndices,
        MushafRepository.pageTypeface(context, pd.number),
        MushafRepository.basmalaTypeface(context, pd.number),
    )
    v.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
    )
    v.layout(0, 0, w, h)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
    v.draw(android.graphics.Canvas(bmp))
    return bmp
}

/** بدايات السور ف الصفحة، بالترتيب: أسطر البسملة اللي كتوافق كل سورة كتبدا فيها. */
private fun headerEntries(pd: PageData, surahs: List<SurahInfo>): List<Pair<Int, SurahInfo>> {
    val starts = surahs.filter { it.page == pd.number }
    if (starts.isEmpty()) return emptyList()
    val basmalas = pd.lines.indices.filter { pd.lines[it] == MushafPageView.BASMALA }
    // سورة بلا بسملة (التوبة) ما كتاخدش شريط، فكنطابقو بالترتيب غير قد ما كاين.
    return starts.zip(basmalas).map { (s, line) -> line to s }
}

private fun headersOnPage(pd: PageData, surahs: List<SurahInfo>): List<Pair<Int, String>> =
    headerEntries(pd, surahs).map { (line, s) -> line to s.name }

/**
 * رقم السورة إلا كان الضغط المطوّل واقع على سطر عنوان سورة ف الصفحة، و 0 إلا لا.
 * الحساب هو نفس حساب الرسم: نفس الصفوف، نفس علو السطر، نفس موضع الكتلة ف الوسط.
 */
private fun surahAtPoint(pd: PageData, surahs: List<SurahInfo>, w: Float, h: Float, x: Float, y: Float): Int {
    if (w <= 0f || h <= 0f) return 0
    val kind = ArrayList<Int>(pd.lines.size)
    val lineOf = ArrayList<Int>(pd.lines.size)
    for ((i, ln) in pd.lines.withIndex()) {
        if (ln.startsWith(MushafPageView.TITLE_MARK)) {
            kind.add(MushafPageView.ROW_TITLE); lineOf.add(i)
        } else {
            kind.add(if (ln == MushafPageView.BASMALA) MushafPageView.ROW_BASMALA else MushafPageView.ROW_TEXT)
            lineOf.add(i)
        }
    }
    val rowH = h / 15f
    val blockTop = (h - 15f * rowH) / 2f
    val bandH = rowH * MushafPageView.BAND_ROW_RATIO
    val bandLeft = w * MushafPageView.BAND_INSET_FRAC
    val bandRight = w - w * MushafPageView.BAND_INSET_FRAC
    if (x < bandLeft || x > bandRight) return 0
    val onPage = surahs.filter { it.page == pd.number }
    for (r in kind.indices) {
        if (kind[r] != MushafPageView.ROW_TITLE) continue
        val cy = blockTop + r * rowH + rowH / 2f
        if (y < cy - bandH / 2f || y > cy + bandH / 2f) continue
        // الاسم مكتوب ف سطر العنوان نفسه، فكنطابقو بيه. هكذا كيخدم حتى ف التوبة
        // اللي ما عندهاش سطر بسملة تحت العنوان.
        val label = pd.lines.getOrNull(lineOf[r])?.removePrefix(MushafPageView.TITLE_MARK) ?: return 0
        return onPage.firstOrNull { MushafPageView.nameFontText(it.name) == label }?.number ?: 0
    }
    return 0
}

private fun headerLinesFor(pd: PageData, surahs: List<SurahInfo>): IntArray =
    headersOnPage(pd, surahs).map { it.first }.toIntArray()

private fun headerNamesFor(pd: PageData, surahs: List<SurahInfo>): Array<String> =
    headersOnPage(pd, surahs).map { it.second }.toTypedArray()

/** عدد البكسلات اللي ماشي بلون الورق، ف عينة: باش نعرفو واش الصورة المحفوظة فيها نص و لا خاوية. */
private fun inkCount(bmp: Bitmap): Int {
    // لون الورق كيتقرا من الركن (دائما خلفية)، حيت الصورة RGB_565 فما كيتقارنش مع ARGB.
    val bg = bmp.getPixel(0, 0)
    var n = 0
    var y = 0
    while (y < bmp.height) {
        var x = 0
        while (x < bmp.width) {
            if (bmp.getPixel(x, y) != bg) n++
            x += 8
        }
        y += 8
    }
    return n
}

/** سطر لوغ واحد كل 200 مللي ثانية: واش الصورة ديال الجار كانت ف الكاش فاش الطبقة بغات ترسمها. */
private var lastMotionLog = 0L
private fun logMotion(side: String, cur: Int, frac: Float, hit: Boolean) {
    val now = android.os.SystemClock.uptimeMillis()
    if (now - lastMotionLog < 200) return
    lastMotionLog = now
    android.util.Log.d("MushafMotion", "%s cur=%d frac=%.3f key=%d %s".format(
        side, cur, frac, if (side == "right") cur - 1 else cur + 1, if (hit) "hit" else "miss"))
}
