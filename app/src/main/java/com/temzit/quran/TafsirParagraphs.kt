package com.temzit.quran

/**
 * ميزة «فقرات التفسير»: معزولة ف ملفها، ما كتمس لا الصفحة لا الخط لا المتن.
 *
 * الحقيقة ديال النص (قيّسناها ف الحزمة tafsir-all-v5، 114 سورة):
 *  - 3513 سطر، ف 106 سور فيهم سطر جديد من اصل الكتاب، و 8 سور بلا حتى سطر جديد:
 *    1، 2، 3، 4، 101، 109، 111، 113 (فيهم الفاتحة و البقرة).
 *  - السطر الوسيط 499 حرف، و 248 سطر كيتعدى 1200 حرف.
 *
 * donc القاعدة، و هي اللي كنطبقو بالضبط:
 *  1. كل سطر جديد ف الأصل كيولي فقرة: كنزيدو سطر فارغ بيناتهم (باش يبانو مفصولين، ماشي لاصقين).
 *  2. السطر اللي كيتعدى MAX حرف كيتقسم ف أقرب نهاية جملة، قبل جملة كتبدا بعلامة خطاب
 *     (أما، وبعد، ثانيا، قال، تنبيه، ...) ولا ملي يوصل الحد.
 *  3. ما كنقطعوش ف وسط آية مقتبسة (﴿ ... ﴾).
 */
internal object TafsirParagraphs {

    /** الحد الأقصى لطول الفقرة بالحروف. */
    const val MAX = 1200

    /** بدايات الجمل اللي كتدل على فقرة جديدة داخل سطر طويل. */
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
     * مواضع الإدراج: كل موضع فيه كنزيدو حرف سطر جديد.
     * سطر جديد موجود من قبل ← كنزيدو واحد آخر (سطر فارغ).
     * بداية جملة داخل سطر طويل ← كنزيدو جوج (فاصل فقرة كامل).
     */
    private fun insertions(text: String, protected: List<IntArray>): List<IntArray> {
        val out = ArrayList<IntArray>()
        val n = text.length
        // 1) الأسطر الموجودة.
        for (i in 0 until n) {
            if (text[i] != '\n') continue
            var j = i + 1
            while (j < n && (text[j] == '\n' || text[j] == ' ' || text[j] == '\t')) j++
            // إلا كان سطر فارغ من قبل، ما كنزيدوش حاجة.
            var k = i + 1
            var alreadyBlank = false
            while (k < n && text[k] == '\n') { alreadyBlank = true; k++ }
            if (!alreadyBlank && k < n) out.add(intArrayOf(k, 1))
            i.let { }
        }
        // 2) الأسطر الطويلة: نفس قاعدة العلامات و الحد.
        var lineStart = 0
        var i = 0
        while (i <= n) {
            val lineEnd = if (i == n) n else if (text[i] == '\n') i else -1
            if (lineEnd >= 0) {
                if (lineEnd - lineStart > MAX) {
                    var paraStart = lineStart
                    var p = lineStart
                    while (p < lineEnd) {
                        val c = text[p]
                        if (c == '.' || c == '؟' || c == '!') {
                            var j = p + 1
                            while (j < lineEnd && text[j].isWhitespace()) j++
                            if (j < lineEnd) {
                                val insideVerse = protected.any { j > it[0] && j < it[1] }
                                if (!insideVerse && (startsWithMarker(text, j) || j - paraStart > MAX)) {
                                    out.add(intArrayOf(j, 2))
                                    paraStart = j
                                }
                            }
                            p = j
                        } else {
                            p++
                        }
                    }
                }
                lineStart = lineEnd + 1
            }
            i++
        }
        out.sortBy { it[0] }
        return out
    }

    /**
     * النص مع الفقرات، و خريطة من كل موضع ف النص الأصلي لموضعو ف النص الجديد
     * (باش تبقى أقواس الآيات و موضع التمرير ف بلاصتهم).
     */
    fun insert(text: String, protected: List<IntArray> = emptyList()): Pair<String, IntArray> {
        val ins = insertions(text, protected)
        val map = IntArray(text.length + 1)
        if (ins.isEmpty()) {
            for (k in map.indices) map[k] = k
            return text to map
        }
        val sb = StringBuilder(text.length + ins.size * 2)
        var added = 0
        var b = 0
        for (k in 0..text.length) {
            while (b < ins.size && ins[b][0] == k) {
                val cnt = ins[b][1]
                for (t in 0 until cnt) sb.append('\n')
                added += cnt
                b++
            }
            map[k] = k + added
            if (k < text.length) sb.append(text[k])
        }
        return sb.toString() to map
    }
}
