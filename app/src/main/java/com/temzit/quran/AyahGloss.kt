package com.temzit.quran

import android.content.Context
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.min

/**
 * ميزة «النقر على الآية لشرح كلماتها»، ف الوضع العمودي وحده، و ف هاد الملف وحدو.
 *
 * ما كتشارك حتى حالة مع القارئ: القارئ كيعطيها الصفحات، رقم الصفحة الحالية، مقاس مساحة
 * الصفحة، و علو بلاصة الشريط العلوي. هي كتحسب السطر و الـ glyph تحت الإصبع، كتلقى الآية
 * من خريطة الآية←سطر اللي ف التطبيق، و كتحل نافذة فيها كلمات الآية و شرح كل كلمة من
 * ملف شرح الغريب اللي مع التطبيق. كلمة بلا شرح كتبان بلا شرح، و ما كتخمّنش.
 */
internal class AyahGlossState {

    var open by mutableStateOf(false)
        private set
    var ayah by mutableStateOf<Ayah?>(null)
        private set
    var words by mutableStateOf<List<Pair<String, String?>>>(emptyList())
        private set
    /** الكلمة اللي كانت تحت الإصبع ف الصفحة: النافذة كتحل عليها مشروحة دغيا. */
    var initialWord by mutableStateOf(-1)
    /** كل عرض جديد (آية أخرى) كيزيد الجيل: النافذة كتبدا من غير كلمة مشروحة و بلا تظليل. */
    var generation by mutableIntStateOf(0)
    /** وقت آخر تنقّل بين الآيات: نقرة قريبة منو ما كتحسبش (السحب ما كيعطي كلمة). */
    var lastMoveAt by mutableStateOf(0L)

    // الضغطة اللي تسنّات: صفحة، سطر، glyph. كتتحل ملي يكون النص و الخريطة واجدين.
    internal var pending by mutableStateOf<IntArray?>(null)   // صفحة، سطر، glyph (من اليمين)

    /** كل الآيات بالترتيب: نافذة الشرح كتسحب بيناتها. */
    internal var ayat: List<Ayah> = emptyList()
    /** كيتعطى ف rememberAyahGlossState: الآية اللي استقرت عليها النافذة. */
    internal var settleOn: ((Ayah) -> Unit)? = null
    /** تشخيص: حل النافذة على (سورة، آية) بلا نقرة. */
    internal var forceOpen: ((Int, Int) -> Unit)? = null
    /** الآيات اللي كتتشغل حسب المدى المختار: من الآية اللي ف النافذة. */
    internal var rangeFor: ((Ayah, AyahRangeMode, Int) -> List<Ayah>)? = null
    /** مشغل التلاوة: عايش مع الحالة ماشي مع النافذة، فالتلاوة كتكمل فاش كتسد النافذة. */
    internal var audio: AyahPlayer? = null
    /** خريطة الآية←الصفحة: شريط السماع كيعرض فيها صفحة اللي كيتقرا. */
    internal var resolver: AyahResolver? = null
    /** تفسير الآية (Tafsir.kt): زر ف هاد النافذة كيحل نافذة التفسير فوقها. */
    internal var tafsir: TafsirState? = null

    fun show(ayah: Ayah, words: List<Pair<String, String?>>, word: Int = -1) {
        this.ayah = ayah
        this.words = words
        this.initialWord = word
        generation++
        open = true
    }

    fun close() {
        open = false
        ayah = null
        words = emptyList()
        initialWord = -1
    }
}

/**
 * نقطة تشخيص للـdebug فقط: الفحص كيقدر يحل نافذة الشرح على آية معينة (سورة:آية) بلا ما يضرب
 * على الصفحة. ف البناء العادي ما كاينش لا هاد الاسم لا اللي كيكتب فيه.
 */
internal object AyahGlossProbe {
    var spec by mutableStateOf<String?>(null)
    var token by mutableIntStateOf(0)

    fun push(value: String?) {
        if (value == null) return
        spec = value
        token++
    }

