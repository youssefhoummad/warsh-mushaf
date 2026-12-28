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
 * حزمة التفسير المحلية: تفسير السور من النبأ (78) إلى الناس (114)، سورة سورة، من كتاب
 * «التيسير في أحاديث التفسير» لمحمد المكي الناصري.
 *
 * الحزمة كتجي من إصدار GitHub، كتتنزّل من داخل التطبيق (بلا منتقي الملفات)، و كتتحقق من
 * sha256 قبل ما تتركب. ف التخزين كتعيش ف files/tafsir_pack وحدها، ما كتلمسش حزمة المصحف،
 * و النص ما كيدخلش للتطبيق: الـAPK كيبقى بحالو.
 *
 * المانيفست: {"kind":"tafsir","version":1,"scope":"78-114","surahs":37,"files":{"tafsir.json":sha256}}
 */
internal object TafsirPack {

    const val DIR_NAME = "tafsir_pack"
    const val MANIFEST = "manifest.json"
    const val DATA = "tafsir.json"

    /** إصدار الحزمة اللي كيتنزّل من داخل التطبيق. */
    const val ZIP_URL =
        "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz30-v1/tafsir-juz30-v1.zip"

    /** بصمة الملف اللي كيتنزّل: إلا تبدل ف الشبكة ما كيتركبش. */
    const val ZIP_SHA256 = "f592b377df3a072e2099df9c95fde8f38f77259aee5d7ad8240f03d4c631518f"

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR_NAME)

    fun isInstalled(ctx: Context): Boolean =
        File(dir(ctx), MANIFEST).isFile && File(dir(ctx), DATA).isFile

    fun meta(ctx: Context): JSONObject? =
        runCatching { JSONObject(File(dir(ctx), MANIFEST).readText()) }.getOrNull()

    fun version(ctx: Context): Int = meta(ctx)?.optInt("version", 0) ?: 0
    fun scope(ctx: Context): String = meta(ctx)?.optString("scope", "") ?: ""
    fun surahCount(ctx: Context): Int = meta(ctx)?.optInt("surahs", 0) ?: 0

    /** نص سورة من الحزمة، ولا null إلا ما كانتش السورة ف الحزمة (أو الحزمة ما مثبتاش). */
    fun text(ctx: Context, surah: Int): String? {
        if (!isInstalled(ctx)) return null
        return runCatching {
            val root = JSONObject(File(dir(ctx), DATA).readText())
            root.getJSONObject("surahs").optJSONObject(surah.toString())
                ?.optString("text", "")?.takeIf { it.isNotBlank() }
        }.getOrNull()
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

    /** كيتحقق من ملف zip كامل قبل ما يتحل: نفس البصمة اللي ف التطبيق. */
    fun verifyZip(zip: File): String? {
        val got = sha256(zip)
        return if (got.equals(ZIP_SHA256, ignoreCase = true)) null else "بصمة الحزمة ما كتطابقش ($got)"
    }

    /** كيحل zip ف مجلد مؤقت، كيتحقق منو، و كيبدل الحزمة القديمة غير إلا كانت سليمة. */
    private fun installFrom(ctx: Context, open: (File) -> Unit): String? {
        val tmp = File(ctx.cacheDir, "tafsir_tmp")
        tmp.deleteRecursively()
        if (!tmp.mkdirs()) return "تعذر إنشاء مجلد مؤقت"
        try {
            open(tmp)
            val err = verify(tmp)
            if (err != null) return err
            val target = dir(ctx)
            val old = File(ctx.cacheDir, "tafsir_old")
            old.deleteRecursively()
            if (target.exists() && !target.renameTo(old)) return "تعذر تبديل الحزمة القديمة"
            if (!tmp.renameTo(target)) {
                old.renameTo(target)
                return "تعذر تثبيت الحزمة"
            }
            old.deleteRecursively()
            return null
        } finally {
            tmp.deleteRecursively()
        }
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

    /** تركيب من ملف اختاره المستخدم (مسار احتياطي؛ الطريق العادي هو التنزيل من داخل التطبيق). */
    fun install(ctx: Context, uri: Uri): String? = installFrom(ctx) { into ->
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            val err = unzip(input, into)
            if (err != null) throw IllegalStateException(err)
        } ?: throw IllegalStateException("تعذر قراءة الملف")
    }

    /** التنزيل من إصدار GitHub ثم التركيب. كيتنادى من خيط الخلفية. */
    fun downloadAndInstall(ctx: Context): String? {
        val zip = File(ctx.cacheDir, "tafsir_pack.zip")
        zip.delete()
        val c = URL(ZIP_URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "WarshMushaf")
            val code = c.responseCode
            if (code !in 200..299) return "تعذر تنزيل الحزمة (HTTP $code)"
            c.inputStream.use { input -> zip.outputStream().use { out -> input.copyTo(out) } }
        } catch (e: Exception) {
            android.util.Log.w("TAFSIRPACK", "download failed: ${e.javaClass.simpleName}: ${e.message}")
            return "تعذر تنزيل الحزمة. تحقق من اتصالك بالإنترنت."
        } finally {
            c.disconnect()
        }
        val zipErr = verifyZip(zip)
        if (zipErr != null) {
            android.util.Log.w("TAFSIRPACK", "zip check failed: $zipErr")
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
        if (err == null) android.util.Log.i("TAFSIRPACK", "installed v${version(ctx)} ${scope(ctx)}")
        return err
    }

    /** حذف الحزمة (يرجع التطبيق للشبكة). */
    fun remove(ctx: Context) {
        dir(ctx).deleteRecursively()
    }
}
