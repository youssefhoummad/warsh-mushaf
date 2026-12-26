package com.temzit.quran.oldui

import java.text.Normalizer

// The window limits alignment so one uncertain recognizer result cannot jump arbitrarily far in the mushaf.
internal const val ALIGN_LOOKAHEAD = 8
internal const val WRONG_AYAH_MIN_WORDS = 4
internal const val WRONG_AYAH_SCORE_MARGIN = 2

// Off-script: at least this many words were spoken and fewer than a quarter of them match the text ahead,
// so the reciter is reading something else (another ayah, possibly on another page).
internal const val OFFSCRIPT_MIN_WORDS = 4

// Start-point seek: how many of the first spoken words probe for the best position, and the minimum score
// (exact word = 2, close word = 1) a position needs before the review may jump to it. One word alone never seeks.
internal const val START_PROBE_WORDS = 5
internal const val START_MIN_SCORE = 3

// One word of an ayah as it appears in the text: its position in the ayah text, and its normalized form for matching.
internal data class WordSpan(val ayah: Ayah, val index: Int, val start: Int, val end: Int, val norm: String)

private val WORD_RUN = Regex("[\\p{L}\\p{M}]+")

internal fun wordSpans(ayah: Ayah): List<WordSpan> {
    val out = ArrayList<WordSpan>()
    for (run in WORD_RUN.findAll(ayah.text)) {
        val norm = wordsOf(run.value).firstOrNull() ?: continue
        out += WordSpan(ayah, out.size, run.range.first, run.range.last + 1, norm)
    }
    return out
}

internal fun pageWordSpans(page: List<Ayah>): List<WordSpan> = page.flatMap { wordSpans(it) }

internal fun reviewWords(page: List<Ayah>, start: Int): List<WordSpan> =
    page.drop(start).filter { it.number > 0 }.flatMap { wordSpans(it) }

internal enum class WordMatch { Exact, Close, None }
internal enum class WordMark { Correct, Unsure, Wrong }
internal enum class GapWrong { Never, WhenIgnored, Always }

internal data class MatchThresholds(
    val minLength: Int,
    val editsShort: Int,
    val editsLong: Int,
    val prefix: Boolean,
    val phonetic: Boolean,
    val gapWrong: GapWrong,
)

internal data class WordAlignment(val marks: Map<Int, WordMark>, val stuckAt: Int)

// The words an alignment judged wrong: the one place both the red marking and the mistake alert read from.
internal fun wrongSpans(words: List<WordSpan>, result: WordAlignment): Set<WordSpan> =
    result.marks.entries.filter { it.value == WordMark.Wrong }.mapNotNullTo(LinkedHashSet()) { words.getOrNull(it.key) }

internal fun phoneticFold(word: String): String = buildString(word.length) {
    for (ch in word) append(when (ch) { 'ض' -> 'ظ'; 'ذ' -> 'ز'; 'ص' -> 'س'; 'ط' -> 'ت'; 'ث' -> 'س'; else -> ch })
}

// Warsh orthography writes words such as الصلوة with و where speech recognizers write the standard ا (الصلاة).
// After normalization a trailing «وه» marks those spellings; folding it to «اه» on both sides lines them up.
internal fun warshFold(word: String): String =
    if (word.length > 3 && word.endsWith("وه")) word.dropLast(2) + "اه" else word

internal fun compareWords(expected: String, heard: String, t: MatchThresholds): WordMatch {
    if (expected == heard) return WordMatch.Exact
    if (heard.length < t.minLength || expected.length < t.minLength) return WordMatch.None
    var e = if (t.phonetic) phoneticFold(expected) else expected
    var h = if (t.phonetic) phoneticFold(heard) else heard
    e = warshFold(e); h = warshFold(h)
    if (e == h) return WordMatch.Close
    // A recognizer often cuts a word short or runs it into the next one, so the prefix check goes both ways.
    if (t.prefix && (e.startsWith(h) || h.startsWith(e))) return WordMatch.Close
    val allowed = if (expected.length >= 6) t.editsLong else t.editsShort
    return if (editDistance(e, h) <= allowed) WordMatch.Close else WordMatch.None
}

// Where the recitation starts: the position whose following words best match the first spoken words, in order.
// Returns -1 when no position is convincing, so the review keeps listening instead of jumping to a wrong place.
internal fun findStart(expected: List<WordSpan>, spoken: List<String>, t: MatchThresholds): Int {
    if (spoken.isEmpty() || expected.isEmpty()) return -1
    var best = -1
    var bestScore = 0
    // The first heard words are often garbled by the recognizer, so the anchor may be the 1st, 2nd or 3rd heard word.
    for (skip in 0..2) {
        val heard = spoken.drop(skip)
        if (heard.isEmpty()) break
        val probe = heard.take(START_PROBE_WORDS)
        for (i in expected.indices) {
            // The anchor word must match at the position itself, not just near it.
            val first = compareWords(expected[i].norm, probe.first(), t)
            if (first == WordMatch.None) continue
            var score = if (first == WordMatch.Exact) 2 else 1
            var pos = i + 1
            for (word in probe.drop(1)) {
                val end = minOf(pos + ALIGN_LOOKAHEAD, expected.size)
                var found = -1
                var close = false
                for (j in pos until end) {
                    when (compareWords(expected[j].norm, word, t)) {
                        WordMatch.Exact -> { found = j; close = false; break }
                        WordMatch.Close -> if (found < 0) { found = j; close = true }
                        WordMatch.None -> {}
                    }
                }
                if (found < 0) continue
                score += if (close) 1 else 2
                pos = found + 1
            }
            if (score > bestScore) { bestScore = score; best = i }
        }
    }
    return if (bestScore >= START_MIN_SCORE) best else -1
}

