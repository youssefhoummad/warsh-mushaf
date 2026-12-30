package com.temzit.quran

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * وسم داخل نص التفسير: من [start] حتى [end]، نوعو «v» آية ولا «h» حديث، و [ayah] هو رقم الآية
 * ف المصحف إلا كان الوسم آية (باش النافذة تحل ف بلاصة الآية، ماشي ف بداية السورة).
 */
internal data class TafsirSpan(val start: Int, val end: Int, val kind: String, val ayah: Int?)

/** حزمة تفسير مثبّتة: المعرّف، المدى (مثلا 78-114)، الإصدار، و عدد السور. */
internal data class InstalledTafsirPack(val id: String, val scope: String, val version: Int, val surahs: Int)

/**
 * حزم التفسير المحلية: كل حزمة كتغطي مدى سور، و كتعيش ف files/tafsir_packs/<id>/ وحدها.
 * كيتعاشرو مع بعضهم: حزمة جزء 30 (78-114) و حزمة جزء 29 (67-77) كيتنزّلو بجوج و كيبقاو
 * بجوج، و النافذة كتقلب على السورة ف الحزم كلها قبل ما تمشي للشبكة.
 *
 * كل حزمة عندها manifest: {"id":"juz29","kind":"tafsir","version":2,"scope":"67-77",
 * "surahs":11,"files":{"tafsir.json":sha256}} — و التطبيق كيتحقق من sha256 قبل ما يبدل.
 */
internal object TafsirPacks {

    const val DIR_NAME = "tafsir_packs"
    const val OLD_DIR_NAME = "tafsir_pack"   // الإصدار الأول: حزمة وحدة بلا مجلد فرعي
    const val MANIFEST = "manifest.json"
    const val DATA = "tafsir.json"
    const val SPANS = "spans.json"

    /** حزمة معروضة للتنزيل من داخل التطبيق. */
    data class Offer(
        val id: String,
        val title: String,
        val scope: String,
        val url: String,
        val zipSha256: String,
        /** إصدار الحزمة اللي ف هاد العرض: إلا كان المثبت أقدم، التطبيق كيعرض «تحديث». */
        val version: Int,
    )

