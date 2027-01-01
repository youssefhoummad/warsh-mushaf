package com.temzit.quran

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * حزمة المصحف: الخطوط وملفات الصفحات خارج التطبيق، تثبَّت مرة واحدة في مجلد التطبيق.
 * التثبيت يتحقق من كل ملف (sha256) ومن عدد الخطوط والصفحات قبل أي تبديل،
 * وإلا يبقى ما كان مثبتا كما هو.
 */
object MushafPack {

    const val DIR_NAME = "mushaf_pack"
    const val MANIFEST = "manifest.json"
    private val CONTENT_FILES = listOf("pages.json", "page_meta.json", "hizbs.json", "surahs.json")

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR_NAME)

    fun isInstalled(ctx: Context): Boolean {
        val d = dir(ctx)
        return File(d, MANIFEST).isFile && CONTENT_FILES.all { File(d, it).isFile } && File(d, "fonts").isDirectory
    }

    fun fontFile(ctx: Context, name: String): File = File(File(dir(ctx), "fonts"), name)

    /** يعيد null إذا كانت الحزمة سليمة، أو نص الخطأ. */
    fun verify(d: File): String? {
        val manifestFile = File(d, MANIFEST)
        if (!manifestFile.isFile) return "لا يوجد ملف بيان في الحزمة"
        val manifest = runCatching { JSONObject(manifestFile.readText()) }.getOrNull()
            ?: return "بيان الحزمة غير صالح"
        val pages = manifest.optInt("pages", 0)
        val fontCount = manifest.optInt("fonts", 0)
        if (pages != 604) return "عدد الصفحات في البيان $pages وليس 604"
        if (fontCount != 50) return "عدد الخطوط في البيان $fontCount وليس 50"
        val files = manifest.optJSONObject("files") ?: return "البيان لا يحمل قائمة الملفات"
        val keys = files.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val f = File(d, name)
            if (!f.isFile) return "ملف ناقص في الحزمة: $name"
            val want = files.optString(name)
            val got = sha256(f)
            if (!got.equals(want, ignoreCase = true)) return "ملف تالف في الحزمة: $name"
        }
        val fontsDir = File(d, "fonts")
        val fonts = fontsDir.listFiles { f -> f.isFile && f.name.endsWith(".ttf") } ?: emptyArray()
        if (fonts.size != 50) return "عدد الخطوط في الحزمة ${fonts.size} وليس 50"
        val pagesJson = File(d, "pages.json")
        val parsed = runCatching { JSONObject(pagesJson.readText()).getJSONArray("pages").length() }.getOrNull()
            ?: return "pages.json غير صالح"
        if (parsed != 604) return "pages.json يحوي $parsed صفحة وليس 604"
        return null
    }

    sealed class InstallResult {
        data object Ok : InstallResult()
        data class Failed(val message: String) : InstallResult()
    }

    /**
     * تثبيت من ملف منزّل داخل التطبيق (المقترح 2: زر «تنزيل حزمة المصحف»).
     * نفس المسار بالضبط: فك الضغط، التحقق، ثم التبديل.
     */
    fun installFromZipFile(ctx: Context, file: File): InstallResult {
        val input = runCatching { file.inputStream() }.getOrNull()
            ?: return InstallResult.Failed("تعذر فتح الحزمة المنزلة")
        return input.use { installStream(ctx, it) }
    }

    /** ينسخ الحزمة إلى مجلد مؤقت، يتحقق منها، ثم يبدلها. لا يمس الحزمة القديمة إذا فشل التحقق. */
    fun install(ctx: Context, uri: Uri): InstallResult {
        val input = runCatching { ctx.contentResolver.openInputStream(uri) }.getOrNull()
            ?: return InstallResult.Failed("تعذر فتح الملف المختار")
        return input.use { installStream(ctx, it) }
    }

    private fun installStream(ctx: Context, input: java.io.InputStream): InstallResult {
        val tmp = File(ctx.cacheDir, "pack_tmp")
        tmp.deleteRecursively()
        if (!tmp.mkdirs()) return InstallResult.Failed("تعذر إنشاء مجلد مؤقت")
        try {
            run {
                ZipInputStream(input.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name.removePrefix("./")
                        if (!entry.isDirectory && name.isNotEmpty()) {
                            val target = File(tmp, name)
                            if (!target.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) {
                                return InstallResult.Failed("مسار غير مقبول في الحزمة: $name")
                            }
                            target.parentFile?.mkdirs()
                            target.outputStream().use { out -> zip.copyTo(out) }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            tmp.deleteRecursively()
            return InstallResult.Failed("تعذر قراءة الحزمة: ${e.message ?: "خطأ"}")
        }
        val problem = verify(tmp)
        if (problem != null) {
            tmp.deleteRecursively()
            return InstallResult.Failed(problem)
        }
        val target = dir(ctx)
        val previous = File(ctx.cacheDir, "pack_previous")
        previous.deleteRecursively()
        if (target.exists() && !target.renameTo(previous)) {
            tmp.deleteRecursively()
            return InstallResult.Failed("تعذر تجهيز المكان للحزمة الجديدة")
        }
        if (!tmp.renameTo(target)) {
            previous.renameTo(target)
            tmp.deleteRecursively()
            return InstallResult.Failed("تعذر تثبيت الحزمة")
        }
        previous.deleteRecursively()
        return InstallResult.Ok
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