private fun editDistance(a: String, b: String): Int {
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
        }
        prev = cur
    }
    return prev[b.length]
}

internal fun alignWords(expected: List<WordSpan>, from: Int, spoken: List<String>, final: Boolean,
                        t: MatchThresholds, stopAtWrong: Boolean): WordAlignment {
    val marks = LinkedHashMap<Int, WordMark>()
    var pos = from.coerceAtLeast(0)
    var ignored = false
    for ((h, word) in spoken.withIndex()) {
        val end = minOf(pos + ALIGN_LOOKAHEAD, expected.size)
        var found = -1
        var kind = WordMatch.None
        for (i in pos until end) {
            val m = compareWords(expected[i].norm, word, t)
            if (m == WordMatch.Exact) { found = i; kind = m; break }
            if (m == WordMatch.Close && found < 0) { found = i; kind = m }
        }
        if (found < 0) { ignored = true; continue }
        if (found > pos) {
            val nextHeard = spoken.getOrNull(h + 1)
            val confirmed = (nextHeard != null && expected.getOrNull(found + 1)?.let { compareWords(it.norm, nextHeard, t) != WordMatch.None } == true) ||
                (final && h == spoken.lastIndex) ||
                // Partial result: do not wait for one more word when the very next expected word was heard exactly, so a
                // skipped or garbled word is flagged without the extra delay.
                (!final && h == spoken.lastIndex && kind == WordMatch.Exact && found == pos + 1 && expected[found].norm.length >= 3)
            if (!confirmed) { ignored = true; continue }
            val wrong = when (t.gapWrong) {
                GapWrong.Never -> false
                GapWrong.WhenIgnored -> ignored
                GapWrong.Always -> true
            }
            if (wrong && stopAtWrong) {
                marks[pos] = WordMark.Wrong
                return WordAlignment(marks, pos)
            }
            val gapMark = if (wrong) WordMark.Wrong else WordMark.Unsure
            for (i in pos until found) marks[i] = gapMark
        }
        marks[found] = if (kind == WordMatch.Exact) WordMark.Correct else WordMark.Unsure
        pos = found + 1
        ignored = false
    }
    return WordAlignment(marks, -1)
}

// Count distinct exact words in reading order. Fuzzy/prefix matches and repeated ASR tokens do not establish a wrong ayah.
internal fun spokenInAyah(ayah: Ayah, spoken: List<String>): Int {
    val words = wordSpans(ayah)
    var pos = 0
    var count = 0
    val counted = mutableSetOf<String>()
    for (heard in spoken) {
        val end = minOf(pos + ALIGN_LOOKAHEAD, words.size)
        var i = pos
        while (i < end && words[i].norm != heard) i++
        if (i < end) {
            if (counted.add(heard)) count++
            pos = i + 1
        }
    }
    return count
}

// Only report a different ayah when four distinct exact words match in order and the best candidate leads by two words.
// [excluded] holds ayat that must never be flagged: the reciter decided that re-reading an earlier ayah is not a
// mistake, so ayat already passed (or before the chosen start) are excluded by the caller.
internal fun wrongAyahWord(page: List<Ayah>, due: Set<Ayah>, spoken: List<String>, excluded: Set<Ayah> = emptySet()): WordSpan? {
    val ranked = page.asSequence()
        .filter { it.number > 0 && it !in due && it !in excluded }
        .map { it to spokenInAyah(it, spoken) }
        .filter { it.second >= WRONG_AYAH_MIN_WORDS }
        .sortedByDescending { it.second }
        .toList()
    val best = ranked.firstOrNull() ?: return null
    val runnerUp = ranked.getOrNull(1)
    if (runnerUp != null && best.second - runnerUp.second < WRONG_AYAH_SCORE_MARGIN) return null
    return wordSpans(best.first).firstOrNull()
}

// Arabic text normalization shared by search-independent speech matching.
internal fun normalizeArabic(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "")
    .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
    .replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
    .replace("ء", "").replace("ـ", "")
    .replace('ۥ', 'و').replace('ۦ', 'ي')

internal fun wordsOf(text: String): List<String> =
    normalizeArabic(text).replace(Regex("[^\\p{L}]+"), " ").split(' ').filter { it.isNotBlank() }

// True when the last OFFSCRIPT_TRAILING spoken words match nothing in order ahead of the cursor (reciter jumped to
// other text, e.g. a verse of another surah after a few correct words), or when most of a longer utterance matches nothing.
internal const val OFFSCRIPT_TRAILING = 3

internal fun isOffScript(expected: List<WordSpan>, from: Int, spoken: List<String>, t: MatchThresholds): Boolean {
    if (spoken.size < OFFSCRIPT_TRAILING || expected.isEmpty() || from >= expected.size) return false
    var pos = from.coerceAtLeast(0)
    var matched = 0
    var lastMatched = -1
    for ((h, word) in spoken.withIndex()) {
        val end = minOf(pos + ALIGN_LOOKAHEAD, expected.size)
        var found = -1
        for (i in pos until end) if (compareWords(expected[i].norm, word, t) != WordMatch.None) { found = i; break }
        if (found >= 0) { matched++; pos = found + 1; lastMatched = h }
    }
    if (spoken.size - 1 - lastMatched >= OFFSCRIPT_TRAILING) return true
    return spoken.size >= OFFSCRIPT_MIN_WORDS && matched * 4 < spoken.size
}
