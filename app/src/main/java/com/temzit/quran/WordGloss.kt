package com.temzit.quran

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface

/**
 * ميزة «شرح الكلمة» وحدها ف هاد الملف: حالتها، النافذة، و القرار على أي كلمة تنفتح.
 * البحث كيعطيها غير (الآية، موضع الحرف)، و هي كتحسب الكلمة و رقمها من نفس ترقيم ملف الشرح.
 */
internal class GlossState {
    var target by mutableStateOf<Triple<Ayah, Int, String>?>(null)

    fun open(ayah: Ayah, offset: Int) {
        val word = wordAt(ayah.text, offset)
        if (word.isNotEmpty()) target = Triple(ayah, wordNumberAt(ayah.text, offset), word)
    }

    fun close() { target = null }
}

@Composable
internal fun rememberGlossState(): GlossState = remember { GlossState() }

@Composable
internal fun GlossOverlay(state: GlossState) {
    val context = LocalContext.current
    state.target?.let { (a, wordNumber, word) ->
        val meaning = remember(a, wordNumber) { LocalExtras.gloss(context, a.surah, a.number, wordNumber) }
        GlossWindow(word = word, surahName = a.surahName, surahNumber = a.surah, ayahNumber = a.number, meaning = meaning,
            onDismiss = { state.close() })
        BackHandler { state.close() }
    }
}

/**
 * نافذة شرح كلمة: الكلمة في عنوانها و شرحها تحتها، من ملف شرح الغريب.
 * كلمة بلا شرح كتقول «لا يوجد شرح لهذه الكلمة» و ما كتخمّنش.
 */
@Composable
internal fun GlossWindow(word: String, surahName: String, surahNumber: Int, ayahNumber: Int, meaning: String?, onDismiss: () -> Unit) {
    val pal = LocalPalette.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    WindowLayer(onDismiss = onDismiss) { win ->
        WindowSurface(win, "", bottomPad = 0.dp, wrapContent = true) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(horizontal = 20.dp, vertical = 4.dp)) {
                // اسم السورة بخط أسماء السور، و الباقي بخط الواجهة.
                SurahAyahLine(name = surahName, number = surahNumber, before = "سورة ",
                    after = " - الآية $ayahNumber", color = pal.muted, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(), center = false)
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
