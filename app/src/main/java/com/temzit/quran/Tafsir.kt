package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.westernNumber
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.CloseGlyph
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * ميزة «تفسير الآية»: زر ف نافذة شرح الكلمة كيجيب تفسير الربع اللي فيه الآية من كتاب
 * «التيسير في أحاديث التفسير» لمحمد المكي الناصري (quranpedia.net، الكتاب 471).
 *
 * الكتاب ماشي مرتب بالآية: وحدتو الربع، و كل ربع فيه فصلين — (ق) فيه نص القرآن ديال الربع و
 * (ت) فيه الشرح. ف الزر كيدير تلاتة ديال الطلبات ف وقت الضغط:
 *   1. الآية عند quranpedia باش ياخد رقم الربع (rubu_al_hizb).
 *   2. البحث ف نصوص الكتب على عنوان الربع باش يلقى رقم فصل (ت).
 *   3. نص داك الفصل.
 * ما كاين حتى نص تفسير ف التطبيق، و ما كيتكتب حتى شي حاجة ف التخزين: غير اللي كيبان ف النافذة.
 *
 * الترقيم: التطبيق كيعد الآيات بترقيم مصحف ورش (مدني آخر)، و quranpedia بترقيم حفص. الآية
 * كتتحول بنفس الخريطة اللي كتستعملها التلاوة (ayah-audio-map.json) قبل ما تتطلب من الشبكة.
 */
internal class TafsirState {

    var open by mutableStateOf(false)
        private set
    var surah by mutableIntStateOf(0)
        private set
    var number by mutableIntStateOf(0)
        private set
    var surahName by mutableStateOf("")
        private set
    var ayahText by mutableStateOf("")
        private set

    /** «الربع الأول من الحزب الخامس»: الربع اللي فيه الآية، بلسان الكتاب. */
    var quarterLine by mutableStateOf("")
        internal set

    var loading by mutableStateOf(false)
        internal set
    var text by mutableStateOf<String?>(null)
        internal set
    /** الشبكة ولا الكتاب ما جاوبوش: رسالة قصيرة و زر إعادة المحاولة. */
    var failed by mutableStateOf(false)
        internal set
    /** السبب القصير اللي كيبان تحت الرسالة: شبكة، ولا رد غير متوقع، ولا ربع بلا تفسير. */
    var reason by mutableStateOf("")
        internal set
    /** الآية اللي وقف عليها الشرح فعلا (كتكون مختلفة على اللي ضغط إلا ما كانش ليها وسم). */
    var landedAyah by mutableIntStateOf(0)
        internal set

    /** النص جاء من حزمة التفسير المحلية، ماشي من الشبكة. */
    var fromPack by mutableStateOf(false)
        internal set
    /** وسوم الآيات و الأحاديث اللي جايّة من الحزمة، و معاها رقم الآية ف المصحف. */
    var spans by mutableStateOf<List<TafsirSpan>>(emptyList())
        internal set

    var generation by mutableIntStateOf(0)
        private set
    internal var ask by mutableStateOf<Pair<Int, Int>?>(null)

    fun openFor(a: Ayah) {
        surah = a.surah
        number = a.number
        surahName = a.surahName
        ayahText = a.text
        open = true
        start()
    }

    fun retry() = start()

    private fun start() {
        loading = true
        text = null
        failed = false
        reason = ""
        fromPack = false
        generation++
        ask = surah to number
    }

    fun close() {
        open = false
    }
}

/** تشخيص للـdebug فقط: حل نافذة التفسير على (سورة:آية) بلا ما تضرب على الزر. */
internal object TafsirProbe {
    var spec by mutableStateOf<String?>(null)
    var token by mutableIntStateOf(0)

    fun push(value: String?) {
        if (value == null) return
        spec = value
        token++
    }
}

