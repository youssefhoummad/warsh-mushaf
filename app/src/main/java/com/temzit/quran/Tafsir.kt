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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.CloseGlyph
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ميزة «تفسير الآية»: زر ف نافذة شرح الكلمة كيجيب تفسير ابن كثير للآية كاملة من الشبكة.
 *
 * ف هاد الملف وحدو، و ما كتشاركش حتى حالة مع شرح الكلمة: النافذة كتعطيها الآية اللي ف وسطها
 * و هي كتجيب النص. ما كاين حتى نص تفسير ف التطبيق، و ما كيتكتب حتى شي حاجة ف التخزين: كل
 * ضغطة على الزر = طلب واحد للشبكة، و النص كيعيش ف الذاكرة غير قد ما النافذة محلولة.
 *
 * المصدر: quranpedia.net، كتاب «تفسير القرآن العظيم» لابن كثير (book 136).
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

    var loading by mutableStateOf(false)
        internal set
    var text by mutableStateOf<String?>(null)
        internal set
    /** الآية ما عندهاش مدخل ف الكتاب (كاينين آيات بلا تفسير ف هاد الكتاب). */
    var noEntry by mutableStateOf(false)
        internal set
    /** الشبكة ما جاوبتش: رسالة قصيرة و زر إعادة المحاولة. */
    var failed by mutableStateOf(false)
        internal set

    /** كل طلب كيزيد الجيل: الـLaunchedEffect ف النافذة كيتبع الجيل. */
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
        noEntry = false
        failed = false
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

/**
 * طلب واحد لـquranpedia: تفسير آية واحدة من الكتاب 136.
 * كيرجع النص، ولا null إلا ما كانش مدخل لهاد الآية. كيرمي إلا كان مشكل ف الشبكة.
 */
private fun loadTafsir(surah: Int, ayah: Int): String? {
    val url = URL("https://api.quranpedia.net/v2/ayahs/$surah:$ayah/books/136")
    val c = url.openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 12000
        c.readTimeout = 25000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "WarshMushaf")
        val code = c.responseCode
        if (code !in 200..299) throw java.io.IOException("HTTP $code")
        val body = c.inputStream.bufferedReader().use { it.readText() }
        val data = JSONObject(body).optJSONArray("data") ?: return null
        if (data.length() == 0) return null
        val t = data.getJSONObject(0).optString("text", "")
        return cleanTafsir(t).ifBlank { null }
    } finally {
        c.disconnect()
    }
}

/** النص كيجيء نصا خاما: كنقادو غير الأسطر الزايدة و المسافات، و ما كنبدلوش حتى حرف. */
private fun cleanTafsir(raw: String): String = raw
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/**
 * نافذة التفسير: سورة و آية ف العنوان، الآية بخط المصحف، و التفسير كامل تحت، و ف الآخر المصدر.
 * كتحل فوق نافذة شرح الكلمة، و فاش كتسد كترجع لشرح الكلمة كيف ما كان.
 */
@Composable
internal fun TafsirHost(state: TafsirState, bottomPad: androidx.compose.ui.unit.Dp) {
    if (!state.open) return
    val pal = LocalPalette.current
    val context = LocalContext.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    val pageFont = remember(context) {
        val f = java.io.File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }

    LaunchedEffect(state.generation) {
        val ask = state.ask ?: return@LaunchedEffect
        val result = runCatching { withContext(Dispatchers.IO) { loadTafsir(ask.first, ask.second) } }
        if (!state.open || state.surah != ask.first || state.number != ask.second) return@LaunchedEffect
        result.fold(
            onSuccess = { t ->
                state.text = t
                state.noEntry = t == null
                state.failed = false
                state.loading = false
            },
            onFailure = { e ->
                android.util.Log.w("TAFSIR", "fetch ${ask.first}:${ask.second} failed: ${e.message}")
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
                Box(Modifier.fillMaxWidth().height(44.dp)) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("تفسير ابن كثير", color = pal.gold, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, fontFamily = AppType.ui)
                        Text("سورة ${state.surahName}، الآية ${state.number}", color = pal.muted,
                            fontSize = 13.sp, fontFamily = AppType.ui)
                    }
                    Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape)
                        .clickable { state.close() }, contentAlignment = Alignment.Center) {
                        CloseGlyph(pal.strong, Modifier.size(22.dp))
                    }
                }
                // الآية نفسها، بخط المصحف، فوق التفسير.
                Text(state.ayahText, color = pal.ink, fontFamily = pageFont, fontSize = 24.sp,
                    lineHeight = 46.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.divider))
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.6f)
                    .verticalScroll(rememberScrollState())) {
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
                            Text("تعذر تحميل التفسير. تحقق من اتصالك بالإنترنت ثم أعد المحاولة.",
                                color = pal.ink, fontSize = 15.sp, lineHeight = 24.sp,
                                fontFamily = AppType.ui, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(14.dp))
                            Text("إعادة المحاولة", color = pal.onAccent, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui,
                                modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(pal.accent)
                                    .clickable { state.retry() }.padding(horizontal = 26.dp, vertical = 9.dp))
                        }
                        state.noEntry -> Text("لا يوجد تفسير لهذه الآية في تفسير ابن كثير.",
                            color = pal.muted, fontSize = 15.sp, lineHeight = 24.sp, fontFamily = AppType.ui,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp))
                        else -> {
                            Text(state.text ?: "", color = pal.ink, fontSize = 16.sp, lineHeight = 27.sp,
                                fontFamily = AppType.ui, textAlign = TextAlign.Justify,
                                modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(pal.divider))
                            Spacer(Modifier.height(8.dp))
                            // المصدر: الكتاب و صاحبه و الموقع، ظاهرين مع النص ماشي مخبيين.
                            Text("«تفسير القرآن العظيم» لابن كثير، من موقع quranpedia.net",
                                color = pal.muted, fontSize = 12.sp, lineHeight = 19.sp,
                                fontFamily = AppType.ui, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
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
internal fun TafsirButton(onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            "تفسير الآية",
            color = pal.accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = AppType.ui,
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, pal.accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .clickable { onClick() }
                .padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