    /** نفس الشي للتكرار: `--es repeat always|custom|once` باش الفحص يجرّب الحلقة بلا ما يضرب على الزر. */
    var repeat by mutableStateOf<String?>(null)

    fun pushRepeat(value: String?) {
        if (value.isNullOrBlank()) return
        repeat = value
    }
}

@Composable
internal fun rememberAyahGlossState(context: Context): AyahGlossState {
    val state = remember { AyahGlossState() }
    val resolver = remember(context) { AyahResolver(context) }
    state.audio = remember(context) { AyahPlayer(context) }
    state.resolver = resolver
    val tafsir = remember { TafsirState() }
    state.tafsir = tafsir
    // تشخيص: `--es tafsir 1:1` كيحل نافذة التفسير بلا ما تضرب على الزر.
    LaunchedEffect(TafsirProbe.token) {
        val spec = TafsirProbe.spec ?: return@LaunchedEffect
        val parts = spec.split(":")
        val s = parts.getOrNull(0)?.toIntOrNull() ?: return@LaunchedEffect
        val a = parts.getOrNull(1)?.toIntOrNull() ?: return@LaunchedEffect
        val ay = resolver.ayahOf(s, a) ?: return@LaunchedEffect
        tafsir.openFor(ay)
    }
    LaunchedEffect(state.pending) {
        val p = state.pending ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) { resolver.ayahAt(p[0], p[1], p[2]) }
        android.util.Log.i("GLOSS", "resolve page=${p[0]} line=${p[1]} glyph=${p[2]} -> " +
            (found?.let { "${it.first.surah}:${it.first.number} word=${it.second}" } ?: "none"))
        state.pending = null
        if (found != null) {
            val words = withContext(Dispatchers.Default) { resolver.wordsOf(context, found.first) }
            state.show(found.first, words, resolver.tokenOf(found.first, found.second))
        }
    }
    state.ayat = resolver.allAyahs() ?: emptyList()
    state.forceOpen = { s, a ->
        val ay = resolver.ayahOf(s, a)
        if (ay != null) state.show(ay, resolver.wordsOf(context, ay), resolver.tokenOf(ay, 0))
    }
    state.rangeFor = { cur, mode, customEnd ->
        when (mode) {
            AyahRangeMode.AYAH -> listOf(cur)
            AyahRangeMode.PAGE -> {
                val p = resolver.pageOf(cur.surah, cur.number)
                if (p == null) listOf(cur)
                else resolver.ayahsOnPage(p).filter { it.surah != cur.surah || it.number >= cur.number }
            }
            AyahRangeMode.SURAH -> state.ayat.filter { it.surah == cur.surah && it.number >= cur.number }
            AyahRangeMode.CUSTOM -> state.ayat.filter { it.surah == cur.surah && it.number in cur.number..customEnd }
        }
    }
    state.settleOn = { next ->
        // آية أخرى: أول كلمة فيها هي اللي كتتحل مشروحة و مظللة، بحال النقرة على الكلمة.
        state.show(next, resolver.wordsOf(context, next), resolver.tokenOf(next, 0))
        state.lastMoveAt = android.os.SystemClock.uptimeMillis()
    }
    return state
}

/**
 * نافذة الشرح: فوق، الآية كاملة بخط المصحف نفسه (نفس خط نص الحزمة اللي كترسم بيه الآيات
 * ف نوافذ البحث و النظرة). كل كلمة ف الآية كتتلمس، و الشرح كيبان تحت.
 *
 * ما كاينش شي ليستة ديال الكلمات: الكلمات هي الآية نفسها، و اللي كيتلمس منها هو اللي كيتشرح.
 * السحب الأفقي: نفس سلوك القارئ (HorizontalPager)، فالآية الجديدة كتدخل مع الإصبع و القديمة
 * كتخرج، و الآية اللي كتستقر هي اللي كتتشرح: أول كلمة فيها كتتحل مشروحة و مظللة.
 */
