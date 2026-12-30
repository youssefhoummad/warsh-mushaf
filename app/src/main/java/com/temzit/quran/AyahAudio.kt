package com.temzit.quran

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette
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
 *
 * المدى: الآية اللي ف النافذة وحدها (الافتراضي)، الصفحة من ديك الآية لآخرها، السورة من ديك
 * الآية لآخرها، ولا مدى مخصص (من الآية اللي ف النافذة حتى آية كيختارها بالزيادة و النقصان).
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

    /** أسماء الأصوات اللي عندها تلاوة بالآية (everyayah): كنسميوها باش المستخدم يعرف شكون كيسمع. */
    private val PER_AYAH_NAME = mapOf(
        "warsh_yassin_al_jazaery_64kbps" to "القارئ ياسين",
        "warsh_ibrahim_aldosary_128kbps" to "إبراهيم الدوسري",
        "warsh_Abdul_Basit_128kbps" to "عبدالباسط عبدالصمد",
    )

    /** واش هاد القارئ عندو تلاوة بالآية بوحدو، ولا غادي يتسمع صوت آخر. */
    fun hasPerAyah(reciterKey: String): Boolean = PER_AYAH.containsKey(reciterKey)

    /** اسم الصوت اللي غادي يتسمع ف الآيات إلا القارئ المختار ما عندوش تلاوة بالآية. */
    fun perAyahName(reciterKey: String): String =
        PER_AYAH_NAME[folder(reciterKey)] ?: "قارئ آخر"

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

/** مدى التلاوة اللي كيختارو المستخدم من الترس. */
internal enum class AyahRangeMode(val label: String) {
    AYAH("هذه الآية فقط"),
    PAGE("هذه الصفحة"),
    SURAH("هذه السورة"),
    CUSTOM("مخصص"),
}

/**
 * التكرار ف الاستماع: مرة واحدة (الافتراضي)، دائما، ولا «مخصص» بعدد مرات كيختاره المستخدم.
 * الحالة عايشة مع اللاعب (AyahPlayer)، فكيبقى التكرار خدام فاش كتسد نافذة الشرح.
 */
internal enum class AyahRepeatMode(val label: String) {
    ONCE("مرة واحدة"),
    ALWAYS("دائما"),
    CUSTOM("مخصص"),
}

/** حالة التشغيل: واقف، كيتنزّل، كيقرا. */
internal enum class AyahAudioState { IDLE, LOADING, PLAYING }

/**
 * مشغل المدى: كياخد لائحة (سورة، آية) و كيقرا ملفاتها بالتتابع، و كينزّل كل ملف قبل ما
 * يبدا فيه و كيجهّز اللي من بعدو. stop() كيسد اللاعب و كيلغي التنزيل الجاري.
 */
internal class AyahPlayer(private val context: Context) {

    var state by mutableStateOf(AyahAudioState.IDLE)
        private set
    var failed by mutableStateOf(false)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var thread: Thread? = null
    private var files: MutableList<IntArray> = mutableListOf()
    private var folder = ""
    private var generation = 0
    private var title = ""
    private var artist = "التلاوة"
    private var savedToggle: (() -> Unit)? = null
    private var savedStop: (() -> Unit)? = null

    /** التكرار: كيعيش مع اللاعب، فكيبقى كما هو من بعد ما كتسد النافذة. */
    var repeatMode by mutableStateOf(AyahRepeatMode.ONCE)
    var repeatCount by mutableIntStateOf(2)

    /** فين وصل السماع: السورة و الآية (بترقيم التطبيق) اللي كتقرا دابا. كيبان ف شريط الشاشة. */
    var nowSurah by mutableIntStateOf(0)
        private set
    var nowAyah by mutableIntStateOf(0)
        private set
    /** مؤقت ولا كيقرا: زر التشغيل/الإيقاف كيعرض الحالة الحقيقية. */
    var paused by mutableStateOf(false)
        private set

    val isPlaying: Boolean get() = state == AyahAudioState.PLAYING && !paused

    /** قيمة التكرار اللي كتعرض ف الشريط: 1، 5، 10، ولا 0 = مالانهاية. */
    val repeatValue: Int
        get() = when (repeatMode) {
            AyahRepeatMode.ONCE -> 1
            AyahRepeatMode.ALWAYS -> 0
            AyahRepeatMode.CUSTOM -> repeatCount
        }

