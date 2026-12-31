package com.temzit.quran

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.surahNameFamily

/**
 * اسم السورة بخط أسماء السور (surah-name.ttf) ف كل بلاصة كيتكتب فيها.
 *
 * نفس الطريق ديال اسم السورة ف زخرفة الصفحة و ف لائحة السور: النص كيدوز من
 * [MushafPageView.nameFontText] (بلا حركات، و بالرسم اللي ف الخط)، و الحجم كيتعدّل
 * ب[SurahNameScale] باش الأسامي كلها تخرج بنفس الارتفاع. اللون و البلاصة كيجيو من
 * اللي كيعيّط، حتى ما يتبدلش التخطيط.
 */
@Composable
internal fun SurahNameText(
    name: String,
    number: Int,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 1,
) {
    if (name.isBlank()) return
    Text(
        MushafPageView.nameFontText(name),
        modifier = modifier,
        color = color,
        fontSize = fontSize * SurahNameScale.of(number),
        fontFamily = surahNameFamily(),
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * سطر «سورة X - الآية N» و شبهو: الكلمات العادية بخط الواجهة، و اسم السورة وحدو بخط الأسماء.
 * الاسم كيتكبّر شوية حيت الخط الزخرفي كيرسم أصغر من حجمو.
 */
@Composable
internal fun SurahAyahLine(
    name: String,
    number: Int,
    before: String,
    after: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    center: Boolean = true,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (before.isNotEmpty()) {
            Text(before, color = color, fontSize = fontSize, fontFamily = AppType.ui,
                modifier = Modifier.alignByBaseline(), maxLines = 1)
        }
        SurahNameText(name, number, color = color, fontSize = fontSize * 1.35f,
            modifier = Modifier.alignByBaseline())
        if (after.isNotEmpty()) {
            Text(after, color = color, fontSize = fontSize, fontFamily = AppType.ui,
                modifier = Modifier.alignByBaseline(), maxLines = 1)
        }
    }
}
