package com.temzit.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temzit.quran.oldui.AppType
import com.temzit.quran.oldui.LocalPalette

/**
 * هوامش القارئ: اسم السورة و رقم الصفحة ف الهامش الأيمن (جهة البداية)، و زروا سرعة الدوزان
 * الأوتوماتيكي ف الهامش الأيسر.
 *
 * كلشي كيت رسم داخل هامش الصفحة نفسه (5% من العرض من كل جهة، نفس اللي كتخليه الصفحة للأسطر)،
 * فما كاين حتى شي حاجة فوق نص الآيات. الملف بوحدو: ما كيمسش لا رسم الصفحة لا السطور لا الخط.
 */

/** هامش الصفحة: نفس النسبة اللي كتستعملها الصفحة (mx = 5% من العرض). */
internal const val PAGE_MARGIN_FRACTION = 0.05f

/**
 * عمود السرعة أوسع من هامش الاسم: الزر خاصو يبان و يتلمس. البلاصة الخاوية ف كل جهة =
 * 5% ديال الشاشة (برا الصفحة) + 5% ديال عرض الصفحة (الهامش الداخلي) = شي 9.5%، و لكن
 * الزر بحدودو و ضغطو كيقرب بزاف من أول حرف. 8% كتخلي شي 13dp خاوية بين الزر و النص،
 * و الزر كيبقى عريض (68dp) و عالي (44dp).
 */
internal const val SPEED_COLUMN_FRACTION = 0.08f

/** أقصى درجة ف الدوزان: 20. */
internal const val MAX_STEP = 20

/**
 * حالة الدوزان الأوتوماتيكي: واقف، و خمسة درجات للسرعة.
 * كل درجة = قداش كتوقف الصفحة قبل ما تدوز للّي من بعدها.
 */
internal class AutoScrollState {
    var active by mutableStateOf(false)
    // السحب بالإصبع كيوقّف الزحف مؤقتا (بلا ما يطفي الدوزان)، و من بعد ما يتسنّد كيرجع.
    var paused by mutableStateOf(false)
    // كتبدا من 5: قريبة من قراية عادية، و من تما 15 درجة فوق و 4 تحت.
    var step by mutableIntStateOf(5)

    /**
     * سرعة الدوزان ف الأفقي: بكسل ف الثانية. كل درجة كتزيد 40 بكسل/ثانية:
     * 1 = 14 (بطيئة بزاف)، 5 = 174، 10 = 374، 20 = 774 (شي تلاتة سطور ف الثانية).
     */
    fun pxPerSecond(): Float = 14f + (step - 1) * 40f

    /** أي ضغطة على زر سرعة كتشغّل الدوزان (إلا كان واقف) و كتبدل الدرجة. */
    fun faster() { active = true; paused = false; if (step < MAX_STEP) step++ }
    fun slower() { active = true; if (step > 1) step-- }
    fun toggle() { active = !active; paused = false }
    // التشغيل كيحيّد أي وقفة ديال الإصبع، و إلا بقى الزر كيشغّل و ما كيمشيش والو.
    fun play() { paused = false; active = true }
    fun stop() { active = false }
}

@Composable
internal fun rememberAutoScrollState(): AutoScrollState = remember { AutoScrollState() }

/** نص عمودي (مدوّر 90°): اسم السورة كيتقرا من فوق لتحت ف الهامش الضيق. */
@Composable
internal fun VerticalText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontFamily: FontFamily? = null,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Text(text, color = color, fontSize = fontSize, maxLines = 1, softWrap = false,
                fontFamily = fontFamily ?: AppType.ui, textAlign = TextAlign.Center)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val p = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Constraints.Infinity))
        layout(p.height, p.width) {
            p.placeWithLayer(0, 0) {
                // 90: النص كيتقرا من فوق لتحت (البداية ف فوق). جربنا -90 و الطرحة ورات
                // العكس (كيتقرا من تحت لفوق)، فرجعناها.
                rotationZ = 90f
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = p.height.toFloat()
            }
        }
    }
}

/**
 * نص أفقي كيصغّر حتى يدخل ف عرض الهامش: الهامش ف الأفقي ضيق (5% من العرض)، و الاسم الطويل
 * بحال «الإنشقاق» ما كيدخلش ب 17sp. كيبدا من الحجم الكبير و كينقص نصف نقطة كل مرة حتى
 * يدخل، و ما كينزلش تحت الحد الأدنى.
 */
