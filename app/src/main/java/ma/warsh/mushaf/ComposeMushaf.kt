package ma.warsh.mushaf

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ma.warsh.mushaf.oldui.Ayah
import ma.warsh.mushaf.oldui.AyahPeekWindow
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
    // حجم البسملة (سلايدر مؤقت ف الإعدادات): كيتقرا من الملف و كيتطبق ف الحين على الصفحة.
    var basmalaScale by remember { mutableFloatStateOf(loadBasmalaScale(context)) }
    var favorites by remember { mutableStateOf(loadFavorites(context)) }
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

    // الصفحة الحالية تُقرأ في تأثير، لا أثناء التركيب، حتى لا تُعاد النوافذ كل إطار.
    LaunchedEffect(pagerState.currentPage) {
        val current = pages.getOrNull(pagerState.currentPage)?.number ?: return@LaunchedEffect
        if (current != page) {
            page = current
            onPageSelected(current)
        }
    }

    // فتح آية من نتيجة بحث: نروح لصفحتها و نسد البحث.
    val openAyah: (Ayah) -> Unit = { ayah ->
        scope.launch { pagerState.scrollToPage((ayah.page - 1).coerceIn(0, pages.size - 1)) }
        peekAyah = null
        searchOpen = false
        query = ""
        searchOutcome = null
    }

    CompositionLocalProvider(LocalPalette provides pal, LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = pal.bg,
            bottomBar = {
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
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                // مساحة الصفحة وحدها: النافذة تصعد داخلها بارتفاع محتواها، والشريط يبقى ظاهرا تحتها.
                Box(Modifier.fillMaxSize()) {
                    // الصفحة كتاخد المساحة كاملة minus الشريط العلوي، فما تقدرش تغطيه.
                    Box(Modifier.fillMaxSize().padding(top = Dp(48f))) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
                        val pd = pages[index]
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            // الصفحة كتتعطى للـ View فاش كيتخلق، ماشي غير فـ update: هكذا أول إطار ديال
                            // الصفحة اللي كتجي مع السحبة كيكون فيه النص، ماشي سطح خاوي.
                            factory = { ctx ->
                                MushafPageView(ctx).also { v ->
                                    v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
                                    v.setBasmalaScale(basmalaScale)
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
                                // اللونان يتبعان المظهر، و حجم البسملة يتبع السلايدر؛
                                // الرسم نفسه (الأسطر، القياسات، الخط) ما تبدلش.
                                view.setColors(pal.bg.toArgb(), pal.ink.toArgb())
                                view.setBasmalaScale(basmalaScale)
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
                    // صفحة الجار مرسومة فـ bitmap فوق الـ pager، مقصوصة على البلاصة اللي خلاها،
                    // فكتبان من أول إطار ديال السحبة، وما كتحتاجش صفحة تانية مركبة حداها.
                    NeighbourBackdrop(pagerState, pages, pal, basmalaScale)
                    }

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
                            onOpen = { openAyah(target) })
                    }

                    if (window.isNotEmpty()) {
                        WindowLayer(onDismiss = { window = "" }) { drag ->
                            // كل نافذة تُغلف بـ WindowSurface كما يفعل التطبيق السابق: هي التي ترسم سطحها
                            // المستدير من الأعلى بلون pal.surface وتحدد ارتفاعها بمحتواها.
                            WindowSurface(drag, heightFraction = if (window == "الإعدادات") null else 0.9f,
                                wrapContent = window == "الإعدادات") {
                                when (window) {
                                    "الإعدادات" -> SettingsWindow(
                                        themeMode = themeMode,
                                        onThemeMode = { mode ->
                                            themeMode = mode
                                            saveThemeMode(context, mode)
                                        },
                                        basmalaScale = basmalaScale,
                                        onBasmalaScale = { v ->
                                            val snapped = (v * 100f).roundToInt() / 100f
                                            basmalaScale = snapped
                                            saveBasmalaScale(context, snapped)
                                        },
                                        onClose = { window = "" },
                                    )
                                    "السورة" -> SurahPickerWindow(
                                        drag = drag,
                                        options = surahs.map { it.number to it.name },
                                        favoriteOnly = false,
                                        showHint = !prefs.getBoolean("surah_hint_dismissed", false),
                                        selectedSurah = pageMeta.getOrNull(page - 1)?.surah ?: 1,
                                        favorites = favorites,
                                        font = searchFont,
                                        onToggleFavorites = {},
                                        onDismissHint = { prefs.edit().putBoolean("surah_hint_dismissed", true).apply() },
                                        onPick = { number ->
                                            surahs.firstOrNull { it.number == number }?.let { s -> scope.launch { pagerState.scrollToPage(s.page - 1) } }
                                            window = ""
                                        },
                                        onToggleFavorite = { number ->
                                            favorites = if (number in favorites) favorites - number else favorites + number
                                            saveFavorites(context, favorites)
                                        },
                                        onPlay = { },
                                        onClose = { window = "" },
                                    )
                                    "الحزب" -> {
                                        val target = hizbTarget
                                        HizbPickerWindow(
                                            drag = drag,
                                            target = target,
                                            bookmark = prefs.getInt("bookmark_hizb", 0),
                                            start = hizbs.getOrNull(target - 1)?.let { h ->
                                                // أول حزب كيبدا من البسملة (آية 0 فالنص)، و العرض كيبدا من الآية 1.
                                                Ayah(h.surah, h.surahName, maxOf(1, h.ayah), "", h.page, h.number)
                                            },
                                            onTarget = { hizbTarget = it },
                                            onToggleBookmark = { },
                                            onGo = { ayah -> scope.launch { pagerState.scrollToPage(ayah.page - 1) }; window = "" },
                                            onClose = { window = "" },
                                        )
                                    }
                                    else -> PagePickerWindow(
                                        drag = drag,
                                        target = pageTarget,
                                        preview = pageMeta.getOrNull(pageTarget - 1)?.preview.orEmpty(),
                                        surahName = pageMeta.getOrNull(pageTarget - 1)?.surahName.orEmpty(),
                                        bookmarked = prefs.getInt("bookmark_page", 0) == pageTarget,
                                        bookmarks = setOf(prefs.getInt("bookmark_page", 0)).filter { it > 0 }.toSet(),
                                        pageTotal = pages.size,
                                        font = searchFont,
                                        onTarget = { pageTarget = it },
                                        onToggleBookmark = { },
                                        onGo = { p -> scope.launch { pagerState.scrollToPage(p - 1) }; window = "" },
                                        onClose = { window = "" },
                                    )
                                }
                            }
                        }
                    }
                // الشريط العلوي: طبقة فوق الصفحة (zIndex 2f) باش الـ AndroidView ما تغطيهش،
                // و الصفحة عندها padding علوي 48dp فالأسفل منو.
                // شريط علوي رفيع فيه زر الإعدادات في اليمين (في RTL المركز الأول هو اليمين)،
                // نفس مكان قائمة التطبيق السابق. زر البحث كيجي فاليسار فمرحلة البحث.
                if (!searchOpen) Box(Modifier.fillMaxWidth().height(Dp(48f)).zIndex(2f)) {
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

/** حجم البسملة المحفوظ (سلايدر مؤقت ف الإعدادات). الافتراضي 0.68 كما ف 1.37. */
internal fun loadBasmalaScale(context: Context): Float =
    context.getSharedPreferences("mushaf", Context.MODE_PRIVATE)
        .getFloat("basmala_scale", MushafPageView.BASMALA_RATIO_DEFAULT)
        .coerceIn(MushafPageView.BASMALA_SCALE_MIN, MushafPageView.BASMALA_SCALE_MAX)

private fun saveBasmalaScale(context: Context, value: Float) {
    context.getSharedPreferences("mushaf", Context.MODE_PRIVATE).edit()
        .putFloat("basmala_scale", value.coerceIn(MushafPageView.BASMALA_SCALE_MIN, MushafPageView.BASMALA_SCALE_MAX))
        .apply()
}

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
private fun NeighbourBackdrop(pagerState: PagerState, pages: List<PageData>, pal: Palette, basmalaScale: Float) {
    val context = LocalContext.current
    var area by remember { mutableStateOf(IntSize.Zero) }
    var right by remember { mutableStateOf<ImageBitmap?>(null) }
    var left by remember { mutableStateOf<ImageBitmap?>(null) }
    var current by remember { mutableStateOf<ImageBitmap?>(null) }

    // كتقرا هنا ماشي داخل الرسم، باش القيمة تتبدل مع كل إطار والسحب كيمشي.
    val frac = pagerState.currentPageOffsetFraction

    LaunchedEffect(pagerState.currentPage, area, pal, basmalaScale) {
        val cur = pagerState.currentPage
        val w = area.width
        val h = area.height
        if (w <= 0 || h <= 0) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val c = pages.getOrNull(cur)?.let { renderPageBitmap(context, it, w, h, pal, basmalaScale) }
            val r = pages.getOrNull(cur - 1)?.let { renderPageBitmap(context, it, w, h, pal, basmalaScale) }
            val l = pages.getOrNull(cur + 1)?.let { renderPageBitmap(context, it, w, h, pal, basmalaScale) }
            withContext(Dispatchers.Main) {
                current = c?.asImageBitmap()
                right = r?.asImageBitmap()
                left = l?.asImageBitmap()
            }
        }
    }

    Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }) {
        val w = size.width
        val h = size.height
        // فـ RTL: اللي من بعد (index + 1) على اليسار، واللي قبل (index - 1) على اليمين.
        val shift = frac * w
        if (shift < -1f) {
            // الصفحة تحركات لليسر، فالبلاصة الخاوية على اليمين، وصفحة (index - 1) هي اللي كتدخل.
            val bandLeft = w + shift
            // الصفحة اللي كيتقرا: نفس الصورة مرسومة فبلاصتها، كتبان غير فاش الـ View يبقى خاوي.
            current?.let { bmp ->
                clipRect(left = 0f, top = 0f, right = bandLeft, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset(shift.roundToInt(), 0))
                }
            }
            right?.let { bmp ->
                clipRect(left = bandLeft, top = 0f, right = w, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset(bandLeft.roundToInt(), 0))
                }
            }
        } else if (shift > 1f) {
            // الصفحة تحركات لليمن، فالبلاصة الخاوية على اليسار، وصفحة (index + 1) هي اللي كتدخل.
            current?.let { bmp ->
                clipRect(left = shift, top = 0f, right = w, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset(shift.roundToInt(), 0))
                }
            }
            left?.let { bmp ->
                clipRect(left = 0f, top = 0f, right = shift, bottom = h) {
                    drawImage(bmp, dstOffset = IntOffset((shift - w).roundToInt(), 0))
                }
            }
        }
    }
}

/** نفس مسار الرسم ديال الصفحة الظاهرة، ولكن فـ bitmap بالقياس اللي غادي ياخدو بلاصتها. */
private fun renderPageBitmap(context: Context, pd: PageData, w: Int, h: Int, pal: Palette, basmalaScale: Float): Bitmap {
    val v = MushafPageView(context)
    v.setColors(pal.bg.toArgb(), pal.ink.toArgb())
    v.setBasmalaScale(basmalaScale)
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
