package com.temzit.quran

import android.content.Context

// The reciter (القارئ) whose recitation the app downloads and plays. Every reciter here reads the Warsh riwaya
// (ورش عن نافع), the same riwaya as the app's text, and every server below answered a live file request when the
// list was built (mp3quran API, reciters with a full 114-surah Warsh moshaf, checked file 001.mp3 on each).
// Each reciter's surahs download into their own folder (files/audio/<key>/NNN.mp3), so switching reciters never
// mixes voices, and each surah needs one download per reciter, then plays offline forever.
internal class Reciter(
    val key: String,
    val name: String,
    val baseUrl: String,
    // Surahs this reciter's server does not carry: playing one of them is refused with a note instead of a
    // misleading "check your internet" error after a 404.
    val missingSurahs: Set<Int> = emptySet(),
    // True only when per-ayah timing data exists for this reciter, so a custom listening range can cut exactly.
    // No current reciter has it: the custom range stays hidden behind a "not available for this reciter" note
    // (her choice), and a future reciter with timing data only has to flip this flag.
    val hasAyahTiming: Boolean = false,
) {
    fun url(surah: Int): String = baseUrl + "%03d.mp3".format(surah)
}

// The default is the reciter the app always used (his files are the ones already on her phone). He reads Warsh
// from the Azraq path; his server lacks three surahs (المائدة، الأنعام، فصلت), which the picker says honestly.
internal val DEFAULT_RECITER_KEY = "iraoui"

internal val RECITERS: List<Reciter> = listOf(
    Reciter(DEFAULT_RECITER_KEY, "محمد الأيراوي", "https://cdn.mp3quran.net/audio/muhammad-iraoui/r1/", missingSurahs = setOf(5, 6, 41)),
    Reciter("kazabri", "عمر القزابري", "https://cdn.mp3quran.net/audio/omar-kazabri/r1/"),
    Reciter("benkirane", "عبد المجيب بنكيران", "https://cdn.mp3quran.net/audio/abdelmoujib-benkirane/r1/"),
    Reciter("kouchi", "العيون الكوشي", "https://cdn.mp3quran.net/audio/laayoun-kouchi/r1/"),
    Reciter("belalia", "رشيد بلعالية", "https://cdn.mp3quran.net/audio/rachid-belalia/r1/"),
    Reciter("yassine", "القارئ ياسين", "https://cdn.mp3quran.net/audio/yassen-jazairi/r1/"),
    Reciter("abdulbasit", "عبدالباسط عبدالصمد", "https://cdn.mp3quran.net/audio/abdulbasit-abdulsamad/r2/"),
    Reciter("husary", "محمود خليل الحصري", "https://cdn.mp3quran.net/audio/mahmoud-husary/r3/"),
    Reciter("saayed", "محمد سايد", "https://cdn.mp3quran.net/audio/muhammad-saayed/r1/"),
    Reciter("dosari", "إبراهيم الدوسري", "https://cdn.mp3quran.net/audio/ibrahim-dosari/r1/"),
)

internal fun reciterByKey(key: String?): Reciter = RECITERS.firstOrNull { it.key == key } ?: RECITERS.first { it.key == DEFAULT_RECITER_KEY }

// The reciter's own folder inside files/audio. The default reciter keeps the historic flat folder (files/audio
// itself): the downloads she already has stay exactly where they are, no migration, nothing downloaded again.
internal fun reciterDir(context: Context, reciter: Reciter): java.io.File {
    val root = java.io.File(context.filesDir, "audio")
    return if (reciter.key == DEFAULT_RECITER_KEY) root else java.io.File(root, reciter.key)
}

internal const val RECITER_KEY = "reciter"

internal fun loadReciter(context: Context): Reciter =
    reciterByKey(context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE).getString(RECITER_KEY, null))

internal fun saveReciter(context: Context, reciter: Reciter) {
    context.getSharedPreferences("quran_settings", Context.MODE_PRIVATE).edit().putString(RECITER_KEY, reciter.key).apply()
}

// One downloaded surah of one reciter, for the storage section: the flat folder is the default reciter's, each
// other reciter has a subfolder named by his key.
internal class DownloadedSurah(val reciter: Reciter, val surah: Int, val bytes: Long)

internal fun listDownloadedSurahs(context: Context): List<DownloadedSurah> {
    val out = mutableListOf<DownloadedSurah>()
    val root = java.io.File(context.filesDir, "audio")
    val surahFile = Regex("\\d{3}\\.mp3")
    fun scan(dir: java.io.File, reciter: Reciter) {
        dir.listFiles()?.filter { it.isFile && it.name.matches(surahFile) && it.length() > 0 }
            ?.forEach { out += DownloadedSurah(reciter, it.name.substring(0, 3).toInt(), it.length()) }
    }
    scan(root, reciterByKey(DEFAULT_RECITER_KEY))
    root.listFiles()?.filter { it.isDirectory }?.forEach { dir -> scan(dir, reciterByKey(dir.name)) }
    return out.sortedWith(compareBy({ it.reciter.key }, { it.surah }))
}

internal fun deleteDownloadedSurah(context: Context, item: DownloadedSurah) {
    runCatching { java.io.File(reciterDir(context, item.reciter), "%03d.mp3".format(item.surah)).delete() }
}

// Half-written downloads (files/audio/[reciter/]NNN.mp3.part<id>) that a process which died left behind. Called once at
// start-up, before any listen can begin, so it can never delete a download that is running.
internal fun cleanPartialDownloads(context: Context) {
    val root = java.io.File(context.filesDir, "audio")
    fun sweep(dir: java.io.File) {
        dir.listFiles()?.forEach { if (it.isFile && it.name.contains(".mp3.part")) runCatching { it.delete() } }
    }
    sweep(root)
    root.listFiles()?.filter { it.isDirectory }?.forEach { sweep(it) }
}
