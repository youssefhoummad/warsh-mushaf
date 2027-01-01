package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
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
    // المقترح 7: الموضع، و التنقل بين السور، و السحب للتقديم.
    positionMs: Int = 0,
    durationMs: Int = 0,
    onSeek: (Int) -> Unit = {},
    onPrev: () -> Unit = {},
    onNext: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().background(pal.surfaceHigh)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = pal.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
                Text(artist, color = pal.muted, fontSize = 12.sp, fontFamily = AppType.ui)
            }
            // السورة السابقة و التالية.
            TextButton(onClick = onPrev) {
                Text("السابقة", color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
            }
            TextButton(onClick = onToggle) {
                Text(if (playing) "إيقاف مؤقت" else "متابعة", color = pal.accent, fontSize = 15.sp, fontFamily = AppType.ui)
            }
            TextButton(onClick = onNext) {
                Text("التالية", color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
            }
            TextButton(onClick = onStop) {
                Text("إيقاف", color = pal.strong, fontSize = 15.sp, fontFamily = AppType.ui)
            }
        }
        // شريط رفيع قابل للسحب، و تحته المنقضي و المتبقي.
        var dragging by remember { mutableStateOf<Float?>(null) }
        val total = if (durationMs > 0) durationMs.toFloat() else 1f
        val shown = dragging ?: positionMs.toFloat().coerceIn(0f, total)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            Box(
                Modifier.fillMaxWidth().height(18.dp)
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { off -> dragging = (off.x / widthPx) * total },
                            onHorizontalDrag = { change, delta ->
                                change.consume()
                                dragging = ((dragging ?: 0f) + (delta / widthPx) * total).coerceIn(0f, total)
                            },
                            onDragEnd = { dragging?.let { onSeek(it.toInt()) }; dragging = null },
                            onDragCancel = { dragging = null },
                        )
                    }
                    .pointerInput(durationMs) {
                        detectTapGestures { off -> onSeek(((off.x / widthPx) * total).toInt()) }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(pal.divider))
                Box(Modifier.fillMaxWidth(if (total > 0f) (shown / total).coerceIn(0f, 1f) else 0f)
                    .height(3.dp).clip(RoundedCornerShape(2.dp)).background(pal.accent))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
            Text(clock(shown.toInt()), color = pal.muted, fontSize = 11.sp, fontFamily = AppType.ui)
            Spacer(Modifier.weight(1f))
            Text("-" + clock((total - shown).toInt().coerceAtLeast(0)), color = pal.muted, fontSize = 11.sp, fontFamily = AppType.ui)
        }
    }
}

/** «12:34»: المنقضي و المتبقي بأرقام غربية. */
private fun clock(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
