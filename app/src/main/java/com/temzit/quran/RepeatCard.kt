package com.temzit.quran

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette

/**
 * كارت التكرار: كيبان و كيتخبى بحركة، ماشي فجأة.
 *
 * هاد الملف بوحدو: الكارت، الحركة ديالو، و الحالة ديال «واش محلول». ما كيمسش لا رسم الصفحة
 * لا السطور لا الخط. الحركة بنفس مقادير التطبيق: 240ms و FastOutSlowInEasing (نفس اللي كتطلع
 * بيه كل نافذة، WINDOW_MOTION_MS ف OldWindows.kt)، و الخروج أقصر شوية حيت الرجوع كيتحس أسرع.
 *
 * الحركة: تلاشي + انزلاق قصير من الشريط اللي فوقو (اللي فيه زر التكرار) + تكبير طفيف من فوق.
 */
private const val CARD_IN_MS = 240
private const val CARD_OUT_MS = 170

/** تشخيص للـdebug فقط: كيبطّئ الحركة باش الفحص يقدر يصوّرها وسط الطريق (`--es animslow 4`). */
internal object RepeatCardProbe {
    var slow: Int = 1
}

@Composable
internal fun RepeatCard(
    visible: Boolean,
    mode: AyahRepeatMode,
    count: Int,
    onMode: (AyahRepeatMode) -> Unit,
    onCount: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val slow = RepeatCardProbe.slow.coerceIn(1, 8)
    val ease = FastOutSlowInEasing
    val inMs = CARD_IN_MS * slow
    val outMs = CARD_OUT_MS * slow
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(inMs, easing = ease)) +
            slideInVertically(tween(inMs, easing = ease)) { -it / 3 } +
            scaleIn(tween(inMs, easing = ease), initialScale = 0.97f,
                transformOrigin = TransformOrigin(0.5f, 0f)),
        exit = fadeOut(tween(outMs, easing = ease)) +
            slideOutVertically(tween(outMs, easing = ease)) { -it / 4 } +
            scaleOut(tween(outMs, easing = ease), targetScale = 0.98f,
                transformOrigin = TransformOrigin(0.5f, 0f)),
    ) {
        CardBody(mode = mode, count = count, onMode = onMode, onCount = onCount, onDismiss = onDismiss)
    }
}

@Composable
private fun CardBody(
    mode: AyahRepeatMode,
    count: Int,
    onMode: (AyahRepeatMode) -> Unit,
    onCount: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(pal.bottomBar.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        for (m in AyahRepeatMode.values()) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable {
                    onMode(m)
                    // «مرة واحدة» و «دائما» كيسدو الكارت. «مخصص» كيبقى محلول باش يتختار عدد المرات.
                    if (m != AyahRepeatMode.CUSTOM) onDismiss()
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (m == mode) pal.accent else Color.Transparent)
                )
                Spacer(Modifier.width(10.dp))
                Text(m.label, color = if (m == mode) pal.accent else pal.ink, fontSize = 15.sp,
                    fontFamily = AppType.ui)
            }
            if (m == AyahRepeatMode.CUSTOM && mode == AyahRepeatMode.CUSTOM) {
                Row(Modifier.fillMaxWidth().padding(start = 28.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("عدد المرات", color = pal.muted, fontSize = 14.sp, fontFamily = AppType.ui)
                    Spacer(Modifier.width(8.dp))
                    RepeatStepChip("−") { if (count > 2) onCount(count - 1) }
                    Text("$count", color = pal.ink, fontSize = 15.sp, fontFamily = AppType.ui,
                        modifier = Modifier.padding(horizontal = 8.dp))
                    RepeatStepChip("+") { if (count < 20) onCount(count + 1) }
                }
            }
        }
    }
}

@Composable
private fun RepeatStepChip(text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    // الرسم 30dp كيما كان، و هدف اللمس 48dp (المقترح 21).
    TouchTarget {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(pal.surface).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, color = pal.accent, fontSize = 17.sp, fontFamily = AppType.ui)
        }
    }
}
