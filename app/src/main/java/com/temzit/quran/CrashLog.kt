package com.temzit.quran

import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

/**
 * سجل الأعطال، كما في التطبيق السابق: أي انهيار غير معالَج يُكتب في ملف داخل تخزين التطبيق الخاص،
 * ثم يمضي معالجة النظام كما هي. في الفتحة الموالية يظهر النص في نافذة حتى يُنسخ ويُرسل.
 */
class MushafApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // خط أسماء السور كيتحمّل ف الخلفية دابا، ماشي أول مرة كتحل نافذة السور.
        SurahNameFont.preload(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { CrashLog.write(this@MushafApplication, thread, error) }
            if (previous != null) previous.uncaughtException(thread, error) else exitProcess(2)
        }
    }
}

object CrashLog {
    private const val FILE_NAME = "crash.log"
    private const val MAX_CHARS = 60_000

    fun write(context: Context, thread: Thread, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        File(context.filesDir, FILE_NAME).writeText("Thread: ${thread.name}\n" + trace.take(MAX_CHARS), Charsets.UTF_8)
    }

    fun read(context: Context): String? = runCatching {
        File(context.filesDir, FILE_NAME).takeIf { it.isFile }?.readText(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
