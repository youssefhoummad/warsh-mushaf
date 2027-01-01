package com.temzit.quran

/**
 * ميزة «فقرات التفسير»: معزولة ف ملفها، ما كتمس لا الصفحة لا الخط لا المتن.
 *
 * علاش: النص اللي كيجي من الكتاب (المكي الناصري، quranpedia 471) كيوصل بلا أي سطر جديد:
 * 114 سورة، كل سورة نص واحد متواصل (2,466,049 حرف ف المجموع)، و الفاصل الوحيد اللي ف الكتاب
 * هو خطوط «ـــــ» و عندهم 45 ف كامل الكتاب. donc الفقرات ما كايناش ف الملف، خاصنا نقرروهوم
 * من النص نفسو بقاعدة ثابتة:
 *
 *  1. كنبداو فقرة جديدة قبل كل جملة كتبدا بعلامة خطاب (أما، وبعد، ثانيا، قال، تنبيه، ...).
 *  2. و ما كنخليوش الفقرة تفوت MAX حرف: ملي توصل، كنقطعو ف أقرب نهاية جملة.
 *
 * النتيجة ف الكتاب كامل: 3052 فقرة، الوسيط 857 حرف، أطول فقرة 3880 (جملة وحدها أطول من الحد،
 * ما كتقطعش حيت التقطيع ف وسط الجملة كيخسر المعنى).
 */
internal object TafsirParagraphs {

    /** الحد الأقصى لطول الفقرة بالحروف. */
    const val MAX = 1200

    /** بدايات الجمل اللي كتدل على فقرة جديدة. */
    private val MARKERS = arrayOf(
        "أما ", "وأما ", "وبعد", "أولا ", "ثانيا ", "ثالثا ", "رابعا ", "ثم إن",
        "تنبيه", "فائدة", "ومما ", "وفي الحديث", "قلت ", "وقوله", "قال ", "هذا ",
        "خلاصة", "الحلقة", "حصة",
    )

    private fun startsWithMarker(text: String, at: Int): Boolean {
        for (m in MARKERS) if (text.startsWith(m, at)) return true
        return false
    }

    /**
     * مواضع بداية الفقرات ف النص (بلا 0).
     * protected: مداخل [بداية، نهاية] ديال الآيات المقتبسة: ما كنقطعوش ف وسط آية.
     */
    fun breaks(text: String, protected: List<IntArray> = emptyList()): IntArray {
        val out = ArrayList<Int>()
        val n = text.length
        var paraStart = 0
        var i = 0
        while (i < n) {
            val c = text[i]
            if (c == '.' || c == '؟' || c == '!') {
                var j = i + 1
                while (j < n && text[j].isWhitespace()) j++
                if (j < n) {
                    val insideVerse = protected.any { j > it[0] && j < it[1] }
                    if (!insideVerse && (startsWithMarker(text, j) || j - paraStart > MAX)) {
                        out.add(j)
                        paraStart = j
                    }
                }
                i = j
            } else {
                i++
            }
        }
        return out.toIntArray()
    }

    /**
     * النص مع سطر فارغ بين الفقرات، و خريطة من كل موضع ف النص الأصلي لموضعو ف النص الجديد
     * (باش تبقى أقواس الآيات و موضع التمرير ف بلاصتهم).
     */
    fun insert(text: String, protected: List<IntArray> = emptyList()): Pair<String, IntArray> {
        val br = breaks(text, protected)
        val map = IntArray(text.length + 1)
        if (br.isEmpty()) {
            for (k in map.indices) map[k] = k
            return text to map
        }
        val sb = StringBuilder(text.length + br.size * 2)
        var cursor = 0
        var added = 0
        var b = 0
        for (k in 0..text.length) {
            if (b < br.size && br[b] == k) {
                sb.append("\n\n")
                added += 2
                b++
            }
            map[k] = k + added
            if (k < text.length) {
                sb.append(text[k])
                cursor = k + 1
            }
        }
        return sb.toString() to map
    }
}
