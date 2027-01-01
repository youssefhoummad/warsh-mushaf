package com.temzit.quran

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * المقترح 2: تنزيل حزمة المصحف من داخل التطبيق.
 *
 * قبل، الشاشة الأولى كان فيها زر واحد كيحل منتقي ملفات النظام، بلا ما تقول منين كتجي الحزمة
 * ولا شحال من ميكابايت. هنا كنعرضو عرض واحد معروف (نفس إصدار المشروع المنشور)، و كننزلو
 * بنفس أسلوب حزم التفسير: تقدم بالبايت، حد للتعليق، تحقق من البصمة، ثم نفس مسار التثبيت.
 *
 * الحجم 56.8 م.ب تقريبا، donc التقدم كيتعرض بالميكابايت ماشي بالنسبة وحدها.
 */
internal object PackDownload {

    const val URL = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/pack-1.54/MushafPack-1.54.zip"
    const val SHA256 = "b10c995bd85b09b59bc3e4868e596162549a9015eaab97ae2b582f4f571fd1ab"
    const val BYTES = 59_516_829L

    /** «56.8 م.ب»: الحجم اللي كيبان ف الشاشة الأولى. */
    fun sizeLabel(): String = String.format(java.util.Locale.US, "%.1f", BYTES / (1024.0 * 1024.0)) + " م.ب"

    /** رسالة واحدة يفهمها القارئ، و التفصيل التقني ف [detail] وراء زر «تفاصيل». */
    class Outcome(val friendly: String?, val detail: String?) {
        val ok: Boolean get() = friendly == null
    }

    private fun fail(friendly: String, detail: String?) = Outcome(friendly, detail)

    /**
     * كينزّل الحزمة و يثبتها. كيتنادى من خيط الخلفية. [onProgress] كيتعيط ليه بالبايت
     * المنزلة و المجموع (ولا -1 إلا ما عرفناش المجموع).
     */
    fun downloadAndInstall(ctx: Context, onProgress: (Long, Long) -> Unit = { _, _ -> }): Outcome {
        val zip = File(ctx.cacheDir, "pack_dl.zip")
        val friendly = "تعذر تنزيل حزمة المصحف. تحقق من اتصالك ثم أعد المحاولة."
        var conn: HttpURLConnection? = null
        try {
            zip.delete()
            conn = (URL(URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 60000          // 57 م.ب: القراءة كتحتاج أكثر من حزمة التفسير
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "WarshMushaf")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                android.util.Log.w("PACKDL", "http=$code")
                return fail(friendly, "HTTP $code من خادم التنزيل")
            }
            val total = conn.contentLengthLong
            val stall = StallWatch(90_000)   // ملف كبير: 90 ثانية بلا بايت = توقف
            stall.start { runCatching { conn.disconnect() } }
            try {
                conn.inputStream.use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            stall.touch()
                            onProgress(done, total)
                        }
                    }
                }
            } finally {
                stall.stop()
                if (stall.fired) return fail(friendly, "توقف الاتصال قبل نهاية التنزيل")
            }
        } catch (e: Exception) {
            android.util.Log.w("PACKDL", "download failed: ${e.javaClass.simpleName}: ${e.message}")
            zip.delete()
            return fail(friendly, "${e.javaClass.simpleName}: ${e.message ?: ""}")
        } finally {
            runCatching { conn?.disconnect() }
        }

        val got = sha256(zip)
        if (!got.equals(SHA256, ignoreCase = true)) {
            android.util.Log.w("PACKDL", "sha mismatch got=$got")
            zip.delete()
            return fail("الملف المنزّل غير مطابق للحزمة المنشورة. أعد المحاولة.",
                "sha256 المنزّل: $got\nالمتوقع: $SHA256")
        }
        val result = MushafPack.installFromZipFile(ctx, zip)
        zip.delete()
        return when (result) {
            is MushafPack.InstallResult.Ok -> Outcome(null, null)
            is MushafPack.InstallResult.Failed -> fail(
                "الملف المنزّل ليس حزمة مصحف صالحة.", result.message)
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/** حارس التعليق: كيتعيط ليه [onStall] إلا ما وصلش حتى بايت ف المدة المحددة. */
internal class StallWatch(private val limitMs: Long) {
    @Volatile private var last = System.currentTimeMillis()
    @Volatile var fired = false
        private set
    private var thread: Thread? = null

    fun start(onStall: () -> Unit) {
        last = System.currentTimeMillis()
        thread = Thread {
            while (!Thread.currentThread().isInterrupted) {
                Thread.sleep(2000)
                if (System.currentTimeMillis() - last > limitMs) {
                    fired = true
                    runCatching { onStall() }
                    return@Thread
                }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun touch() { last = System.currentTimeMillis() }

    fun stop() { thread?.interrupt() }
}
