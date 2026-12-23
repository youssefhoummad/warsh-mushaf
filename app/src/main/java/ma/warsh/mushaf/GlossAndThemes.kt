package ma.warsh.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.warsh.mushaf.oldui.AppType
import ma.warsh.mushaf.oldui.LocalPalette
import ma.warsh.mushaf.oldui.WindowLayer
import ma.warsh.mushaf.oldui.WindowSurface

/**
 * نافذة موضوعات السورة: النوع و النبذة و الموضوعات و المقاصد، من ملف التطبيق السابق نفسه.
 * النافذة على ارتفاع محتواها (wrapContent)، و إن طال النص يتمرر داخلها.
 */
@Composable
internal fun SurahThemesWindow(surahName: String, surahNumber: Int, onDismiss: () -> Unit) {
    val pal = LocalPalette.current
    val context = LocalContext.current
    val info = remember(surahNumber) { LocalExtras.surah(context, surahNumber) }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
    WindowLayer(onDismiss = onDismiss) { win ->
        WindowSurface(win, "", bottomPad = 0.dp, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text("سورة $surahName", color = pal.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    fontFamily = AppType.ui, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                if (info == null || info.isEmpty) {
                    Text("لا توجد موضوعات محفوظة لهذه السورة.", color = pal.muted, fontSize = 15.sp,
                        fontFamily = AppType.ui, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        textAlign = TextAlign.Center)
                } else {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        if (info.type.isNotEmpty()) {
                            Text(info.type, color = pal.gold, fontSize = 14.sp, fontFamily = AppType.ui,
                                modifier = Modifier.padding(bottom = 6.dp))
                        }
                        if (info.intro.isNotEmpty()) Section("نبذة عنها", info.intro, pal)
                        if (info.topics.isNotEmpty()) Section("موضوعاتها", info.topics, pal)
                        if (info.purposes.isNotEmpty()) Section("مقاصدها", info.purposes, pal)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, body: String, pal: ma.warsh.mushaf.oldui.Palette) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, color = pal.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(pal.surfaceHigh).padding(10.dp)) {
            Text(body, color = pal.ink, fontSize = 15.sp, lineHeight = 24.sp, fontFamily = AppType.ui)
        }
    }
}

/**
 * نافذة شرح كلمة: الكلمة في عنوانها و شرحها تحتها، من ملف شرح الغريب.
 * كلمة بلا شرح كتقول «لا يوجد شرح لهذه الكلمة» و ما كتخمّنش.
 */
@Composable
internal fun GlossWindow(word: String, surahName: String, ayahNumber: Int, meaning: String?, onDismiss: () -> Unit) {
    val pal = LocalPalette.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    WindowLayer(onDismiss = onDismiss) { win ->
        WindowSurface(win, "", bottomPad = 0.dp, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text("سورة $surahName - الآية $ayahNumber", color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
                Spacer(Modifier.height(6.dp))
                Text(word, color = pal.accent, fontSize = 24.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
                    fontFamily = AppType.ui)
                Spacer(Modifier.height(8.dp))
                if (meaning.isNullOrBlank()) {
                    Text("لا يوجد شرح لهذه الكلمة.", color = pal.muted, fontSize = 15.sp, fontFamily = AppType.ui)
                } else {
                    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight - 120.dp).verticalScroll(rememberScrollState())) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(pal.surfaceHigh).padding(10.dp)) {
                            Text(meaning, color = pal.ink, fontSize = 16.sp, lineHeight = 26.sp, fontFamily = AppType.ui)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
