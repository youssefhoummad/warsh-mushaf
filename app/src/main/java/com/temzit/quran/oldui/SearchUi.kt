package com.temzit.quran.oldui

// البحث: نافذة البحث و صفحة النتائج و نافذة النظرة (الضغط المطول)، منقولة من التطبيق السابق
// (quran v105، MainActivity.kt: SearchResultsPage L3501، SearchHitRow L3531، AyahPeekWindow L3558)
// حرفيا، غير private -> internal. الجديد الوحيد هو SearchSheet: الغلاف اللي كيجمع خانة البحث و النتائج
// داخل مساحة الصفحة (التطبيق السابق كان كيديرهم فوق الصفحة بشريط الحالة).

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** The search results as a page: the count, then one row per hit. [bottomPad] keeps the last row clear of the page bar. */
@Composable
internal fun SearchResultsPage(outcome: QuranSearch.Outcome?, query: String, loaded: Boolean, loadError: String, font: FontFamily?,
                              bottomPad: Dp, modifier: Modifier = Modifier, onPeek: (Ayah) -> Unit, onOpen: (Ayah) -> Unit) {
    val pal = LocalPalette.current
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!loaded) {
            Text(if (loadError.isNotEmpty()) "تعذّر تحميل نص القرآن الكامل. أعد فتح التطبيق بعد قليل."
                else "نص القرآن الكامل قيد التحميل. أعد المحاولة بعد لحظات.",
                color = pal.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
        } else if (outcome == null || outcome.query != query) {
            CircularProgressIndicator(color = pal.accent)
        } else if (outcome.total == 0) {
            Text("لا توجد نتائج في القرآن الكامل", color = pal.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
        } else {
            Column(Modifier.fillMaxSize()) {
                val note = if (outcome.total > outcome.hits.size)
                    "تم عرض أول ${westernNumber(outcome.hits.size)} نتيجة من أصل ${westernNumber(outcome.total)}. ضيّق كلمات البحث لرؤية نتائج أقل."
                else "عدد النتائج: ${westernNumber(outcome.total)}"
                Text(note, color = pal.muted, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp))
                Text("اضغط نتيجة لفتح صفحتها، واضغط مطولاً لرؤية الآية وما قبلها وما بعدها.", color = pal.muted, fontSize = 12.sp,
                    lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp))
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 4.dp, bottom = bottomPad + 16.dp)) {
                    items(outcome.hits) { hit -> SearchHitRow(hit, font, onPeek, onOpen) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchHitRow(hit: QuranSearch.Hit, font: FontFamily?, onPeek: (Ayah) -> Unit, onOpen: (Ayah) -> Unit) {
    val pal = LocalPalette.current
    // الحدود ديال التلوين: كنبداو من الحروف، ماشي من الحركات ولا الفراغ.
    var from = hit.from.coerceIn(0, hit.snippet.length)
    var to = hit.to.coerceIn(from, hit.snippet.length)
    while (from < to && isMarkOrSpace(hit.snippet[from])) from++
    while (to > from && isMarkOrSpace(hit.snippet[to - 1])) to--
    // التلوين كيتحسب من المستطيل اللي كتحتلو الكلمة فعليا بعد ما يتلاى النص بخط ورش، ماشي من عدد الحروف:
    // هكذا الصندوق ما كيتعداش للكلمة اللي حداها.
    var highlight by remember(hit.snippet, from, to, font) { mutableStateOf<Rect?>(null) }
    val snippet = buildAnnotatedString {
        append(hit.snippet.substring(0, from))
        withStyle(SpanStyle(color = pal.accent, fontWeight = FontWeight.Bold)) {
            append(hit.snippet.substring(from, to))
        }
        append(hit.snippet.substring(to))
    }
    Surface(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp))
        .combinedClickable(onClick = { onOpen(hit.ayah) }, onLongClick = { onPeek(hit.ayah) }),
        shape = RoundedCornerShape(18.dp), color = pal.surface) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("${hit.ayah.surahName} - الآية ${westernNumber(hit.ayah.number)} · صفحة ${westernNumber(hit.ayah.page)}",
                color = pal.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Box {
                Canvas(Modifier.matchParentSize()) {
                    highlight?.let { r ->
                        // شوية توسيع (3dp) باش الديل ديال الحرف الكبير (دال «الحمد») يدخل فالصندوق:
                        // ذيل الدال كيخرج شوية على مستطيل الحرف نفسو. الجيران بعيدين بزاف على 3dp.
                        val pad = 3.dp.toPx()
                        drawRoundRect(color = pal.accent.copy(alpha = .16f),
                            topLeft = Offset(r.left - pad, r.top - pad),
                            size = Size(r.width + pad * 2f, r.height + pad * 2f),
                            cornerRadius = CornerRadius(6.dp.toPx()))
                    }
                }
                Text(snippet, color = pal.ink, fontSize = 17.sp, lineHeight = 28.sp, fontFamily = AppType.quran(font),
                    onTextLayout = { layout -> highlight = wordRect(layout, from, to) })
            }
        }
    }
}

