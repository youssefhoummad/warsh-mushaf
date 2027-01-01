package com.temzit.quran

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType

/**
 * المقترح 17: «جارٍ فتح المصحف…» ف وسط الشاشة، كيبان غير منين الصفحة ما زال ما واجدة.
 * قبل، الشاشة كتبقى بلون الورق وحدها حتى تتقرا الحزمة، و المستعمل كيحسبها معلّقة.
 */
@Composable
internal fun OpeningIndicator(dark: Boolean) {
    val ink = if (dark) Color(0xFFBDB5A6) else Color(0xFF7A7268)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("جارٍ فتح المصحف…", color = ink, fontSize = 15.sp, fontFamily = AppType.ui)
    }
}