    /** كيبدل التكرار من الشريط: 1 ← 5 ← 10 ← مالانهاية ← 1. كيفعل ف اللاعب الحقيقي. */
    fun nextRepeat(): Int {
        val next = when (repeatValue) {
            1 -> 5
            5 -> 10
            10 -> 0
            else -> 1
        }
        when (next) {
            1 -> repeatMode = AyahRepeatMode.ONCE
            0 -> repeatMode = AyahRepeatMode.ALWAYS
            else -> { repeatMode = AyahRepeatMode.CUSTOM; repeatCount = next }
        }
        android.util.Log.i("AYAH", "repeat from the bar -> mode=$repeatMode count=$repeatCount")
        return next
    }

    /** زر التشغيل/الإيقاف: كيوقف مؤقتا و يكمل من نفس البلاصة، ماشي كيبدا من الأول. */
    fun pause() {
        if (state != AyahAudioState.PLAYING || paused) return
        runCatching { player?.pause() }
        paused = true
        publishSystem(playing = false)
    }

    fun resume() {
        if (!paused) return
        runCatching { player?.start() }
        paused = false
        publishSystem(playing = true)
    }

    fun togglePause() {
        if (paused) resume() else pause()
    }

    /** آخر مدى تشغّل: باش زر «تشغيل» ف الشريط يعاود من غير ما يبقى ميت. */
    private var lastReciter: String? = null
    private var lastTracks: List<Pair<Int, Int>> = emptyList()
    private var lastTitle = ""

    /** واش زر التشغيل عندو شي حاجة يديرها دابا. */
    val canPlay: Boolean
        get() = state != AyahAudioState.IDLE || paused || lastTracks.isNotEmpty()

    /** زر واحد: إيقاف مؤقت ← إكمال ← إعادة آخر مدى. كيرجع false إلا ما كان والو يتقرا. */
    fun togglePlayback(): Boolean {
        if (paused) { resume(); return true }
        if (state == AyahAudioState.PLAYING) { pause(); return true }
        if (state == AyahAudioState.LOADING) return true
        val reciter = lastReciter ?: return false
        if (lastTracks.isEmpty()) return false
        play(reciter, lastTracks, lastTitle)
        return true
    }
    private var origin: List<IntArray> = emptyList()
    private var pass = 1

    fun stop() {
        val wasActive = state != AyahAudioState.IDLE || player != null
        generation++
        files = mutableListOf()
        origin = emptyList()
        pass = 1
        thread?.interrupt()
        thread = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        state = AyahAudioState.IDLE
        paused = false
        if (wasActive) {
            runCatching { context.stopService(Intent(context, RecitationService::class.java)) }
            releaseBridge()
        }
    }

    /**
     * ميديا ديال النظام: نفس الـMediaSession و نفس الإشعار ديال التلاوة ف التطبيق، فكيبان ف شريط
     * الإشعارات و ف شاشة القفل، و منو كيتسد الصوت بنفس زر النافذة.
     */
    private fun repeatText(): String = when (repeatMode) {
        AyahRepeatMode.ONCE -> ""
        AyahRepeatMode.ALWAYS -> "تكرار: دائما"
        AyahRepeatMode.CUSTOM -> "تكرار: $pass من $repeatCount"
    }

    private fun publishSystem(playing: Boolean) {
        android.util.Log.i("AYAH", "system media title=$title artist=$artist playing=$playing repeat=${repeatText()}")
        runCatching {
            context.startService(
                Intent(context, RecitationService::class.java)
                    .putExtra(RecitationService.EXTRA_TITLE, title)
                    .putExtra(RecitationService.EXTRA_ARTIST, artist)
                    .putExtra(RecitationService.EXTRA_PLAYING, playing)
                    .putExtra(RecitationService.EXTRA_REPEAT, repeatText())
            )
        }
    }

    /** زر النظام كيدير نفس اللي كيدير زر النافذة: كيوقف التلاوة. */
    private fun claimBridge() {
        savedToggle = PlayerBridge.onToggle
        savedStop = PlayerBridge.onStop
        PlayerBridge.onToggle = { stop() }
        PlayerBridge.onStop = { stop() }
    }

    private fun releaseBridge() {
        PlayerBridge.onToggle = savedToggle
        PlayerBridge.onStop = savedStop
        savedToggle = null
        savedStop = null
    }

