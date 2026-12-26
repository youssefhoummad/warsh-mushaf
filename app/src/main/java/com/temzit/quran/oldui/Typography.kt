package com.temzit.quran.oldui

import androidx.compose.ui.text.font.FontFamily

/**
 * One place that decides which typeface a piece of text gets, so no screen can drift on its own.
 *
 * Her rule: the device's system font everywhere in the app, and the Warsh mushaf face only for the
 * Quran's own text - the ayat on the page, a mushaf word shown on its own, the surah names, and the
 * ayah lines that quote them. Everything the app writes itself - explanations, tafsir, notes,
 * settings, buttons, labels, titles - uses [ui].
 */
internal object AppType {
    /** The device font: everything the app says in its own voice. */
    val ui: FontFamily = FontFamily.Default

    /** The mushaf face for the Quran's own words; the system font stands in only before the face loads. */
    fun quran(mushaf: FontFamily?): FontFamily = mushaf ?: FontFamily.Default
}

/**
 * How big the page text is set, from the reader's own font-size setting.
 *
 * Portrait keeps exactly the size she picked. Landscape has the full width of the phone and very little height,
 * so the same number reads smaller there; the page is set three tenths larger. Everything else inside the page - the
 * line height, the gaps between words, the ayah markers, the surah banner - is a fraction of this one number,
 * so it all grows with the size instead of needing a second number per orientation.
 */
internal const val LANDSCAPE_TEXT_SCALE = 1.3f

/** Line height as a multiple of the text size, so the spacing follows the size rather than sitting at a fixed sp. */
internal const val PAGE_LINE_HEIGHT_EM = 1.72f
internal const val LANDSCAPE_LINE_HEIGHT_EM = 1.86f

internal fun pageTextSize(setting: Int, landscape: Boolean): Float =
    if (landscape) setting * LANDSCAPE_TEXT_SCALE else setting.toFloat()

internal fun pageLineHeightEm(landscape: Boolean): Float =
    if (landscape) LANDSCAPE_LINE_HEIGHT_EM else PAGE_LINE_HEIGHT_EM
