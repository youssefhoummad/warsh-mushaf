package com.temzit.quran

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
import androidx.compose.foundation.verticalScroll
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
import com.temzit.quran.oldui.SettingsAction
import com.temzit.quran.oldui.SettingsSection
import com.temzit.quran.oldui.westernNumber

/** علامة محفوظة: رقم الصفحة، اسم السورة، و أول سطر منها (المعاينة من page_meta). */
internal data class BookmarkEntry(val page: Int, val surahName: String, val preview: String)

/**
 * المقترح 10: نافذة «العلامات». قبل، العلامات كانت نقاط على المسطرة و ما كانش عندها لائحة،
 * فالمستخدم ما يقدرش يرجع لصفحة حفظها. هنا كل علامة بسطرها: السورة، أول سطر، رقم الصفحة،
 * و الضغط كيمشي للصفحة، و «حذف» كتحيدها.
 */
@Composable
internal fun BookmarksWindow(
    entries: List<BookmarkEntry>,
    onOpen: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("العلامات", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center) {
                CloseGlyph(pal.strong, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            if (entries.isEmpty()) {
                Text("لا توجد صفحات محفوظة بعد. اضغط علامة الحفظ في نافذة الصفحة لحفظ صفحة.",
                    color = pal.muted, fontSize = 14.sp, lineHeight = 22.sp, fontFamily = AppType.ui,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp))
            } else {
                SettingsSection("الصفحات المحفوظة (${westernNumber(entries.size)})", pal) {
                    entries.sortedBy { it.page }.forEach { e ->
                        Row(Modifier.fillMaxWidth().clickable { onOpen(e.page) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(e.surahName, color = pal.ink, fontSize = 16.sp, fontFamily = AppType.ui)
                                    Spacer(Modifier.width(8.dp))
                                    Text("صفحة ${westernNumber(e.page)}", color = pal.muted, fontSize = 12.5.sp,
                                        fontFamily = AppType.ui)
                                }
                                if (e.preview.isNotBlank()) {
                                    Text(e.preview, color = pal.muted, fontSize = 12.5.sp, lineHeight = 18.sp,
                                        fontFamily = AppType.quran(null), maxLines = 1,
                                        modifier = Modifier.padding(top = 3.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            SettingsAction("حذف", pal) { onDelete(e.page) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