// ================================ فهرس الكتاب ================================
// الكتاب ماشي مرتب بالآية: وحدتو الربع. كل ربع فيه فصل (ت) ف العنوان ديالو، و العناوين ف الكتاب
// ماشي بوحدة: «في المصحف الكريم»، «فى المصحف الكريم»، «من المصحف الكريم»، «في القرآن الكريم»،
// «بالمصحف الكريم»، و الحزب مكتوب مرة «الخامس» و مرة «الواحد والخمسين». فما كنطابقوش النص حرفيا:
// كنقراو من العنوان رقم الربع و رقم الحزب، و كنربطو رقم الربع برقم الفصل.

private val QUARTER_WORDS = listOf("الأول", "الثاني", "الثالث", "الأخير")
private val HIZB_UNITS = listOf("", "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس",
    "السابع", "الثامن", "التاسع")
private val HIZB_TEENS = listOf("العاشر", "الحادي عشر", "الثاني عشر", "الثالث عشر", "الرابع عشر",
    "الخامس عشر", "السادس عشر", "السابع عشر", "الثامن عشر", "التاسع عشر")
private val HIZB_TENS = listOf("", "", "العشرين", "الثلاثين", "الأربعين", "الخمسين", "الستين")

/** الحزب 1..60 بنفس رسم الكتاب: الخامس، الخامس عشر، الواحد والعشرين، الستين. */
private fun hizbWord(n: Int): String = when {
    n <= 0 -> ""
    n <= 9 -> HIZB_UNITS[n]
    n <= 19 -> HIZB_TEENS[n - 10]
    n % 10 == 0 -> HIZB_TENS[n / 10]
    else -> (if (n % 10 == 1) "الواحد" else HIZB_UNITS[n % 10]) + " و" + HIZB_TENS[n / 10]
}

private fun segment(t: String, start: String, ends: List<String>): String {
    val i = t.indexOf(start)
    if (i < 0) return ""
    var s = t.substring(i + start.length).trim()
    for (e in ends) {
        val j = s.indexOf(e)
        if (j >= 0) s = s.substring(0, j)
    }
    return s.trim()
}

private fun ordinalNumber(word: String): Int = when (word.removePrefix("و")) {
    "الأول", "الواحد", "الحادي" -> 1
    "الثاني" -> 2
    "الثالث" -> 3
    "الرابع" -> 4
    "الخامس" -> 5
    "السادس" -> 6
    "السابع" -> 7
    "الثامن" -> 8
    "التاسع" -> 9
    "العاشر" -> 10
    "العشرين", "العشرون" -> 20
    "الثلاثين", "الثلاثون", "الثلاثسن" -> 30
    "الأربعين", "الأربعون", "الربعين", "الربعون" -> 40
    "الخمسين", "الخمسون" -> 50
    "الستين", "الستون" -> 60
    else -> 0
}

/** «الخامس» 5، «الخامس عشر» 15، «الواحد والعشرين» 21، «الستين» 60. */
private fun hizbNumber(s: String): Int? {
    val words = s.split(" ").map { it.trim() }.filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    var teen = false
    var total = 0
    for (w in words) {
        if (w.removePrefix("و") == "عشر") { teen = true; continue }
        total += ordinalNumber(w)
    }
    val n = if (teen) 10 + total else total
    return if (n in 1..60) n else null
}

/** رقم الربع (1..240) من عنوان فصل: «الربع الأول من الحزب الخامس في المصحف الكريم». */
private fun quarterOf(title: String): Int? {
    val t = title.replace('ى', 'ي')
    // الكتاب كيسمى الربع الرابع «الأخير»، و كيقسم بعض الأرباع على «أثمان»: «الثمن الأول من الربع …».
    if (!t.contains("الربع ") || !t.contains("الحزب ")) return null
    val qWord = segment(t, "الربع ", listOf(" من ", " في ", " فى ", " بال"))
    val q = when (qWord) {
        "الأول" -> 1
        "الثاني" -> 2
        "الثالث" -> 3
        "الرابع", "الأخير" -> 4
        else -> 0
    }
    if (q == 0) return null
    val hWord = segment(t, "الحزب ", listOf(" في ", " فى ", " من ", " بالمصحف", " بالقرآن", " في المصحف", " من المصحف"))
    val h = hizbNumber(hWord) ?: return null
    return (h - 1) * 4 + q
}

