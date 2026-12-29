package com.temzit.quran

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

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
    )

    val offers: List<Offer> = listOf(
        Offer(
            id = "juz30",
            title = "تفسير جزء 30 (النبأ - الناس)",
            scope = "78-114",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz30-v4/tafsir-juz30-v4.zip",
            zipSha256 = "2aeef6609475f8379c3c743b3f25c6bd5d741a9d6718f0ab2047e8fee3587f7c",
        ),
        Offer(
            id = "juz29",
            title = "تفسير جزء 29 (الملك - المرسلات)",
            scope = "67-77",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz29-v4/tafsir-juz29-v4.zip",
            zipSha256 = "02001a3fbd0401ad9198cacc5b54b96cb81356d6f815e852bfe7579f57b19e08",
        ),
        Offer(
            id = "juz28",
            title = "تفسير جزء 28 (المجادلة - التحريم)",
            scope = "58-66",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz28-v4/tafsir-juz28-v4.zip",
            zipSha256 = "092deee632489bb1e8c47fffa06e334b385217b82f56dacf56f9d2ba5073b901",
        ),
        Offer(
            id = "juz27",
            title = "تفسير جزء 27 (الذاريات - الحديد)",
            scope = "51-57",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz27-v4/tafsir-juz27-v4.zip",
            zipSha256 = "ad249f8d449af5130f040cbdd2292105d1fd98fe5af0232f2fb496c3e9e0b6f5",
        ),
        Offer(
            id = "juz26",
            title = "تفسير جزء 26 (الأحقاف - الذاريات)",
            scope = "46-51",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz26-v4/tafsir-juz26-v4.zip",
            zipSha256 = "243090b95a17f5430da25ed7806182e8db8f311b2a5c2de3b0bdae6c5d6e4950",
        ),
        Offer(
            id = "juz25",
            title = "تفسير جزء 25 (فصلت - الجاثية)",
            scope = "41-45",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz25-v4/tafsir-juz25-v4.zip",
            zipSha256 = "50eb90eddf202e3429eccdc1141594574f3e147b0d439d2bf719368ac67ad881",
        ),
        Offer(
            id = "juz24",
            title = "تفسير جزء 24 (الزمر - فصلت)",
            scope = "39-41",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz24-v4/tafsir-juz24-v4.zip",
            zipSha256 = "bae539a3d6bd9fb287ff1ee282bf223f812e8482fcb2e9475d42808822dc1074",
        ),
        Offer(
            id = "juz23",
            title = "تفسير جزء 23 (يس - الزمر)",
            scope = "36-39",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz23-v4/tafsir-juz23-v4.zip",
            zipSha256 = "2b630ae3c92e46d34a62a4e9c2429bcf2c7e4a385cbbe651cfa1813b11e26a2b",
        ),
        Offer(
            id = "juz22",
            title = "تفسير جزء 22 (الأحزاب - يس)",
            scope = "33-36",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz22-v4/tafsir-juz22-v4.zip",
            zipSha256 = "2b0910f3ad81e1dd29cadcc39c9acd8f3a741ae911b579b2507ae1fff74fc77b",
        ),
        Offer(
            id = "juz21",
            title = "تفسير جزء 21 (العنكبوت - الأحزاب)",
            scope = "29-33",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz21-v4/tafsir-juz21-v4.zip",
            zipSha256 = "34022bb1ea120eb9d062058fa45464b42d7038e58a9044845bd22cbbd79e58d8",
        ),
        Offer(
            id = "juz20",
            title = "تفسير جزء 20 (النمل - العنكبوت)",
            scope = "27-29",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz20-v4/tafsir-juz20-v4.zip",
            zipSha256 = "1d24a12920f773a2bfe88c2e024070d7f9fae5df11a6d2751720d98063225403",
        ),
        Offer(
            id = "juz19",
            title = "تفسير جزء 19 (الفرقان - النمل)",
            scope = "25-27",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz19-v4/tafsir-juz19-v4.zip",
            zipSha256 = "97b7a1b48edbf0836ce081050bd4f09242e2792c7b5299efabdb6a9171b668f9",
        ),
        Offer(
            id = "juz18",
            title = "تفسير جزء 18 (المؤمنون - الفرقان)",
            scope = "23-25",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz18-v4/tafsir-juz18-v4.zip",
            zipSha256 = "b1bc88b6551677928babbf23b9602394db503c38e3016137e29bc833843a68c4",
        ),
        Offer(
            id = "juz17",
            title = "تفسير جزء 17 (الأنبياء - الحج)",
            scope = "21-22",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz17-v4/tafsir-juz17-v4.zip",
            zipSha256 = "3c027514589699410b8a10d0d1eac4fa736a1d2baea5c9ad91bf1bb6abe07c57",
        ),
        Offer(
            id = "juz16",
            title = "تفسير جزء 16 (الكهف - طه)",
            scope = "18-20",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz16-v4/tafsir-juz16-v4.zip",
            zipSha256 = "8d829b65bd5baf6d30b78c4ada1a2dfcb47eeec7ce84f397990aacc683391cd9",
        ),
        Offer(
            id = "juz15",
            title = "تفسير جزء 15 (الإسراء - الكهف)",
            scope = "17-18",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz15-v4/tafsir-juz15-v4.zip",
            zipSha256 = "d097bf595d2478c89f971801ff392e33e9d9ebfcb696474c9cd0f377e56a9784",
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
    fun spans(ctx: Context, surah: Int): List<Triple<Int, Int, String>> {
        val pack = packFor(ctx, surah) ?: return emptyList()
        val f = File(folderOf(ctx, pack), SPANS)
        if (!f.isFile) return emptyList()
        val root = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONObject("spans")?.optJSONArray(surah.toString()) ?: return emptyList()
        val out = ArrayList<Triple<Int, Int, String>>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val a = row.optInt(0, -1)
            val b = row.optInt(1, -1)
            val k = row.optString(2, "")
            if (a in 0 until b && (k == "v" || k == "h")) out.add(Triple(a, b, k))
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
     * تنزيل حزمة من إصدار GitHub ثم تركيبها. كيتنادى من خيط الخلفية.
     * كيرجع null إلا نجح، ولا رسالة قصيرة بالعربية كتبان للمستخدم. كل خطوة داخلة ف try:
     * حتى خطأ غير متوقع كيرجع برسالة، فما كتبقاش الواجهة عالقة ف «جارٍ التنزيل…» بلا خبر.
     */
    fun downloadAndInstall(ctx: Context, offer: Offer, onProgress: (Long, Long) -> Unit = { _, _ -> }): String? {
        val zip = File(ctx.cacheDir, "tafsir_${offer.id}.zip")
        return try {
            zip.delete()
            val c = URL(offer.url).openConnection() as HttpURLConnection
            var total = -1L
            try {
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "WarshMushaf")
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
                            onProgress(done, total)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("TAFSIRPACK", "download ${offer.id} failed: ${e.javaClass.simpleName}: ${e.message}")
                return "تعذر تنزيل الحزمة. تحقق من اتصالك بالإنترنت. (${e.javaClass.simpleName})"
            } finally {
                c.disconnect()
            }
            val size = zip.length()
            if (size <= 0) return "تعذر تنزيل الحزمة (الملف خاوي)"
            val got = sha256(zip)
            if (!got.equals(offer.zipSha256, ignoreCase = true)) {
                android.util.Log.w("TAFSIRPACK", "zip check failed for ${offer.id}: got=$got size=$size total=$total")
                zip.delete()
                return "الحزمة المنزّلة ما كتطابقش البصمة"
            }
            val err = installFrom(ctx) { into ->
                zip.inputStream().use { input ->
                    val e = unzip(input, into)
                    if (e != null) throw IllegalStateException(e)
                }
            }
            zip.delete()
            if (err == null) android.util.Log.i("TAFSIRPACK", "installed ${offer.id} ${offer.scope}")
            err
        } catch (e: Throwable) {
            android.util.Log.w("TAFSIRPACK", "install ${offer.id} crashed: ${e.javaClass.simpleName}: ${e.message}")
            runCatching { zip.delete() }
            "تعذر تركيب الحزمة (${e.javaClass.simpleName})"
        }
    }

    fun remove(ctx: Context, id: String) {
        val pack = installed(ctx).firstOrNull { it.id == id }
        if (pack != null) folderOf(ctx, pack).deleteRecursively()
        File(dir(ctx), id).deleteRecursively()
        cache.remove(id)
    }
}