// مستطيل الكلمة كما ترسمت فعلا: اجتماع مستطيلات حروفها (بلا الحركات و الفراغ).
private fun wordRect(layout: TextLayoutResult, from: Int, to: Int): Rect? {
    var r: Rect? = null
    for (i in from until to) {
        if (i >= layout.layoutInput.text.length) break
        if (isMarkOrSpace(layout.layoutInput.text[i])) continue
        val b = layout.getBoundingBox(i)
        r = r?.let { old ->
            Rect(minOf(old.left, b.left), minOf(old.top, b.top), maxOf(old.right, b.right), maxOf(old.bottom, b.bottom))
        } ?: b
    }
    return r
}

// حركة (تشكيل) أو فراغ: ما كيدخلش ف حدود التلوين.
private fun isMarkOrSpace(c: Char): Boolean {
    if (c == ' ' || c == '\u00A0') return true
    val t = Character.getType(c)
    return t == Character.NON_SPACING_MARK.toInt() || t == Character.ENCLOSING_MARK.toInt() || t == Character.FORMAT.toInt()
}

/**
 * The window a long press on a search result opens: the ayah before the hit, the hit itself and the ayah after it, all from
 * the same surah. The whole window is at most half the screen tall, and the text scrolls inside it when the three ayat are
 * longer than that, so the window is the smaller of "three ayat" and "half the screen".
 */
