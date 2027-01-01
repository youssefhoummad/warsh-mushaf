package com.temzit.quran

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.temzit.quran.oldui.Ayah
import com.temzit.quran.oldui.AyahPeekWindow
import com.temzit.quran.oldui.Palette
import com.temzit.quran.oldui.QuranSearch
import com.temzit.quran.oldui.SearchGlyph
import com.temzit.quran.oldui.SearchSheet
import java.io.File

/**
 * ميزة «البحث» وحدها ف هاد الملف: حالتها، زرّها ف الشريط العلوي، خانتها و نتائجها، و نافذة النظرة.
 * القارئ كيعطيها غير (الآية اللي بغى يفتحها) و (الكلمة اللي تلمست) و ما كيشارك معاها حتى حالة.
 */
internal class SearchState {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var ayahs by mutableStateOf<List<Ayah>>(emptyList())
    var outcome by mutableStateOf<QuranSearch.Outcome?>(null)
    var error by mutableStateOf("")
    var peek by mutableStateOf<Ayah?>(null)
    var font by mutableStateOf<FontFamily?>(null)

    // المستخدم بغا البحث يتفكّر: فاش كيرجع للبحث كيلقى آخر كلمات كتب و نتائجها.
    // بحث واحد كيتفكّر، ماشي ليستة تاريخ.
    fun toggle() { open = !open }

    fun close() {
        // الكلمات و النتائج كيبقاو: البحث كيتفكّر فاش كيتفتح من جديد.
        open = false
        peek = null
    }
}

/**
 * حالة البحث مع تحميل النص و فهرسته: نفس المسار اللي كان ف القارئ، منقول هنا بلا تغيير.
 * النص كيتقرا من الحزمة مرة واحدة، و الفهرس كيتجهز ف الخلفية قبل أول حرف.
 */
@Composable
internal fun rememberSearchState(context: Context): SearchState {
    val font = remember(context) {
        val f = File(MushafPack.dir(context), "UthmanicWarsh-v-3.0.ttf")
        if (f.isFile) runCatching { FontFamily(Font(f)) }.getOrNull() else null
    }
    val state = remember(context) { SearchState().also { it.font = font } }
    LaunchedEffect(state.open) {
        if (!state.open || state.ayahs.isNotEmpty() || state.error.isNotEmpty()) return@LaunchedEffect
        if (!MushafRepository.hasText(context)) {
            state.error = "حزمة النص الجديدة (الإصدار 2) غير مثبتة. ثبِّت الحزمة الجديدة ليعمل البحث."
            return@LaunchedEffect
        }
        state.ayahs = withContext(Dispatchers.Default) { MushafRepository.loadAyahs(context) }
        withContext(Dispatchers.Default) { QuranSearch.warmUp(state.ayahs) }
    }
    LaunchedEffect(state.query, state.open) {
        if (!state.open || state.query.isBlank() || state.ayahs.isEmpty()) { state.outcome = null; return@LaunchedEffect }
        val q = state.query
        state.outcome = withContext(Dispatchers.Default) { QuranSearch.search(state.ayahs, q) }
    }
    return state
}

/** صفحة البحث و نافذة النظرة. [onOpenAyah] كتفتح صفحة الآية، و [onWordTap] كتشرح الكلمة. */
@Composable
internal fun SearchOverlay(
    state: SearchState,
    onOpenAyah: (Ayah) -> Unit,
    onWordTap: (Ayah, Int) -> Unit,
    currentSurah: Int = 0,
    currentSurahName: String = "",
) {
    if (state.open) {
        SearchSheet(
            query = state.query,
            onQuery = { state.query = it },
            outcome = state.outcome,
            loaded = state.ayahs.isNotEmpty(),
            loadError = state.error,
            font = state.font,
            onPeek = { state.peek = it },
            onOpen = { ayah -> onOpenAyah(ayah) },
            onClose = { state.close() },
            currentSurah = currentSurah,
            currentSurahName = currentSurahName,
            peekOpen = state.peek != null,
        )
    }
    state.peek?.let { target ->
        AyahPeekWindow(state.ayahs, target, state.font,
            onDismiss = { state.peek = null },
            onOpen = { onOpenAyah(target) },
            onWordTap = onWordTap)
    }
    BackHandler(enabled = state.peek != null || state.open) {
        if (state.peek != null) state.peek = null else state.close()
    }
}

/** زر البحث ف الشريط العلوي، ف نفس بلاصته و نفس شكل الأيقونة. */
@Composable
internal fun SearchButton(state: SearchState, pal: Palette, modifier: Modifier = Modifier) {
    Box(
        modifier.size(Dp(48f)).clip(CircleShape)
            .clickable { state.toggle() }
            .semantics { contentDescription = "بحث" },
        contentAlignment = Alignment.Center,
    ) {
        SearchGlyph(pal.accent, Modifier.size(Dp(22f)))
    }
}

