package ma.warsh.mushaf

import android.content.Context
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.warsh.mushaf.oldui.AppType
import ma.warsh.mushaf.oldui.Ayah
import ma.warsh.mushaf.oldui.LocalPalette
import ma.warsh.mushaf.oldui.WindowLayer
import ma.warsh.mushaf.oldui.WindowSurface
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

    // الضغطة اللي تسنّات: صفحة، سطر، glyph. كتتحل ملي يكون النص و الخريطة واجدين.
    internal var pending by mutableStateOf<IntArray?>(null)   // صفحة، سطر، glyph، نسبة الموضع ف السطر

    /** كيتعطى ف rememberAyahGlossState: تنقّل بين الآيات بالسحب الأفقي داخل النافذة. */
    internal var moveBy: ((Int) -> Unit)? = null

    fun show(ayah: Ayah, words: List<Pair<String, String?>>, word: Int = -1) {
        this.ayah = ayah
        this.words = words
        this.initialWord = word
        open = true
    }

    fun close() {
        open = false
        ayah = null
        words = emptyList()
        initialWord = -1
    }
}

@Composable
internal fun rememberAyahGlossState(context: Context): AyahGlossState {
    val state = remember { AyahGlossState() }
    val resolver = remember(context) { AyahResolver(context) }
    LaunchedEffect(state.pending) {
        val p = state.pending ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) { resolver.ayahAt(p[0], p[1], p[2]) }
        val frac = p[3] / 1000f
        state.pending = null
        if (found != null) {
            val words = withContext(Dispatchers.Default) { resolver.wordsOf(context, found) }
            val word = resolver.wordAt(context, found, frac)
            state.show(found, words, word)
        }
    }
    state.moveBy = { delta ->
        val list = resolver.allAyahs()
        val cur = state.ayah
        if (list != null && cur != null) {
            val i = list.indexOfFirst { it.surah == cur.surah && it.number == cur.number }
            val j = i + delta
            if (i >= 0 && j in list.indices) {
                val next = list[j]
                state.show(next, resolver.wordsOf(context, next))
            }
        }
    }
    return state
}

/**
 * نافذة الشرح: فوق، الآية كاملة بخط المصحف نفسه (نفس خط نص الحزمة اللي كترسم بيه الآيات
 * ف نوافذ البحث و النظرة). كل كلمة ف الآية كتتلمس، و الشرح كيبان تحت.
 *
 * ما كاينش شي ليستة ديال الكلمات: الكلمات هي الآية نفسها، و اللي كيتلمس منها هو اللي كيتشرح.
 */
