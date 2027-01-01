package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.CloseGlyph
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.Palette
import com.temzit.quran.oldui.SettingsAction
import com.temzit.quran.oldui.SettingsSection

// نافذة القراء: عشرة قراء ورش من mp3quran، و المختار عليه علامة. التغيير كيتسجل في الإعدادات
// و كيخص السورة الموالية، و التلاوة الجارية ما كتتبدلش فوسطها.
@Composable
internal fun RecitersWindow(current: Reciter, onPick: (Reciter) -> Unit, onClose: () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("القراء", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center) {
                CloseGlyph(pal.strong, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            SettingsSection("القراء", pal) {
                RECITERS.forEach { r ->
                    Row(Modifier.fillMaxWidth()
                        .clickable { onPick(r) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, color = if (r.key == current.key) pal.accent else pal.ink,
                            fontSize = 16.sp, fontFamily = AppType.ui, modifier = Modifier.weight(1f))
                        if (r.key == current.key) Text("مختار", color = pal.accent, fontSize = 13.sp, fontFamily = AppType.ui)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

// نافذة التلاوات المنزلة: كل سورة محفوظة مع حجمها و زر حذف، فالمساحة كتتحرر بلا ما يحتاج شيء آخر.
@Composable
internal fun DownloadsWindow(
    items: List<Triple<Reciter, Int, Long>>,
    surahName: (Int) -> String,
    onDelete: (Reciter, Int) -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    val total = items.sumOf { it.third }
    // المقترح 8: الحذف كان فوريًا بلا تأكيد. هنا سؤال واحد قبل ما تتمحى التلاوة.
    var pending by remember { mutableStateOf<Triple<Reciter, Int, Long>?>(null) }
    pending?.let { (r, n, _) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = pal.surface,
            title = { Text("حذف التلاوة", color = pal.strong, fontSize = 18.sp, fontFamily = AppType.ui) },
            text = { Text("ستُحذف تلاوة سورة ${surahName(n)} بصوت ${r.name} من الهاتف، ويمكن تنزيلها مرة أخرى.", color = pal.muted, fontSize = 14.sp, lineHeight = 22.sp, fontFamily = AppType.ui) },
            confirmButton = { TextButton(onClick = { onDelete(r, n); pending = null }) { Text("حذف", color = pal.accent) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("إلغاء", color = pal.accent) } },
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("التلاوات المنزلة", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center) {
                CloseGlyph(pal.strong, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            if (items.isEmpty()) {
                Text("لا توجد تلاوات محفوظة بعد. شغّل سورة مرة واحدة فتُحفظ للاستماع بلا إنترنت.",
                    color = pal.muted, fontSize = 14.sp, lineHeight = 22.sp, fontFamily = AppType.ui,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp))
            } else {
                SettingsSection("المحفوظ · ${formatSize(total)}", pal) {
                    items.forEach { (reciter, number, bytes) ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                SurahAyahLine(name = surahName(number), number = number,
                                    before = "", after = "", color = pal.ink,
                                    fontSize = 16.sp, center = false)
                                Text("${reciter.name} · ${formatSize(bytes)}", color = pal.muted, fontSize = 12.5.sp,
                                    fontFamily = AppType.ui, modifier = Modifier.padding(top = 2.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            SettingsAction("حذف", pal) { pending = Triple(reciter, number, bytes) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

// الحجم بأرقام غربية، كيما باقي التطبيق.
internal fun formatSize(bytes: Long): String {
    val mb = bytes / 1048576.0
    if (mb >= 1.0) return String.format(java.util.Locale.US, "%.1f م.ب", mb)
    return String.format(java.util.Locale.US, "%.0f ك.ب", bytes / 1024.0)
}

/**
 * اختيار السماع من شريط الشاشة: الصفحة (افتراضي)، السورة كاملة، ولا آيات محددة.
 * نفس قشرة نوافذ التطبيق: عنوان، قسم، و صفوف — و المدى كيتعدل ب أزرار، بلا لوحة مفاتيح.
 */
@Composable
internal fun ListenScopeWindow(
    scope: String,
    from: Int,
    to: Int,
    surahName: String,
    ayahCount: Int,
    reciterName: String,
    ayahVoiceNote: String?,
    onOpenReciters: () -> Unit,
    onPick: (String) -> Unit,
    onFrom: (Int) -> Unit,
    onTo: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("السماع", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center) { CloseGlyph(pal.strong, Modifier.size(22.dp)) }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            // القارئ من هنا: نفس إعداد التطبيق (اللي ف الإعدادات)، ماشي قيمة تانية.
            SettingsSection("القارئ", pal) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("القارئ", color = pal.ink, fontSize = 16.sp, fontFamily = AppType.ui)
                        Text(reciterName, color = pal.muted, fontSize = 12.5.sp, fontFamily = AppType.ui)
                        // إلا كان القارئ ما عندوش تلاوة بالآية، كنقولو بصوت شكون غادي تتسمع —
                        // ماشي نسكتو و نسمعو صوت آخر.
                        if (ayahVoiceNote != null) {
                            Text(ayahVoiceNote, color = pal.accent, fontSize = 11.5.sp, fontFamily = AppType.ui)
                        }
                    }
                    SettingsAction("تغيير", pal) { onOpenReciters() }
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsSection("ما يُسمع", pal) {
                listOf("الصفحة", "السورة", "آيات محددة").forEach { name ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(name) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = if (name == scope) pal.accent else pal.ink, fontSize = 16.sp,
                            fontFamily = AppType.ui, modifier = Modifier.weight(1f))
                        if (name == scope) Text("مختار", color = pal.accent, fontSize = 13.sp, fontFamily = AppType.ui)
                    }
                }
            }
            if (scope == "آيات محددة") {
                Spacer(Modifier.height(14.dp))
                SettingsSection("المدى", pal) {
                    StepperRow("من الآية", from, pal, onFrom)
                    StepperRow("إلى الآية", to, pal, onTo)
                }
                Text(
                    (if (surahName.isNotEmpty()) "سورة $surahName" else "") +
                        (if (ayahCount > 0) " · $ayahCount آية" else ""),
                    color = pal.muted, fontSize = 12.sp, fontFamily = AppType.ui,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun StepperRow(label: String, value: Int, pal: Palette, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = pal.ink, fontSize = 15.sp, fontFamily = AppType.ui,
            modifier = Modifier.weight(1f))
        StepButton("−10", pal) { onChange((value - 10).coerceAtLeast(1)) }
        StepButton("−1", pal) { onChange((value - 1).coerceAtLeast(1)) }
        Text(value.toString(), color = pal.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = AppType.ui, modifier = Modifier.padding(horizontal = 10.dp))
        StepButton("+1", pal) { onChange(value + 1) }
        StepButton("+10", pal) { onChange(value + 10) }
    }
}

@Composable
private fun StepButton(text: String, pal: Palette, onClick: () -> Unit) {
    Box(Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(8.dp))
        .background(pal.barIndicator).clickable { onClick() }
        .padding(horizontal = 9.dp, vertical = 5.dp)) {
        Text(text, color = pal.accent, fontSize = 13.sp, fontFamily = AppType.ui)
    }
}
