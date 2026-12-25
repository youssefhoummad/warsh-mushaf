package ma.warsh.mushaf

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.warsh.mushaf.oldui.AppType
import ma.warsh.mushaf.oldui.LocalPalette
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * تشغيل تلاوة الآية اللي ف نافذة الشرح، ف هاد الملف وحدو.
 *
 * المصدر: everyayah.com، ملف لكل آية (SSSAAA.mp3). كل آية كتحفظ ف filesDir/ayah_audio فما
 * كيتنزّلش نفس الملف مرتين. تلاوات ورش بملف لكل آية عندهم تلاتة غير: ياسين الجزائري،
 * إبراهيم الدوسري، عبد الباسط. القارئ اللي عندو ملف لكل آية كيتشغل بملفاتو، و اللي ما عندوش
 * (محمد الأيراوي) كيتشغل بملفات إبراهيم الدوسري.
 *
 * الترقيم: ملفات everyayah بالعدد الكوفي (6236) و نص التطبيق بالعدد المدني الأخير (6214)،
 * فـ 59 سورة فيها فرق. ayah-audio-map.json كيعطي لكل آية ف التطبيق مدى ملفاتها الكوفية،
 * و الآية اللي كتفرق على جوج ملفات كتتشغل بجوج على التتابع.
 */
internal object AyahAudio {

    /** كل قارئ عندو ملفات لكل آية ف everyayah (مجلد)، و اللي ما عندوش كيتعطى ملفات الدوسري. */
    private val PER_AYAH = mapOf(
        "yassine" to "warsh_yassin_al_jazaery_64kbps",
        "dosari" to "warsh_ibrahim_aldosary_128kbps",
        "abdulbasit" to "warsh_Abdul_Basit_128kbps",
    )
    const val FALLBACK_KEY = "dosari"

    fun folder(reciterKey: String): String = PER_AYAH[reciterKey] ?: PER_AYAH.getValue(FALLBACK_KEY)

    fun url(folder: String, surah: Int, ayah: Int): String =
        "https://everyayah.com/data/warsh/$folder/%03d%03d.mp3".format(surah, ayah)

    fun cacheFile(context: Context, folder: String, surah: Int, ayah: Int): File {
        val dir = File(File(context.filesDir, "ayah_audio"), folder)
        if (!dir.isDirectory) dir.mkdirs()
        return File(dir, "%03d%03d.mp3".format(surah, ayah))
    }

    private var map: Map<Int, Map<Int, IntArray>>? = null

    /**
     * ملفات الآية ف ترقيم everyayah، بالترتيب. الآية اللي ما فيها شي فرق كتاخد ملف واحد
     * بنفس الرقم، و اللي كتفرق على جوج ملفات كتاخد جوج.
     */
    fun filesFor(context: Context, surah: Int, ayah: Int): List<Int> {
        val m = map ?: runCatching {
            val text = context.assets.open("ayah-audio-map.json").use { it.bufferedReader().readText() }
            val root = JSONObject(text).getJSONObject("m")
            val out = HashMap<Int, Map<Int, IntArray>>(root.length() * 2)
            for (key in root.keys()) {
                val arr = root.getJSONArray(key)
                val rows = HashMap<Int, IntArray>(arr.length() * 2)
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONArray(i)
                    rows[e.getInt(0)] = intArrayOf(e.getInt(1), e.getInt(2))
                }
                out[key.toInt()] = rows
            }
            out
        }.getOrNull().also { map = it } ?: return listOf(ayah)
        val range = m[surah]?.get(ayah) ?: return listOf(ayah)
        return if (range[1] >= range[0]) (range[0]..range[1]).toList() else listOf(range[0])
    }
}

/** حالة التشغيل: واقف، كيتنزّل، كيقرا. */
internal enum class AyahAudioState { IDLE, LOADING, PLAYING }

/**
 * مشغل الآية: كينزّل ملفات الآية مرة وحدة و كيحفظهم، و من بعد كيقرا بالتتابع.
 * stop() كيسد اللاعب و كيلغي أي تنزيل جاري.
 */
internal class AyahPlayer(private val context: Context) {

    var state by mutableStateOf(AyahAudioState.IDLE)
        private set
    var failed by mutableStateOf(false)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var thread: Thread? = null
    private var queue: MutableList<Int> = mutableListOf()
    private var folder = ""
    private var surah = 0
    private var generation = 0

    fun stop() {
        generation++
        queue = mutableListOf()
        thread?.interrupt()
        thread = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        state = AyahAudioState.IDLE
    }