/** سطر الربع بلسان الكتاب: «الربع الأول من الحزب الخامس». */
internal fun quarterLine(rubu: Int): String {
    val q = (rubu - 1) % 4
    val h = (rubu - 1) / 4 + 1
    return "الربع ${QUARTER_WORDS[q]} من الحزب ${hizbWord(h)}"
}

/** فهرس الربع ← (رقم فصل التفسير، عنوانه كما ف الكتاب). كيتقرا مرة ف عمر التطبيق، ف الذاكرة غير. */
internal object QuarterIndex {
    private var byQuarter: Map<Int, List<Int>>? = null

    private fun build(): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, MutableList<Int>>(256)
        var page = 1
        var last = 1
        do {
            val body = httpGet("https://api.quranpedia.net/v2/books/471/chapters?per_page=600&page=$page", "chapters")
            val o = JSONObject(body)
            val data = o.optJSONArray("data") ?: break
            last = o.optJSONObject("meta")?.optInt("last_page", 1) ?: 1
            for (i in 0 until data.length()) {
                val c = data.getJSONObject(i)
                val title = c.optString("title_ar", "")
                // غير فصول التفسير (ت). فصول (ق) فيها نص القرآن، و «الأثمان» ماشي ربع كامل.
                // بعض الأرباع مقسمة على قسمين: «… (ت) (القسم الأول من هذا الربع)»، فما كنشترطوش الآخر.
                if (!title.contains("(ت)")) continue
                val q = quarterOf(title) ?: continue
                out.getOrPut(q) { ArrayList(2) }.add(c.optInt("id", 0))
            }
            page++
        } while (page <= last && page <= 4)
        return out
    }

    /** فصول الربع بالترتيب: واحد عادة، و إلا كان الكتاب كيقسم الربع على أثمان كيرجع أكثر من واحد. */
    fun chapters(rubu: Int): List<Int> {
        val m = byQuarter ?: build().also { byQuarter = it }
        return m[rubu] ?: emptyList()
    }
}

// ================================ الشبكة ================================

/**
 * خطأ التفسير: كيحمل سبب قصير بالعربية كيبان للمستخدم تحت الرسالة، و تفصيل تقني ف اللوغ.
 * السبب القصير هو اللي كيخلي المستخدم (و حنا معاه) نعرفو واش المشكل ف الشبكة ولا ف الخادم
 * ولا ف الكتاب، بلا ما نحتاجو نقراو اللوغ.
 */
internal const val REASON_NET = "تعذر الاتصال بالخادم"
internal const val REASON_PARSE = "رد غير متوقع من الخادم"
internal const val REASON_NODATA = "لا يوجد تفسير لهذا الربع في هذا الكتاب"

internal class TafsirError(val reason: String, detail: String) : Exception(detail)

private fun httpGet(url: String, step: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 12000
        c.readTimeout = 25000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "WarshMushaf")
        val code = c.responseCode
        if (code !in 200..299) {
            android.util.Log.w("TAFSIR", "step=$step http=$code url=$url")
            throw TafsirError(REASON_NET, "step=$step HTTP $code")
        }
        return c.inputStream.bufferedReader().use { it.readText() }
    } catch (e: TafsirError) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("TAFSIR", "step=$step url=$url ex=${e.javaClass.simpleName}: ${e.message}")
        throw TafsirError(REASON_NET, "step=$step ${e.javaClass.simpleName}: ${e.message}")
    } finally {
        c.disconnect()
    }
}

/**
 * رقم الربع (1..240) اللي فيه الآية، من quranpedia.
 * `data` ف هاد الرد كائن واحد (ماشي لائحة): `/v2/ayahs/{key}` كيرجع آية وحدة.
 */
private fun fetchRubu(hafsKey: String): Int {
    val body = httpGet("https://api.quranpedia.net/v2/ayahs/$hafsKey", "ayah")
    val root = JSONObject(body)
    val one = root.optJSONObject("data") ?: root.optJSONArray("data")?.optJSONObject(0)
        ?: throw TafsirError(REASON_PARSE, "no data for $hafsKey")
    return one.optInt("rubu_al_hizb", 0)
}