@Composable
internal fun AyahGlossHost(state: AyahGlossState) {
    if (!state.open) return
    val pal = LocalPalette.current
    val context = LocalContext.current
    val a = state.ayah ?: return
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
    // خط المصحف: نفس خط نص الحزمة (UthmanicWarsh)، هو اللي كيترسمو بيه الآيات ف التطبيق.
    val pageFont = remember(context) {
        val f = java.io.File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }
    var tappedIndex by remember(a) { mutableIntStateOf(state.initialWord) }
    var layout by remember(a) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    // مواضع الكلمات داخل نص الآية: بداية كل كلمة ف النص الكامل.
    val tokens = remember(a) { a.text.split(Regex("\\s+")).filter { it.isNotEmpty() } }
    val starts = remember(tokens) {
        val out = ArrayList<Int>(tokens.size)
        var i = 0
        for (t in tokens) {
            while (i < a.text.length && a.text[i].isWhitespace()) i++
            out.add(i)
            i += t.length
        }
        out
    }
    fun rangeOf(k: Int): IntRange {
        val from = starts[k]
        val to = if (k + 1 < starts.size) starts[k + 1] else a.text.length
        return from until to
    }
    // الكلمة المشروحة كتتظلل ف الآية: هي البلاصة الوحيدة اللي كتبان فيها الكلمة.
    val shown = remember(a, tappedIndex) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(a.text)
            if (tappedIndex in tokens.indices) {
                val r = rangeOf(tappedIndex)
                addStyle(androidx.compose.ui.text.SpanStyle(background = pal.favBadge.copy(alpha = 0.55f)),
                    r.first, r.last + 1)
            }
        }
    }
    val swipe = remember(a) { floatArrayOf(0f) }
    WindowLayer(onDismiss = { state.close() }) { win ->
        WindowSurface(win, "", bottomPad = 0.dp, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(horizontal = 18.dp, vertical = 4.dp)) {
                Text("سورة ${a.surahName}، الآية ${a.number}", color = pal.accent, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, fontFamily = AppType.ui, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                // الآية كاملة فوق بخط المصحف، و كل كلمة كتتلمس. السحب الأفقي كينقّل بين الآيات
                // بلا ما تسد النافذة: يسار = اللي بعد، يمين = اللي قبل.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight * 0.45f)
                        .verticalScroll(rememberScrollState())
                        .pointerInput(a) {
                            detectHorizontalDragGestures(
                                onDragStart = { swipe[0] = 0f },
                                onDragEnd = {
                                    val d = swipe[0]
                                    swipe[0] = 0f
                                    if (abs(d) > 80f) state.moveBy?.invoke(if (d < 0) 1 else -1)
                                },
                            ) { _, drag -> swipe[0] += drag }
                        },
                ) {
                    Text(
                        text = shown,
                        color = pal.ink,
                        fontFamily = pageFont,
                        fontSize = 26.sp,
                        lineHeight = 52.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(a) {
                                detectTapGestures { pos ->
                                    val off = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
                                    for (k in starts.indices) {
                                        if (off in rangeOf(k)) { tappedIndex = k; break }
                                    }
                                }
                            },
                        onTextLayout = { layout = it },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.divider))
                Spacer(Modifier.height(10.dp))
                if (tappedIndex !in tokens.indices) {
                    Text("المس كلمة من الآية لترى شرحها.", color = pal.muted, fontSize = 15.sp,
                        fontFamily = AppType.ui, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        textAlign = TextAlign.Center)
                } else {
                    val meaning = state.words.getOrNull(tappedIndex)?.second
                    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.3f).verticalScroll(rememberScrollState())) {
                        Text(meaning ?: "لا يوجد شرح لهذه الكلمة.", color = if (meaning == null) pal.muted else pal.ink,
                            fontSize = 16.sp, lineHeight = 26.sp, fontFamily = AppType.ui)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
    BackHandler { state.close() }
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
        val hit = resolver.pointToLineGlyph(context, pd, b.width.toFloat(), b.height - padTopPx,
            down.position.x, down.position.y - padTopPx)
        android.util.Log.i("GLOSS", "tap page=${pd.number} box=${b.width}x${b.height} at=(${down.position.x},${down.position.y}) hit=$hit")
        if (hit == null) return@awaitEachGesture
        up.consume()
        state.pending = intArrayOf(pd.number, hit.first, hit.second, (hit.third * 1000f).toInt())
    }
}

/**
 * القياس: نفس قياس الرسم ف MushafPageView (نفس الهوامش، نفس علو السطر، نفس سقف الحجم،
 * نفس حلقة التصغير)، فالسطر و الحرف اللي تحت الإصبع هو اللي كيتحسب. الرسم ما كيتلمسش.
 */
internal class AyahResolver(private val context: Context) {

    private var ayahs: List<Ayah>? = null
    private var map: Map<Long, IntArray>? = null

