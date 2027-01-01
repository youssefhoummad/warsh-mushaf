package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.westernNumber

/**
 * المقترح 3: الإيماءات الأربع ما كانش عندها أي شرح ف الشاشة، و أهمها (وجه السماع) ما يمكنش
 * يكتشفو حد. هاد البطاقة كتبان مرة وحدة ف أول فتح، و كتتخزن ملي كتسد، و من بعد كتتعاود
 * تتفتح من الإعدادات: «إيماءات القارئ».
 */
private val GESTURES = listOf(
    "لمسة على الصفحة تُخفي الشريطين وتُعيدهما.",
    "سحب أفقي على الشريط السفلي يفتح وجه السماع: التشغيل والتكرار والمدى.",
    "ضغط مطول على سطر اسم السورة يفتح نبذة السورة وموضوعاتها.",
    "لمسة على آية تفتح شرح كلماتها.",
)

@Composable
internal fun GesturesCard(onClose: () -> Unit) {
    val pal = LocalPalette.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.surface,
        title = { Text("إيماءات القارئ", color = pal.gold, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                GESTURES.forEachIndexed { i, line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(pal.surahBadge), contentAlignment = Alignment.Center) {
                            Text(westernNumber(i + 1), color = pal.accent, fontSize = 12.sp, fontFamily = AppType.ui)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(line, color = pal.ink, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = AppType.ui)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("فهمت", color = pal.accent) } },
    )
}

/**
 * تلميح لمرة واحدة عند أول إخفاء للشريطين: «لمسة أخرى تعيد الأشرطة».
 * كيبان فوق الصفحة بلا ما يمنع اللمس، و كيمشي وحدو بعد ثانيتين.
 */
@Composable
internal fun BarsHint() {
    val pal = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(bottom = 90.dp), contentAlignment = Alignment.BottomCenter) {
        Text(
            "لمسة أخرى تعيد الأشرطة",
            color = pal.onAccent,
            fontSize = 13.sp,
            fontFamily = AppType.ui,
            modifier = Modifier.clip(CircleShape).background(pal.accent.copy(alpha = 0.92f))
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}