@Composable
internal fun AyahGlossHost(state: AyahGlossState, bottomPad: androidx.compose.ui.unit.Dp, reciterKey: String) {
    if (!state.open) return
    val pal = LocalPalette.current
    val context = LocalContext.current
    val a = state.ayah ?: return
    val list = state.ayat
    if (list.isEmpty()) return
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
    // خط المصحف: نفس خط نص الحزمة (UthmanicWarsh)، هو اللي كيترسمو بيه الآيات ف التطبيق.
    val pageFont = remember(context) {
        val f = java.io.File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }
    // التلاوة: المشغل عايش مع الحالة (AyahAudio.kt) فكتكمل فاش كتسد النافذة، و كتبدل الآية مع
    // السحب داخل النافذة. كتوقف غير من زر الإيقاف ولا من ميديا النظام ولا فاش كيسالي المدى.
    val audio = state.audio ?: remember { AyahPlayer(context) }
    var tappedIndex by remember(state.generation) { mutableIntStateOf(state.initialWord) }
    var pageHeightPx by remember { mutableIntStateOf(0) }
    // مدى التلاوة: الآية وحدها افتراضيا، و الترس كيبدلو.
    var rangeOpen by remember { mutableStateOf(false) }
    // التكرار: الاختيار عايش ف اللاعب (state.audio)، ماشي ف النافذة، فكيبقى من بعد ما كتسد.
    var repeatOpen by remember { mutableStateOf(false) }
    // تشخيص: `--es repeat always` كيختار التكرار قبل ما تبدا التلاوة.
    remember(state.generation) {
        when (AyahGlossProbe.repeat) {
            "always" -> audio.repeatMode = AyahRepeatMode.ALWAYS
            "custom" -> { audio.repeatMode = AyahRepeatMode.CUSTOM; audio.repeatCount = 2 }
            "once" -> audio.repeatMode = AyahRepeatMode.ONCE
        }
    }
    var rangeMode by remember { mutableStateOf(AyahRangeMode.AYAH) }
    var customEnd by remember(state.generation) { mutableIntStateOf(a.number) }
    val lastAyah = remember(a.surah, state.ayat) {
        state.ayat.filter { it.surah == a.surah }.maxOfOrNull { it.number } ?: a.number
    }
    val density = LocalDensity.current
    val startIndex = remember(a.surah, a.number, list) {
        list.indexOfFirst { it.surah == a.surah && it.number == a.number }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = startIndex) { list.size }
    // التنقّل بين الآيات: الـpager كيحرّك الآيتين مع الإصبع، و فاش كتستقر واحدة كتولي هي
    // اللي كتتشرح — أول كلمة فيها، بحال النقرة على الكلمة ف الصفحة.
    LaunchedEffect(pagerState, list) {
        snapshotFlow { pagerState.settledPage }.collect { p ->
            val next = list.getOrNull(p) ?: return@collect
            val cur = state.ayah
            if (cur == null || next.surah != cur.surah || next.number != cur.number) {
                state.settleOn?.invoke(next)
            }
        }
    }
    // السحب لآية أخرى و التلاوة خدامة: كتمشي معاه من الآية الجديدة بنفس المدى.
    LaunchedEffect(state.generation) {
        if (audio.state != AyahAudioState.IDLE) {
            val ayat = state.rangeFor?.invoke(a, rangeMode, customEnd) ?: listOf(a)
            audio.play(reciterKey, ayat.map { it.surah to it.number }, rangeTitle(a, rangeMode, customEnd))
        }
    }
    WindowLayer(onDismiss = { state.close() }) { win ->
        // النافذة كتوقف فوق الشريط السفلي: ما كتغطيهش و ما كتحلش بلا شريط.
        WindowSurface(win, "", bottomPad = bottomPad, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight)
                .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp)) {
                // سطر علوي: زر واحد (تشغيل/إيقاف) ف اليمين، ترس المدى ف اليسار، و العنوان ف الوسط.
                Box(Modifier.fillMaxWidth()) {
                    Text("سورة ${a.surahName}، الآية ${a.number}", color = pal.accent, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, fontFamily = AppType.ui, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 96.dp))
                    Box(Modifier.align(androidx.compose.ui.Alignment.CenterStart)) {
                        AyahPlayToggle(audio.state) {
                            if (audio.state == AyahAudioState.IDLE) {
                                val ayat = state.rangeFor?.invoke(a, rangeMode, customEnd) ?: listOf(a)
                                val tracks = ayat.map { it.surah to it.number }
                                audio.play(reciterKey, tracks, rangeTitle(a, rangeMode, customEnd))
                            } else {
                                audio.stop()
                            }
                        }
                    }
                    Row(Modifier.align(androidx.compose.ui.Alignment.CenterEnd),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        AyahRepeatButton(repeatOpen || audio.repeatMode != AyahRepeatMode.ONCE) {
                            repeatOpen = !repeatOpen
                            if (repeatOpen) rangeOpen = false
                        }
                        AyahRangeGear(rangeOpen || rangeMode != AyahRangeMode.AYAH) {
                            rangeOpen = !rangeOpen
                            if (rangeOpen) repeatOpen = false
                        }
                    }
                }
                RepeatCard(
                    visible = repeatOpen,
                    mode = audio.repeatMode,
                    count = audio.repeatCount,
                    onMode = { m -> audio.repeatMode = m },
                    onCount = { v -> audio.repeatCount = v },
                    onDismiss = { repeatOpen = false },
                )
                if (rangeOpen) {
                    AyahRangePanel(
                        mode = rangeMode,
                        onMode = { m -> rangeMode = m; audio.stop() },
                        currentAyah = a.number,
                        customEnd = customEnd,
                        lastAyah = lastAyah,
                        onCustomEnd = { v -> customEnd = v; audio.stop() },
                    )
                }
                AyahAudioNote(audio.state, audio.failed)
                Spacer(Modifier.height(10.dp))
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(max = maxHeight * 0.45f)
                        .height(with(density) { pageHeightPx.toDp() }.coerceAtLeast(1.dp)),
                ) { p ->
                    val item = list.getOrNull(p) ?: return@HorizontalPager
                    AyahGlossPage(
                        item = item,
                        highlight = if (p == pagerState.settledPage) tappedIndex else -1,
                        font = pageFont,
                        ink = pal.ink,
                        mark = pal.favBadge,
                        onTap = { tappedIndex = it },
                        onLayout = { if (p == pagerState.settledPage) pageHeightPx = it.size.height },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.divider))
                Spacer(Modifier.height(10.dp))
                val tokens = remember(a) { a.text.split(Regex("\\s+")).filter { it.isNotEmpty() } }
                if (tappedIndex !in tokens.indices) {
                    Text("المس كلمة من الآية لترى شرحها.", color = pal.muted, fontSize = 15.sp,
                        fontFamily = AppType.ui, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        textAlign = TextAlign.Center)
                } else {
                    val meaning = state.words.getOrNull(tappedIndex)?.second
                    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.3f).verticalScroll(rememberScrollState())) {
                        // الشرح ف الوسط، بهامش سفلي واسع.
                        Text(meaning ?: "لا يوجد شرح لهذه الكلمة.", color = if (meaning == null) pal.muted else pal.ink,
                            fontSize = 16.sp, lineHeight = 26.sp, fontFamily = AppType.ui,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(16.dp))
                    }
                }
                // تفسير الآية كاملة من الشبكة (Tafsir.kt): إضافة تحت الشرح، الشرح ما تبدلش.
                val tafsirState = state.tafsir
                if (tafsirState != null) TafsirButton { tafsirState.openFor(a) }
            }
        }
    }
    BackHandler { state.close() }
}

