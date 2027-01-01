package com.temzit.quran

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * التلاوة: سورة كاملة بصوت قارئ ورش من mp3quran، تُبث و تُحفظ في نفس الوقت.
 *
 * البايتات كتنزل مرة واحدة فـ files/audio/<reciter>/NNN.mp3، و المشغل كيقرا من نفس الملف و هو كيكبر
 * (GrowingFileSource)، فالتلاوة كتبدا من أول بايت و الملف اللي بقى هو اللي كيتقرا منو بلا إنترنت من بعد.
 *
 * واخا الصوت كيتوقف: عند فصل السماعات، و كيخفت عند إشعار آخر (تركيز الصوت)، و كيكمل و الشاشة مطفية
 * عبر خدمة أمامية بنوتيفيكيشن فيه إيقاف/متابعة.
 */
internal class RecitationPlayer(private val context: Context) {

    private var player: MediaPlayer? = null
    private var fetch: AudioFetch? = null
    private var fetchThread: Thread? = null
    private var focusRequest: AudioFocusRequest? = null
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** حالة المشغل للواجهة: تعمل/متوقفة، عنوان، و من يقرأ. */
    var onState: ((playing: Boolean, title: String, artist: String) -> Unit)? = null
    var playing: Boolean = false
    // المقترح 7: الموضع و المدة باش الشريط يعرض المنقضي و المتبقي، و يتسحب للتقديم.
    var position: Int = 0
        private set
    var duration: Int = 0
        private set
    /** اسم السورة من رقمها، كيتعطى من القارئ باش «السورة التالية» تعرف اسمها. */
    var surahNameOf: ((Int) -> String)? = null
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val mp = player
            if (mp != null) {
                position = runCatching { mp.currentPosition }.getOrDefault(position)
                duration = runCatching { mp.duration }.getOrDefault(duration).coerceAtLeast(0)
                if (playing) ticker.postDelayed(this, 500)
            }
        }
    }

    val currentSurah: Int get() = surah

    private var surah = 0
    private var title = ""
    private var artist = ""
    private var surahName = ""
    private var lastReciter: Reciter? = null
    private var chaining = false

    /**
     * التكرار ف السورة كاملة: 1، 5، 10، ولا 0 = مالانهاية. نفس القيم اللي ف شريط الشاشة،
     * و كيتطبق على المشغل الحقيقي: فاش كتسالي السورة كتعاود من الأول حتى يكمل العدد.
     */
    var repeatValue by mutableIntStateOf(1)
        private set
    private var pass = 1

    /** كيدور 1 ← 5 ← 10 ← مالانهاية ← 1، بحال زر الشريط. */
    fun nextRepeat(): Int {
        repeatValue = when (repeatValue) { 1 -> 5; 5 -> 10; 10 -> 0; else -> 1 }
        pass = 1
        android.util.Log.i("RECITE", "repeat -> value=$repeatValue")
        return repeatValue
    }

    fun dir(reciter: Reciter): File = File(File(context.filesDir, "audio"), reciter.key).apply { mkdirs() }

    fun file(reciter: Reciter, surah: Int): File = File(dir(reciter), "%03d.mp3".format(surah))

    fun isSaved(reciter: Reciter, surah: Int): Boolean = file(reciter, surah).let { it.isFile && it.length() > 0 }

    /** كل ما نُزّل: (القارئ، السورة، الحجم). */
    fun downloads(): List<Triple<Reciter, Int, Long>> = RECITERS.flatMap { r ->
        dir(r).listFiles { f -> f.isFile && f.name.endsWith(".mp3") && !f.name.endsWith(".part") }
            ?.mapNotNull { f -> f.nameWithoutExtension.toIntOrNull()?.let { n -> Triple(r, n, f.length()) } }
            ?: emptyList()
    }

    /** التقديم و التأخير من الشريط: نفس الموضع ف المشغل و ف ميديا النظام. */
    fun seekTo(ms: Int) {
        val mp = player ?: return
        runCatching { mp.seekTo(ms.coerceAtLeast(0)) }
        position = ms.coerceAtLeast(0)
        publish()
        startService()
    }

    /** السورة التالية أو السابقة بنفس القارئ (المقترح 7). */
    fun skip(delta: Int) {
        val r = lastReciter ?: return
        val s = surah + delta
        if (s < 1 || s > 114) return
        play(r, s, surahNameOf?.invoke(s) ?: "")
    }

    fun delete(reciter: Reciter, surah: Int) {
        file(reciter, surah).delete()
    }

    /** حجم التلاوة على الشبكة قبل التنزيل (HEAD)، ولا -1 إلا ما عرفناش. */
    fun remoteSize(reciter: Reciter, surah: Int): Long = runCatching {
        val c = java.net.URL(reciter.url(surah)).openConnection() as java.net.HttpURLConnection
        c.requestMethod = "HEAD"
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "WarshMushaf")
        val n = if (c.responseCode in 200..299) c.contentLengthLong else -1L
        c.disconnect()
        n
    }.getOrDefault(-1L)

    /**
     * يشغّل سورة كاملة. إن كانت محفوظة يقرأ من الملف مباشرة، و إلا يبث و يحفظ في نفس الوقت.
     * [save] = false (المقترح 8: «تشغيل بلا حفظ»): كيتنزّل ف الكاش و كيتمحى، ما كيتخزنش.
     */
    fun play(reciter: Reciter, surah: Int, surahName: String, save: Boolean = true) {
        stop()
        this.surah = surah
        this.surahName = surahName
        lastReciter = reciter
        if (!chaining) pass = 1 else chaining = false
        title = "سورة $surahName"
        artist = reciter.name
        val target = if (save) file(reciter, surah)
                     else File(context.cacheDir, "stream_${reciter.key}_$surah.mp3")
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        mp.setOnCompletionListener {
            // التكرار: كنعاودو نفس السورة من الأول حتى يكمل العدد، و إلا كنسدو كيف العادة.
            val r = lastReciter
            val again = r != null && surah > 0 && (repeatValue == 0 || pass < repeatValue)
            if (again) {
                val s = surah
                val name = surahName
                pass++
                chaining = true
                android.util.Log.i("RECITE", "repeat pass=$pass value=$repeatValue surah=$s")
                play(r!!, s, name)
            } else {
                pass = 1
                stop()
            }
        }
        mp.setOnErrorListener { _, _, _ -> stop(); true }
        try {
            if (isSaved(reciter, surah)) {
                mp.setDataSource(context, Uri.fromFile(target))
            } else {
                val part = File(target.parentFile, target.name + ".part")
                part.delete()
                val f = AudioFetch(part, finalFile = target)
                fetch = f
                mp.setDataSource(GrowingFileSource(f))
                val url = reciter.url(surah)
                fetchThread = Thread {
                    if (!fetchAudio(url, target, f)) {
                        // الفشل في التنزيل ما كيوقفش التشغيل: اللاعب كيقرا اللي وصل، و إلا ما وصلش شي حاجة كيسد.
                        if (f.downloaded.get() == 0L) f.failed.set(true)
                    }
                }.also { it.isDaemon = true; it.start() }
            }
            mp.prepare()
            requestFocus()
            mp.start()
            player = mp
            playing = true
            position = 0
            duration = runCatching { mp.duration }.getOrDefault(0).coerceAtLeast(0)
            ticker.removeCallbacks(tick)
            ticker.post(tick)
            publish()
            startService()
        } catch (t: Throwable) {
            runCatching { mp.release() }
            player = null
            playing = false
            publish()
            fetch?.cancelled?.set(true)
            fetch = null
        }
    }

    fun toggle() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            playing = false
        } else {
            requestFocus()
            mp.start()
            playing = true
        }
        publish()
        startService()
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playing = false
        fetch?.cancelled?.set(true)
        fetch = null
        fetchThread = null
        surah = 0
        abandonFocus()
        publish()
        runCatching { context.stopService(android.content.Intent(context, RecitationService::class.java)) }
    }

    /** يخفت عند إشعار آخر، و يتوقف عند فقدان التركيز كليا. */
    fun onFocusChange(change: Int) {
        val mp = player ?: return
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> { stop() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (mp.isPlaying) { mp.pause(); playing = false; publish() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> runCatching { mp.setVolume(0.2f, 0.2f) }
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { mp.setVolume(1f, 1f) }
            }
        }
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= 26) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener { change -> onFocusChange(change) }
                .build().also { focusRequest = it }
            audio.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audio.requestAudioFocus({ change -> onFocusChange(change) }, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= 26) focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        else {
            @Suppress("DEPRECATION")
            audio.abandonAudioFocus(null)
        }
    }

    private fun publish() {
        onState?.invoke(playing, title, artist)
    }

    /** النوتيفيكيشن و الشاشة المطفية: الخدمة الأمامية كتحمل الجلسة و الأزرار. */
    private fun startService() {
        if (!playing) return
        val intent = android.content.Intent(context, RecitationService::class.java)
            .putExtra(RecitationService.EXTRA_TITLE, title)
            .putExtra(RecitationService.EXTRA_ARTIST, artist)
            .putExtra(RecitationService.EXTRA_PLAYING, playing)
            .putExtra(RecitationService.EXTRA_POSITION, position)
            .putExtra(RecitationService.EXTRA_DURATION, duration)
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