    /** كيقرا المدى: لائحة (سورة، رقم الآية ف نص التطبيق)، و عنوان كيبان ف ميديا ديال النظام. */
    fun play(reciterKey: String, tracks: List<Pair<Int, Int>>, title: String) {
        stop()
        if (tracks.isEmpty()) return
        val gen = generation
        this.title = title
        this.artist = runCatching { reciterByKey(reciterKey)?.name }.getOrNull() ?: "التلاوة"
        claimBridge()
        lastReciter = reciterKey
        lastTracks = tracks
        lastTitle = title
        publishSystem(playing = true)
        folder = AyahAudio.folder(reciterKey)
        val list = mutableListOf<IntArray>()
        for ((s, a) in tracks) for (f in AyahAudio.filesFor(context, s, a)) list.add(intArrayOf(s, f, a))
        files = list
        origin = list.toList()
        pass = 1
        failed = false
        state = AyahAudioState.LOADING
        android.util.Log.i("AYAH", "play reciter=$reciterKey folder=$folder tracks=${tracks.size} files=${list.size} first=${tracks.first()}")
        startNext(gen)
    }

    private val ioLock = Any()

    /**
     * تنزيل واحد ف كل مرة. بلا هاد القفل، الجلب المسبق و التنزيل اللي كيبدا ف نفس الوقت
     * كانو كيكتبو نفس الملف .part، فالملف كيتشوه و اللاعب كيسالي الملف ف الحين.
     */
    private fun download(target: File, url: String): Boolean = synchronized(ioLock) {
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
            if (!part.renameTo(target)) return false
            target.length() > 0
        }.getOrDefault(false)
    }

    /** كيجهّز الملف الجاي ف الخلفية بلا ما يبدل الحالة. */
    private fun prefetch(surah: Int, kufi: Int, gen: Int) {
        val file = AyahAudio.cacheFile(context, folder, surah, kufi)
        if (file.isFile) return
        Thread {
            if (gen == generation) download(file, AyahAudio.url(folder, surah, kufi))
        }.also { it.isDaemon = true; it.start() }
    }

    private fun startNext(gen: Int) {
        if (gen != generation) return
        val item = files.firstOrNull()
        if (item == null) {
            val again = when (repeatMode) {
                AyahRepeatMode.ONCE -> false
                AyahRepeatMode.ALWAYS -> true
                AyahRepeatMode.CUSTOM -> pass < repeatCount
            }
            if (again && origin.isNotEmpty()) {
                pass++
                files = origin.toMutableList()
                android.util.Log.i("AYAH", "repeat pass=$pass mode=$repeatMode count=$repeatCount")
                startNext(gen)
                return
            }
            android.util.Log.i("AYAH", "range finished mode=$repeatMode passes=$pass")
            state = AyahAudioState.IDLE
            publishSystem(playing = false)
            return
        }
        val surah = item[0]
        val kufi = item[1]
        val file = AyahAudio.cacheFile(context, folder, surah, kufi)
        if (file.isFile && file.length() > 0) {
            files.removeAt(0)
            playItem(surah, kufi, item[2], file, gen)
            return
        }
        // الملف ما كاينش: كننزّلوه، و من بعد كنقراو هاد الملف بالضبط (ماشي اللي من بعدو).
        state = AyahAudioState.LOADING
        thread = Thread {
            val ok = download(file, AyahAudio.url(folder, surah, kufi))
            main.post {
                if (gen != generation) return@post
                android.util.Log.i("AYAH", "download $surah/$kufi ok=$ok")
                if (!ok || !file.isFile) {
                    failed = true
                    state = AyahAudioState.IDLE
                    return@post
                }
                val appAyah = item[2]
                files.removeAt(0)
                playItem(surah, kufi, appAyah, file, gen)
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** كيقرا ملف واحد، و فاش كيسالي كيمشي لللي من بعدو. */
    private fun playItem(surah: Int, kufi: Int, appAyah: Int, file: File, gen: Int) {
        if (gen != generation) return
        if (files.isNotEmpty()) prefetch(files.first()[0], files.first()[1], gen)
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val t0 = android.os.SystemClock.elapsedRealtime()
        mp.setOnCompletionListener {
            android.util.Log.i("AYAH", "completed $surah/$kufi after ${android.os.SystemClock.elapsedRealtime() - t0}ms")
            runCatching { mp.release() }
            if (player === mp) player = null
            startNext(gen)
        }
        mp.setOnErrorListener { _, _, _ ->
            android.util.Log.i("AYAH", "error $surah/$kufi after ${android.os.SystemClock.elapsedRealtime() - t0}ms")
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
            paused = false
            nowSurah = surah
            nowAyah = appAyah
            publishSystem(playing = true)
            android.util.Log.i("AYAH", "playing $surah/$kufi dur=${mp.duration} left=${files.size}")
        }.onFailure {
            android.util.Log.i("AYAH", "prepare failed $surah/$kufi: $it")
            runCatching { mp.release() }
            if (gen == generation) { failed = true; state = AyahAudioState.IDLE }
        }
    }
}

/**
 * زر واحد على اليمين: مثلث (واقف) ← دايرة (كيتنزّل) ← مربع (كيقرا). الضغط فاش كيقرا كيوقف.
 */
@Composable
internal fun AyahPlayToggle(state: AyahAudioState, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val tint = pal.accent
    val desc = if (state == AyahAudioState.IDLE) "تشغيل التلاوة" else "إيقاف التلاوة"
    Box(Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(22.dp).clickable(onClick = onClick).semantics { contentDescription = desc }
        ) {
            when (state) {
                AyahAudioState.LOADING -> drawArc(
                    color = tint, startAngle = 0f, sweepAngle = 300f, useCenter = false,
                    style = Stroke(width = size.width * 0.14f),
                )
                AyahAudioState.PLAYING -> {
                    val w = size.width * 0.34f
                    drawRect(tint, Offset((size.width - w) / 2f, size.height * 0.10f), Size(w, size.height * 0.80f))
                }
                AyahAudioState.IDLE -> {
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
}

/** ترس على اليسار: كيحل مدى التلاوة. */
@Composable
internal fun AyahRangeGear(active: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val tint = if (active) pal.accent else pal.muted
    Box(Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(22.dp).clickable(onClick = onClick).semantics { contentDescription = "مدى التلاوة" }
        ) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val rOuter = size.width * 0.44f
            val rInner = size.width * 0.20f
            // التروس: تمن أسنان قصيرة حول الحلقة.
            for (i in 0 until 8) {
                val a = (i * 45f) * (Math.PI / 180f).toFloat()
                val x0 = c.x + rOuter * 0.78f * kotlin.math.cos(a)
                val y0 = c.y + rOuter * 0.78f * kotlin.math.sin(a)
                val x1 = c.x + rOuter * kotlin.math.cos(a)
                val y1 = c.y + rOuter * kotlin.math.sin(a)
                drawLine(tint, Offset(x0, y0), Offset(x1, y1), strokeWidth = size.width * 0.13f)
            }
            drawCircle(tint, radius = rOuter * 0.62f, center = c, style = Stroke(width = size.width * 0.13f))
            drawCircle(tint, radius = rInner * 0.55f, center = c)
        }
    }
}

/** زر التكرار حدا الترس: كيحل مرة واحدة / دائما / مخصص. */
@Composable
internal fun AyahRepeatButton(active: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val tint = if (active) pal.accent else pal.muted
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = "التكرار" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_repeat),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * مدى التلاوة داخل النافذة: أربعة اختيارات، و «مخصص» كيبان تحتها من الآية اللي ف النافذة
 * حتى آية كيختارها بالزيادة و النقصان.
 */
@Composable
internal fun AyahRangePanel(
    mode: AyahRangeMode,
    onMode: (AyahRangeMode) -> Unit,
    currentAyah: Int,
    customEnd: Int,
    lastAyah: Int,
    onCustomEnd: (Int) -> Unit,
) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(pal.bottomBar.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        for (m in AyahRangeMode.values()) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { onMode(m) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (m == mode) pal.accent else Color.Transparent)
                        .then(Modifier),
                )
                Spacer(Modifier.width(10.dp))
                Text(m.label, color = if (m == mode) pal.accent else pal.ink, fontSize = 15.sp,
                    fontFamily = AppType.ui)
            }
            if (m == AyahRangeMode.CUSTOM && mode == AyahRangeMode.CUSTOM) {
                Row(Modifier.fillMaxWidth().padding(start = 28.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("من الآية $currentAyah إلى الآية", color = pal.muted, fontSize = 14.sp,
                        fontFamily = AppType.ui)
                    Spacer(Modifier.width(8.dp))
                    StepChip("−") { if (customEnd > currentAyah) onCustomEnd(customEnd - 1) }
                    Text("$customEnd", color = pal.ink, fontSize = 15.sp, fontFamily = AppType.ui,
                        modifier = Modifier.padding(horizontal = 8.dp))
                    StepChip("+") { if (customEnd < lastAyah) onCustomEnd(customEnd + 1) }
                }
            }
        }
    }
}

@Composable
private fun StepChip(text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(pal.surface).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = pal.accent, fontSize = 17.sp, fontFamily = AppType.ui)
    }
}

/** سطر تحت العنوان: كيتنزّل، ولا تعذّر. */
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
        modifier = Modifier.fillMaxWidth().height(18.dp), textAlign = TextAlign.Center)
}
