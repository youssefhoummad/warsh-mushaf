package com.temzit.quran

import android.content.Context
import android.graphics.Typeface
import android.os.SystemClock

/**
 * خط أسماء السور: كيتحمّل مرة وحدة ف بداية التطبيق ف الخلفية، ماشي أول مرة كتحل فيها نافذة السور.
 *
 * القياس ف المحاكي: أول فتح ديال نافذة السور 211ms، و الدافي 154ms، و تحميل الخط وحدو ~57ms.
 * تحميلو ف البدء كيحيّد داك الفرق من الطريق ديال الضغط.
 */
internal object SurahNameFont {

    @Volatile
    private var tf: Typeface? = null

    fun preload(context: Context) {
        if (tf != null) return
        val app = context.applicationContext
        Thread {
            val t0 = SystemClock.elapsedRealtime()
            tf = runCatching {
                Typeface.createFromAsset(app.assets, MushafPageView.SURAH_NAME_FONT)
            }.getOrNull()
            WindowOpenTiming.stage("font", "surah-name.ttf preloaded in", t0)
        }.also {
            it.isDaemon = true
            it.priority = Thread.NORM_PRIORITY - 1
        }.start()
    }

    /** الخط إلا كان واجد، و إلا كيترجع null و النافذة كتحمّلو ف الحين (بحال قبل). */
    fun get(): Typeface? = tf
}