    private fun load() {
        if (ayahs == null && MushafRepository.hasText(context)) {
            ayahs = runCatching { MushafRepository.loadAyahs(context) }.getOrNull()
        }
        if (map == null) {
            map = runCatching {
                val text = context.assets.open("ayah-lines.json").use { it.bufferedReader().readText() }
                val arr = JSONArray(text)
                val out = HashMap<Long, IntArray>(arr.length() * 2)
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONArray(i)
                    // المفتاح: الصفحة و السطر و الحرف، باش نلقاو الآية اللي كتغطي الموضع.
                    val key = (e.getInt(2).toLong() shl 40) or (e.getInt(3).toLong() shl 20) or e.getInt(4).toLong()
                    out[key] = intArrayOf(e.getInt(0), e.getInt(1))
                }
                out
            }.getOrNull()
        }
    }

    /** (السطر، الـ glyph) تحت نقطة ف مساحة الصفحة، أو null إلا كانت النقطة على بسملة أو زخرفة. */
    fun pointToLineGlyph(context: Context, pd: PageData, w: Float, h: Float, x: Float, y: Float): Triple<Int, Int, Float>? {
        if (w <= 0f || h <= 0f) return null
        val mx = w * 0.05f
        val maxW = w - 2f * mx
        val top = h * 0.035f
        val bottom = h * 0.959f
        val rowH = h / 15f
        if (y < 0f || y > h) return null
        val row = (y / rowH).toInt().coerceIn(0, 14)
        // الصفوف: كل سطر عنوان سورة كياخد صف، و من بعدو سطرو.
        var r = 0
        var lineIndex = -1
        for ((i, ln) in pd.lines.withIndex()) {
            // سطر الزخرفة كياخد صف براسو؛ الضغطة عليه ما كتشرحش شي حاجة.
            if (ln.startsWith(MushafPageView.TITLE_MARK)) {
                if (r == row) return null
                r++
                continue
            }
            if (r == row) { lineIndex = i; break }
            r++
        }
        if (lineIndex < 0) return null
        val ln = pd.lines[lineIndex]
        if (ln == MushafPageView.BASMALA || ln.startsWith(MushafPageView.TITLE_MARK)) return null
        if (x < mx || x > w - mx) return null

        val baseSize = (bottom - top) / 15f * 0.95f
        val standard = min(baseSize, maxW / MushafPageView.BOOK_LINE_EM)
        var size = if (pd.number == 1 || pd.number == 2) standard * MushafPageView.NARROW_SCALE else standard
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

        val narrow = pd.number == 1 || pd.number == 2
        val full = paint.measureText(ln)
        val stretch = if (narrow || full <= 0f) 1f else maxW / full
        val rightX = if (narrow) w / 2f + full * 0.5f else w - mx
        // الحرف k: من rightX - measure(prefix k+1) × stretch  حتى  rightX - measure(prefix k) × stretch
        var glyph = 0
        var prev = 0f
        for (k in 1..ln.length) {
            val width = paint.measureText(ln.substring(0, k)) * stretch
            val left = rightX - width
            if (x >= left) { glyph = k - 1; break }
            prev = left
            glyph = k - 1
        }
        if (prev < 0f) return null
        // نسبة الموضع الأفقي داخل عرض السطر: منها كنعرفو الكلمة اللي تحت الإصبع.
        val frac = ((x - mx) / maxW).coerceIn(0f, 1f)
        return Triple(lineIndex, glyph, frac)
    }

    /** الآية اللي كتغطي (سطر، حرف) ف الصفحة: آخر آية بدات ف هاد الموضع ولا قبلو. */
    /** كل الآيات بالترتيب: التنقّل بين الآيات ف نافذة الشرح كيدور عليها. */
    fun allAyahs(): List<Ayah>? {
        load()
        return ayahs
    }

    fun ayahAt(page: Int, line: Int, glyph: Int): Ayah? {
        load()
        val m = map ?: return null
        val list = ayahs ?: return null
        var bestKey: Long? = null
        var best: Pair<Int, Int>? = null
        for (e in m.entries) {
            val key = e.key
            val p = (key ushr 40).toInt()
            if (p != page) continue
            val l = ((key ushr 20) and 0xFFFFF).toInt()
            val g = (key and 0xFFFFF).toInt()
            if (l > line || (l == line && g > glyph)) continue
            if (best == null || l > best.first || (l == best.first && g > best.second)) {
                best = l to g
                bestKey = key
            }
        }
        val key = bestKey ?: return null
        val ids = m[key] ?: return null
        return list.firstOrNull { it.surah == ids[0] && it.number == ids[1] }
    }

    /**
     * الكلمة اللي تحت الإصبع: نسبة الموضع الأفقي داخل السطر كتتقاس على عرض الكلمات بنفس خط
     * النص، و اللي كتحتوي ديك النسبة هي الكلمة. للآية اللي ف سطر واحد هادي مطابقة؛ للآية اللي
     * كتفرق على سطور كتكون تقدير معقول (النص هو هو، غير الخط كيبدل).
     */
    fun wordAt(context: Context, ayah: Ayah, frac: Float): Int {
        val tokens = ayah.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return -1
        val tf = runCatching {
            android.graphics.Typeface.createFromFile(java.io.File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf"))
        }.getOrNull() ?: return -1
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = 100f }
        val widths = tokens.map { paint.measureText(it) }
        val total = widths.sum()
        if (total <= 0f) return -1
        val target = frac * total
        var acc = 0f
        for (i in widths.indices) {
            acc += widths[i]
            if (target <= acc) return i
        }
        return tokens.size - 1
    }

    /** كلمات الآية و شرح كل واحدة، من نص الآية و من ملف شرح الغريب. */
    fun wordsOf(context: Context, ayah: Ayah): List<Pair<String, String?>> {
        val parts = ayah.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return parts.mapIndexed { index, word ->
            word to LocalExtras.gloss(context, ayah.surah, ayah.number, index + 1)
        }
    }
}
