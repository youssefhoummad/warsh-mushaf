package com.temzit.quran

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** حزمة تفسير مثبّتة: المعرّف، المدى (مثلا 78-114)، الإصدار، و عدد السور. */
internal data class InstalledTafsirPack(val id: String, val scope: String, val version: Int, val surahs: Int)

/**
 * حزم التفسير المحلية: كل حزمة كتغطي مدى سور، و كتعيش ف files/tafsir_packs/<id>/ وحدها.
 * كيتعاشرو مع بعضهم: حزمة جزء 30 (78-114) و حزمة جزء 29 (67-77) كيتنزّلو بجوج و كيبقاو
 * بجوج، و النافذة كتقلب على السورة ف الحزم كلها قبل ما تمشي للشبكة.
 *
 * كل حزمة عندها manifest: {"id":"juz29","kind":"tafsir","version":2,"scope":"67-77",
 * "surahs":11,"files":{"tafsir.json":sha256}} — و التطبيق كيتحقق من sha256 قبل ما يبدل.
 */
internal object TafsirPacks {

    const val DIR_NAME = "tafsir_packs"
    const val OLD_DIR_NAME = "tafsir_pack"   // الإصدار الأول: حزمة وحدة بلا مجلد فرعي
    const val MANIFEST = "manifest.json"
    const val DATA = "tafsir.json"
    const val SPANS = "spans.json"

    /** حزمة معروضة للتنزيل من داخل التطبيق. */
    data class Offer(
        val id: String,
        val title: String,
        val scope: String,
        val url: String,
        val zipSha256: String,
    )

