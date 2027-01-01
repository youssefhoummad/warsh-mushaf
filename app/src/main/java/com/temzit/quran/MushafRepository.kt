package com.temzit.quran

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import org.json.JSONObject

data class PageData(val number: Int, val lines: List<String>, val centeredLineIndices: Set<Int> = emptySet())

data class SurahInfo(val number: Int, val name: String, val page: Int, val ayahs: Int)
data class HizbInfo(val number: Int, val surah: Int, val surahName: String, val ayah: Int, val page: Int)
data class PageMeta(val page: Int, val hizb: Int, val surah: Int, val surahName: String, val preview: String)

object MushafRepository {

    private val tfCache = object : LruCache<Int, Typeface>(8) {}

    private fun readPack(ctx: Context, name: String): String =
        java.io.File(MushafPack.dir(ctx), name).readText(Charsets.UTF_8)

    fun loadPages(ctx: Context): List<PageData> {
        val txt = readPack(ctx, "pages.json")
        val arr = JSONObject(txt).getJSONArray("pages")
        val out = ArrayList<PageData>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val la = o.getJSONArray("l")
            val lines = ArrayList<String>(la.length())
            for (j in 0 until la.length()) lines.add(la.getString(j))
            out.add(PageData(o.getInt("p"), lines))
        }
        val centered = out.map { mutableSetOf<Int>() }
        for (pageIndex in out.indices) {
            val pageLines = out[pageIndex].lines
            for (lineIndex in pageLines.indices) {
                // آخر سطر ف سورة كيتوسط دايما: السطر اللي قبل البسملة، و اللي قبل عنوان السورة
                // (سورة التوبة ما عندهاش بسملة، فالعنوان هو اللي كيبدا السورة).
                if (pageLines[lineIndex].startsWith(MushafPageView.TITLE_MARK) && lineIndex > 0) {
                    centered[pageIndex].add(lineIndex - 1)
                }
                if (pageLines[lineIndex] == MushafPageView.BASMALA && lineIndex > 0) {
                    // السطر اللي قبل البسملة كيتوسط؛ إلا كان سطر عنوان سورة، فالسطر اللي قبلو هو اللي كيتوسط.
                    var before = lineIndex - 1
                    if (pageLines[before].startsWith(MushafPageView.TITLE_MARK) && before > 0) before -= 1
                    centered[pageIndex].add(before)
                }
            }
            // آخر سطر ف الصفحة كيتوسط إلا كانت الصفحة اللي من بعدها كتبدا ببسملة و لا بعنوان سورة:
            // ف الحالتين هاد السطر هو آخر سطر ف السورة، و ف المصحف المطبوع كيتوسط.
            if (pageIndex > 0) {
                val firstNext = out[pageIndex].lines.firstOrNull { it.isNotBlank() }
                if (firstNext == MushafPageView.BASMALA || firstNext?.startsWith(MushafPageView.TITLE_MARK) == true) {
                    centered[pageIndex - 1].add(out[pageIndex - 1].lines.lastIndex)
                }
            }
        }
        if (out.isNotEmpty()) {
            centered[out.lastIndex].add(out.last().lines.lastIndex)
            // 1.39: آخر سطرين من سورة الناس ف الصفحة الأخيرة ما كيتمدوش أفقيا (كان غير الأخير)،
            // كيبقاو بعرض كلماتهم ف الوسط كيما السطر الأخير.
            val lastPage = out.last()
            if (lastPage.lines.size >= 2 && lastPage.lines[lastPage.lines.lastIndex - 1] != MushafPageView.BASMALA) {
                centered[out.lastIndex].add(lastPage.lines.lastIndex - 1)
            }
        }
        return out.mapIndexed { index, page -> page.copy(centeredLineIndices = centered[index]) }
    }

    fun loadSurahs(ctx: Context): List<SurahInfo> {
        val txt = readPack(ctx, "surahs.json")
        val arr = JSONObject(txt).getJSONArray("surahs")
        val out = ArrayList<SurahInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(SurahInfo(o.getInt("n"), o.getString("name"), o.getInt("page"), o.getInt("ayahs")))
        }
        return out
    }

    fun loadHizbs(ctx: Context): List<HizbInfo> {
        val txt = readPack(ctx, "hizbs.json")
        val arr = JSONObject(txt).getJSONArray("hizbs")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HizbInfo(o.getInt("n"), o.getInt("s"), o.getString("name"), o.getInt("a"), o.getInt("p"))
        }
    }

    fun loadPageMeta(ctx: Context): List<PageMeta> {
        val txt = readPack(ctx, "page_meta.json")
        val arr = JSONObject(txt).getJSONArray("pages")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PageMeta(o.getInt("p"), o.getInt("h"), o.getInt("s"), o.getString("name"), o.optString("preview"))
        }
    }

    /**
     * خطوط المصحف تأتي 50 خطا مشتركا (QCF4_Warsh_01_W .. QCF4_Warsh_50_W) وليس خطا لكل صفحة:
     * كل خط يحمل رموز صفحات متتالية تبدأ من U+F100. لذلك نستخرج مجموعة كل صفحة من
     * pages.json نفسها ونربطها بملف الخط المطابق. لا تغيير في الرسم ولا في قياس الخط.
     */
    @Volatile
    private var pageToFont: IntArray? = null

    private fun buildFontMap(ctx: Context): IntArray {
        val pages = loadPages(ctx)
        val out = IntArray(pages.size)
        var group = 0
        var prevMax = -1
        pages.forEachIndexed { i, pd ->
            var mn = Int.MAX_VALUE
            var mx = -1
            for (ln in pd.lines) {
                for (ch in ln) {
                    val o = ch.code
                    if (o in 0xE000..0xFFFF) {
                        if (o < mn) mn = o
                        if (o > mx) mx = o
                    }
                }
            }
            if (mx >= 0) {
                if (mn <= prevMax) group++
                prevMax = mx
            }
            out[i] = group
        }
        return out
    }

    fun fontFileName(ctx: Context, page: Int): String {
        val map = pageToFont ?: buildFontMap(ctx).also { pageToFont = it }
        val index = (map.getOrElse(page - 1) { 0 }) + 1
        return String.format(java.util.Locale.US, "QCF4_Warsh_%02d_W.ttf", index)
    }

    fun pageTypeface(ctx: Context, page: Int): Typeface {
        tfCache.get(page)?.let { return it }
        val tf = Typeface.createFromFile(MushafPack.fontFile(ctx, fontFileName(ctx, page)))
        tfCache.put(page, tf)
        return tf
    }

    /** البسملة موجودة داخل خط الصفحة نفسه عند الرمز U+F8DD (كاملة)، فلا حاجة لملف bsml.ttf. */
    fun basmalaTypeface(ctx: Context, page: Int): Typeface = pageTypeface(ctx, page)

    /** نص القرآن الكامل (للبحث): quran_text.json من الحزمة v2، بنفس ترتيب التطبيق السابق. */
    fun hasText(ctx: Context): Boolean = java.io.File(MushafPack.dir(ctx), "quran_text.json").isFile

    private var ayahTexts: Map<Long, String>? = null
    private var pageFirstAyah: Map<Int, Int>? = null

    /** رقم أول آية ف صفحة (الترتيب ديال النص هو ترتيب المصحف). */
    fun firstAyahOfPage(ctx: Context, page: Int): Int {
        val idx = pageFirstAyah ?: LinkedHashMap<Int, Int>().also { m ->
            // آية 0 هي البسملة ف أول الفاتحة، ماشي آية: ما كتتحسبش.
            for (a in loadAyahs(ctx)) if (a.number > 0 && !m.containsKey(a.page)) m[a.page] = a.number
            pageFirstAyah = m
        }
        return idx[page] ?: 0
    }

    /** نص آية واحدة من غير ما نعاودو نقراو الملف كامل ف كل مرة (كيتبنى مرة ف الخلفية). */
    fun ayahText(ctx: Context, surah: Int, ayah: Int): String {
        val idx = ayahTexts ?: loadAyahs(ctx).associate {
            ((it.surah.toLong() shl 32) or it.number.toLong()) to it.text
        }.also { ayahTexts = it }
        return idx[(surah.toLong() shl 32) or ayah.toLong()].orEmpty()
    }

    fun loadAyahs(ctx: Context): List<com.temzit.quran.oldui.Ayah> {
        val f = java.io.File(MushafPack.dir(ctx), "quran_text.json")
        if (!f.isFile) return emptyList()
        val root = JSONObject(f.readText(Charsets.UTF_8))
        val surahs = root.getJSONArray("surahs")
        val out = ArrayList<com.temzit.quran.oldui.Ayah>(6300)
        for (i in 0 until surahs.length()) {
            val s = surahs.getJSONObject(i)
            val number = s.getInt("number")
            val name = s.getString("name_ar")
            val ayat = s.getJSONArray("ayahs")
            for (j in 0 until ayat.length()) {
                val a = ayat.getJSONObject(j)
                out.add(com.temzit.quran.oldui.Ayah(number, name, a.getInt("ayah"), a.getString("text"), a.getInt("page"), a.getInt("hizb")))
            }
        }
        return out
    }
}
