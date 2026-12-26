package com.temzit.quran

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.InputStream

/**
 * الشرحان المحليان، كما في التطبيق السابق، من نفس الملفين:
 *
 *  - شرح الغريب: تفسير كل كلمة من كلمات الآية (word-glosses.json، من كتابَي «السراج» للخضيري و«التبيان» لابن الهائم).
 *  - موضوعات السورة ومقاصدها ونبذة عنها (surah-info.json).
 *
 * الملفان داخل التطبيق، فما كاين حتى اتصال. كلمة بلا شرح كترجع null، و النافذة كتقولها بصراحة بدل ما تخمّن.
 * الكلمات مُرقّمة داخل الآية (الأولى 1)، و هو نفس ترقيم الملف.
 */
internal object LocalExtras {

    class SurahInfo(val type: String, val intro: String, val topics: String, val purposes: String) {
        val isEmpty: Boolean get() = type.isEmpty() && intro.isEmpty() && topics.isEmpty() && purposes.isEmpty()
    }

    // النصوص مشتركة، و لكل آية خريطة: رقم الكلمة -> رقم نصها.
    private var supplied: Pair<List<String>, Map<String, Map<Int, Int>>>? = null
    private var suppliedTried = false

    @Synchronized
    private fun suppliedTable(context: Context): Pair<List<String>, Map<String, Map<Int, Int>>>? {
        supplied?.let { return it }
        if (suppliedTried) return supplied
        suppliedTried = true
        supplied = runCatching {
            val root = JSONObject(String(context.assets.open("word-glosses.json").use { it.readBytes() }, Charsets.UTF_8))
            val texts = root.getJSONArray("m")
            val list = ArrayList<String>(texts.length())
            for (i in 0 until texts.length()) list.add(texts.getString(i))
            val groups = root.getJSONObject("g")
            val map = HashMap<String, Map<Int, Int>>(groups.length())
            for (key in groups.keys()) {
                val words = groups.getJSONObject(key)
                val slots = HashMap<Int, Int>(words.length())
                for (w in words.keys()) slots[w.toInt()] = words.getInt(w)
                map[key] = slots
            }
            list to map
        }.getOrNull()
        return supplied
    }

    /** شرح كلمة واحدة من آية. [wordNumber] يبدأ من 1، كما في الملف. */
    fun gloss(context: Context, surah: Int, ayah: Int, wordNumber: Int): String? {
        val (texts, groups) = suppliedTable(context) ?: return null
        val idx = groups["$surah:$ayah"]?.get(wordNumber) ?: return null
        return texts.getOrNull(idx)?.takeIf { it.isNotBlank() }
    }

    private var surahRoot: JSONObject? = null
    private var surahTried = false

    private fun surahs(context: Context): JSONObject? {
        if (surahTried) return surahRoot
        surahTried = true
        surahRoot = runCatching {
            // سمية .json عادية: البناء كيحيد .gz من اسم الملف فـ APK.
            val raw = BufferedInputStream(context.assets.open("surah-info.json"))
            val stream: InputStream = raw
            JSONObject(stream.bufferedReader().use { it.readText() })
        }.getOrNull()
        return surahRoot
    }

    fun surah(context: Context, surah: Int): SurahInfo? {
        val item = surahs(context)?.optJSONObject(surah.toString()) ?: return null
        return SurahInfo(
            type = item.optString("t").trim(),
            intro = item.optString("i").trim(),
            topics = item.optString("o").trim(),
            purposes = item.optString("p").trim(),
        )
    }
}

/**
 * رقم الكلمة داخل الآية (من 1) عند موضع حرف في نصها. الفراغ كيرجع الكلمة اللي قبله.
 * هو نفس ترقيم ملف الشرح، فالكلمة الملموسة و مفتاحها كيتلاقاو بلا تخمين.
 */
internal fun wordNumberAt(text: String, offset: Int): Int {
    if (text.isEmpty()) return 1
    val o = offset.coerceIn(0, text.length - 1)
    var count = 0
    var inWord = false
    for (i in text.indices) {
        val ws = text[i].isWhitespace()
        if (!ws && !inWord) { count++; inWord = true }
        if (ws) inWord = false
        if (i == o) break
    }
    return count.coerceAtLeast(1)
}

/** الكلمة نفسها عند ذلك الموضع، لتُعرض في عنوان النافذة. */
internal fun wordAt(text: String, offset: Int): String {
    if (text.isEmpty()) return ""
    val o = offset.coerceIn(0, text.length - 1)
    var start = o
    var end = o
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    while (end < text.length && !text[end].isWhitespace()) end++
    return text.substring(start, end).trim()
}