    val offers: List<Offer> = listOf(
        Offer(
            id = "juz9",
            title = "تفسير جزء 9 (الأعراف - الأنفال)",
            scope = "7-8",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz9-v4/tafsir-juz9-v4.zip",
            zipSha256 = "55e8a0c95c4eafc7567a69c694f42099807c9bd50bb14daeadc6adffaa5adef4",
        ),
        Offer(
            id = "juz8",
            title = "تفسير جزء 8 (الأنعام - الأعراف)",
            scope = "6-7",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz8-v4/tafsir-juz8-v4.zip",
            zipSha256 = "26c4b43b987261dfed1082fd5987cab768a91df754dbd74ee86dc66f8f96816f",
        ),
        Offer(
            id = "juz7",
            title = "تفسير جزء 7 (المائدة - الأنعام)",
            scope = "5-6",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz7-v4/tafsir-juz7-v4.zip",
            zipSha256 = "58c77cd45d64f172a05c6d47786fc8ddea595dd0a1f98b463bac9b1a629782cd",
        ),
        Offer(
            id = "juz6",
            title = "تفسير جزء 6 (المائدة)",
            scope = "5",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz6-v4/tafsir-juz6-v4.zip",
            zipSha256 = "4601db15b65eb4c6d09d7be24e61940d9037370df695e6108533dc74ad515b6a",
        ),
        Offer(
            id = "juz5",
            title = "تفسير جزء 5 (النساء)",
            scope = "4",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz5-v4/tafsir-juz5-v4.zip",
            zipSha256 = "867ec2e3620e546ac30038e83071758b9903354301e5e0c50b5b090521eed0b9",
        ),
        Offer(
            id = "juz4",
            title = "تفسير جزء 4 (آل عمران - النساء)",
            scope = "3-4",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz4-v4/tafsir-juz4-v4.zip",
            zipSha256 = "4644f3122f1fee1c8def8d80d5961c1239f87e845afff0de4e9812cf99726774",
        ),
        Offer(
            id = "juz3",
            title = "تفسير جزء 3 (البقرة - آل عمران)",
            scope = "2-3",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz3-v4/tafsir-juz3-v4.zip",
            zipSha256 = "31a7a4510d97a16f7507d1d53c972882bf421db7b083b19475d7e48a372cbefb",
        ),
        Offer(
            id = "juz2",
            title = "تفسير جزء 2 (البقرة)",
            scope = "2",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz2-v4/tafsir-juz2-v4.zip",
            zipSha256 = "a4470bab4e4ffb1e5255b51947ac71453adedd75d23beef0bc2714b025bb6e36",
        ),
        Offer(
            id = "juz1",
            title = "تفسير جزء 1 (الفاتحة - البقرة)",
            scope = "1-2",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz1-v4/tafsir-juz1-v4.zip",
            zipSha256 = "2dafe014aaefa4414ff1c168f0e93c19a45cfad22b2722c6ecd43de056889bee",
        ),
        Offer(
            id = "juz13",
            title = "تفسير جزء 13 (يوسف - إبراهيم)",
            scope = "12-14",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz13-v4/tafsir-juz13-v4.zip",
            zipSha256 = "08f55e69af853dc8f04c483557dca4368148bd39c1d9fba057612dfa367a8c2e",
        ),
        Offer(
            id = "juz12",
            title = "تفسير جزء 12 (هود - يوسف)",
            scope = "11-12",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz12-v4/tafsir-juz12-v4.zip",
            zipSha256 = "b14ab9aa72f8de2cc84b8ba51ead7720aa34dbc616dae28a9a581ec51dad8b21",
        ),
        Offer(
            id = "juz11",
            title = "تفسير جزء 11 (التوبة - يونس)",
            scope = "9-10",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz11-v4/tafsir-juz11-v4.zip",
            zipSha256 = "34764217f55e682b1ce82bb5941c65848e3e477bd04111cf10e653311e5c65e3",
        ),
        Offer(
            id = "juz10",
            title = "تفسير جزء 10 (الأنفال - التوبة)",
            scope = "8-9",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz10-v4/tafsir-juz10-v4.zip",
            zipSha256 = "5bd9aa6fb7202111a348acb0358709fe5a28032b21529f958d41efa86188b01c",
        ),
        Offer(
            id = "juz14",
            title = "تفسير جزء 14 (الحجر - النحل)",
            scope = "15-16",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz14-v4/tafsir-juz14-v4.zip",
            zipSha256 = "d993abc1fa42de23206821342741f988ca33e3c9e930bbea2ff3dd549f4da6dd",
        ),
        Offer(
            id = "juz30",
            title = "تفسير جزء 30 (النبأ - الناس)",
            scope = "78-114",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz30-v4/tafsir-juz30-v4.zip",
            zipSha256 = "1939f358071c27f4a80914ee1e87cdd9ce7edf70c756126e3620db291c525286",
        ),
        Offer(
            id = "juz29",
            title = "تفسير جزء 29 (الملك - المرسلات)",
            scope = "67-77",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz29-v4/tafsir-juz29-v4.zip",
            zipSha256 = "22d94090851577b33cfb1013a088e53ea88ad0e60b036a3cf90d9e47b7af46a8",
        ),
        Offer(
            id = "juz28",
            title = "تفسير جزء 28 (المجادلة - التحريم)",
            scope = "58-66",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz28-v4/tafsir-juz28-v4.zip",
            zipSha256 = "19e1944a7bca5ab17f91a36b9c4e43e972e47298e23beb302d673d5a163edb23",
        ),
        Offer(
            id = "juz27",
            title = "تفسير جزء 27 (الذاريات - الحديد)",
            scope = "51-57",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz27-v4/tafsir-juz27-v4.zip",
            zipSha256 = "6cc3e8cddc336fa098c0ddc3f1ea0bca8344cb72605ce966531b33ed8c8f3396",
        ),
        Offer(
            id = "juz26",
            title = "تفسير جزء 26 (الأحقاف - الذاريات)",
            scope = "46-51",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz26-v4/tafsir-juz26-v4.zip",
            zipSha256 = "4c8cc7e1ad0071d23c2abddbd0f241e5b8ae9cff854255e6f7f370a804644981",
        ),
        Offer(
            id = "juz25",
            title = "تفسير جزء 25 (فصلت - الجاثية)",
            scope = "41-45",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz25-v4/tafsir-juz25-v4.zip",
            zipSha256 = "7c07c761030650a9b2b7724ffb2533d44a0ecb41a8f22e4493ec2f303c0627da",
        ),
        Offer(
            id = "juz24",
            title = "تفسير جزء 24 (الزمر - فصلت)",
            scope = "39-41",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz24-v4/tafsir-juz24-v4.zip",
            zipSha256 = "c3ccf10da275c1616c242b2a22aa27aa36c6eb28a4e09d204a8986ba6971ed31",
        ),
        Offer(
            id = "juz23",
            title = "تفسير جزء 23 (يس - الزمر)",
            scope = "36-39",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz23-v4/tafsir-juz23-v4.zip",
            zipSha256 = "5ada770547fbbfd801dee7c1a7e86eaf9b833c7a29cf69daf36b5050a123f85e",
        ),
        Offer(
            id = "juz22",
            title = "تفسير جزء 22 (الأحزاب - يس)",
            scope = "33-36",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz22-v4/tafsir-juz22-v4.zip",
            zipSha256 = "ec79bec27f1950b89ef95d86fb7a8b4b2ad222a5a38825dbcf9478aeccab12e7",
        ),
        Offer(
            id = "juz21",
            title = "تفسير جزء 21 (العنكبوت - الأحزاب)",
            scope = "29-33",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz21-v4/tafsir-juz21-v4.zip",
            zipSha256 = "2aa1263c4da63aac003f5f5fc059e2eefe2c8ff7d84fa9c9659f32c1e2fa6371",
        ),
        Offer(
            id = "juz20",
            title = "تفسير جزء 20 (النمل - العنكبوت)",
            scope = "27-29",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz20-v4/tafsir-juz20-v4.zip",
            zipSha256 = "370be3f92cb242dfb41b1a19df3e85eecf6073dffaab9e6de91cb32ead1b735d",
        ),
        Offer(
            id = "juz19",
            title = "تفسير جزء 19 (الفرقان - النمل)",
            scope = "25-27",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz19-v4/tafsir-juz19-v4.zip",
            zipSha256 = "88adea3bb6b87209e117c9c26f4fc46419232f807538f286f52c64036a1d0573",
        ),
        Offer(
            id = "juz18",
            title = "تفسير جزء 18 (المؤمنون - الفرقان)",
            scope = "23-25",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz18-v4/tafsir-juz18-v4.zip",
            zipSha256 = "3abb485dcbfefb2b6caf35a5e25420e6e1525b346214928e9a1e176037298f33",
        ),
        Offer(
            id = "juz17",
            title = "تفسير جزء 17 (الأنبياء - الحج)",
            scope = "21-22",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz17-v4/tafsir-juz17-v4.zip",
            zipSha256 = "97508184fc0a5fdc7c64413701569cb439d7ee0bfc4a79b52a826184e7b5f2cf",
        ),
        Offer(
            id = "juz16",
            title = "تفسير جزء 16 (الكهف - طه)",
            scope = "18-20",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz16-v4/tafsir-juz16-v4.zip",
            zipSha256 = "cff27c134dfe7801fa620cdaca115671747e2abfd342705154442ef34045143c",
        ),
        Offer(
            id = "juz15",
            title = "تفسير جزء 15 (الإسراء - الكهف)",
            scope = "17-18",
            url = "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-juz15-v4/tafsir-juz15-v4.zip",
            zipSha256 = "d5b9ba4dbec57614dfeef1c738e79c21fc061f21ad05c9c6d5a8a3157a4c5513",
        ),
    )

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR_NAME)

    /**
     * معرّف ثابت للحزمة. الحزمة القديمة (v1) ما كانش عندها "id"، و سميّناها بمداها «78-114»،
     * و من بعد ولى معرّفها «juz30» ف العروض — ف كانت كتبان «غير مثبّتة» حتى و هي مثبتة.
     * دابا المعرّف كيتحسب من المدى إلا ما كانش مكتوب ف البيان.
     */
    private fun idFor(manifestId: String?, scope: String): String =
        manifestId?.takeIf { it.isNotBlank() }
            ?: offers.firstOrNull { it.scope == scope }?.id
            ?: scope

    /** الحزم المثبتة، مرتبة بالمدى. */
    fun installed(ctx: Context): List<InstalledTafsirPack> {
        migrate(ctx)
        val root = dir(ctx)
        val out = ArrayList<InstalledTafsirPack>()
        root.listFiles { f -> f.isDirectory }?.forEach { d ->
            if (!File(d, MANIFEST).isFile || !File(d, DATA).isFile) return@forEach
            val m = runCatching { JSONObject(File(d, MANIFEST).readText()) }.getOrNull() ?: return@forEach
            if (m.optString("kind", "") != "tafsir") return@forEach
            val scope = m.optString("scope", "")
            out.add(
                InstalledTafsirPack(
                    id = idFor(m.optString("id", ""), scope),
                    scope = scope,
                    version = m.optInt("version", 0),
                    surahs = m.optInt("surahs", 0),
                )
            )
        }
        return out.sortedBy { it.scope }
    }

    /** مجلد الحزمة على القرص (اسم المجلد ماشي بالضرورة هو المعرّف). */
    private fun folderOf(ctx: Context, pack: InstalledTafsirPack): File {
        val root = dir(ctx)
        File(root, pack.id).takeIf { it.isDirectory }?.let { return it }
        return root.listFiles { f -> f.isDirectory }?.firstOrNull { d ->
            val m = runCatching { JSONObject(File(d, MANIFEST).readText()) }.getOrNull()
            m != null && m.optString("scope", "") == pack.scope
        } ?: File(root, pack.id)
    }

    /** الحزمة المثبتة اللي كتغطي سورة، ولا null. */
    fun packFor(ctx: Context, surah: Int): InstalledTafsirPack? =
        installed(ctx).firstOrNull { inScope(it.scope, surah) }

    fun inScope(scope: String, surah: Int): Boolean {
        val parts = scope.split("-")
        val a = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return false
        val b = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: a
        return surah in a..b
    }

    // ذاكرة فقط: كل حزمة كتقرا مرة ف عمر التطبيق (ماشي على القرص).
    private val cache = HashMap<String, JSONObject>()

    /** نص سورة من الحزم المثبتة، ولا null إلا ما كانتش السورة ف حتى حزمة. */
    fun text(ctx: Context, surah: Int): String? {
        val pack = packFor(ctx, surah) ?: return null
        val root = cache[pack.id] ?: runCatching {
            JSONObject(File(folderOf(ctx, pack), DATA).readText())
        }.getOrNull()?.also { cache[pack.id] = it } ?: return null
        return runCatching {
            root.getJSONObject("surahs").optJSONObject(surah.toString())
                ?.optString("text", "")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * وسوم الآيات و الأحاديث ف نص سورة: [بداية، نهاية، نوع] حيث النوع «v» آية و «h» حديث.
     * الوسم كيتدار وقت بناء الحزمة (ماشي ف التطبيق)، و اللي مشكوك فيه كيبقى بلا وسم.
     */
    fun spans(ctx: Context, surah: Int): List<Triple<Int, Int, String>> {
        val pack = packFor(ctx, surah) ?: return emptyList()
        val f = File(folderOf(ctx, pack), SPANS)
        if (!f.isFile) return emptyList()
        val root = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONObject("spans")?.optJSONArray(surah.toString()) ?: return emptyList()
        val out = ArrayList<Triple<Int, Int, String>>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            val a = row.optInt(0, -1)
            val b = row.optInt(1, -1)
            val k = row.optString(2, "")
            if (a in 0 until b && (k == "v" || k == "h")) out.add(Triple(a, b, k))
        }
        return out
    }

    /** الحزمة القديمة (مجلد واحد) كتنقل لمجلد الحزم باسم مداها. */
    private fun migrate(ctx: Context) {
        val old = File(ctx.filesDir, OLD_DIR_NAME)
        if (!old.isDirectory) return
        val m = runCatching { JSONObject(File(old, MANIFEST).readText()) }.getOrNull()
        val scope = m?.optString("scope", "") ?: ""
        if (scope.isBlank()) return
        val id = idFor(m?.optString("id", ""), scope)
        val target = File(dir(ctx), id)
        if (target.exists()) return
        dir(ctx).mkdirs()
        if (!old.renameTo(target)) old.copyRecursively(target, overwrite = true).also { old.deleteRecursively() }
        android.util.Log.i("TAFSIRPACK", "migrated the old single pack to $id")
    }

    /** التحقق من حزمة تفسير مفكوكة: null إلا كانت سليمة، أو نص الخطأ. */
    fun verify(d: File): String? {
        val mf = File(d, MANIFEST)
        if (!mf.isFile) return "لا يوجد ملف بيان في الحزمة"
        val m = runCatching { JSONObject(mf.readText()) }.getOrNull() ?: return "بيان الحزمة غير صالح"
        if (m.optString("kind", "") != "tafsir") return "هاد الملف ماشي حزمة تفسير"
        if (m.optInt("version", 0) < 1) return "رقم إصدار الحزمة غير صالح"
        if (m.optString("scope", "").isBlank()) return "الحزمة بلا مدى سور"
        val data = File(d, DATA)
        if (!data.isFile) return "ملف التفسير ناقص في الحزمة"
        val files = m.optJSONObject("files") ?: return "البيان لا يحمل قائمة الملفات"
        val want = files.optString(DATA, "")
        if (want.isBlank()) return "البيان لا يحمل بصمة ملف التفسير"
        if (!sha256(data).equals(want, ignoreCase = true)) return "ملف التفسير تالف في الحزمة"
        val root = runCatching { JSONObject(data.readText()) }.getOrNull() ?: return "ملف التفسير غير صالح"
        val surahs = runCatching { root.getJSONObject("surahs") }.getOrNull() ?: return "ملف التفسير بلا سور"
        val declared = m.optInt("surahs", 0)
        if (declared != surahs.length()) return "عدد السور في البيان $declared وليس ${surahs.length()}"
        return null
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzip(input: java.io.InputStream, into: File): String? {
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.removePrefix("./")
                if (!entry.isDirectory && name.isNotEmpty()) {
                    val target = File(into, name)
                    if (!target.canonicalPath.startsWith(into.canonicalPath + File.separator)) {
                        return "مسار غير مقبول في الحزمة: $name"
                    }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out -> zip.copyTo(out) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return null
    }

    /** كيحل الحزمة ف مجلد مؤقت، كيتحقق منها، و كيبدل غير حزمة نفس المدى. */
    private fun installFrom(ctx: Context, open: (File) -> Unit): String? {
        val tmp = File(ctx.cacheDir, "tafsir_tmp")
        tmp.deleteRecursively()
        if (!tmp.mkdirs()) return "تعذر إنشاء مجلد مؤقت"
        try {
            open(tmp)
            val err = verify(tmp)
            if (err != null) return err
            val m = runCatching { JSONObject(File(tmp, MANIFEST).readText()) }.getOrNull()
            val scope = m?.optString("scope", "") ?: ""
            if (scope.isBlank()) return "الحزمة بلا مدى سور"
            val id = idFor(m?.optString("id", ""), scope)
            val root = dir(ctx)
            root.mkdirs()
            val target = File(root, id)
            val old = File(ctx.cacheDir, "tafsir_old")
            old.deleteRecursively()
            if (target.exists() && !target.renameTo(old)) return "تعذر تبديل الحزمة القديمة"
            if (!tmp.renameTo(target)) {
                // بعض الأجهزة كترفض rename بين مجلدين: كننسخو بدل ما نطيحو.
                val ok = runCatching { tmp.copyRecursively(target, overwrite = true); true }.getOrDefault(false)
                if (!ok) {
                    old.renameTo(target)
                    return "تعذر تثبيت الحزمة"
                }
                tmp.deleteRecursively()
            }
            old.deleteRecursively()
            cache.remove(id)
            return null
        } finally {
            tmp.deleteRecursively()
        }
    }

    fun install(ctx: Context, uri: Uri): String? = installFrom(ctx) { into ->
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            val err = unzip(input, into)
            if (err != null) throw IllegalStateException(err)
        } ?: throw IllegalStateException("تعذر قراءة الملف")
    }

    /**
     * حارس التوقف: إلا ما تحرّك حتى تقدّم ف المدة [ms]، كيقطع الاتصال و كيعلم بالوقفة.
     * بلا هاد الحارس، اتصال كيسيل ولا كيتوقف كيخلي الصف عالق ف «جارٍ التنزيل…» بلا خبر،
     * و المستعمل ما عندو ما يدير.
     */
    private class StallWatch(private val ms: Long) {
        @Volatile private var last = System.currentTimeMillis()
        @Volatile private var stopped = false
        @Volatile var fired = false
            private set
        fun touch() { last = System.currentTimeMillis() }
        fun start(onStall: () -> Unit) {
            val t = Thread {
                while (!stopped) {
                    try { Thread.sleep(2000) } catch (e: InterruptedException) { return@Thread }
                    if (System.currentTimeMillis() - last > ms) {
                        fired = true
                        runCatching { onStall() }
                        return@Thread
                    }
                }
            }
            t.isDaemon = true
            t.start()
        }
        fun stop() { stopped = true }
    }

    /**
     * تنزيل حزمة من إصدار GitHub ثم تركيبها. كيتنادى من خيط الخلفية.
     * كيرجع null إلا نجح، ولا رسالة قصيرة بالعربية كتبان للمستخدم. كل خطوة داخلة ف try:
     * حتى خطأ غير متوقع كيرجع برسالة، فما كتبقاش الواجهة عالقة ف «جارٍ التنزيل…» بلا خبر.
     * و كل مرحلة عندها حد زمني: التنزيل كيتقطع إلا ما وصلش حتى بايت ف 50 ثانية،
     * و التحقق و فك الضغط عندهم 60 ثانية، فما كاين حتى مسار كيعلق بلا نتيجة.
     */
    fun downloadAndInstall(ctx: Context, offer: Offer, onProgress: (Long, Long) -> Unit = { _, _ -> }): String? {
        val zip = File(ctx.cacheDir, "tafsir_${offer.id}.zip")
        val stallMsg = "تعذر تنزيل الحزمة: توقف الاتصال قبل ما تكمل. جرّب مرة أخرى."
        val verifyMsg = "تعذر التحقق من الحزمة (بطء غير متوقع). جرّب مرة أخرى."
        var watch: StallWatch? = null
        return try {
            zip.delete()
            val c = URL(offer.url).openConnection() as HttpURLConnection
            var total = -1L
            try {
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "WarshMushaf")
                val w = StallWatch(50_000)
                watch = w
                w.start { runCatching { c.disconnect() } }
                val code = c.responseCode
                if (code !in 200..299) {
                    android.util.Log.w("TAFSIRPACK", "download ${offer.id} http=$code")
                    return "تعذر تنزيل الحزمة (HTTP $code)"
                }
                total = c.contentLengthLong
                c.inputStream.use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(1 shl 14)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            w.touch()
                            onProgress(done, total)
                        }
                    }
                }
                w.stop()
            } catch (e: Exception) {
                android.util.Log.w("TAFSIRPACK", "download ${offer.id} failed: ${e.javaClass.simpleName}: ${e.message}")
                if (watch?.fired == true) return stallMsg
                return "تعذر تنزيل الحزمة. تحقق من اتصالك بالإنترنت. (${e.javaClass.simpleName})"
            } finally {
                c.disconnect()
                watch?.stop()
            }
            val size = zip.length()
            if (size <= 0) return "تعذر تنزيل الحزمة (الملف خاوي)"
            // التحقق من البصمة و فك الضغط ف خيط وحدو بمدة محدودة، حتى ما يعلقش بلا خبر.
            var vErr: String? = verifyMsg
            val vt = Thread {
                val got = sha256(zip)
                if (!got.equals(offer.zipSha256, ignoreCase = true)) {
                    android.util.Log.w("TAFSIRPACK", "zip check failed for ${offer.id}: got=$got size=$size total=$total")
                    vErr = "الحزمة المنزّلة ما كتطابقش البصمة"
                    return@Thread
                }
                vErr = installFrom(ctx) { into ->
                    zip.inputStream().use { input ->
                        val e = unzip(input, into)
                        if (e != null) throw IllegalStateException(e)
                    }
                }
            }
            vt.isDaemon = true
            vt.start()
            vt.join(60_000)
            if (vt.isAlive) {
                android.util.Log.w("TAFSIRPACK", "verify/unzip stuck for ${offer.id}")
                runCatching { zip.delete() }
                return verifyMsg
            }
            val err = vErr
            zip.delete()
            if (err == null) android.util.Log.i("TAFSIRPACK", "installed ${offer.id} ${offer.scope}")
            err
        } catch (e: Throwable) {
            android.util.Log.w("TAFSIRPACK", "install ${offer.id} crashed: ${e.javaClass.simpleName}: ${e.message}")
            runCatching { zip.delete() }
            "تعذر تركيب الحزمة (${e.javaClass.simpleName})"
        }
    }

    fun remove(ctx: Context, id: String) {
        val pack = installed(ctx).firstOrNull { it.id == id }
        if (pack != null) folderOf(ctx, pack).deleteRecursively()
        File(dir(ctx), id).deleteRecursively()
        cache.remove(id)
    }
}
