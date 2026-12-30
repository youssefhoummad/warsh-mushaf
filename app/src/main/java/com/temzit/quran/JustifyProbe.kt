package com.temzit.quran

import android.graphics.Paint
import android.graphics.Typeface

/**
 * تشخيص للـdebug وحدو: كيحسب، على الصفحات كاملة، الأسطر اللي كانت كتوسط بقاعدة العرض
 * (أقصر من 0.93 من أعرض سطر) — يعني الأسطر اللي كتبدل شكلها ملي ولّى كل سطر كيتمدّد.
 * ما كيتنفّذش ف النسخة العادية (BuildConfig.DEBUG)، و ما كيبدلش حتى حاجة ف الرسم.
 */
internal object JustifyProbe {

    data class Hit(val page: Int, val line: Int, val ratio: Float)

    fun scan(pages: List<PageData>, typeface: (Int) -> Typeface?, centered: (Int) -> Set<Int>): List<Hit> {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = 40f
        val widths = ArrayList<FloatArray>(pages.size)
        var widest = 0f
        for (pg in pages) {
            p.typeface = typeface(pg.number)
            val row = FloatArray(pg.lines.size)
            for (i in pg.lines.indices) {
                val ln = pg.lines[i]
                val w = if (ln == MushafPageView.BASMALA || ln.startsWith(MushafPageView.TITLE_MARK)) 0f
                        else p.measureText(ln)
                row[i] = w
                if (w > widest) widest = w
            }
            widths.add(row)
        }
        if (widest <= 0f) return emptyList()
        val out = ArrayList<Hit>()
        for ((pi, pg) in pages.withIndex()) {
            val c = centered(pg.number)
            for (i in pg.lines.indices) {
                val w = widths[pi][i]
                if (w <= 0f || i in c) continue
                val ratio = w / widest
                if (ratio < MushafPageView.SHORT_LINE_RATIO) out.add(Hit(pg.number, i, ratio))
            }
        }
        return out
    }
}
