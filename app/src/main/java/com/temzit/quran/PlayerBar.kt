package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.Palette

/**
 * شريط المشغل: عنوان السورة و القارئ، و زر إيقاف مؤقت/متابعة و زر إيقاف.
 * كيجي فوق الشريط السفلي، و الشريط السفلي كيبقى تحتو كيما هو.
 */
@Composable
internal fun PlayerBar(
    playing: Boolean,
    title: String,
    artist: String,
    pal: Palette,
    onToggle: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(pal.surfaceHigh).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = pal.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Text(artist, color = pal.muted, fontSize = 12.sp, fontFamily = AppType.ui)
        }
        TextButton(onClick = onToggle) {
            Text(if (playing) "إيقاف مؤقت" else "متابعة", color = pal.accent, fontSize = 15.sp, fontFamily = AppType.ui)
        }
        TextButton(onClick = onStop) {
            Text("إيقاف", color = pal.strong, fontSize = 15.sp, fontFamily = AppType.ui)
        }
    }
}
