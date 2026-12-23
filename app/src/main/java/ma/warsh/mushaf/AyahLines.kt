package ma.warsh.mushaf

import android.content.Context
import org.json.JSONArray
import java.util.zip.GZIPInputStream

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

    private var flat: IntArray? = null
    private var offsets: IntArray? = null

    private fun load(ctx: Context): IntArray? {
        flat?.let { return it }
        val data = runCatching {
            ctx.assets.open("ayah-lines.json.gz").use { GZIPInputStream(it).bufferedReader().readText() }
        }.getOrNull() ?: return null
        val arr = JSONArray(data)
        val out = IntArray(arr.length() * 5)
        for (i in 0 until arr.length()) {
            val e = arr.getJSONArray(i)
            for (j in 0 until 5) out[i * 5 + j] = e.getInt(j)
        }
        flat = out
        return out
    }

    private fun surahOffsets(ctx: Context): IntArray {
        offsets?.let { return it }
        val surahs = MushafRepository.loadSurahs(ctx)
        val out = IntArray(surahs.size + 1)
        var acc = 0
        surahs.forEachIndexed { i, s ->
            out[i] = acc
            acc += s.ayahs
        }
        out[surahs.size] = acc
        return out.also { offsets = it }
    }

    /** (الصفحة، السطر الأول، الـ glyph الأول، السطر الأخير، الـ glyph الأخير) أو null. */
    fun forAyah(ctx: Context, surah: Int, ayah: Int): IntArray? {
        val flat = load(ctx) ?: return null
        val off = surahOffsets(ctx)
        if (surah < 1 || surah > off.size - 1 || ayah < 1) return null
        if (ayah > off[surah] - off[surah - 1]) return null
        val idx = off[surah - 1] + (ayah - 1)
        if (idx * 5 + 4 >= flat.size) return null
        return intArrayOf(flat[idx * 5], flat[idx * 5 + 1], flat[idx * 5 + 2], flat[idx * 5 + 3], flat[idx * 5 + 4])
    }
}