/** نص الفصل كامل: الكتاب كيقسمه على صفحات، و هنا كنلصقوهم بالترتيب. */
private fun fetchChapterText(chapterId: Int): String {
    val body = httpGet("https://api.quranpedia.net/v2/books/471/passages?chapter=$chapterId", "passages")
    val data: JSONArray = JSONObject(body).optJSONArray("data")
        ?: throw TafsirError(REASON_PARSE, "no passages array for chapter $chapterId")
    val sb = StringBuilder()
    for (i in 0 until data.length()) {
        val t = cleanText(data.getJSONObject(i).optString("text", ""))
        if (t.isBlank()) continue
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(t)
    }
    return sb.toString().trim()
}

/** النص كيجيء نصا خاما: كنقادو غير الأسطر الزايدة و المسافات، و ما كنبدلوش حتى حرف. */
private fun cleanText(raw: String): String = raw
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/**
 * كل اللي كيتدار ف الضغطة: الآية ← رقم الربع ← فصل الربع ف الكتاب ← نصو.
 * كيرجع (عنوان الربع، النص)، ولا كيرمي TafsirError بسبب قصير و تفصيل للوغ.
 */
private fun loadQuarter(context: android.content.Context, surah: Int, ayah: Int): Pair<String, String> {
    val hafs = AyahAudio.filesFor(context, surah, ayah).firstOrNull() ?: ayah
    val rubu = fetchRubu("$surah:$hafs")
    if (rubu < 1) throw TafsirError(REASON_PARSE, "no quarter for $surah:$hafs")
    val ids = QuarterIndex.chapters(rubu)
    if (ids.isEmpty()) {
        android.util.Log.w("TAFSIR", "no tafsir chapter for quarter $rubu ($surah:$hafs)")
        throw TafsirError(REASON_NODATA, "no chapter for quarter $rubu")
    }
    val sb = StringBuilder()
    for (id in ids) {
        val part = fetchChapterText(id)
        if (part.isBlank()) continue
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(part)
    }
    if (sb.isEmpty()) throw TafsirError(REASON_NODATA, "empty quarter $rubu")
    android.util.Log.i("TAFSIR", "quarter $rubu for $surah:$hafs -> chapters $ids, ${sb.length} chars")
    return quarterLine(rubu) to sb.toString()
}

// ================================ النافذة ================================

/**
 * نافذة التفسير: الربع اللي فيه الآية ف العنوان، الآية بخط المصحف، و شرح الربع كامل تحت،
 * و ف الآخر المصدر. كتحل فوق نافذة شرح الكلمة، و فاش كتسد كترجع لشرح الكلمة كيف ما كان.
 */
