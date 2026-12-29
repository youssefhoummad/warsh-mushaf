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
            id = "juz29",
            title = "تفسير جزء 29 (الملك - المرسلات)",
            scope = "67-77",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz29-v2/tafsir-juz29-v2.zip",
            zipSha256 = "4dc83a8d06147e2e9697e46c3bad02fac385d508bf7635872547e864a7cf55bc",
        ),
        Offer(
            id = "juz30",
            title = "تفسير قصار السور (النبأ - الناس)",
            scope = "78-114",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz30-v1/tafsir-juz30-v1.zip",
            zipSha256 = "f592b377df3a072e2099df9c95fde8f38f77259aee5d7ad8240f03d4c631518f",
        ),
    )

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR_NAME)

    /** الحزم المثبتة، مرتبة بالمدى. */
    fun installed(ctx: Context): List<InstalledTafsirPack> {
        migrate(ctx)
        val root = dir(ctx)
        val out = ArrayList<InstalledTafsirPack>()
        root.listFiles { f -> f.isDirectory }?.forEach { d ->
            if (!File(d, MANIFEST).isFile || !File(d, DATA).isFile) return@forEach
            val m = runCatching { JSONObject(File(d, MANIFEST).readText()) }.getOrNull() ?: return@forEach
            if (m.optString("kind", "") != "tafsir") return@forEach
            out.add(
                InstalledTafsirPack(
                    id = d.name,
                    scope = m.optString("scope", ""),
                    version = m.optInt("version", 0),
                    surahs = m.optInt("surahs", 0),
                )
            )
        }
        return out.sortedBy { it.scope }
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
            JSONObject(File(File(dir(ctx), pack.id), DATA).readText())
        }.getOrNull()?.also { cache[pack.id] = it } ?: return null
        return runCatching {
            root.getJSONObject("surahs").optJSONObject(surah.toString())
                ?.optString("text", "")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /** الحزمة القديمة (مجلد واحد) كتنقل لمجلد الحزم باسم مداها. */
    private fun migrate(ctx: Context) {
        val old = File(ctx.filesDir, OLD_DIR_NAME)
        if (!old.isDirectory) return
        val m = runCatching { JSONObject(File(old, MANIFEST).readText()) }.getOrNull()
        val id = m?.optString("id", "")?.takeIf { it.isNotBlank() }
            ?: m?.optString("scope", "")?.takeIf { it.isNotBlank() }
            ?: return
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
            val id = m?.optString("id", "")?.takeIf { it.isNotBlank() }
                ?: m?.optString("scope", "")?.takeIf { it.isNotBlank() }
                ?: return "الحزمة بلا معرّف"
            val root = dir(ctx)
            root.mkdirs()
            val target = File(root, id)
            val old = File(ctx.cacheDir, "tafsir_old")
            old.deleteRecursively()
            if (target.exists() && !target.renameTo(old)) return "تعذر تبديل الحزمة القديمة"
            if (!tmp.renameTo(target)) {
                old.renameTo(target)
                return "تعذر تثبيت الحزمة"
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

    /** تنزيل حزمة من إصدار GitHub ثم تركيبها. كيتنادى من خيط الخلفية. */
    fun downloadAndInstall(ctx: Context, offer: Offer): String? {
        val zip = File(ctx.cacheDir, "tafsir_${offer.id}.zip")
        zip.delete()
        val c = URL(offer.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "WarshMushaf")
            val code = c.responseCode
            if (code !in 200..299) return "تعذر تنزيل الحزمة (HTTP $code)"
            c.inputStream.use { input -> zip.outputStream().use { out -> input.copyTo(out) } }
        } catch (e: Exception) {
            android.util.Log.w("TAFSIRPACK", "download ${offer.id} failed: ${e.javaClass.simpleName}: ${e.message}")
            return "تعذر تنزيل الحزمة. تحقق من اتصالك بالإنترنت."
        } finally {
            c.disconnect()
        }
        val got = sha256(zip)
        if (!got.equals(offer.zipSha256, ignoreCase = true)) {
            android.util.Log.w("TAFSIRPACK", "zip check failed for ${offer.id}: $got")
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
        return err
    }

    fun remove(ctx: Context, id: String) {
        File(dir(ctx), id).deleteRecursively()
        cache.remove(id)
    }
}
