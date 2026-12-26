package com.temzit.quran

import android.content.Context
import org.json.JSONArray

/**
 * خريطة الآية إلى موضعها في الصفحة: أي سطر، و أي glyph داخل السطر.
 *
 * الحزمة ما فيها شي خريطة آية←سطر: pages.json فيه غير الأسطر، و quran_text.json فيه الآيات مع رقم الصفحة.
 * هاد الخريطة مبنية من مصدر عام ديال نفس الرواية و نفس الترقيم (quran-ws/quran-text، mushaf warsh): مواقع
 * الكلمات، بدايات الأسطر، بدايات الصفحات و بدايات الآيات. و تحققت مع الحزمة ديالنا: 6214 آية كلها بنفس
 * السورة و نفس الصفحة، و عدد الأسطر في كل صفحة من 604 كيطابق الحزمة (سطر البسملة 'b' كيتعامل معاه وحدو).
 *
 * التنسيق: 5 أعداد لكل آية بالترتيب: الصفحة، السطر الأول، الـ glyph الأول، السطر الأخير، الـ glyph الأخير.
 * ما كاينة هنا لا حركة لا تغيير في الرسم: غير مواضع.
 */
internal object AyahLines {

    private var map: Map<Long, IntArray>? = null

    // المفتاح: السورة و رقم الآية، و القيمة: الصفحة، سطر أول، glyph أول، سطر آخر، glyph آخر.
    // المفتاح كيتحسب من السورة و الآية مباشرة، بلا عد تراكمي: عدد الآيات فـ surahs.json ديال الحزمة
    // ما كيطابقش النص (البقرة 285 فيه و 286 فالنص)، فالعد التراكمي كيغلط.
    private fun load(ctx: Context): Map<Long, IntArray>? {
        map?.let { return it }
        // الملف كيتصيفط بسمية .json عادية: البناء كيحيد .gz و كيدخلو فـ APK بلاها، و الحل بسمية .gz
        // كان كيرجع null بلا ما يبان شي خطأ.
        val data = runCatching {
            ctx.assets.open("ayah-lines.json").use { it.bufferedReader().readText() }
        }.getOrNull() ?: return null
        val arr = JSONArray(data)
        val out = HashMap<Long, IntArray>(arr.length() * 2)
        for (i in 0 until arr.length()) {
            val e = arr.getJSONArray(i)
            val key = (e.getInt(0).toLong() shl 32) or e.getInt(1).toLong()
            out[key] = intArrayOf(e.getInt(2), e.getInt(3), e.getInt(4), e.getInt(5), e.getInt(6))
        }
        map = out
        return out
    }

    /** (الصفحة، السطر الأول، الـ glyph الأول، السطر الأخير، الـ glyph الأخير) أو null. */
    fun forAyah(ctx: Context, surah: Int, ayah: Int): IntArray? {
        val m = load(ctx) ?: return null
        return m[(surah.toLong() shl 32) or ayah.toLong()]
    }
}