/**
 * آية واحدة داخل النافذة: النص بخط المصحف، التظليل على الكلمة المشروحة، و اللمس كيختار كلمة.
 * كتتقاس على قد ما كتبدل باش الـpager يعرف علو الصفحة.
 */
@Composable
private fun AyahGlossPage(
    item: Ayah,
    highlight: Int,
    font: FontFamily?,
    ink: androidx.compose.ui.graphics.Color,
    mark: androidx.compose.ui.graphics.Color,
    onTap: (Int) -> Unit,
    onLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit,
) {
    val tokens = remember(item) { item.text.split(Regex("\\s+")).filter { it.isNotEmpty() } }
    val starts = remember(item) {
        val out = ArrayList<Int>(tokens.size)
        var i = 0
        for (t in tokens) {
            while (i < item.text.length && item.text[i].isWhitespace()) i++
            out.add(i)
            i += t.length
        }
        out
    }
    fun rangeOf(k: Int): IntRange {
        val from = starts[k]
        val to = if (k + 1 < starts.size) starts[k + 1] else item.text.length
        return from until to
    }
    // الكلمة المشروحة كتتظلل ف الآية: هي البلاصة الوحيدة اللي كتبان فيها الكلمة.
    val shown = remember(item, highlight) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(item.text)
            if (highlight in tokens.indices) {
                val r = rangeOf(highlight)
                addStyle(androidx.compose.ui.text.SpanStyle(background = mark.copy(alpha = 0.55f)),
                    r.first, r.last + 1)
            }
        }
    }
    var layout by remember(item) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            text = shown,
            color = ink,
            fontFamily = font,
            fontSize = 26.sp,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(item) {
                    detectTapGestures { pos ->
                        val off = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
                        for (k in starts.indices) {
                            if (off in rangeOf(k)) { onTap(k); break }
                        }
                    }
                },
            onTextLayout = { layout = it; onLayout(it) },
        )
    }
}

