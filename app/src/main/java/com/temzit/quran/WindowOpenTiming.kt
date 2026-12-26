package com.temzit.quran

import android.os.SystemClock
import android.util.Log

/**
 * قياس زمن فتح النوافذ (تشخيص، و كيبان ف الـrelease حيت ما فيهش شي حاجة حساسة).
 *
 * الهدف: نعرف فين كيمشي الوقت بين الضغط على زر ف الشريط السفلي و أول إطار ديال النافذة،
 * باش نصلحو بالأرقام ماشي بالكلام. كل سطر كيتكتب ف logcat بالوسم WINOPEN.
 */
internal object WindowOpenTiming {

    private var tapAt = 0L
    private var tapName = ""

    fun tap(name: String) {
        tapAt = SystemClock.elapsedRealtime()
        tapName = name
        Log.i("WINOPEN", "tap $name")
    }

    /** أول إطار ديال نافذة: كيتسجل مرة وحدة ف كل فتح. */
    fun shown(name: String) {
        if (tapAt == 0L) return
        Log.i("WINOPEN", "$name shown after ${SystemClock.elapsedRealtime() - tapAt}ms (tap $tapName)")
        tapAt = 0L
    }

    fun stage(name: String, what: String, from: Long) {
        Log.i("WINOPEN", "$name $what ${SystemClock.elapsedRealtime() - from}ms")
    }
}
