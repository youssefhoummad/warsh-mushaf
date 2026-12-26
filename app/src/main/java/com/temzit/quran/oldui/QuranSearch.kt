package com.temzit.quran.oldui

// Search over the whole Quran (all 114 surahs, 604 pages).
// The ayah texts are folded once into a search form (no tashkeel, no Quran marks, normalized alef, ya, ta marbuta and
// hamza), the index is built on first use and kept until the loaded text changes. Each folded character remembers where
// it came from, so a match can be shown on the original text with its marks.
//
// The folded text then goes through the same word rules as the query (see canonical), so a word typed in the modern
// spelling finds the rasm as the mushaf writes it (her question, 87086566): الصلاة finds الصلوٰة, الحياة finds الحيوٰة,
// الزكاة finds الزكوٰة, التوراة finds التورىٰة, يا أيها finds يـٰٓأيها, شيئا finds شيـًٔا.
internal object QuranSearch {
    const val MAX_RESULTS = 1000

    class Hit(val ayah: Ayah, val snippet: String, val from: Int, val to: Int)

    // total: how many ayat match (can be more than hits.size when the list is capped at MAX_RESULTS).
    class Outcome(val query: String, val hits: List<Hit>, val total: Int)

    private class Form(val folded: String, val origin: IntArray)

    // Each ayah is kept in two forms: the Quran's dagger alef read as ا, and the dagger alef dropped.
    // A query matches when it matches either form, so both "الرحمن" and "الرحمان" are found.
    private class Entry(val ayah: Ayah, val withAlef: Form, val withoutAlef: Form) {
        // The same forms with the spaces removed, built only when a query has a space in it: the rasm writes
        // «يا أيها» joined as «يـٰٓأيها», so a two-word query has to be able to meet it.
        @Volatile var joinedAlef: Form? = null
        @Volatile var joinedWithoutAlef: Form? = null
    }

    private class Found(val form: Form, val at: Int, val length: Int)

    private var indexSource: List<Ayah>? = null
    private var index: List<Entry> = emptyList()

    // Word endings where the rasm and the modern spelling differ. Applied to the text and to the query alike, so the
    // two spellings end up identical: وه/اه (الصلوة/الصلاة), ياه/اه (التورية/التوراة), واا/ا (الربواا/الربا),
    // يا/ي (علىٰ/على). The rasm also carries two alefs where the modern spelling has one, so اا collapses to ا.
    private val WORD_RULES = listOf("واه" to "اه", "ياه" to "اه", "واا" to "ا", "وه" to "اه", "يا" to "ي")