    /** كيقرا الآية (سورة، رقم ف نص التطبيق) بالقارئ المختار. */
    fun play(reciterKey: String, surah: Int, ayah: Int) {
        stop()
        val gen = generation
        val files = AyahAudio.filesFor(context, surah, ayah)
        if (files.isEmpty()) return
        val dir = AyahAudio.folder(reciterKey)
        this.folder = dir
        this.surah = surah
        failed = false
        android.util.Log.i("AYAH", "play reciter=$reciterKey folder=$dir surah=$surah ayah=$ayah files=$files")
        state = AyahAudioState.LOADING
        thread = Thread {
            var ok = true
            for (f in files) {
                if (!download(AyahAudio.cacheFile(context, dir, surah, f), AyahAudio.url(dir, surah, f))) {
                    ok = false; break
                }
            }
            main.post {
                if (gen != generation) return@post
                android.util.Log.i("AYAH", "download done ok=$ok gen=$gen")
                if (!ok) {
                    failed = true
                    state = AyahAudioState.IDLE
                } else {
                    queue = files.toMutableList()
                    startNext(gen)
                }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    private fun download(target: File, url: String): Boolean {
        if (target.isFile && target.length() > 0) return true
        val part = File(target.parentFile, target.name + ".part")
        return runCatching {
            part.delete()
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.inputStream.use { input -> part.outputStream().use { output -> input.copyTo(output, 32 * 1024) } }
            c.disconnect()
            part.renameTo(target)
        }.getOrDefault(false)
    }

    /** كيبدا الملف الجاي ف التتابع؛ فاش كيسالي الكل كيرجع واقف. */
    private fun startNext(gen: Int) {
        if (gen != generation) return
        val next = queue.firstOrNull()
        if (next == null) {
            state = AyahAudioState.IDLE
            return
        }
        queue.removeAt(0)
        val file = AyahAudio.cacheFile(context, folder, surah, next)
        if (!file.isFile) {
            failed = true
            state = AyahAudioState.IDLE
            return
        }
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        mp.setOnCompletionListener {
            runCatching { mp.release() }
            if (player === mp) player = null
            startNext(gen)
        }
        mp.setOnErrorListener { _, _, _ ->
            runCatching { mp.release() }
            if (player === mp) player = null
            if (gen == generation) { failed = true; state = AyahAudioState.IDLE }
            true
        }
        runCatching {
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.start()
            player = mp
            state = AyahAudioState.PLAYING
            android.util.Log.i("AYAH", "playing $file dur=${mp.duration}")
        }.onFailure {
            android.util.Log.i("AYAH", "prepare failed $file: $it")
            runCatching { mp.release() }
            if (gen == generation) { failed = true; state = AyahAudioState.IDLE }
        }
    }
}

/** زر التشغيل: مثلث، و كيولي دايرة ديال التحميل فاش كيتنزّل. */
@Composable
internal fun AyahPlayButton(state: AyahAudioState, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val tint = pal.accent
    Box(Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (state == AyahAudioState.LOADING) {
            Canvas(Modifier.size(20.dp)) {
                drawArc(
                    color = tint, startAngle = 0f, sweepAngle = 300f, useCenter = false,
                    style = Stroke(width = size.width * 0.12f),
                )
            }
        } else {
            Canvas(
                Modifier.size(22.dp).clickable(onClick = onClick)
                    .semantics { contentDescription = "تشغيل التلاوة" }
            ) {
                val p = Path().apply {
                    moveTo(size.width * 0.22f, size.height * 0.10f)
                    lineTo(size.width * 0.22f, size.height * 0.90f)
                    lineTo(size.width * 0.88f, size.height * 0.50f)
                    close()
                }
                drawPath(p, tint)
            }
        }
    }
}

/** زر التعليق: جوج خطوط، كيتلون غير فاش كاينة شي تلاوة. */
@Composable
internal fun AyahPauseButton(active: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val tint = if (active) pal.accent else pal.muted
    Box(Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(20.dp).clickable(onClick = onClick)
                .semantics { contentDescription = "تعليق التلاوة" }
        ) {
            val w = size.width * 0.26f
            drawRect(tint, Offset(size.width * 0.16f, 0f), Size(w, size.height))
            drawRect(tint, Offset(size.width * 0.58f, 0f), Size(w, size.height))
        }
    }
}

/** سطر تحت العنوان: كيتنزّل، كيقرا، ولا تعذّر. */
@Composable
internal fun AyahAudioNote(state: AyahAudioState, failed: Boolean) {
    val pal = LocalPalette.current
    val text = when {
        failed -> "تعذّر تشغيل التلاوة. تأكد من الاتصال."
        state == AyahAudioState.LOADING -> "كتنزّل التلاوة…"
        else -> ""
    }
    if (text.isEmpty()) return
    Text(text, color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}