@Composable
internal fun TafsirHost(state: TafsirState, bottomPad: androidx.compose.ui.unit.Dp) {
    if (!state.open) return
    // زر الرجوع كيسد نافذة التفسير الأولى (كان ناقص: الرجوع كان كيدير حاجة أخرى و النافذة كتبقى).
    // كتتركب من بعد نافذة شرح الكلمة، فكتغلبها: الرجوع كيسد اللي فوق، من بعد اللي تحتها.
    BackHandler { state.close() }
    val pal = LocalPalette.current
    val context = LocalContext.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    val pageFont = remember(context) {
        val f = java.io.File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }

    LaunchedEffect(state.generation) {
        val ask = state.ask ?: return@LaunchedEffect
        // الحزمة المحلية أولاً: إلا كانت السورة فيها، ما كاين حتى طلب للشبكة.
        val packed = runCatching { withContext(Dispatchers.IO) { TafsirPacks.text(context, ask.first) } }.getOrNull()
        if (!state.open || state.surah != ask.first || state.number != ask.second) return@LaunchedEffect
        if (packed != null) {
            android.util.Log.i("TAFSIR", "surah ${ask.first} from the local pack (${packed.length} chars)")
            state.quarterLine = ""
            state.fromPack = true
            state.spans = runCatching { withContext(Dispatchers.IO) { TafsirPacks.spans(context, ask.first) } }
                .getOrDefault(emptyList())
            state.text = packed
            state.failed = false
            state.loading = false
            return@LaunchedEffect
        }
        val result = runCatching { withContext(Dispatchers.IO) { loadQuarter(context, ask.first, ask.second) } }
        if (!state.open || state.surah != ask.first || state.number != ask.second) return@LaunchedEffect
        result.fold(
            onSuccess = { (title, text) ->
                state.fromPack = false
                state.spans = emptyList()
                state.quarterLine = title
                state.text = text
                state.failed = false
                state.loading = false
            },
            onFailure = { e ->
                val err = e as? TafsirError
                android.util.Log.w("TAFSIR", "quarter for ${ask.first}:${ask.second} failed: " +
                    "${err?.reason ?: e.javaClass.simpleName} | ${e.message}")
                state.reason = err?.reason ?: REASON_NET
                state.failed = true
                state.loading = false
            },
        )
    }

    WindowLayer(onDismiss = { state.close() }) { win ->
        WindowSurface(win, bottomPad = bottomPad, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight)
                .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp)) {
                // العنوان: المصدر ف الوسط، زر الإغلاق ف الطرف.
                Box(Modifier.fillMaxWidth().height(66.dp)) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        // العنوان كيحمل رقم الآية المفتوحة (طلب المستخدم).
                        Text("تفسير الآية ${westernNumber(state.number)}", color = pal.gold, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, fontFamily = AppType.ui)
                        // تحت العنوان: اسم السورة ف الزخرفة وحدو، بلا «الآية N»، و بمساحة حوله.
                        Spacer(Modifier.height(6.dp))
                        SurahNameText(state.surahName, state.surah, color = pal.muted, fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                    }
                    Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape)
                        .clickable { state.close() }, contentAlignment = Alignment.Center) {
                        CloseGlyph(pal.strong, Modifier.size(22.dp))
                    }
                }
                // الربع اللي كنشرحو: الكتاب ماشي مرتب بالآية، هادا هو الوحدة ديالو.
                if (state.quarterLine.isNotEmpty()) {
                    Text(state.quarterLine, color = pal.accent, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
                }
                // إلا ما كانش شرح بالضبط لهاد الآية، كنقولو عند شمن آية وقف — ماشي نسكتو
                // و نخليوه يحسب راسو ف بداية السورة.
                val landedAyah = state.landedAyah
                if (landedAyah > 0 && landedAyah != state.number) {
                    Text("لا يوجد شرح مستقل لهذه الآية. الشرح المعروض يذكر الآية $landedAyah.",
                        color = pal.accent, fontSize = 11.sp, lineHeight = 17.sp,
                        fontFamily = AppType.ui, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp))
                }
                if (state.landedAyah == 0 && state.text != null && !state.loading) {
                    Text("حزمة التفسير المثبتة لا تحدد مواضع الآيات، فلا يمكن الانتقال إلى الآية. حدّثها من الإعدادات.",
                        color = pal.accent, fontSize = 11.sp, lineHeight = 17.sp,
                        fontFamily = AppType.ui, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp))
                }
                // بلا نص الآية ف الرأس (طلب المستخدم): الرأس كيبقى غير العنوان و السورة/الآية.
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.divider))
                Spacer(Modifier.height(10.dp))
                val tafsirScroll = remember(state.generation) { ScrollState(0) }
                var tafsirLayout by remember(state.generation) {
                    mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
                }
                Column(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.62f)
                    .verticalScroll(tafsirScroll)) {
                    when {
                        state.loading -> Row(Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = pal.accent, strokeWidth = 2.dp)
                            Spacer(Modifier.size(12.dp))
                            Text("جارٍ تحميل التفسير…", color = pal.muted, fontSize = 15.sp, fontFamily = AppType.ui)
                        }
                        state.failed -> Column(Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            val noData = state.reason == REASON_NODATA
                            Text(
                                if (noData) "لا يوجد تفسير لهذا الربع في هذا الكتاب."
                                else "تعذر تحميل التفسير. تحقق من اتصالك بالإنترنت ثم أعد المحاولة.",
                                color = pal.ink, fontSize = 15.sp, lineHeight = 24.sp,
                                fontFamily = AppType.ui, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth())
                            // السبب القصير: باش المستخدم يعرف واش المشكل ف الشبكة ولا ف الخادم
                            // ولا ف الكتاب، بلا ما يحتاج لوغ.
                            if (state.reason.isNotEmpty() && !noData) {
                                Text("(${state.reason})", color = pal.muted, fontSize = 12.sp,
                                    fontFamily = AppType.ui, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                            }
                            if (!noData) {
                                Spacer(Modifier.height(14.dp))
                                Text("إعادة المحاولة", color = pal.onAccent, fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui,
                                    modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(pal.accent)
                                        .clickable { state.retry() }.padding(horizontal = 26.dp, vertical = 9.dp))
                            }
                        }
                        else -> {
                            // الوضع الداكن كيتعرف من لون الخلفية، ماشي من إعداد زايد.
                            val dark = pal.bg.luminance() < 0.5f
                            // وين كنحلو: ف بلاصة الآية اللي ضغط عليها، ماشي ف بداية السورة.
                            // إلا ما كانش ليها وسم (الآيات المشكوك فيها ما توسمتش)، كنمشيو لأقرب
                            // آية موسومة من بعدها، و إلا ما كان والو، كنبقاو ف بداية السورة.
                            // الوسم اللي غادي نحلو عليه: الآية نفسها، و إلا أقرب آية موسومة من
                            // بعدها، و إلا أقرب وحدة من قبلها. إلا ما كان حتى وسم، كنبقاو ف الأول
                            // و كنقولو للمستخدم عند شمن آية وقف الشرح.
                            // الوسوم ف هاد الكتاب هي آيات مقتبسة داخل الشرح، ماشي عناوين للآية
                            // المشروحة. فكنحلو غير على وسم كيسمّي الآية نفسها؛ و إلا قلنا بصراحة
                            // شمن آية كيذكر الشرح المعروض — ما كنخبّيوش نقص الوسم بوراء نص آخر.
                            val verses = remember(state.spans) {
                                state.spans.filter { it.kind == "v" && it.ayah != null }
                            }
                            val exactSpan = remember(verses, state.number) {
                                verses.firstOrNull { it.ayah == state.number }
                            }
                            val targetSpan = remember(exactSpan, verses, state.number) {
                                exactSpan ?: verses.minByOrNull { kotlin.math.abs((it.ayah ?: 0) - state.number) }
                            }
                            // حزمة قديمة (بلا أرقام آيات فالوسوم): ما كاين حتى وسم كيتسمى.
                            val noSpanAtAll = state.spans.isEmpty() || verses.isEmpty()
                            val target = targetSpan?.start ?: 0
                            // الآيات المقتبسة ف الشرح: بأقواس مزخرفة (﴿ ﴾) و بخط الآيات نفسو، كيما ف
                            // الصفحة. و التظليل الزمردي ديال الأحاديث تحيد كامل (طلب المستخدم،
                            // مرحلة قادمة): ما بقاش تظليل لا على الحديث لا على غيره.
                            val bodyAndOffset = remember(state.text, state.spans, state.number, targetSpan) {
                                val text = state.text ?: ""
                                val targetAyah = targetSpan?.ayah ?: state.number
                                val sb = StringBuilder(text.length + 64)
                                val verseRanges = ArrayList<IntArray>()   // [start, end] ف النص الجديد
                                var scrollOffset = 0
                                var cursor = 0
                                for (sp in state.spans.sortedBy { it.start }) {
                                    val s0 = sp.start.coerceIn(0, text.length)
                                    val e0 = sp.end.coerceIn(0, text.length)
                                    if (e0 <= cursor || s0 < cursor) continue
                                    if (s0 > cursor) sb.append(text, cursor, s0)
                                    if (sp.kind == "v") {
                                        // النص ف الكتاب كيوصل بأقواس ﴿ ﴾ من قبل (7679 زوج)، و الوسم كيغطي
                                        // غير الداخل: القوس كيكون بالضبط قبل البداية ولا بعد النهاية.
                                        // donc ما كنزيدو حتى حرف: كنمدو التنسيق على القوس اللي موجود
                                        // (و إلا كان ما كاينش، الآية كتتزين بلا قوس، و النص كيبقى كيما هو).
                                        // (قبل كانت الأقواس كتخرج مزدوجة ﴿﴿ ... ﴾﴾.)
                                        val bracketBefore = s0 > 0 && text[s0 - 1] == '\uFD3F'
                                        val bracketAfter = e0 < text.length && text[e0] == '\uFD3E'
                                        val open = if (bracketBefore) sb.length - 1 else sb.length
                                        val inner = sb.length
                                        sb.append(text, s0, e0)
                                        val closeEnd = sb.length + if (bracketAfter) 1 else 0
                                        if (closeEnd > open) verseRanges.add(intArrayOf(open, closeEnd))
                                        cursor = e0
                                        if (sp.ayah != null && sp.ayah == targetAyah) scrollOffset = inner
                                    } else {
                                        // الحديث: بلا تظليل. النص كيتكتب كيما هو.
                                        sb.append(text, s0, e0)
                                        cursor = e0
                                    }
                                }
                                if (cursor < text.length) sb.append(text, cursor, text.length)
                                val plain = sb.toString()
                                // الفقرات: 106 سور فيهم سطر جديد من الأصل، و 8 بلا حتى واحد.
                                // كل سطر أصلي كيولي فقرة (سطر فارغ بيناتهم)، و السطر الطويل
                                // كيتقسم بقاعدة العلامات (TafsirParagraphs). الأقواس و موضع
                                // التمرير كيتبدلو مع النص حيت المواضع كتزاد فيها.
                                val (paraText, pmap) = TafsirParagraphs.insert(plain, verseRanges)
                                val built = buildAnnotatedString {
                                    append(paraText)
                                    for (r in verseRanges) {
                                        val s0 = pmap[r[0].coerceIn(0, plain.length)]
                                        val e0 = pmap[r[1].coerceIn(0, plain.length)]
                                        if (e0 > s0) addStyle(SpanStyle(fontFamily = pageFont, fontSize = 22.sp,
                                            color = pal.ink), s0, e0)
                                    }
                                }
                                built to pmap[scrollOffset.coerceIn(0, plain.length)]
                            }
                            val body = bodyAndOffset.first
                            LaunchedEffect(state.generation, bodyAndOffset.second, tafsirLayout) {
                                val lr = tafsirLayout ?: return@LaunchedEffect
                                val len = lr.layoutInput.text.length
                                if (len == 0) return@LaunchedEffect
                                val line = lr.getLineForOffset(bodyAndOffset.second.coerceIn(0, len - 1))
                                tafsirScroll.scrollTo(lr.getLineTop(line).toInt())
                                state.landedAyah = targetSpan?.ayah ?: 0
                            }
                            Text(body, color = pal.ink, fontSize = 16.sp, lineHeight = 30.sp,
                                fontFamily = AppType.ui, textAlign = TextAlign.Justify,
                                onTextLayout = { tafsirLayout = it },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

/** الزر اللي ف نافذة شرح الكلمة: «تفسير الآية». كيضاف تحت الشرح و ما كيبدلش فيه والو. */
@Composable
internal fun TafsirButton(available: Boolean, onOpenSettings: () -> Unit, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            // المقترح 18: الزر كيقول حالته. «تفسير الآية» إلا كانت الحزمة مثبتة ولا كاين اتصال،
            // و «(يتطلب اتصالًا)» إلا ما كان حتى واحد، و الضغطة كتمشي لقسم التفسير ف الإعدادات.
            if (available) "تفسير الآية" else "تفسير الآية (يتطلب اتصالًا)",
            color = pal.accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = AppType.ui,
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, pal.accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .clickable { if (available) onClick() else onOpenSettings() }
                .padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