@Composable
internal fun FitText(
    text: String,
    color: Color,
    maxSp: Float,
    minSp: Float,
    fontFamily: FontFamily? = null,
    modifier: Modifier = Modifier,
) {
    var size by remember(text, maxSp) { mutableStateOf(maxSp.sp) }
    Text(
        text,
        color = color,
        fontSize = size,
        maxLines = 1,
        softWrap = false,
        fontFamily = fontFamily ?: AppType.ui,
        textAlign = TextAlign.Center,
        onTextLayout = { r ->
            // didOverflowWidth كتضرب غير إلا كان النص محصور ف عرض الهامش.
            if (r.didOverflowWidth && size.value > minSp) size = (size.value - 0.5f).sp
        },
        modifier = modifier,
    )
}

/**
 * الهوامش فوق الصفحة: الاسم و الرقم ف اليمين، و السرعة ف اليسار.
 * كل شي كيت رسم ف عرض الهامش بوحدو (5% من عرض الشاشة) و ما كيدخلش على النص.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderMargins(
    surahName: String,
    pageNumber: Int,
    auto: AutoScrollState,
    showSpeed: Boolean,
    // كلشي كيبان و كيتخبى بلمسة على الصفحة.
    visible: Boolean = true,
    // خط أسماء السور (surah-name.ttf) إلا كان واجد: نفس خط الزخرفة فالورقة.
    nameFont: FontFamily? = null,
    // ف الأفقي: الاسم ف فوق الهامش و الرقم ف التحت، بجوج أفقيين و ماشي مدوّرين (طلب المستعمل).
    horizontal: Boolean = false,
    // ف الأفقي ما كاينش نظام النوافذ (النوافذ عمودية بوحدها)، فهادولي كيكونو null و الهامش
    // كيبقى عرض بوحدو بلا شي إيماءة ميتة.
    onOpenSurah: (() -> Unit)? = null,
    onOpenPage: (() -> Unit)? = null,
    onOpenHizb: (() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    val margin = PAGE_MARGIN_FRACTION
    if (!visible) return
    // كلشي ف الهامش بشفافية 60%: ما كيغلبش على نص المصحف.
    Box(Modifier.fillMaxSize().alpha(0.6f)) {
        // الهامش الأيمن = جهة البداية ف RTL.
        if (horizontal) Column(
            // الشريطان كيدوزو فوق الصفحة، فالاسم و الرقم كيبقاو برا مساحتهم باش ما يتغطاوش.
            Modifier.fillMaxHeight().fillMaxWidth(margin).align(Alignment.CenterStart)
                .statusBarsPadding().navigationBarsPadding()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // الاسم ف فوق الهامش، أفقي، و بحجم كيدخل ف العرض.
            FitText(MushafPageView.nameFontText(surahName), pal.ink, 17f, 6.5f, nameFont,
                Modifier.then(if (onOpenSurah != null) Modifier.clickable { onOpenSurah() } else Modifier)
                    .androidxSemantics("السورة"))
            // الرقم ف التحت، أفقي، 14sp.
            Text("$pageNumber", color = pal.ink, fontSize = 14.sp, maxLines = 1,
                softWrap = false, fontFamily = AppType.ui, textAlign = TextAlign.Center,
                modifier = Modifier.then(
                    if (onOpenPage != null) Modifier.combinedClickable(
                        onClick = onOpenPage,
                        onLongClick = onOpenHizb ?: onOpenPage,
                    ) else Modifier
                ).androidxSemantics("الصفحة"))
        } else Column(
            Modifier.fillMaxHeight().fillMaxWidth(margin).align(Alignment.CenterStart),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // الاسم بنفس خط الزخرفة: nameFontText كيعطي المفتاح اللي كيشعل الرسمة المزخرفة.
            // الاسم بوحدو كيكبر (طلب المستعمل): 17sp. الرقم كيبقى 14sp.
            VerticalText(MushafPageView.nameFontText(surahName), pal.ink, 17.sp, nameFont,
                Modifier.then(if (onOpenSurah != null) Modifier.clickable { onOpenSurah() } else Modifier)
                    .androidxSemantics("السورة"))
            Spacer(Modifier.height(26.dp))
            // رقم الصفحة: ضغطة كتحل نافذة الصفحة، و ضغطة طويلة كتحل نافذة الحزب
            // (هو المدخل الوحيد اللي بقى للحزب من بعد ما تحيّد الشريط السفلي).
            // الرقم كيتقرا من فوق لتحت، بنفس اتجاه الاسم (كان أفقيا و الاسم مدوّر).
            VerticalText("$pageNumber", pal.ink, 14.sp, null,
                Modifier.then(
                    if (onOpenPage != null) Modifier.combinedClickable(
                        onClick = onOpenPage,
                        onLongClick = onOpenHizb ?: onOpenPage,
                    ) else Modifier
                ).androidxSemantics("الصفحة"))
        }
        // الهامش الأيسر: سرعة الدوزان — ف الأفقي وحده. ف العمودي الصفحة كتعمر الشاشة و
        // ما كاينش دوزان، فالهامش كيبقى خاوي.
        if (showSpeed) Column(
            Modifier.fillMaxHeight().fillMaxWidth(SPEED_COLUMN_FRACTION).align(Alignment.CenterEnd),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MarginButton("+", auto.step < MAX_STEP, "أسرع", size = 38.dp, glyph = 18.sp) { auto.faster() }
            Spacer(Modifier.height(20.dp))
            // وسط الهامش: زر الدوزان الواحد (تشغيل / إيقاف). رقم الدرجة تحيّد.
            ToggleButton(auto)
            Spacer(Modifier.height(20.dp))
            MarginButton("−", auto.step > 1, "أبطأ", size = 38.dp, glyph = 18.sp) { auto.slower() }
        }
    }
}

/**
 * زر ف الهامش: دايرة 46dp، أضيق من المستطيل اللي كان قبل (كان كيعمر العمود كامل = 64dp)،
 * و العلامة 22sp بحد ذهبي رقيق. مساحة اللمس هي الدايرة كاملة (46dp).
 */