/**
 * الإيماءة: نقرة واحدة على نص آية ف الصفحة. ما كتاخدش النقرة إلا إلا كان تحت الإصبع نص
 * آية فعلا، فالنقرة على الفراغ بين السطور ولا على الهامش كتبقى للنقر العادي (الشريطين).
 */
internal fun Modifier.ayahGlossTap(
    state: AyahGlossState,
    context: Context,
    pages: List<PageData>,
    pageIndex: () -> Int,
    box: () -> IntSize,
    padTopPx: Float,
    enabled: Boolean,
): Modifier = this.pointerInput(pages, enabled) {
    if (!enabled) return@pointerInput
    val resolver = AyahResolver(context)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        if (abs(up.position.x - down.position.x) > slop || abs(up.position.y - down.position.y) > slop) {
            return@awaitEachGesture
        }
        val pd = pages.getOrNull(pageIndex()) ?: return@awaitEachGesture
        val b = box()
        val hit = resolver.pointToLineGlyph(pd, b.width.toFloat(), b.height - padTopPx,
            down.position.x, down.position.y - padTopPx)
        android.util.Log.i("GLOSS", "tap page=${pd.number} box=${b.width}x${b.height} at=(${down.position.x},${down.position.y}) hit=$hit")
        if (hit == null) return@awaitEachGesture
        up.consume()
        state.pending = intArrayOf(pd.number, hit.first, hit.second)
    }
}

/**
 * القياس: نفس قياس الرسم ف MushafPageView (نفس الهوامش، نفس علو السطر، نفس سقف الحجم،
 * نفس حلقة التصغير)، فالسطر و الحرف اللي تحت الإصبع هو اللي كيتحسب. الرسم ما كيتلمسش.
 *
 * الأسطر ف الحزمة معكوسة: أول codepoint ف السطر هو أقصى اليسار، و drawText كيرسمهم من
 * اليسار. إذن رقم الـ glyph 0 من اليمين هو آخر codepoint ف السطر. المواضع ف ayah-words.json
 * محسوبة بنفس الترتيب (0 = أقصى اليمين)، و كل آية عندها ف كل سطر مقطع [سطر، أول glyph،
 * آخر glyph، السورة، الآية، أول كلمة، عدد الكلمات].
 */
internal class AyahResolver(private val context: Context) {

    private var ayahs: List<Ayah>? = null
    private var segments: Map<Int, Array<IntArray>>? = null