    // One character in search form, or null when it is dropped (marks, tatweel, bare hamza).
    // last is the previous kept letter: the rasm writes a hamza over nothing in words such as «شيـًٔا», and that hamza
    // belongs on the seat of the letter before it.
    private fun fold(c: Char, daggerAlef: Boolean, last: Char): Char? {
        val code = c.code
        if (code == 0x0670) return if (daggerAlef) 'ا' else null
        if (code == 0x0640 || code == 0x0621 || code == 0x0887 || code == 0x0888 || code == 0x08C9) return null
        if (code == 0x0654 || code == 0x0655) return when (last) {
            'ي' -> 'ي'
            'و' -> 'و'
            else -> null
        }
        if (code in 0x0610..0x061A || code in 0x064B..0x065F || code in 0x06D6..0x06ED || code in 0x08D3..0x08FF) return null
        // Warsh text writes alef with attached vowels as letters U+0870..U+0879 (used for the alef of the article).
        if (code in 0x0870..0x0879) return 'ا'
        val type = Character.getType(c)
        if (type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt() || type == Character.FORMAT.toInt()) return null
        return when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى', 'ی', 'ۍ', 'ۑ', 'ے' -> 'ي'
            'ئ' -> 'ي'
            'ؤ' -> 'و'
            'ة' -> 'ه'
            else -> if (c.isWhitespace()) ' ' else c.lowercaseChar()
        }
    }

    private fun form(text: String, daggerAlef: Boolean): Form {
        val sb = StringBuilder(text.length)
        val origin = IntArray(text.length)
        var n = 0
        var last = ' '
        for (i in text.indices) {
            val f = fold(text[i], daggerAlef, last) ?: continue
            sb.append(f)
            origin[n++] = i
            if (f != ' ') last = f
        }
        return canonical(Form(sb.toString(), origin.copyOf(n)))
    }

    // The word rules above, applied word by word so the origins stay aligned with the text.
    private fun canonical(f: Form): Form {
        val out = StringBuilder(f.folded.length)
        val org = IntArray(f.origin.size)
        var n = 0
        var i = 0
        while (i < f.folded.length) {
            if (f.folded[i] == ' ') {
                out.append(' ')
                org[n++] = f.origin[i]
                i++
                continue
            }
            var j = i
            while (j < f.folded.length && f.folded[j] != ' ') j++
            var word = f.folded.substring(i, j)
            var idx = f.origin.copyOfRange(i, j)
            var changed = true
            while (changed) {
                changed = false
                for ((pat, rep) in WORD_RULES) {
                    if (word.length > pat.length && word.endsWith(pat)) {
                        val keep = word.length - pat.length
                        word = word.substring(0, keep) + rep
                        idx = idx.copyOf(keep + rep.length)
                        changed = true
                        break
                    }
                }
                if (changed) continue
                val at = word.indexOf("اا")
                if (at >= 0) {
                    word = word.substring(0, at + 1) + word.substring(at + 2)
                    idx = IntArray(word.length) { k -> if (k <= at) idx[k] else idx[k + 1] }
                    changed = true
                }
            }
            for (k in word.indices) {
                out.append(word[k])
                org[n++] = idx[k]
            }
            i = j
        }
        return Form(out.toString(), org.copyOf(n))
    }

    // The same form without its spaces, for a query that is more than one word.
    private fun joined(f: Form): Form {
        val sb = StringBuilder(f.folded.length)
        val org = IntArray(f.origin.size)
        var n = 0
        for (k in f.folded.indices) {
            if (f.folded[k] == ' ') continue
            sb.append(f.folded[k])
            org[n++] = f.origin[k]
        }
        var s = sb.toString()
        var idx = org.copyOf(n)
        while (true) {
            val at = s.indexOf("اا")
            if (at < 0) break
            s = s.substring(0, at + 1) + s.substring(at + 2)
            idx = IntArray(s.length) { k -> if (k <= at) idx[k] else idx[k + 1] }
        }
        return Form(s, idx)
    }

    // Builds the index once for the given list; a new list (after a reload) builds it again.
    @Synchronized
    private fun indexOf(source: List<Ayah>): List<Entry> {
        if (indexSource === source) return index
        val built = source.filter { it.text.isNotBlank() }.map { ayah ->
            Entry(ayah, form(ayah.text, true), form(ayah.text, false))
        }
        index = built
        indexSource = source
        return built
    }

    private fun locate(a: Form, b: Form, needleA: String, needleB: String): Found? {
        val i = a.folded.indexOf(needleA)
        if (i >= 0) return Found(a, i, needleA.length)
        if (needleB.isEmpty()) return null
        val j = b.folded.indexOf(needleB)
        return if (j >= 0) Found(b, j, needleB.length) else null
    }

    /**
     * Builds the index over the whole mushaf ahead of the first query, so the first keystroke does not pay for it. Runs on
     * a background thread; calling it twice over the same list costs nothing (indexOf keeps the last one).
     */
    fun warmUp(source: List<Ayah>) { indexOf(source) }

    // Runs on a background thread (the caller uses Dispatchers.Default). An empty list means the text is not loaded yet.
    fun search(source: List<Ayah>, query: String): Outcome {
        val trimmed = query.trim()
        val formA = form(trimmed, true)
        val formB = form(trimmed, false)
        val needleA = formA.folded
        val needleB = formB.folded
        if (needleA.isEmpty() || source.isEmpty()) return Outcome(query, emptyList(), 0)
        // A query of more than one word may have to meet text the rasm wrote joined («يا أيها» / «يـٰٓأيها»).
        val spaced = needleA.contains(' ') || needleB.contains(' ')
        val joinedA = if (spaced) joined(formA).folded else ""
        val joinedB = if (spaced) joined(formB).folded else ""
        val hits = ArrayList<Hit>()
        var total = 0
        for (entry in indexOf(source)) {
            var found = locate(entry.withAlef, entry.withoutAlef, needleA, needleB)
            if (found == null && spaced) {
                val ja = entry.joinedAlef ?: joined(entry.withAlef).also { entry.joinedAlef = it }
                val jb = entry.joinedWithoutAlef ?: joined(entry.withoutAlef).also { entry.joinedWithoutAlef = it }
                found = locate(ja, jb, joinedA, joinedB)
            }
            if (found == null) continue
            total++
            if (hits.size < MAX_RESULTS) hits += hitFor(entry.ayah, found)
        }
        return Outcome(query, hits, total)
    }

    // Snippet of about 50 characters on each side of the match, with the match range inside the snippet.
    private fun hitFor(ayah: Ayah, found: Found): Hit {
        val text = ayah.text
        val origin = found.form.origin
        val start = origin[found.at]
        val end = origin[found.at + found.length - 1] + 1
        val ctxStart = maxOf(0, start - 50)
        val ctxEnd = minOf(text.length, end + 50)
        val prefix = if (ctxStart > 0) "… " else ""
        val suffix = if (ctxEnd < text.length) " …" else ""
        val body = text.substring(ctxStart, ctxEnd)
        val hlStart = prefix.length + (start - ctxStart)
        return Hit(ayah, prefix + body + suffix, hlStart, hlStart + (end - start))
    }
}