@Composable
private fun MarginButton(
    label: String,
    enabled: Boolean,
    description: String,
    size: androidx.compose.ui.unit.Dp = 46.dp,
    glyph: androidx.compose.ui.unit.TextUnit = 22.sp,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (enabled) pal.surfaceHigh else pal.surfaceHigh.copy(alpha = 0.5f))
            // حد رقيق بالذهبي: بلا حد الزر كيذوب ف لون الورقة و كيبان غير الرمز الصغير.
            .border(1.dp, if (enabled) pal.accent.copy(alpha = 0.45f) else pal.divider, CircleShape)
            .clickable(enabled = enabled) { onClick() }
            .androidxSemantics(description),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) pal.accent else pal.muted.copy(alpha = 0.5f),
            fontSize = glyph, fontFamily = AppType.ui, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * زر الدوزان الواحد: ضغطة كتشغّل، و ضغطة أخرى كتوقف. الأيقونة كتتبدل مع الحالة.
 * الرسم مؤقت (مثلث / مربع) حتال ما يوصل الرسم اللي غادي يعطينا: كيتبدل غير ف ToggleIcon.
 */
@Composable
private fun ToggleButton(auto: AutoScrollState) {
    val pal = LocalPalette.current
    val running = auto.active
    Box(
        Modifier.size(46.dp).clip(CircleShape)
            .background(pal.surfaceHigh)
            .border(1.dp, pal.accent.copy(alpha = 0.45f), CircleShape)
            .clickable { if (running) auto.stop() else auto.play() }
            .androidxSemantics(if (running) "إيقاف" else "تشغيل"),
        contentAlignment = Alignment.Center,
    ) {
        ToggleIcon(running)
    }
}

/**
 * رسم المستعمل: Tabler square-rounded-chevrons-down، نسختين كما عطاهم (24x24).
 * واقف = المخطط، خدام = المعمّر. اللون ديال التطبيق كيتحط بالـtint، ماشي برسم جديد.
 */
@Composable
private fun ToggleIcon(running: Boolean) {
    val pal = LocalPalette.current
    androidx.compose.foundation.Image(
        painter = painterResource(
            if (running) R.drawable.ic_autoscroll_running else R.drawable.ic_autoscroll_stopped
        ),
        contentDescription = null,
        colorFilter = ColorFilter.tint(pal.accent),
        modifier = Modifier.size(22.dp),
    )
}

/** تسمية للفحص و لقارئ الشاشة: كل عنصر ف الهامش عندو سمية. */
internal fun Modifier.androidxSemantics(description: String): Modifier =
    this.then(Modifier.semantics { contentDescription = description })