    private fun load() {
        if (ayahs == null && MushafRepository.hasText(context)) {
            ayahs = runCatching { MushafRepository.loadAyahs(context) }.getOrNull()
        }
        if (segments == null) {
            segments = runCatching {
                val text = context.assets.open("ayah-words.json").use { it.bufferedReader().readText() }
                val pages = org.json.JSONObject(text).getJSONObject("pages")
                val out = HashMap<Int, Array<IntArray>>(pages.length() * 2)
                for (key in pages.keys()) {
                    val arr = pages.getJSONArray(key)
                    val rows = Array(arr.length()) { i ->
                        val e = arr.getJSONArray(i)
                        IntArray(7) { k -> e.getInt(k) }
                    }
                    rows.sortWith(compareBy<IntArray>({ it[0] }, { it[1] }))
                    out[key.toInt()] = rows
                }
                out
            }.getOrNull()
        }
    }

    /** كل الآيات بالترتيب: التنقّل بين الآيات ف نافذة الشرح كيدور عليها. */
    fun allAyahs(): List<Ayah>? {
        load()
        return ayahs
    }

    /**
     * (السطر، رقم الـ glyph من اليمين) تحت نقطة ف مساحة الصفحة، أو null إلا ما كانش نص
     * آية تحت الإصبع (بسملة، سطر عنوان، هامش).
     */
    fun pointToLineGlyph(pd: PageData, w: Float, h: Float, x: Float, y: Float): Pair<Int, Int>? {
        if (w <= 0f || h <= 0f) return null
        val mx = w * 0.05f
        val maxW = w - 2f * mx
        val top = h * 0.035f
        val bottom = h * 0.959f
        val rowH = h / 15f
        fun miss(why: String): Pair<Int, Int>? {
            android.util.Log.i("GLOSS", "miss page=${pd.number} w=$w h=$h at=($x,$y) rowH=$rowH: $why")
            return null
        }
        if (y < 0f || y > h) return miss("y outside the page")
        // كل سطر ف الصفحة كياخد صف واحد: صف = موضع السطر ف ليستة الأسطر.
        val lineIndex = (y / rowH).toInt().coerceIn(0, 14)
        if (lineIndex >= pd.lines.size) return miss("row $lineIndex past ${pd.lines.size} lines")
        val ln = pd.lines[lineIndex]
        if (ln == MushafPageView.BASMALA || ln.startsWith(MushafPageView.TITLE_MARK)) return miss("row $lineIndex is a title/basmala row")

        val baseSize = (bottom - top) / 15f * 0.95f
        val standard = min(baseSize, maxW / MushafPageView.BOOK_LINE_EM)
        val narrow = pd.number == 1 || pd.number == 2
        var size = if (narrow) standard * MushafPageView.NARROW_SCALE else standard
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = MushafRepository.pageTypeface(context, pd.number)
        paint.textSize = size
        var guard = 0
        while (guard < 300) {
            var fits = true
            for (l in pd.lines) {
                if (l != MushafPageView.BASMALA && !l.startsWith(MushafPageView.TITLE_MARK) && paint.measureText(l) > maxW) {
                    fits = false; break
                }
            }
            if (fits) break
            size *= 0.97f
            paint.textSize = size
            guard++
        }

        val full = paint.measureText(ln)
        if (full <= 0f) return miss("empty line")
        // نفس قاعدة الرسم: السطر القصير كيتوسط بلا تمديد.
        val centred = narrow || lineIndex in pd.centeredLineIndices ||
            full < maxW * MushafPageView.SHORT_LINE_RATIO
        val stretch = if (centred) 1f else maxW / full
        val rightX = if (centred) w / 2f + full * 0.5f else w - mx
        val leftX = rightX - full * stretch
        if (x < leftX || x > rightX) return miss("x outside the drawn line $leftX..$rightX")
        // المسافة من حافة اليمين بوحدات النص: آخر glyph هو أول واحد ف القراءة.
        android.util.Log.i("GLOSS", "line page=${pd.number} row=$lineIndex len=${ln.length} size=$size stretch=$stretch rightX=$rightX x=$x")
        val d = (rightX - x) / stretch
        var glyph = 0
        while (glyph < ln.length - 1) {
            val upto = paint.measureText(ln, ln.length - (glyph + 1), ln.length)
            if (upto > d) break
            glyph++
        }
        return lineIndex to glyph
    }