@Composable
internal fun AyahPeekWindow(ayahs: List<Ayah>, target: Ayah, font: FontFamily?, onDismiss: () -> Unit, onOpen: () -> Unit,
                            onWordTap: (Ayah, Int) -> Unit = { _, _ -> }) {
    val pal = LocalPalette.current
    val halfScreen = (LocalConfiguration.current.screenHeightDp / 2).dp
    val shown = remember(ayahs, target) {
        val inSurah = ayahs.filter { it.surah == target.surah && it.number > 0 }
        val at = inSurah.indexOfFirst { it.number == target.number }
        // A hit on the basmala row of al-Fatiha (ayah 0) is not in the numbered list: it has no ayah before it.
        val before = if (at > 0) inSurah[at - 1] else null
        val after = if (at >= 0) inSurah.getOrNull(at + 1) else inSurah.firstOrNull()
        listOfNotNull(before, target, after)
    }
    WindowLayer(onDismiss = onDismiss) { win ->
        // wrapContent = true: السطح يأخذ ارتفاع محتواه، لا ارتفاع الطبقة. بدونه كان العمود داخل السطح
        // يتمدد (fillMaxHeight) فتصير النافذة بطول الشاشة و يبقى فراغ كبير فوق الآيات.
        WindowSurface(win, "", bottomPad = 0.dp, wrapContent = true) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.fillMaxWidth().heightIn(max = halfScreen).padding(start = 22.dp, end = 22.dp, bottom = 8.dp)) {
                    // Her change: the sheet's one action now sits at the top, on the left edge of the sheet (the end side in
                    // RTL, not the start side), under the name «فتح الصفحة». The header keeps the start side.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${target.surahName} - الآية ${westernNumber(target.number)}", color = pal.accent, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, fontFamily = AppType.ui, modifier = Modifier.weight(1f))
                        TextButton(onClick = { win.close { onOpen() } }) {
                            Text("فتح الصفحة", color = pal.accent, fontSize = 16.sp, fontFamily = AppType.ui)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    // الآيات كيتدفقو متواصلين كيما الصفحة: نص واحد كيلف على السطور، و بيناتهم غير علامة صغيرة
                    // فيها رقم الآية. الآية اللي جينا ليها كتظلل بخلفية خفيفة، و الكلمة كتبقى كتتلمس.
                    val built = remember(shown, target, pal) {
                        val spans = ArrayList<Pair<Ayah, Int>>()
                        val text = androidx.compose.ui.text.buildAnnotatedString {
                            shown.forEachIndexed { index, a ->
                                if (index > 0) {
                                    pushStyle(
                                        androidx.compose.ui.text.SpanStyle(
                                            fontSize = 13.sp, color = pal.accent, fontFamily = AppType.ui,
                                        )
                                    )
                                    append("  \uFD3F${westernNumber(a.number)}\uFD3E  ")
                                    pop()
                                }
                                val start = length
                                pushStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        background = if (a.number == target.number && a.surah == target.surah)
                                            pal.accent.copy(alpha = .12f) else Color.Transparent,
                                    )
                                )
                                append(a.text)
                                pop()
                                spans.add(a to start)
                            }
                        }
                        text to spans
                    }
                    var layout by remember(built) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                    Text(built.first, color = pal.ink, fontSize = 24.sp, lineHeight = 42.sp,
                        fontFamily = AppType.quran(font), textAlign = TextAlign.Right,
                        onTextLayout = { layout = it },
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .pointerInput(built) {
                                // الضغطة الطويلة على الكلمة كتشرحها، و الضغطة القصيرة كتبقى كتشرحها زادة.
                                fun wordAtPos(pos: androidx.compose.ui.geometry.Offset) {
                                    val l = layout ?: return
                                    val offset = l.getOffsetForPosition(pos)
                                    // الكلمة الملموسة: أي آية فيها هاد الموضع، و الموضع داخلها.
                                    val hit = built.second.lastOrNull { it.second <= offset } ?: return
                                    val local = offset - hit.second
                                    if (local >= 0 && local <= hit.first.text.length) onWordTap(hit.first, local)
                                }
                                detectTapGestures(onLongPress = { wordAtPos(it) }, onTap = { wordAtPos(it) })
                            })
                }
            }
        }
    }
}

/**
 * خانة البحث و نتائجها، فوق الصفحة داخل مساحة القراءة. الخانة كتاخد التركيز فاش كتحل.
 * [onOpen] كتحل صفحة الآية، و [onPeek] كتحل نافذة النظرة (الآيات اللي قبل و بعد).
 */
@Composable
internal fun SearchSheet(
    query: String,
    onQuery: (String) -> Unit,
    outcome: QuranSearch.Outcome?,
    loaded: Boolean,
    loadError: String,
    font: FontFamily?,
    onPeek: (Ayah) -> Unit,
    onOpen: (Ayah) -> Unit,
    onClose: () -> Unit,
    /** نافذة النظرة محلولة: الكيبورد كيتخبى، و ملي كتتسد كيرجع التركيز و الكيبورد كيما كانو. */
    peekOpen: Boolean = false,
) {
    val pal = LocalPalette.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(peekOpen) {
        if (peekOpen) {
            hadFocus = true
            runCatching { focusManager.clearFocus(force = true) }
            keyboard?.hide()
        } else if (hadFocus) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
            hadFocus = false
        }
    }
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                shape = RoundedCornerShape(50), color = pal.surface, shadowElevation = 6.dp) {
                OutlinedTextField(query, onQuery, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = pal.surface, unfocusedContainerColor = pal.surface,
                        focusedBorderColor = pal.accent, unfocusedBorderColor = pal.divider, cursorColor = pal.accent,
                        focusedTextColor = pal.ink, unfocusedTextColor = pal.ink),
                    placeholder = { Text("ابحث في القرآن كله", color = pal.muted) }, trailingIcon = {
                        TextButton(onClick = onClose) { Text("إغلاق", color = pal.accent) }
                    })
            }
        }
        if (query.isNotBlank()) {
            SearchResultsPage(outcome, query, loaded = loaded, loadError = loadError, font = font,
                bottomPad = 0.dp, modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
                onPeek = onPeek, onOpen = onOpen)
        }
    }
}
