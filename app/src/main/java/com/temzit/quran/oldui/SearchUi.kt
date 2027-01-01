package com.temzit.quran.oldui

// البحث: نافذة البحث و صفحة النتائج و نافذة النظرة (الضغط المطول)، منقولة من التطبيق السابق
// (quran v105، MainActivity.kt: SearchResultsPage L3501، SearchHitRow L3531، AyahPeekWindow L3558)
// حرفيا، غير private -> internal. الجديد الوحيد هو SearchSheet: الغلاف اللي كيجمع خانة البحث و النتائج
// داخل مساحة الصفحة (التطبيق السابق كان كيديرهم فوق الصفحة بشريط الحالة).

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * نتائج البحث كما ف التصميم: عدّاد «نص الآيات (N)» بالذهبي على اليمين، من بعد صف لكل نتيجة،
 * و خط رقيق بين الصفوف. بلا سطور تلميح (التصميم ما فيهاش).
 */
@Composable
internal fun SearchResultsPage(outcome: QuranSearch.Outcome?, query: String, loaded: Boolean, loadError: String, font: FontFamily?,
                              bottomPad: Dp, modifier: Modifier = Modifier, onPeek: (Ayah) -> Unit, onOpen: (Ayah) -> Unit,
                              currentSurah: Int = 0, currentSurahName: String = "") {
    // المقترح 6 (ج): نطاق البحث، المصحف كامل ولا السورة اللي كتقرا.
    var inSurahOnly by remember(query, currentSurah) { mutableStateOf(false) }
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
            val hits = if (inSurahOnly && currentSurah > 0) outcome.hits.filter { it.ayah.surah == currentSurah } else outcome.hits
            Column(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    // شريحة النطاق فوق النتائج.
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ScopeChip("في المصحف", !inSurahOnly, pal, true) { inSurahOnly = false }
                        Spacer(Modifier.width(6.dp))
                        ScopeChip("في السورة الحالية", inSurahOnly, pal, currentSurah > 0) { inSurahOnly = true }
                    }
                    // العدّاد: على اليمين، بالذهبي، بالأرقام الغربية داخل قوسين.
                    Text("نص الآيات (${westernNumber(hits.size)})", color = pal.gold, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, fontFamily = AppType.ui, textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp))
                }
                LazyColumn(Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 0.dp, bottom = bottomPad + 16.dp)) {
                    items(hits) { hit ->
                        SearchHitRow(hit, font, query, onPeek, onOpen)
                        HorizontalDivider(color = pal.divider, thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchHitRow(hit: QuranSearch.Hit, font: FontFamily?, query: String,
                          onPeek: (Ayah) -> Unit, onOpen: (Ayah) -> Unit) {
    val pal = LocalPalette.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp)
            // المقترح 6 (ب): اللمس كيحل نافذة المعاينة، و «فتح الصفحة» اللي فيها كتنقل للصفحة.
            // قبل، اللمس كان كيقفز للصفحة قبل ما يتحقق القارئ من النتيجة.
            .clickable { onPeek(hit.ayah) },
            verticalAlignment = Alignment.CenterVertically) {
            // العدسة ف حد الصف على اليمين.
            SearchGlyph(pal.muted, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            // اسم السورة بخط عريض، و تحته رقم الآية.
            // اسم السورة لاصق ف اليمين حدا العدسة (Start ف RTL)، ماشي ف حد العمود من اليسار.
            Column(Modifier.width(94.dp), horizontalAlignment = Alignment.Start) {
                Text(hit.ayah.surahName, color = pal.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    fontFamily = AppType.ui, maxLines = 1, textAlign = TextAlign.Start)
                Text("آية ${westernNumber(hit.ayah.number)}", color = pal.muted, fontSize = 12.sp,
                    fontFamily = AppType.ui, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            // بداية الآية، مقطوعة بـ«…» ف حد السطر.
            // المقترح 6 (أ): الكلمة المطابقة مظللة داخل سطر النتيجة.
            val marked = remember(hit, query) { highlightMatch(hit.ayah.text, query, pal.accent) }
            Text(marked, color = pal.ink, fontSize = 18.sp, lineHeight = 26.sp,
                fontFamily = AppType.quran(font), maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            // سهم «‹» على اليسار.
            ChevronLeftGlyph(pal.muted, Modifier.size(18.dp), strokeDp = 1.6f)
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
 * شاشة البحث كما ف تصميم المستخدم: رأس فيه «بحث» و سهم رجوع على اليمين، خانة مدوّرة فيها
 * العدسة على اليمين و «×» على اليسار كتفرّغ الكلمات، من بعد عدّاد «نص الآيات (N)» بالذهبي،
 * و صف لكل نتيجة: اسم السورة بخط عريض و تحته «آية N»، و بداية الآية مقطوعة بـ«…»،
 * و عدسة ف حد الصف على اليمين، و سهم «‹» على اليسار، و خط رقيق بين الصفوف.
 * الشاشة كتحل خاوية: بلا نص إرشادي ف الخانة و بلا سطر تلميح تحتها (طلب المستخدم).
 * [onOpen] كتحل صفحة الآية، و [onPeek] كتحل نافذة النظرة (الضغط المطول).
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
    currentSurah: Int = 0,
    currentSurahName: String = "",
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
    // الشاشة كتسد الصفحة: كل لمسة كتوقف هنا، حتى فالبلاصة الخاوية. بلا هاد السطر اللمسة
    // كتعدي للصفحة اللي تحت (AndroidView) و كتحل شرح كلمة على شاشة ما فيها حتى كلمة.
    Column(Modifier.fillMaxSize().background(pal.bg)
        .pointerInput(Unit) { detectTapGestures { } }) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            // الرأس: سهم الرجوع ف اليمين و «بحث» حده.
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(pal.surfaceHigh)
                    .clickable { onClose() }.semantics { contentDescription = "رجوع" },
                    contentAlignment = Alignment.Center) {
                    ChevronRightGlyph(pal.accent, Modifier.size(20.dp), strokeDp = 2.2f)
                }
                Spacer(Modifier.width(10.dp))
                Text("بحث", color = pal.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = AppType.ui)
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            // الخانة: العدسة على اليمين داخل الخانة، و «×» على اليسار كتفرّغها. بلا نص إرشادي.
            Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                shape = RoundedCornerShape(50), color = pal.surface, shadowElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SearchGlyph(pal.muted, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        // النص كيبدا من اليمين حدا العدسة (Start ف RTL)، ماشي من اليسار حدا «×».
                        textStyle = TextStyle(color = pal.ink, fontSize = 17.sp, fontFamily = AppType.ui,
                            textAlign = TextAlign.Start),
                        cursorBrush = SolidColor(pal.accent),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    if (query.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(26.dp).clip(CircleShape).background(pal.divider)
                            .clickable { onQuery("") }.semantics { contentDescription = "مسح" },
                            contentAlignment = Alignment.Center) {
                            CloseGlyph(pal.surface, Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
        if (query.isNotBlank()) {
            SearchResultsPage(outcome, query, loaded = loaded, loadError = loadError, font = font,
                bottomPad = 0.dp, modifier = Modifier.fillMaxWidth().weight(1f),
                onPeek = onPeek, onOpen = onOpen,
                currentSurah = currentSurah, currentSurahName = currentSurahName)
        }
    }
}

/** شريحة نطاق البحث: «في المصحف» / «في السورة الحالية» (المقترح 6 ج). */
@Composable
private fun ScopeChip(label: String, chosen: Boolean, pal: Palette, enabled: Boolean, onClick: () -> Unit) {
    val bg = if (chosen) pal.accent else pal.surfaceHigh
    val fg = if (chosen) pal.onAccent else if (enabled) pal.ink else pal.muted
    Box(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(bg)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 13.sp, fontFamily = AppType.ui)
    }
}

/**
 * الكلمة المطابقة مظللة داخل سطر النتيجة (المقترح 6 أ). البحث كيتجاهل التشكيل، donc كنقارنو
 * النص بلا حركات: كنشيلو الحركات من الطرفين و كنحسبو المواضع ف النص الأصلي.
 */
internal fun highlightMatch(text: String, query: String, accent: Color): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    // نسخة بلا حركات، و خريطة من كل موضع فيها لموضعو ف الأصل.
    val stripped = StringBuilder()
    val map = ArrayList<Int>(text.length)
    for (i in text.indices) {
        val c = text[i]
        if (isMarkOrSpace(c)) continue
        stripped.append(c)
        map.add(i)
    }
    val hay = stripped.toString()
    val needle = q.filter { !isMarkOrSpace(it) }
    if (needle.isEmpty()) return AnnotatedString(text)
    val at = hay.indexOf(needle)
    if (at < 0) return AnnotatedString(text)
    val from = map[at]
    val to = map[minOf(at + needle.length - 1, map.size - 1)] + 1
    return buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(background = accent.copy(alpha = 0.28f)), from, minOf(to, text.length))
    }
}