    /**
     * الآية اللي كتغطي (سطر، glyph) ف الصفحة، و رقم الكلمة فيها (0 = أول كلمة ف الآية).
     * الآية كتختار من المقطع اللي كيحتوي الموضع، ماشي من آخر آية بدات قبلو.
     */
    fun ayahAt(page: Int, line: Int, glyph: Int): Pair<Ayah, Int>? {
        load()
        val list = ayahs ?: return null
        val rows = segments?.get(page) ?: return null
        var best: IntArray? = null
        var bestD = Int.MAX_VALUE
        var before: IntArray? = null
        for (s in rows) {
            if (s[0] != line) {
                if (s[0] < line) before = s
                continue
            }
            val d = when {
                glyph < s[1] -> s[1] - glyph
                glyph > s[2] -> glyph - s[2]
                else -> 0
            }
            if (d < bestD) { bestD = d; best = s }
        }
        val s = best ?: before ?: return null
        val word = s[5] + (glyph - s[1]).coerceIn(0, s[6] - 1)
        val a = list.firstOrNull { it.surah == s[3] && it.number == s[4] } ?: return null
        return a to word
    }

    /** الصفحة اللي فيها الآية. */
    fun pageOf(surah: Int, ayah: Int): Int? {
        load()
        val m = segments ?: return null
        for ((page, rows) in m) for (s in rows) if (s[3] == surah && s[4] == ayah) return page
        return null
    }

    /** آيات الصفحة بالترتيب (من أول آية كتبدا فيها لآخر واحدة). */
    fun ayahsOnPage(page: Int): List<Ayah> {
        load()
        val list = ayahs ?: return emptyList()
        val rows = segments?.get(page) ?: return emptyList()
        val out = ArrayList<Ayah>()
        for (s in rows) {
            val a = list.firstOrNull { it.surah == s[3] && it.number == s[4] } ?: continue
            if (out.none { it.surah == a.surah && it.number == a.number }) out.add(a)
        }
        return out
    }

    /** آية برقمها (سورة، آية) من نص الحزمة. */
    fun ayahOf(surah: Int, ayah: Int): Ayah? {
        load()
        return ayahs?.firstOrNull { it.surah == surah && it.number == ayah }
    }

    /**
     * رقم الكلمة ف الآية ← موضعها ف tokens ديال النص: علامة ۞ وحدها token بلا حروف، و
     * ما كتحسبش كلمة (لا ف المواضع لا ف الشرح).
     */
    fun tokenOf(ayah: Ayah, word: Int): Int {
        val toks = ayah.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        var k = 0
        for ((i, t) in toks.withIndex()) {
            if (t.any { Character.isLetter(it) }) {
                if (k == word) return i
                k++
            }
        }
        return -1
    }

    /** كلمات الآية و شرح كل واحدة، من نص الآية و من ملف شرح الغريب. */
    fun wordsOf(context: Context, ayah: Ayah): List<Pair<String, String?>> {
        val parts = ayah.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return parts.mapIndexed { index, word ->
            word to LocalExtras.gloss(context, ayah.surah, ayah.number, index + 1)
        }
    }
}

/** عنوان التلاوة ف ميديا النظام: السورة و المدى اللي كيتقرا. */
private fun rangeTitle(a: Ayah, mode: AyahRangeMode, customEnd: Int): String = when (mode) {
    AyahRangeMode.AYAH -> "سورة ${a.surahName}، الآية ${a.number}"
    AyahRangeMode.PAGE -> "سورة ${a.surahName}، من الآية ${a.number} لآخر الصفحة"
    AyahRangeMode.SURAH -> "سورة ${a.surahName}، من الآية ${a.number}"
    AyahRangeMode.CUSTOM -> "سورة ${a.surahName}، من الآية ${a.number} إلى $customEnd"
}