    /**
     * عرض واحد: التفسير كامل ف حزمة وحدة. المستخدم كيدير «تنزيل» مرة وحدة و كيتنزّل القرآن
     * كامل (114 سورة) بملف واحد و بصمة وحدة و شريط تقدّم واحد، بدل ثلاثين جزء.
     * حزم الأجزاء بقاو منشورين ف الإصدارات، و التطبيق ما بقاش كيعرضهم.
     */
    val offers: List<Offer> = listOf(
        Offer(
            id = "all",
            title = "تفسير القرآن",
            scope = "1-114",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-all-v5/tafsir-all-v5.zip",
            zipSha256 = "62f34c54ec8e190aced00b5aa36d5feec07b4d8ed14268c529e4a0faff9a81fc",
            version = 5,
        ),
    )

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR_NAME)

    /**
     * معرّف ثابت للحزمة. الحزمة القديمة (v1) ما كانش عندها "id"، و سميّناها بمداها «78-114»،
     * و من بعد ولى معرّفها «juz30» ف العروض — ف كانت كتبان «غير مثبّتة» حتى و هي مثبتة.
     * دابا المعرّف كيتحسب من المدى إلا ما كانش مكتوب ف البيان.
     */
    private fun idFor(manifestId: String?, scope: String): String =
        manifestId?.takeIf { it.isNotBlank() }
            ?: offers.firstOrNull { it.scope == scope }?.id
            ?: scope

    /** الحزم المثبتة، مرتبة بالمدى. */
    fun installed(ctx: Context): List<InstalledTafsirPack> {
        migrate(ctx)
        val root = dir(ctx)
        val out = ArrayList<InstalledTafsirPack>()
        root.listFiles { f -> f.isDirectory }?.forEach { d ->
            if (!File(d, MANIFEST).isFile || !File(d, DATA).isFile) return@forEach
            val m = runCatching { JSONObject(File(d, MANIFEST).readText()) }.getOrNull() ?: return@forEach
            if (m.optString("kind", "") != "tafsir") return@forEach
            val scope = m.optString("scope", "")
            out.add(
                InstalledTafsirPack(
                    id = idFor(m.optString("id", ""), scope),
                    scope = scope,
                    version = m.optInt("version", 0),
                    surahs = m.optInt("surahs", 0),
                )
            )
        }
        return out.sortedBy { it.scope }
    }

    /** مجلد الحزمة على القرص (اسم المجلد ماشي بالضرورة هو المعرّف). */
    private fun folderOf(ctx: Context, pack: InstalledTafsirPack): File {
        val root = dir(ctx)
        File(root, pack.id).takeIf { it.isDirectory }?.let { return it }
        return root.listFiles { f -> f.isDirectory }?.firstOrNull { d ->
            val m = runCatching { JSONObject(File(d, MANIFEST).readText()) }.getOrNull()
            m != null && m.optString("scope", "") == pack.scope
        } ?: File(root, pack.id)
    }

    /** الحزمة المثبتة اللي كتغطي سورة، ولا null. */
    fun packFor(ctx: Context, surah: Int): InstalledTafsirPack? =
        installed(ctx).firstOrNull { inScope(it.scope, surah) }

    fun inScope(scope: String, surah: Int): Boolean {
        val parts = scope.split("-")
        val a = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return false
        val b = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: a
        return surah in a..b
    }

    // ذاكرة فقط: كل حزمة كتقرا مرة ف عمر التطبيق (ماشي على القرص).
    private val cache = HashMap<String, JSONObject>()

    /** نص سورة من الحزم المثبتة، ولا null إلا ما كانتش السورة ف حتى حزمة. */
    fun text(ctx: Context, surah: Int): String? {
        val pack = packFor(ctx, surah) ?: return null
        val root = cache[pack.id] ?: runCatching {
            JSONObject(File(folderOf(ctx, pack), DATA).readText())
        }.getOrNull()?.also { cache[pack.id] = it } ?: return null
        return runCatching {
            root.getJSONObject("surahs").optJSONObject(surah.toString())
                ?.optString("text", "")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * وسوم الآيات و الأحاديث ف نص سورة: [بداية، نهاية، نوع] حيث النوع «v» آية و «h» حديث.
     * الوسم كيتدار وقت بناء الحزمة (ماشي ف التطبيق)، و اللي مشكوك فيه كيبقى بلا وسم.
     */
    fun spans(ctx: Context, surah: Int): List<TafsirSpan> {
        val pack = packFor(ctx, surah) ?: return emptyList()
        val f = File(folderOf(ctx, pack), SPANS)
        if (!f.isFile) return emptyList()
        val root = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONObject("spans")?.optJSONArray(surah.toString()) ?: return emptyList()
        val out = ArrayList<TafsirSpan>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val a = row.optInt(0, -1)
            val b = row.optInt(1, -1)
            val k = row.optString(2, "")
            // الرقم الرابع = رقم الآية ف المصحف (غير للآيات). الحزم القديمة ما كانش عندها.
            val ay = row.optInt(3, -1)
            if (a in 0 until b && (k == "v" || k == "h")) {
                out.add(TafsirSpan(a, b, k, if (ay > 0) ay else null))
            }
        }
        return out
    }

    /** الحزمة القديمة (مجلد واحد) كتنقل لمجلد الحزم باسم مداها. */
    private fun migrate(ctx: Context) {
        val old = File(ctx.filesDir, OLD_DIR_NAME)
        if (!old.isDirectory) return
        val m = runCatching { JSONObject(File(old, MANIFEST).readText()) }.getOrNull()
        val scope = m?.optString("scope", "") ?: ""
        if (scope.isBlank()) return
        val id = idFor(m?.optString("id", ""), scope)
        val target = File(dir(ctx), id)
        if (target.exists()) return
        dir(ctx).mkdirs()
        if (!old.renameTo(target)) old.copyRecursively(target, overwrite = true).also { old.deleteRecursively() }
        android.util.Log.i("TAFSIRPACK", "migrated the old single pack to $id")
    }

    /** التحقق من حزمة تفسير مفكوكة: null إلا كانت سليمة، أو نص الخطأ. */
    fun verify(d: File): String? {
        val mf = File(d, MANIFEST)
        if (!mf.isFile) return "لا يوجد ملف بيان في الحزمة"
        val m = runCatching { JSONObject(mf.readText()) }.getOrNull() ?: return "بيان الحزمة غير صالح"
        if (m.optString("kind", "") != "tafsir") return "هاد الملف ماشي حزمة تفسير"
        if (m.optInt("version", 0) < 1) return "رقم إصدار الحزمة غير صالح"
        if (m.optString("scope", "").isBlank()) return "الحزمة بلا مدى سور"
        val data = File(d, DATA)
        if (!data.isFile) return "ملف التفسير ناقص في الحزمة"
        val files = m.optJSONObject("files") ?: return "البيان لا يحمل قائمة الملفات"
        val want = files.optString(DATA, "")
        if (want.isBlank()) return "البيان لا يحمل بصمة ملف التفسير"
        if (!sha256(data).equals(want, ignoreCase = true)) return "ملف التفسير تالف في الحزمة"
        val root = runCatching { JSONObject(data.readText()) }.getOrNull() ?: return "ملف التفسير غير صالح"
        val surahs = runCatching { root.getJSONObject("surahs") }.getOrNull() ?: return "ملف التفسير بلا سور"
        val declared = m.optInt("surahs", 0)
        if (declared != surahs.length()) return "عدد السور في البيان $declared وليس ${surahs.length()}"
        return null
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzip(input: java.io.InputStream, into: File): String? {
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.removePrefix("./")
                if (!entry.isDirectory && name.isNotEmpty()) {
                    val target = File(into, name)
                    if (!target.canonicalPath.startsWith(into.canonicalPath + File.separator)) {
                        return "مسار غير مقبول في الحزمة: $name"
                    }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out -> zip.copyTo(out) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return null
    }

    /** كيحل الحزمة ف مجلد مؤقت، كيتحقق منها، و كيبدل غير حزمة نفس المدى. */
    private fun installFrom(ctx: Context, open: (File) -> Unit): String? {
        val tmp = File(ctx.cacheDir, "tafsir_tmp")
        tmp.deleteRecursively()
        if (!tmp.mkdirs()) return "تعذر إنشاء مجلد مؤقت"
        try {
            open(tmp)
            val err = verify(tmp)
            if (err != null) return err
            val m = runCatching { JSONObject(File(tmp, MANIFEST).readText()) }.getOrNull()
            val scope = m?.optString("scope", "") ?: ""
            if (scope.isBlank()) return "الحزمة بلا مدى سور"
            val id = idFor(m?.optString("id", ""), scope)
            val root = dir(ctx)
            root.mkdirs()
            val target = File(root, id)
            val old = File(ctx.cacheDir, "tafsir_old")
            old.deleteRecursively()
            if (target.exists() && !target.renameTo(old)) return "تعذر تبديل الحزمة القديمة"
            if (!tmp.renameTo(target)) {
                // بعض الأجهزة كترفض rename بين مجلدين: كننسخو بدل ما نطيحو.
                val ok = runCatching { tmp.copyRecursively(target, overwrite = true); true }.getOrDefault(false)
                if (!ok) {
                    old.renameTo(target)
                    return "تعذر تثبيت الحزمة"
                }
                tmp.deleteRecursively()
            }
            old.deleteRecursively()
            cache.remove(id)
            return null
        } finally {
            tmp.deleteRecursively()
        }
    }

    fun install(ctx: Context, uri: Uri): String? = installFrom(ctx) { into ->
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            val err = unzip(input, into)
            if (err != null) throw IllegalStateException(err)
        } ?: throw IllegalStateException("تعذر قراءة الملف")
    }

    /**
     * حارس التوقف: إلا ما تحرّك حتى تقدّم ف المدة [ms]، كيقطع الاتصال و كيعلم بالوقفة.
     * بلا هاد الحارس، اتصال كيسيل ولا كيتوقف كيخلي الصف عالق ف «جارٍ التنزيل…» بلا خبر،
     * و المستعمل ما عندو ما يدير.
     */
    private class StallWatch(private val ms: Long) {
        @Volatile private var last = System.currentTimeMillis()
        @Volatile private var stopped = false
        @Volatile var fired = false
            private set
        fun touch() { last = System.currentTimeMillis() }
        fun start(onStall: () -> Unit) {
            val t = Thread {
                while (!stopped) {
                    try { Thread.sleep(2000) } catch (e: InterruptedException) { return@Thread }
                    if (System.currentTimeMillis() - last > ms) {
                        fired = true
                        runCatching { onStall() }
                        return@Thread
                    }
                }
            }
            t.isDaemon = true
            t.start()
        }
        fun stop() { stopped = true }
    }

    /**
     * تنزيل حزمة من إصدار GitHub ثم تركيبها. كيتنادى من خيط الخلفية.
     * كيرجع null إلا نجح، ولا رسالة قصيرة بالعربية كتبان للمستخدم. كل خطوة داخلة ف try:
     * حتى خطأ غير متوقع كيرجع برسالة، فما كتبقاش الواجهة عالقة ف «جارٍ التنزيل…» بلا خبر.
     * و كل مرحلة عندها حد زمني: التنزيل كيتقطع إلا ما وصلش حتى بايت ف 50 ثانية،
     * و التحقق و فك الضغط عندهم 60 ثانية، فما كاين حتى مسار كيعلق بلا نتيجة.
     */
    fun downloadAndInstall(ctx: Context, offer: Offer, onProgress: (Long, Long) -> Unit = { _, _ -> }): String? {
        val zip = File(ctx.cacheDir, "tafsir_${offer.id}.zip")
        val stallMsg = "تعذر تنزيل الحزمة: توقف الاتصال قبل ما تكمل. جرّب مرة أخرى."
        val verifyMsg = "تعذر التحقق من الحزمة (بطء غير متوقع). جرّب مرة أخرى."
        var watch: StallWatch? = null
        return try {
            zip.delete()
            val c = URL(offer.url).openConnection() as HttpURLConnection
            var total = -1L
            try {
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "WarshMushaf")
                val w = StallWatch(50_000)
                watch = w
                w.start { runCatching { c.disconnect() } }
                val code = c.responseCode
                if (code !in 200..299) {
                    android.util.Log.w("TAFSIRPACK", "download ${offer.id} http=$code")
                    return "تعذر تنزيل الحزمة (HTTP $code)"
                }
                total = c.contentLengthLong
                c.inputStream.use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(1 shl 14)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            w.touch()
                            onProgress(done, total)
                        }
                    }
                }
                w.stop()
            } catch (e: Exception) {
                android.util.Log.w("TAFSIRPACK", "download ${offer.id} failed: ${e.javaClass.simpleName}: ${e.message}")
                if (watch?.fired == true) return stallMsg
                return "تعذر تنزيل الحزمة. تحقق من اتصالك بالإنترنت. (${e.javaClass.simpleName})"
            } finally {
                c.disconnect()
                watch?.stop()
            }
            val size = zip.length()
            if (size <= 0) return "تعذر تنزيل الحزمة (الملف خاوي)"
            // التحقق من البصمة و فك الضغط ف خيط وحدو بمدة محدودة، حتى ما يعلقش بلا خبر.
            var vErr: String? = verifyMsg
            val vt = Thread {
                val got = sha256(zip)
                if (!got.equals(offer.zipSha256, ignoreCase = true)) {
                    android.util.Log.w("TAFSIRPACK", "zip check failed for ${offer.id}: got=$got size=$size total=$total")
                    vErr = "الحزمة المنزّلة ما كتطابقش البصمة"
                    return@Thread
                }
                vErr = installFrom(ctx) { into ->
                    zip.inputStream().use { input ->
                        val e = unzip(input, into)
                        if (e != null) throw IllegalStateException(e)
                    }
                }
            }
            vt.isDaemon = true
            vt.start()
            vt.join(60_000)
            if (vt.isAlive) {
                android.util.Log.w("TAFSIRPACK", "verify/unzip stuck for ${offer.id}")
                runCatching { zip.delete() }
                return verifyMsg
            }
            val err = vErr
            zip.delete()
            if (err == null) {
                // التفسير دابا حزمة وحدة: أي حزمة جزء قديمة كتحيد، باش ما يبقاش نص مكرر ولا ناقص.
                purgeOthers(ctx, offer.id)
                android.util.Log.i("TAFSIRPACK", "installed ${offer.id} ${offer.scope}")
            }
            err
        } catch (e: Throwable) {
            android.util.Log.w("TAFSIRPACK", "install ${offer.id} crashed: ${e.javaClass.simpleName}: ${e.message}")
            runCatching { zip.delete() }
            "تعذر تركيب الحزمة (${e.javaClass.simpleName})"
        }
    }

    /** «حذف» كتحيد التفسير كامل: الحزمة الموحدة و أي حزمة جزء قديمة. */
    fun remove(ctx: Context, id: String) {
        dir(ctx).deleteRecursively()
        File(ctx.filesDir, OLD_DIR_NAME).deleteRecursively()
        cache.clear()
    }

    /** حجم الحزمة المثبتة ف الديسك بالبايت، باش الصف يقول للمستخدم شحال خدا. */
    fun bytesOf(ctx: Context, id: String): Long =
        File(dir(ctx), id).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** كيحيد كل الحزم الأخرى غير [keep]: التفسير حزمة وحدة، و القديمة ما خاصهاش تبقى. */
    private fun purgeOthers(ctx: Context, keep: String) {
        dir(ctx).listFiles()?.forEach { f -> if (f.name != keep) f.deleteRecursively() }
        val keepSet = setOf(keep)
        cache.keys.retainAll(keepSet)
    }
}
