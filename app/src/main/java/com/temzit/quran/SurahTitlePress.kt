package com.temzit.quran

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette
import com.temzit.quran.oldui.WindowLayer
import com.temzit.quran.oldui.WindowSurface

/**
 * ميزة «الضغطة المطولة على اسم السورة» وحدها ف هاد الملف: حالتها، الإيماءة، و النافذة اللي كتحل.
 * ما كتشارك حتى حالة مع القارئ: القارئ كيعطيها غير الأسطر و السور و مقاس مساحة الصفحة.
 */
internal class SurahTitlePressState {
    var surah by mutableIntStateOf(0)
    // من وين تحلّات: «السورة» إلا كانت من زر «موضوعات السورة» داخل نافذة السور، و «» إلا
    // كانت من الضغطة المطولة على اسم السورة ف الصفحة. النافذة اللي كتحل من داخل نافذة
    // كتسدّها (باش ما يبقاش جوج مرسومين فوق بعضهم)، و فاش كتسد كترجع ليها.
    var returnTo by mutableStateOf("")
    fun show(number: Int, from: String = "") { surah = number; returnTo = from }
    fun close() { surah = 0 }
}

@Composable
internal fun rememberSurahTitlePress(): SurahTitlePressState = remember { SurahTitlePressState() }

/** النافذة اللي كتحل بالضغطة المطولة، و بنفس المفتاح من زر (i) ف قائمة السور. */
@Composable
internal fun SurahTitlePressHost(state: SurahTitlePressState, surahs: List<SurahInfo>,
                                 onClosed: (String) -> Unit = {}) {
    if (state.surah > 0) {
        val s = surahs.firstOrNull { it.number == state.surah }
        // سدّ النبذة كيرجع للنافذة اللي حلّاتها (نافذة السور)، ماشي للصفحة.
        val dismiss = { val back = state.returnTo; state.close(); onClosed(back) }
        SurahThemesWindow(surahName = s?.name ?: "", surahNumber = state.surah, onDismiss = dismiss)
        BackHandler { dismiss() }
    }
}

/**
 * الإيماءة: ضغطة مطولة على سطر عنوان سورة ف الصفحة. ما كتستهلكش الحدث إلا ملي تلقى سطر عنوان،
 * فالسحب بين الصفحات ما كيتأثرش. [padTopPx] هي بلاصة الشريط العلوي، محفوظة دايما فوق الصفحة.
 */
internal fun Modifier.surahTitleLongPress(
    pages: List<PageData>,
    surahs: List<SurahInfo>,
    currentPage: () -> Int,
    box: () -> IntSize,
    padTopPx: Float,
    state: SurahTitlePressState,
): Modifier = this.pointerInput(pages, surahs) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pd = pages.getOrNull(currentPage()) ?: return@awaitEachGesture
        val b = box()
        val n = surahAtPoint(
            pd, surahs,
            w = b.width.toFloat(),
            h = b.height - padTopPx,
            x = down.position.x, y = down.position.y - padTopPx,
        )
        if (n <= 0) return@awaitEachGesture
        val longPress = awaitLongPressOrCancellation(down.id)
        if (longPress != null) {
            longPress.consume()
            state.show(n)
        }
    }
}

/**
 * رقم السورة إلا كان الضغط المطوّل واقع على سطر عنوان سورة ف الصفحة، و 0 إلا لا.
 * الحساب هو نفس حساب الرسم: نفس الصفوف، نفس علو السطر، نفس موضع الكتلة ف الوسط.
 */
private fun surahAtPoint(pd: PageData, surahs: List<SurahInfo>, w: Float, h: Float, x: Float, y: Float): Int {
    if (w <= 0f || h <= 0f) return 0
    val kind = ArrayList<Int>(pd.lines.size)
    val lineOf = ArrayList<Int>(pd.lines.size)
    for ((i, ln) in pd.lines.withIndex()) {
        if (ln.startsWith(MushafPageView.TITLE_MARK)) {
            kind.add(MushafPageView.ROW_TITLE); lineOf.add(i)
        } else {
            kind.add(if (ln == MushafPageView.BASMALA) MushafPageView.ROW_BASMALA else MushafPageView.ROW_TEXT)
            lineOf.add(i)
        }
    }
    val rowH = h / 15f
    val blockTop = (h - 15f * rowH) / 2f
    val bandH = rowH * MushafPageView.BAND_ROW_RATIO
    val bandLeft = w * MushafPageView.BAND_INSET_FRAC
    val bandRight = w - w * MushafPageView.BAND_INSET_FRAC
    if (x < bandLeft || x > bandRight) return 0
    val onPage = surahs.filter { it.page == pd.number }
    for (r in kind.indices) {
        if (kind[r] != MushafPageView.ROW_TITLE) continue
        val cy = blockTop + r * rowH + rowH / 2f
        if (y < cy - bandH / 2f || y > cy + bandH / 2f) continue
        // الاسم مكتوب ف سطر العنوان نفسه، فكنطابقو بيه. هكذا كيخدم حتى ف التوبة
        // اللي ما عندهاش سطر بسملة تحت العنوان.
        val label = pd.lines.getOrNull(lineOf[r])?.removePrefix(MushafPageView.TITLE_MARK) ?: return 0
        return onPage.firstOrNull { MushafPageView.nameFontText(it.name) == label }?.number ?: 0
    }
    return 0
}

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
private fun Section(title: String, body: String, pal: com.temzit.quran.oldui.Palette) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, color = pal.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(pal.surfaceHigh).padding(10.dp)) {
            Text(body, color = pal.ink, fontSize = 15.sp, lineHeight = 24.sp, fontFamily = AppType.ui)
        }
    }
}
