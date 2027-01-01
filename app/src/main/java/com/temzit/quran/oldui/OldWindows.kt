package com.temzit.quran.oldui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.pm.PackageManager
import android.widget.Toast
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberUpdatedState
import com.temzit.quran.HizbInfo
import com.temzit.quran.MushafPageView
import com.temzit.quran.MushafRepository
import com.temzit.quran.SurahAyahLine
import com.temzit.quran.SurahNameText
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.window.DialogWindowProvider
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density

internal class Palette(
    val bg: Color, val surface: Color, val surfaceHigh: Color, val divider: Color,
    val ink: Color, val strong: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val gold: Color,
    val ornament: Color, val ornamentText: Color,
    val favBadge: Color, val onFavBadge: Color, val surahBadge: Color, val onSurahBadge: Color,
    val ruler: Color, val rulerTick: Color,
    // Green of the reading-tracking sheet: microphone and start button.
    val go: Color, val onGo: Color,
    // Brown of the "ابدأ الآن" buttons, with white text and icon.
    val brown: Color, val onBrown: Color,
    // Bottom bar (hizb, page, surah): its own tone, a thin top line, the muted item text and the selected pill.
    val bottomBar: Color, val bottomBarLine: Color, val barMuted: Color, val barIndicator: Color,
    // Review marks: an unclear word (gray) and a word heard wrong (red).
    val unsure: Color, val wrong: Color,
)

// Light values are the original colors of the app, except the bottom bar, which is a darker warm tone so it stands off the page.

internal val LightPalette = Palette(
    bg = Color(0xFFFDFBF7), surface = Color(0xFFFDFBF7), surfaceHigh = Color(0xFFF1ECE1), divider = Color(0xFFE3D7C4),
    ink = Color(0xFF2E2A24), strong = Color(0xFF0B0905), muted = Color(0xFFADA9A1),
    accent = Color(0xFF81592A), onAccent = Color(0xFFFDFBF7), gold = Color(0xFFA38158),
    ornament = Color(0xFFA38158), ornamentText = Color(0xFF81592A),
    favBadge = Color(0xFFEDCFAA), onFavBadge = Color(0xFF2E2A24), surahBadge = Color(0xFFC7A880), onSurahBadge = Color(0xFF2E2A24),
    ruler = Color(0xFFAAD2AC), rulerTick = Color(0xFF829B81),
    go = Color(0xFF2E8B4E), onGo = Color(0xFFFFFFFF),
    brown = Color(0xFF7A4F26), onBrown = Color(0xFFFFFFFF),
    bottomBar = Color(0xFFF0E9DC), bottomBarLine = Color(0xFFE3D7C4), barMuted = Color(0xFF6E685E), barIndicator = Color(0xFFFDFBF7),
    unsure = Color(0xFF8E8E8E), wrong = Color(0xFFC62828),
)

// Dark values are sampled from the reference screenshot.

// Dark values are sampled from the reference screenshot.
internal val DarkPalette = Palette(
    bg = Color(0xFF1D1C1B), surface = Color(0xFF363233), surfaceHigh = Color(0xFF4B423D), divider = Color(0xFF242424),
    ink = Color(0xFFF9F9F9), strong = Color(0xFFF9F9F9), muted = Color(0xFFC3B3A8),
    accent = Color(0xFFBFA289), onAccent = Color(0xFF1D1C1B), gold = Color(0xFFBFA289),
    ornament = Color(0xFF8A7558), ornamentText = Color(0xFFA08C73),
    favBadge = Color(0xFFE0C9A6), onFavBadge = Color(0xFF1D1C1B), surahBadge = Color(0xFF665B52), onSurahBadge = Color(0xFFF9F9F9),
    ruler = Color(0xFF4B423D), rulerTick = Color(0xFFBFA289),
    go = Color(0xFF5CBE85), onGo = Color(0xFF102015),
    brown = Color(0xFF7D5A36), onBrown = Color(0xFFFFFFFF),
    bottomBar = Color(0xFF363233), bottomBarLine = Color(0xFF4B423D), barMuted = Color(0xFFC3B3A8), barIndicator = Color(0xFF4B423D),
    unsure = Color(0xFF9A9A9A), wrong = Color(0xFFEF5350),
)

internal val LocalPalette = staticCompositionLocalOf { LightPalette }

// Corner radius shared by the reader windows (surah, settings) and the 3-dots menu.

// Corner radius shared by the reader windows (surah, settings) and the 3-dots menu.
private val WindowCorner = 34.dp

// The dim behind an open window: the same weight the dialog windows had, so a window reads the same either way.

// The dim behind an open window: the same weight the dialog windows had, so a window reads the same either way.
private val ScrimColor = Color(0x99000000)

// One height for the three pickers, the tallest of them, so the sheet does not change size when she switches.

// One height for the three pickers, the tallest of them, so the sheet does not change size when she switches.
private const val PICKER_SHEET_HEIGHT = 0.78f
/** How long a tab-tap cross-slide lasts, in milliseconds, on the app's own frame clock. */

/** How long a tab-tap cross-slide lasts, in milliseconds, on the app's own frame clock. */
private const val SLIDE_MS = 240L
/** Real-time ceiling for the same slide: past this the motion lands rather than stretching on a slow device. */

/** Real-time ceiling for the same slide: past this the motion lands rather than stretching on a slow device. */
private const val SLIDE_MAX_MS = 420L

// True when the app is in dark mode. Provided by QuranApp, read by dialogs and bottom sheets.
internal val LocalDark = compositionLocalOf { false }

// Dialogs and bottom sheets run in their own window: transparent bars and the app's icon colours,
// so no mismatched system bar shows over them. The dim behind them is not changed here.

// One destination of the bar: the number (or the surah's name) over its caption. Shared by the bottom bar and the rail,
// so both read the same.
/** كيسجل أول إطار ديال النافذة مرة وحدة، باش يبان الوقت الحقيقي بين الضغط و الظهور. */
@Composable
internal fun shownOnce(name: String): Modifier {
    val done = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    return Modifier.onGloballyPositioned {
        if (!done.value) {
            done.value = true
            com.temzit.quran.WindowOpenTiming.shown(name)
        }
    }
}

/** خط أسماء السور من assets، كيتحمل مرة وحدة و يبقى. */
@Composable
internal fun surahNameFamily(): androidx.compose.ui.text.font.FontFamily {
    val ctx = LocalContext.current
    return remember(ctx) {
        // واجد من بداية التطبيق (SurahNameFont.preload)؛ إلا ما كانش، كنحمّلوه ف الحين.
        val preloaded = com.temzit.quran.SurahNameFont.get()
        val t0 = android.os.SystemClock.elapsedRealtime()
        val tf = preloaded ?: runCatching {
            android.graphics.Typeface.createFromAsset(ctx.assets, MushafPageView.SURAH_NAME_FONT)
        }.getOrNull()
        com.temzit.quran.WindowOpenTiming.stage(
            "font", if (preloaded != null) "already preloaded, took" else "loaded in", t0)
        if (tf != null) androidx.compose.ui.text.font.FontFamily(tf)
        else androidx.compose.ui.text.font.FontFamily.Default
    }
}

@Composable
internal fun TabValue(value: String, selected: Boolean, pal: Palette) {
    Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
        color = if (selected) pal.accent else pal.barMuted, maxLines = 1, textAlign = TextAlign.Center)
}

@Composable
internal fun TabCaption(caption: String, selected: Boolean, pal: Palette) {
    Text(caption, fontSize = 10.sp, color = if (selected) pal.accent else pal.barMuted)
}

// The bottom bar turned on its side, for landscape: the same destinations, in the same order, as a navigation rail down the
// right edge (the start side in an RTL app), icon over label, in the bar's own colours and with its own pill on the chosen
// one. It floats OVER the page - the page keeps its full width and does not move when the rail comes or goes - and a light
// shadow along its inner edge lifts it off the text. It comes and goes with the rest of the chrome exactly as the bar does.
// The recitation control covers the pages destination and no more, just as it covers that button in the bar.

// Icon outlines are Lucide icons (ISC licence, see NOTICE), written as SVG path data on a 24-unit grid.
// LucideGlyph draws them with a constant stroke in dp, round caps and round joins, tinted by the caller.
private fun lucidePaths(vararg data: String): List<Path> = data.map { PathParser().parsePathString(it).toPath() }

private val MicOutline by lazy {
    lucidePaths("M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z", "M19 10v2a7 7 0 0 1-14 0v-2", "M12 19v3")
}

private val BrainOutline by lazy {
    lucidePaths(
        "M12 5a3 3 0 1 0-5.997.125 4 4 0 0 0-2.526 5.77 4 4 0 0 0 .556 6.588A4 4 0 1 0 12 18Z",
        "M12 5a3 3 0 1 1 5.997.125 4 4 0 0 1 2.526 5.77 4 4 0 0 1-.556 6.588A4 4 0 1 1 12 18Z",
        "M15 13a4.5 4.5 0 0 1-3-4 4.5 4.5 0 0 1-3 4",
        "M17.599 6.5a3 3 0 0 0 .399-1.375",
        "M6.003 5.125A3 3 0 0 0 6.401 6.5",
        "M3.477 10.896a4 4 0 0 1 .585-.396",
        "M19.938 10.5a4 4 0 0 1 .585.396",
        "M6 18a4 4 0 0 1-1.967-.516",
        "M19.967 17.484A4 4 0 0 1 18 18",
    )
}

private val GearOutline by lazy {
    lucidePaths(
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
    )
}
// Lucide "heart": a soft, rounded favorites mark (replaces the sharp-cornered bookmark).

// Lucide "heart": a soft, rounded favorites mark (replaces the sharp-cornered bookmark).
private val HeartOutline by lazy {
    lucidePaths("M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z")
}
// Lucide "bookmark" (ISC, see NOTICE): used for page favorites in the page window.

// Lucide "bookmark" (ISC, see NOTICE): used for page favorites in the page window.
private val BookmarkOutline by lazy {
    lucidePaths("m19 21-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z")
}

private val DotsOutline by lazy {
    lucidePaths("M11 5a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M11 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M11 19a1 1 0 1 0 2 0a1 1 0 1 0-2 0")
}

private val BulbOutline by lazy {
    lucidePaths(
        "M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5",
        "M9 18h6", "M10 22h4",
    )
}

private val ArrowLeftOutline by lazy { lucidePaths("m12 19-7-7 7-7", "M19 12H5") }

private val ArrowRightOutline by lazy { lucidePaths("M5 12h14", "m12 5 7 7-7 7") }
// Lucide "search": circle and handle. Lucide "x": two crossing strokes. Lucide "play": triangle.

// Lucide "search": circle and handle. Lucide "x": two crossing strokes. Lucide "play": triangle.
private val SearchOutline by lazy { lucidePaths("M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16Z", "m21 21-4.3-4.3") }

private val CloseOutline by lazy { lucidePaths("M18 6 6 18", "m6 6 12 12") }

private val ChevronUpOutline by lazy { lucidePaths("m18 15-6-6-6 6") }
// سهم لليسار (Lucide "chevron-left"): ديل صف نتيجة البحث. و سهم لليمن: زر الرجوع ف رأس البحث.
private val ChevronLeftOutline by lazy { lucidePaths("m15 18-6-6 6-6") }
private val ChevronRightOutline by lazy { lucidePaths("m9 18 6-6-6-6") }

private val PlayOutline by lazy { lucidePaths("M6 3l14 9-14 9Z") }
// Two vertical bars (pause), drawn with a thick stroke.

// Two vertical bars (pause), drawn with a thick stroke.
private val PauseOutline by lazy { lucidePaths("M8 5v14", "M16 5v14") }

@Composable
internal fun LucideGlyph(paths: List<Path>, color: Color, modifier: Modifier = Modifier, strokeDp: Float = 2f, fillColor: Color? = null) {
    Canvas(modifier) {
        // Draw in the 24-unit grid, then scale back; the stroke is divided by the same factor so it stays strokeDp on screen.
        val k = size.minDimension / 24f
        withTransform({ scale(k, k, Offset.Zero) }) {
            val stroke = Stroke(width = strokeDp.dp.toPx() / k, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { p ->
                if (fillColor != null) drawPath(p, fillColor)
                drawPath(p, color, style = stroke)
            }
        }
    }
}

// Brain outline (Lucide "brain"): two lobes, a centre split and folds on each side.

// Brain outline (Lucide "brain"): two lobes, a centre split and folds on each side.
@Composable
private fun BrainGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(BrainOutline, color, modifier)
}


// Margin around the reading text, and its line height as a multiple of the text size (free flow, one text per page).

// A short tick each time a wheel comes to rest on a new value: the hizb wheel and the page ruler both use it. It is a
// system click, so it follows the phone's own sound settings and never plays over recitation, which has its own player.
/** What the harness needs to know about the open window: where it ends, and how much of it the navigation bar covers. */
/**
 * Where each of the bar's three items sits on screen, in the order the bar lists them, one holder per bar drawn (the
 * reader's own bar and the one a window draws). The harness uses it to check that both bars read the same way round.
 */
internal object BarProbe {
    class Bar(val direction: String) { val x = java.util.Collections.synchronizedMap(LinkedHashMap<String, Float>()) }
    @Volatile var bars: MutableList<Bar> = java.util.Collections.synchronizedList(mutableListOf())
    fun newBar(direction: String): Bar = Bar(direction).also { if (com.temzit.quran.BuildConfig.DEBUG) bars.add(it) }
    fun reset() { bars = java.util.Collections.synchronizedList(mutableListOf()) }
}

/**
 * The tab-tap cross-slide, held above the window layer for the whole time the reader is open. The animated value has
 * to survive the swap and every remount of the layer: created inside the layer, a remount would start the arriving
 * window at its final offset and the motion would vanish with nothing to show for it.
 */

/**
 * The tab-tap cross-slide, held above the window layer for the whole time the reader is open. The animated value has
 * to survive the swap and every remount of the layer: created inside the layer, a remount would start the arriving
 * window at its final offset and the motion would vanish with nothing to show for it.
 */
private class WindowSwapState {
    /** 1 at the start offset of a swap, 0 when the arriving window is in its place. Read at draw time only. */
    val progress = mutableFloatStateOf(0f)
    /** The tab the previous composition showed: the one leaving, and the side the arriving one comes from. */
    var shownTab by mutableStateOf("")
    /** True while the frame loop is running, so composition knows the start offset is already on screen. */
    var animating by mutableStateOf(false)
    /** The tab whose start offset has been put in place during composition. Plain field: never observed. */
    var primedFor: String = ""
}

internal object WindowProbe {
    /** Which tab the reader's own bar shows as selected. Set where the reader draws the bar, never by a window. */
    @Volatile var readerTab: String = ""
    @Volatile var surfaceBottom: Float = -1f
    @Volatile var surfaceHeight: Float = -1f
    @Volatile var navInset: Int = -1
    @Volatile var screenHeight: Int = -1
    /** Where the reader's bar begins on screen, so a test can check a list reaches it. */
    @Volatile var barTopY: Float = -1f
    /** The reader's bar in full: its items plus the strip under them, so a sheet can end exactly at its top. */
    @Volatile var readerBarHeightPx: Float = 0f
    /** Harness hook: bump it to send the surah list to its last row. Compose state, so the list sees the change. */
    var surahScrollToken by androidx.compose.runtime.mutableIntStateOf(0)
    /** Harness hook: surah, ayah, zero-based word index - opens that word's explanation. Compose state. */
    var forcedGloss by androidx.compose.runtime.mutableStateOf<List<Int>?>(null)
    /** Set by the harness to stand in for a real navigation bar the harness does not draw. -1 means off. */
    @Volatile var forcedNavInsetDp: Int = -1
    /** The slide value of each drawn frame while a window swap runs, with its direction and the travel width. */
    val slideFrames: MutableList<FloatArray> = java.util.Collections.synchronizedList(mutableListOf())
    /** Start of the current swap on the probe's own clock, so each recorded frame carries its time in ms. */
    @Volatile private var slideT0 = System.nanoTime()
    fun noteSlide(v: Float, dir: Int, w: Float) {
        if (slideFrames.size < 400) {
            val ms = (System.nanoTime() - slideT0) / 1_000_000f
            slideFrames.add(floatArrayOf(v, dir.toFloat(), w, ms))
        }
    }
    fun resetSlide() { slideFrames.clear(); slideT0 = System.nanoTime() }

    /** Where each window that is on screen sits, left and width in root coordinates, newest first. */
    /** Each window the layout placed: left edge, width, and which window it is, so a frame can be read per window. */
    val surfaceXs: MutableList<Triple<Float, Float, String>> = java.util.Collections.synchronizedList(mutableListOf())
    fun noteSurface(x: Float, w: Float, tab: String) { if (com.temzit.quran.BuildConfig.DEBUG) surfaceXs.add(Triple(x, w, tab)) }
    fun resetSurfaces() { surfaceXs.clear() }
}

internal object WheelTick {
    /** The page the ruler's marker is sitting on, for the harness only. */
    @Volatile var centredPage: Int = -1
    /** The page of the last ruler tick, for the harness only. */
    @Volatile var lastTickPage: Int = -1
    /** How many times a wheel asked to be felt, and how many times it asked for its own tone. Harness counters. */
    @Volatile var haptics: Int = 0
    @Volatile var sounds: Int = 0
    /**
     * Temporary, for her: how many vibrations the app asked for, and how many the vibrator service accepted without
     * throwing. Shown in the hizb window's corner until she reports what her phone does. Compose state so the number
     * on screen follows the wheel.
     */
    var asked by androidx.compose.runtime.mutableIntStateOf(0)
    var accepted by androidx.compose.runtime.mutableIntStateOf(0)

    /**
     * One wheel step: a short vibration and a short tone the app plays itself, so neither depends on the phone's
     * touch-sound setting. The vibration also depends on the phone's vibration setting, which the app cannot override.
     */
    /** How many ticks were actually played, as opposed to attempted: the harness counts these. */
    @Volatile var played: Int = 0
    private var vibrator: android.os.Vibrator? = null

    /**
     * A buzz on a channel that is not touch feedback. Android 13+ carries VibrationAttributes with USAGE_UNKNOWN;
     * Android 12 and 12L carry AudioAttributes USAGE_ASSISTANCE_SONIFICATION, the only non-touch usage those
     * versions accept. Neither is gated by the phone's touch-vibration setting - which is what swallowed the tick
     * while the service still reported every call as accepted.
     */
    fun buzz(context: android.content.Context, ms: Long, amplitude: Int): Boolean = runCatching {
        val v = vibrator ?: (context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator).also { vibrator = it }
        val effect = android.os.VibrationEffect.createOneShot(ms, amplitude)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_UNKNOWN))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
        true
    }.getOrDefault(false)



    fun play(view: android.view.View, context: android.content.Context) {
        if (com.temzit.quran.BuildConfig.DEBUG) { haptics++; asked++ }
        // The vibrator service first, and the view's haptic only as a last attempt: a haptic asked of a dialog's view
        // can be dropped silently, and a one-shot at a low amplitude is below what a phone can render. 60 ms at the
        // maximum amplitude, so the buzz is unmistakable; then the click Android itself uses; then the view. The app
        // holds VIBRATE.
        val buzzed = buzz(context, 60L, 255) || runCatching {
            val v = vibrator ?: (context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator).also { vibrator = it }
            v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK))
            true
        }.getOrDefault(false)
        if (buzzed && com.temzit.quran.BuildConfig.DEBUG) accepted++
        val felt = buzzed || runCatching {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }.getOrDefault(false)
        if (com.temzit.quran.BuildConfig.DEBUG) sounds++
        // The generator is made for this tick and released a moment later, so none is held open between ticks and none
        // outlives the window. A failure here is counted as a failure now, so a phone where the generator cannot be made
        // shows up as no sound instead of a rising counter with silence behind it.
        val sounded = runCatching {
            // 40 من 100 بدل 60: نفس النغمة و نفس المدة، غير أخف (طلب المستخدم).
            val t = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 40)
            t.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 12)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { t.release() } }, 150)
        }.isSuccess
        if (felt && sounded && com.temzit.quran.BuildConfig.DEBUG) played++
    }
}

private val WheelItemHeight = 52.dp

// Value v sits at LazyColumn index v, so hizb 1 (value 0) is at the top and the list grows downward.

// Value v sits at LazyColumn index v, so hizb 1 (value 0) is at the top and the list grows downward.
private fun wheelIndexOf(value: Int, count: Int): Int = value.coerceIn(0, count - 1)

private fun wheelValueAt(index: Int, count: Int): Int = index.coerceIn(0, count - 1)

// One vertical ruler: whichever item sits under the gold band is the selected value.
// Motion is a snap fling (the list keeps moving and slows down, then glides to the nearest tick under the band).
// The parent is told the new value only when the wheel comes to rest, so nothing is updated or recomposed
// during the fling and the fling is not interrupted by the wheel's own state changes.
// Ticks recede: at the band they are full size and opaque, at the ends of the viewport they are smaller and fainter.
// That is set in a graphics layer that reads the list's layout when drawn, so it does not recompose during motion.
// A tap on a tick glides it under the band.

// One vertical ruler: whichever item sits under the gold band is the selected value.
// Motion is a snap fling (the list keeps moving and slows down, then glides to the nearest tick under the band).
// The parent is told the new value only when the wheel comes to rest, so nothing is updated or recomposed
// during the fling and the fling is not interrupted by the wheel's own state changes.
// Ticks recede: at the band they are full size and opaque, at the ends of the viewport they are smaller and fainter.
// That is set in a graphics layer that reads the list's layout when drawn, so it does not recompose during motion.
// A tap on a tick glides it under the band.
@Composable
private fun VerticalWheel(
    value: Int,
    count: Int,
    modifier: Modifier,
    onValueChange: (Int) -> Unit,
    ruler: Boolean = false,
    itemContent: @Composable (value: Int, centred: Boolean) -> Unit,
) {
    val pal = LocalPalette.current
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = wheelIndexOf(value, count))
    // Hidden until it has been centred on the current value the first time.
    val settled = remember { mutableStateOf(false) }
    // The tick under the band, followed on screen while the wheel moves.
    val centred by remember { derivedStateOf { centredRulerIndex(listState) } }
    val scope = rememberCoroutineScope()

    Box(modifier.clip(RoundedCornerShape(24.dp)).background(pal.ruler)) {
        // The hizb wheel carries a scale down one side, read the same way as the page picker's ruler: a tick per hizb,
        // a longer tick every fifth, and the longest at the band. It sits on the start side (the right in this RTL app),
        // which is where the page ruler puts its scale and where the eye already looks for the scale in these windows.
        if (ruler) {
            Canvas(Modifier.align(Alignment.CenterStart).width(18.dp).fillMaxHeight()) {
                val info = listState.layoutInfo
                val centreY = size.height / 2f
                val tick = pal.rulerTick
                info.visibleItemsInfo.forEach { item ->
                    val y = item.offset + item.size / 2f
                    val distance = kotlin.math.abs(y - centreY)
                    val atBand = distance < item.size / 2f
                    val fifth = (item.index + 1) % 5 == 0
                    val length = when {
                        atBand -> 16.dp.toPx()
                        fifth -> 11.dp.toPx()
                        else -> 7.dp.toPx()
                    }
                    val alpha = (1f - (distance / (size.height / 2f)) * 0.7f).coerceIn(0.25f, 1f)
                    drawLine(color = tick.copy(alpha = if (atBand) 1f else alpha),
                        start = Offset(size.width - length, y), end = Offset(size.width, y),
                        strokeWidth = if (atBand) 2.4.dp.toPx() else 1.2.dp.toPx())
                }
            }
        }
        // No frame around the selected value (her request): the selection reads from the colour and the weight of
        // the label itself, which are set by the item content.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Half the viewport minus half an item above and below, so the first and last values can sit under the band.
            val edgePadding = (maxHeight - WheelItemHeight) / 2

            LaunchedEffect(maxHeight) {
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
                try {
                    listState.centreRulerItem(wheelIndexOf(latestValue, count), animated = false)
                } finally {
                    settled.value = true
                }
            }

            // Value changed from outside (the dialog opened, or the wheel was reset): slide to it.
            // A value the wheel reported itself is already under the band, so nothing moves.
            LaunchedEffect(value) {
                if (!settled.value) return@LaunchedEffect
                val index = wheelIndexOf(value, count)
                if (centredRulerIndex(listState) == index) return@LaunchedEffect
                listState.centreRulerItem(index, animated = true)
            }

            // A short tick each time a new value passes under the band, so the wheel can be felt as well as seen.
            val wheelView = androidx.compose.ui.platform.LocalView.current
            val tickContext = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(listState) {
                // One step is felt for every value the wheel passes, not only for the values a frame happens to land on,
                // so a fast flick still ticks instead of jumping silently. At most four at a time, so a hard fling does
                // not fire a burst.
                var lastIndex = -1
                snapshotFlow { centredRulerIndex(listState) }
                    .distinctUntilChanged()
                    .collect { index ->
                        if (!settled.value || index == null) return@collect
                        if (lastIndex < 0) { lastIndex = index; return@collect }
                        val from = lastIndex
                        lastIndex = index
                        val step = if (index > from) 1 else -1
                        var i = from + step
                        var fired = 0
                        while (fired < 4 && (if (step > 0) i <= index else i >= index)) {
                            WheelTick.play(wheelView, tickContext); fired++; i += step
                        }
                    }
            }

            // When the wheel comes to rest, report the tick under the band.
            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress }
                    .distinctUntilChanged()
                    .collect { moving ->
                        if (moving || !settled.value) return@collect
                        val index = centredRulerIndex(listState) ?: return@collect
                        val reported = wheelValueAt(index, count)
                        if (reported != latestValue) latestOnValueChange(reported)
                    }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = edgePadding),
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                modifier = Modifier.fillMaxSize().alpha(if (settled.value) 1f else 0f),
            ) {
                items(count) { index ->
                    Box(
                        Modifier.fillMaxWidth().height(WheelItemHeight)
                            .graphicsLayer {
                                // How far this tick is from the centre of the viewport: 0 at the band, 1 at the ends.
                                // Full size at the band, and at three ticks away (or further) the smallest and faintest.
                                val info = listState.layoutInfo
                                val item = info.visibleItemsInfo.firstOrNull { it.index == index }
                                val step = WheelItemHeight.toPx() * 3f
                                val ratio = if (item == null || step <= 0f) 1f else {
                                    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                    (abs(item.offset + item.size / 2f - centre) / step).coerceIn(0f, 1f)
                                }
                                scaleX = 1f - 0.4f * ratio
                                scaleY = scaleX
                                alpha = 1f - 0.6f * ratio
                            }
                            .clickable { scope.launch { listState.centreRulerItem(index, animated = true) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        itemContent(wheelValueAt(index, count), index == centred)
                    }
                }
            }

        }
    }
}

@Composable
private fun SurahNumberBadge(number: Int, isFavorite: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    // Favorites get a solid light-gold disc and bold dark text; other numbers keep the dashed ring.
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (isFavorite) pal.favBadge else Color.Transparent).drawBehind {
        if (!isFavorite) drawCircle(color = pal.divider, style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6.dp.toPx(), 3.3.dp.toPx()))))
    }.clickable(onClick = onClick).semantics {
        contentDescription = if (isFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة"
    }, contentAlignment = Alignment.Center) {
        Text(westernNumber(number), color = if (isFavorite) pal.onFavBadge else pal.strong, fontSize = 19.sp,
            fontWeight = if (isFavorite) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal)
    }
}

// Page favorites icon: Lucide bookmark, outline when off, solid gold when on.

// Page favorites icon: Lucide bookmark, outline when off, solid gold when on.
@Composable
private fun BookmarkGlyph(isMarked: Boolean, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    if (isMarked) LucideGlyph(BookmarkOutline, pal.gold, modifier, fillColor = pal.gold)
    else LucideGlyph(BookmarkOutline, pal.strong, modifier)
}

// One shared favorites icon for every favorites spot: Lucide heart, outline when off, solid gold when on.

// One shared favorites icon for every favorites spot: Lucide heart, outline when off, solid gold when on.
@Composable
private fun FavoriteGlyph(isFavorite: Boolean, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    if (isFavorite) LucideGlyph(HeartOutline, pal.gold, modifier, fillColor = pal.gold)
    else LucideGlyph(HeartOutline, pal.strong, modifier)
}

// Search results: the list of hits (surah name, ayah number, snippet with the match highlighted), or a short Arabic note.
/**
 * Drops a head like «الميمنة: » from a gloss only when the text before the first colon is the word itself. The CSV
 * spells the word and its head slightly differently in places (the superscript alef written out, hamza forms), so the
 * comparison ignores marks and tatweel, folds the alef forms, the alef maqsura and the ta marbuta, and accepts either
 * spelling of the superscript alef. A head that is not the word is left alone, and a row is never left empty.
 * Her rule: the gloss text itself is never changed - this only removes a head that repeats the word.
 */

/**
 * The surah picker, on its own: the favourites filter, the hint card, the list of the hundred and fourteen and the
 * play button on each row. Everything it reads comes in as a parameter and everything it changes goes out through a
 * callback, so it owns no state of its own.
 */
@Composable
internal fun SurahPickerWindow(
    drag: DragDismissState,
    options: List<Pair<Int, String>>,
    favoriteOnly: Boolean,
    showHint: Boolean,
    selectedSurah: Int,
    favorites: Set<Int>,
    font: FontFamily?,
    onToggleFavorites: () -> Unit,
    onDismissHint: () -> Unit,
    onPick: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    // null = الاستماع غير موجود بعد في هذا التطبيق: الزر يبقى في مكانه كما هو مرسوم، لكنه باهت ولا يفعل شيئا.
    onPlay: ((Int) -> Unit)?,
    // موضوعات السورة: زر صغير في نفس السطر، بلا ما يتبدل شكل السطر.
    onInfo: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    val visibleOptions = options
                    // The list scrolls, so this window takes a share of the screen rather than its full content height.
                    Column(Modifier.fillMaxWidth().fillMaxHeight()
                            // 18dp above the header for the close button, nothing below the list: the list's own 8dp
                            // of bottom padding is the whole gap between the last row and the bar.
                            .padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 0.dp)
                            .then(shownOnce("السورة"))) {
                        Box(Modifier.fillMaxWidth().height(56.dp)) {
                            Text("السُّوَر", Modifier.align(Alignment.Center), color = pal.strong, fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Surface(shape = CircleShape, color = pal.surface,
                                modifier = Modifier.align(Alignment.CenterEnd).size(44.dp).clickable { onToggleFavorites() }
                                    .semantics { contentDescription = if (favoriteOnly) "عرض كل السور" else "عرض المفضلة فقط" }) {
                                // Lucide heart: outline when the list is all surahs, solid gold while only favorites are shown.
                                Box(contentAlignment = Alignment.Center) { FavoriteGlyph(favoriteOnly, Modifier.size(26.dp)) }
                            }
                            // The pickers' close button: the same 46dp circle in the surface-high tone, the same 20dp
                            // glyph, the same distance from the top (18dp + half a 56dp row) and from the end edge
                            // (14dp of the window's own padding plus 8dp here, plus half the button).
                            // زر الإغلاق بلا دائرة، كيما القلب حداك.
                            Box(Modifier.align(Alignment.CenterStart).padding(end = 8.dp).size(46.dp).clip(CircleShape)
                                .clickable { onClose() }.semantics { contentDescription = "إغلاق" }, contentAlignment = Alignment.Center) {
                                CloseGlyph(pal.strong, Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        if (showHint) {
                            Surface(Modifier.fillMaxWidth().padding(horizontal = 2.dp).padding(bottom = 30.dp), shape = RoundedCornerShape(30.dp), color = pal.surface) {
                                Surface(Modifier.padding(11.dp), shape = RoundedCornerShape(26.dp), color = pal.surfaceHigh) {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 108.dp).padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        BulbIcon(Modifier.size(38.dp))
                                        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.End) {
                                            Text("وصول أسرع للسور", color = pal.ink, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.End)
                                            Text("إذا كانت هناك سور تقرأها بشكل مستمر للوصول أسرع إليها اضغط على رقم السورة لإضافتها لقائمة المفضلة.",
                                                color = pal.muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.End)
                                        }
                                        // الدايرة 27dp كيما هي، و لكن اللي كيتضرب عليه 44dp: مساحة لمس كاملة
                                        // حول الدايرة (قبل كان غير 27dp، و كان كيبان كأنو مربع صغير مقصوص).
                                        Box(
                                            Modifier.size(44.dp).clip(CircleShape).clickable { onDismissHint() }
                                                .semantics { contentDescription = "إخفاء بطاقة الإرشاد" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Surface(shape = CircleShape, color = pal.divider, modifier = Modifier.size(27.dp)) {
                                                Box(contentAlignment = Alignment.Center) { CloseGlyph(pal.muted, Modifier.size(14.dp)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Surface(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(31.dp), color = pal.surface) {
                            Box(Modifier.fillMaxSize()) {
                                val rowPx = with(LocalDensity.current) { 68.7.dp.toPx() }
                                val currentIdx = visibleOptions.indexOfFirst { it.first == selectedSurah }.coerceAtLeast(0)
                                val estViewport = with(LocalDensity.current) { (LocalConfiguration.current.screenHeightDp * 0.95f - 94f).dp.toPx() }
                                fun centreArgs(viewport: Float): Pair<Int, Int> {
                                    val target = viewport / 2f - rowPx / 2f
                                    val k = (target / rowPx).toInt()
                                    val r = target - k * rowPx
                                    val first = currentIdx - (k + 1)
                                    return if (first < 0) 0 to 0 else first to (rowPx - r).toInt().coerceAtLeast(0)
                                }
                                val surahListState = remember { val (i, o) = centreArgs(estViewport); LazyListState(i, o) }
                                // Harness hook: jump to the end of the list, so the last row's edge can be rendered.
                                LaunchedEffect(WindowProbe.surahScrollToken) {
                                    if (WindowProbe.surahScrollToken > 0) {
                                        // A big offset: the list clamps it to its maximum, which is the true end.
                                        surahListState.scrollToItem(visibleOptions.lastIndex.coerceAtLeast(0), 5000)
                                    }
                                }
                                LaunchedEffect(Unit) {
                                    val vp = snapshotFlow { surahListState.layoutInfo.viewportSize.height }.first { it > 0 }
                                    val (i, o) = centreArgs(vp.toFloat() - 0f)
                                    surahListState.scrollToItem(i, o)
                                }
                                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), state = surahListState, contentPadding = PaddingValues(top = 10.dp, bottom = 8.dp)) {
                                    items(visibleOptions) { (number, name) ->
                                        Column {
                                            // Forced right-to-left: number on the right, then the name, the مكية/مدنية tag, and play on the far left.
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Row(Modifier.fillMaxWidth().height(68.dp)
                                                .background(if (number == selectedSurah) pal.surfaceHigh else Color.Transparent, RoundedCornerShape(11.dp))
                                                .clickable { onPick(number) }
                                                .padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                                SurahNumberBadge(number, number in favorites) { onToggleFavorite(number) }
                                                Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    // الاسم بخط أسماء السور نفسه (نفس خط الزخرفة ف الصفحة). هاد الخط
                                                    // كيرسم «سُورَةُ» براسو، فكنمرر غير الاسم بلا «سورة».
                                                    // نفس قاعدة الصفحة: حجم الاسم نسبة من عرض الشاشة (6.46%).
                                                    val namePx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() } * (37.2f / 576f)
                                                    val nameSp = with(LocalDensity.current) { namePx.toSp() }
                                                    // كل اسم بنفس الارتفاع: الخط كيرسم كل سورة بمقاس مختلف
                                                    // (SurahNameScale.kt)، فكنصحح الحجم لكل اسم. الخط و اللون
                                                    // و البلاصة كما هوما.
                                                    val sized = (nameSp.value * com.temzit.quran.SurahNameScale.of(number)).sp
                                                    Text(MushafPageView.nameFontText(name), color = pal.gold, fontSize = sized, lineHeight = (sized.value * 1.24f).sp,
                                                        fontFamily = surahNameFamily(), textAlign = TextAlign.Center,
                                                        // الكلمة «سورة» كترسمها الخط، فالنص ما فيهاش؛ الوصف كيبقى كامل
                                                        // باش قارئ الشاشة و أدوات الفحص يلقاو «سورة كذا».
                                                        modifier = Modifier.semantics { contentDescription = "سورة $name" })
                                                }
                                                Surface(shape = RoundedCornerShape(10.dp), color = pal.surahBadge) {
                                                    Text(if (number in MadaniSurahs) "مدنية" else "مكية", color = pal.onSurahBadge, fontSize = 13.sp,
                                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                // معلومات السورة: نفس مقاس زر الاستماع، بأيقونة معلومات و ليس تشغيلا.
                                                // الرسم 34dp، و هدف اللمس 48dp (المقترح 21).
                                                com.temzit.quran.TouchTarget {
                                                    Surface(shape = CircleShape, color = pal.surface,
                                                        modifier = Modifier.size(34.dp).clickable { onInfo(number) }
                                                            .semantics { contentDescription = "موضوعات السورة" }) {
                                                        Box(contentAlignment = Alignment.Center) { InfoGlyph(pal.strong, Modifier.size(18.dp)) }
                                                    }
                                                }
                                                Spacer(Modifier.width(6.dp))
                                                com.temzit.quran.TouchTarget {
                                                Surface(shape = CircleShape, color = pal.surface,
                                                    modifier = Modifier.size(34.dp)
                                                        .then(if (onPlay == null) Modifier else Modifier.clickable { onPlay(number) })
                                                        .semantics {
                                                            contentDescription = if (onPlay == null) "الاستماع غير متاح بعد" else "استماع"
                                                        }) {
                                                    // الزر الباهت يعني: مرسوم، ولم يُشتغل به بعد. زر ذهبي لا يفعل شيئا أسوأ من زر باهت.
                                                    Box(contentAlignment = Alignment.Center) {
                                                        PlayGlyph(if (onPlay == null) pal.muted else pal.gold, Modifier.size(15.dp))
                                                    }
                                                }
                                                }
                                            }
                                            }
                                            HorizontalDivider(Modifier.padding(horizontal = 9.dp), color = pal.divider, thickness = 0.7.dp)
                                        }
                                    }
                                }
                                // The rows dissolve into the sheet's own fill at both edges instead of being sliced by them
                                // (her request): a fade to the sheet's flat colour, not a card and not a bar. No padding is
                                // added, so the last row still reaches the bar when the list ends.
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, pal.surface))))
                                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(28.dp)
                                    .background(Brush.verticalGradient(listOf(pal.surface, Color.Transparent))))
                            }
                        }
                    }
}

/**
 * The hizb picker, on its own: the saved mark, the ruler of the sixty hizbs, the hizb it would take her to and the
 * button that goes there. Everything it reads comes in as a parameter and everything it changes goes out through a
 * callback, so it owns no state of its own.
 */

/**
 * The hizb picker, on its own: the saved mark, the ruler of the sixty hizbs, the hizb it would take her to and the
 * button that goes there. Everything it reads comes in as a parameter and everything it changes goes out through a
 * callback, so it owns no state of its own.
 */
@Composable
internal fun HizbPickerWindow(
    drag: DragDismissState,
    initial: Int,
    bookmark: Int,
    hizbs: List<HizbInfo>,
    font: FontFamily?,
    onToggleBookmark: (Int) -> Unit,
    onGo: (Ayah) -> Unit,
    onClose: () -> Unit,
) {
    // الحزب المختار كيتعاش ف هاد النافذة وحدها: النافذة اللي برا ما كتبدلش حالتها مع كل خطوة
    // ديال الدولاب، فالدولاب كيتحرك و ما كيتعاودش رسم النافذة كاملة (كان كيبرّق).
    var target by remember { mutableIntStateOf(initial) }
    val start = hizbs.getOrNull(target - 1)?.let { h ->
        // أول حزب كيبدا من البسملة (آية 0 فالنص)، و العرض كيبدا من الآية 1.
        Ayah(h.surah, h.surahName, maxOf(1, h.ayah), "", h.page, h.number)
    }
    val surahName = start?.surahName.orEmpty()
    val surahNumber = start?.surah ?: 0
    // نص أول سطر من الحزب: كيتقرا مرة ف الخلفية و كيتبدل غير فاش الدولاب كيوقف، ماشي مع كل خطوة.
    val context = androidx.compose.ui.platform.LocalContext.current
    var preview by remember { mutableStateOf("") }
    LaunchedEffect(target) {
        preview = ""
        kotlinx.coroutines.delay(260)
        val h = hizbs.getOrNull(target - 1) ?: return@LaunchedEffect
        preview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.temzit.quran.PreviewText.of(
                runCatching { MushafRepository.ayahText(context, h.surah, h.ayah) }.getOrDefault(""))
        }
    }
    val pal = LocalPalette.current
    // Laid out left to right on every phone.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 22.dp, vertical = 18.dp)
                            .then(shownOnce("الحزب"))) {
                            Box(Modifier.fillMaxWidth().height(56.dp)) {
                                // Reference mark for this hizb: saves it (the wheel then shows the mark beside its name). 48 dp touch target.
                                Box(Modifier.align(Alignment.CenterStart).size(48.dp).clip(CircleShape)
                                    .clickable { onToggleBookmark(target) }
                                    .semantics { contentDescription = if (target == bookmark) "إزالة علامة الحزب" else "حفظ الحزب" },
                                    contentAlignment = Alignment.Center) {
                                    BookmarkGlyph(target == bookmark, Modifier.size(30.dp))
                                }
                                // زر الإغلاق بلا دائرة، كيما الإشارة المرجعية حداك: الجوج زوايا كيتشابهو.
                                Box(Modifier.align(Alignment.CenterEnd).size(46.dp).clip(CircleShape)
                                    .clickable { onClose() }.semantics { contentDescription = "إغلاق" }, contentAlignment = Alignment.Center) { CloseGlyph(pal.strong, Modifier.size(20.dp)) }
                            }
                            // نفس الجزء المشترك ديال نافذة الصفحة: اسم السورة ف الزخرفة، و سطر
                            // البداية تحتو (سطرين على الأكثر).
                            com.temzit.quran.PickerTop(surahName, surahNumber, preview, font)
                            // العجلة في الوسط: فراغ مرن فوقها وآخر تحتها، فيتوسطها الفراغ بين الرأس والأزرار.
                            Spacer(Modifier.weight(1f))
                            // The hizb ruler: hizbs only, top to bottom from hizb 1 to hizb 60. Ticks at the ends look smaller and fainter.
                            // Changing the hizb does not touch the ruler, so the selected position stays the same.
                            // Narrower than the full dialog width: about 60%, centred, but never narrower than 180dp so the labels fit.
                            // ارتفاع الدولاب = 5 × WheelItemHeight (52dp) بالضبط. القيمة فردية، فالحزب المختار كيبقى فوسط
                            // الدولاب و كيبقى فوقو و تحتو عدد صحيح من الأرقام: ما كيتقطع حتى حزب فالحافة.
                            BoxWithConstraints(Modifier.fillMaxWidth().height(WheelItemHeight * 6)) {
                                val wheelWidth = (maxWidth * 0.6f).coerceAtLeast(180.dp).coerceAtMost(maxWidth)
                                VerticalWheel(value = target - 1, count = 60, ruler = true,
                                    modifier = Modifier.align(Alignment.TopCenter).width(wheelWidth).fillMaxHeight(),
                                    onValueChange = { target = it + 1 }) { v, centred ->
                                    val hizbColor = when {
                                        centred -> pal.accent
                                        (v + 1) == bookmark -> pal.gold
                                        else -> pal.ink
                                    }
                                    // الرقم كيتكتب مع كل صف و كيتحرك معاه (ماشي رقم واحد للصف المختار)،
                                    // و الإشارة المرجعية كتبقى حدا الاسم.
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Text(westernNumber(v + 1), color = hizbColor, fontSize = 12.sp,
                                            fontFamily = AppType.ui, maxLines = 1, softWrap = false)
                                        Spacer(Modifier.width(8.dp))
                                        Text(hizbOrdinal(v + 1), color = hizbColor, fontSize = 20.sp,
                                            fontWeight = if (centred) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = AppType.ui, maxLines = 1, softWrap = false)
                                        if ((v + 1) == bookmark) {
                                            Spacer(Modifier.width(4.dp))
                                            LucideGlyph(BookmarkOutline, pal.accent, Modifier.size(18.dp), strokeDp = 2f, fillColor = pal.accent)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (start != null) {
                                // بلا اسم السورة: هو دابا فوق. هنا غير رقم الآية و رقم الصفحة.
                                com.temzit.quran.PickerBottom(start.number, start.page)
                            } else {
                                Text("غير متوفر", modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    color = pal.muted, fontSize = 15.sp, textAlign = TextAlign.Center)
                            }
                            // The button sits on the sheet's bottom edge whatever the sheet's height is.
                            Spacer(Modifier.weight(1f))
                            Button(onClick = {
                                start?.let { onGo(it) }
                            }, enabled = start != null, modifier = Modifier.fillMaxWidth().height(54.dp),
                                shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = pal.surahBadge, contentColor = pal.accent)) {
                                Text("انتقال", fontSize = 21.sp)
                            }
                        }
    }
}

/**
 * The page picker, on its own: the ayah preview, the ruler, the page it would take her to and the two step buttons.
 * Everything it reads comes in as a parameter and everything it changes goes out through a callback, so it can be
 * worked on without touching the reader's own state.
 */

/**
 * The page picker, on its own: the ayah preview, the ruler, the page it would take her to and the two step buttons.
 * Everything it reads comes in as a parameter and everything it changes goes out through a callback, so it can be
 * worked on without touching the reader's own state.
 */
@Composable
internal fun PagePickerWindow(
    drag: DragDismissState,
    target: Int,
    preview: String,
    surahName: String,
    surahNumber: Int,
    firstAyah: Int,
    bookmarked: Boolean,
    bookmarks: Set<Int>,
    pageTotal: Int,
    font: FontFamily?,
    onTarget: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onGo: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 22.dp, vertical = 18.dp)
        .then(shownOnce("الصفحة"))) {
        Box(Modifier.fillMaxWidth().height(56.dp)) {
            // نفس ترتيب باقي النوافذ: × ف اليمين و العلامة المرجعية ف اليسار (كان العكس هنا،
            // فكانت نافذة الانتقال وحدها مختلفة على نافذة الحزب و نافذة السور).
            // الرسم 30dp كيما كان، و هدف اللمس 48dp (المقترح 21).
            com.temzit.quran.TouchTarget(Modifier.align(Alignment.CenterEnd)) {
                BookmarkGlyph(bookmarked, Modifier.size(30.dp).clickable { onToggleBookmark() }
                    .semantics { contentDescription = if (bookmarked) "إزالة علامة الصفحة" else "حفظ الصفحة" })
            }
            Box(Modifier.align(Alignment.CenterStart).size(46.dp).clip(CircleShape)
                .clickable { onClose() }.semantics { contentDescription = "إغلاق" }, contentAlignment = Alignment.Center) { CloseGlyph(pal.strong, Modifier.size(20.dp)) }
        }
        // نفس هيكل نافذة الحزب بالضبط (المستخدم سمّاه التماثل): الرأس، الزخرفة، سطر البداية
        // (و بلاصة سطرين محجوزة)، ثم شريط الدولاب بنفس الارتفاع، ثم «الآية N - صفحة M»، ثم الانتقال.
        // الفرق الوحيد بين النافذتين هو اتجاه الدولاب: هنا أفقي، و هناك عمودي. donc اسم السورة
        // و سطر الأرقام كيجيو ف نفس البلاصة و بنفس القياس ف الجوج.
        com.temzit.quran.PickerTop(surahName, surahNumber, preview, font)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(WheelItemHeight * 6), contentAlignment = Alignment.Center) {
            PageRuler(target, bookmarks) { onTarget(it) }
        }
        Spacer(Modifier.height(8.dp))
        com.temzit.quran.PickerBottom(firstAyah, target)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            // السهمان معكوسان: كل جهة تشير في الاتجاه الذي تتحرك فيه.
            // المقترح 20 (كلام المستخدم: «الواجهة صحيحة، الوظائف مقلوبة»): الرسم كيما هو،
            // و الفعل تبدل: السهم اللي كيشير لليمين كيرجع للصفحة السابقة، و اللي كيشير
            // لليسار كيمشي للصفحة الموالية، كيما التقليب ف مصحف كيتقرا من اليمين لليسار.
            PageStepButton(pointsRight = true, enabled = target > 1, onClick = { if (target > 1) onTarget(target - 1) })
            Button(onClick = { onGo(target) }, modifier = Modifier.weight(1f).padding(horizontal = 12.dp).height(54.dp),
                shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = pal.surahBadge, contentColor = pal.accent)) {
                Text("انتقال", fontSize = 21.sp)
            }
            PageStepButton(pointsRight = false, enabled = target < pageTotal, onClick = { if (target < pageTotal) onTarget(target + 1) })
        }
    }
}

@Composable
internal fun PageStepButton(pointsRight: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(Modifier.size(54.dp).clip(CircleShape).background(if (enabled) pal.accent else pal.surfaceHigh)
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        // Lucide arrows: pointsRight=false is the left-pointing arrow, pointsRight=true the right-pointing one.
        LucideGlyph(if (pointsRight) ArrowRightOutline else ArrowLeftOutline, if (enabled) pal.onAccent else pal.muted, Modifier.size(25.dp))
    }
}

private const val RULER_PAGE_COUNT = 604

private val RulerPageWidth = 12.dp

// LazyRow index k shows page 604 - k, so page numbers grow toward the left, as in the reference picture.

// LazyRow index k shows page 604 - k, so page numbers grow toward the left, as in the reference picture.
private fun rulerPageAt(index: Int): Int = RULER_PAGE_COUNT - index

private fun rulerIndexOf(page: Int): Int = RULER_PAGE_COUNT - page.coerceIn(1, RULER_PAGE_COUNT)

// Index of the tick whose centre is nearest to the centre of the viewport, which is where the marker is.

// Index of the tick whose centre is nearest to the centre of the viewport, which is where the marker is.
private fun centredRulerIndex(state: LazyListState): Int? {
    val info = state.layoutInfo
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - centre) }?.index
}

// Moves tick [index] under the centre marker. The lazy list first brings it into view, then the
// measured offset is corrected, so the result does not depend on how the padding is applied.
private suspend fun LazyListState.centreRulerItem(index: Int, animated: Boolean) {
    if (animated) animateScrollToItem(index) else scrollToItem(index)
    // Wait one frame per pass so the offsets read below are the ones on screen.
    repeat(2) {
        withFrameNanos { }
        val info = layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
        val delta = (item.offset + item.size / 2 - centre).toFloat()
        if (abs(delta) < 0.5f) return
        if (animated) animateScrollBy(delta) else scrollBy(delta)
    }
}

@Composable
private fun PageRuler(page: Int, bookmarks: Set<Int>, onPageChange: (Int) -> Unit) {
    val pal = LocalPalette.current
    val latestPage by rememberUpdatedState(page)
    val latestOnPageChange by rememberUpdatedState(onPageChange)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = rulerIndexOf(page))
    // The ruler stays hidden until it has been centred on the current page the first time.
    val settled = remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(24.dp)).background(pal.ruler)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Half the viewport minus half a tick on each side, so page 604 and page 1 can both sit under the marker.
            val sidePadding = (maxWidth - RulerPageWidth) / 2

            // Runs on first composition and again after rotation or any width change.
            LaunchedEffect(maxWidth) {
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
                try {
                    listState.centreRulerItem(rulerIndexOf(latestPage), animated = false)
                } finally {
                    settled.value = true
                }
            }

            // Page changed from outside the ruler (step buttons): slide the ruler to it.
            LaunchedEffect(page) {
                if (!settled.value) return@LaunchedEffect
                if (centredRulerIndex(listState) == rulerIndexOf(page)) return@LaunchedEffect
                listState.centreRulerItem(rulerIndexOf(page), animated = true)
            }

            LaunchedEffect(listState) {
                snapshotFlow { centredRulerIndex(listState) }
                    .collect { if (it != null) WheelTick.centredPage = rulerPageAt(it) }
            }

            // A short tick each time a new page passes under the marker, the same as the hizb wheel.
            val rulerView = androidx.compose.ui.platform.LocalView.current
            val tickContext = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(listState) {
                // Every fifth page crossed, counted from the movement itself so a fast flick still ticks at each
                // multiple of five instead of only where a frame happens to land. At most four at a time.
                var lastPage = -1
                snapshotFlow { centredRulerIndex(listState) }
                    .distinctUntilChanged()
                    .collect { index ->
                        if (!settled.value || index == null) return@collect
                        val page = rulerPageAt(index)
                        if (lastPage < 0) { lastPage = page; return@collect }
                        val from = lastPage
                        lastPage = page
                        if (page == from) return@collect
                        val up = page > from
                        var p = if (up) (from / 5 + 1) * 5 else ((from - 1) / 5) * 5
                        var fired = 0
                        while (fired < 4 && (if (up) p <= page else p >= page)) {
                            WheelTick.lastTickPage = p
                            WheelTick.play(rulerView, tickContext)
                            fired++
                            p += if (up) 5 else -5
                        }
                    }
            }

            // When the ruler comes to rest, report the page under the marker. Nothing is reported mid-fling.
            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress }
                    .distinctUntilChanged()
                    .collect { moving ->
                        if (moving || !settled.value) return@collect
                        val index = centredRulerIndex(listState) ?: return@collect
                        val reportedPage = rulerPageAt(index)
                        if (reportedPage != latestPage) latestOnPageChange(reportedPage)
                    }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = sidePadding),
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                    modifier = Modifier.fillMaxSize().alpha(if (settled.value) 1f else 0f),
                ) {
                    items(RULER_PAGE_COUNT) { index ->
                        val tickPage = rulerPageAt(index)
                        val major = tickPage == 1 || tickPage % 5 == 0
                        Box(Modifier.width(RulerPageWidth).fillMaxHeight().drawBehind {
                            val x = size.width / 2f
                            val bottom = if (major) size.height * .62f else size.height * .52f
                            drawLine(pal.rulerTick, Offset(x, size.height * .25f), Offset(x, bottom),
                                strokeWidth = if (major) 2.dp.toPx() else 1.2.dp.toPx())
                            if (tickPage in bookmarks) {
                                // The same Lucide heart as the page dialog, solid gold, scaled to the tick (1 unit = k dp).
                                val k = 0.7.dp.toPx()
                                withTransform({ translate(x - 12f * k, size.height * .62f - 3f * k); scale(k, k, Offset.Zero) }) {
                                    val outline = Stroke(width = 1.dp.toPx() / k, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    HeartOutline.forEach { p ->
                                        drawPath(p, pal.gold)
                                        drawPath(p, pal.gold, style = outline)
                                    }
                                }
                            }
                        }) {
                            if (major) {
                                Text(tickPage.toString(), Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).wrapContentWidth(unbounded = true),
                                    color = pal.ink, fontSize = 8.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // Fixed marker in the centre; the ticks scroll underneath it.
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2f
                drawLine(pal.gold, Offset(x, size.height * .22f), Offset(x, size.height * .72f), strokeWidth = 4.dp.toPx())
            }
        }
    }
}

@Composable
private fun BulbIcon(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    // Lucide "lightbulb" in gold.
    LucideGlyph(BulbOutline, pal.gold, modifier)
}

// Search (Lucide "search"): replaces the old text glyph in the top bar and the surah dialog.

// Search (Lucide "search"): replaces the old text glyph in the top bar and the surah dialog.
@Composable
internal fun SearchGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(SearchOutline, color, modifier)
}

// Close (Lucide "x"): replaces the old multiplication-sign text in the dialogs.

// Close (Lucide "x"): replaces the old multiplication-sign text in the dialogs.
@Composable
internal fun CloseGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(CloseOutline, color, modifier)
}

// Chevron up (Lucide "chevron-up"): expands the compact reading bar back to the full sheet.

// Chevron up (Lucide "chevron-up"): expands the compact reading bar back to the full sheet.
@Composable
private fun ChevronUpGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(ChevronUpOutline, color, modifier)
}

@Composable
internal fun ChevronLeftGlyph(color: Color, modifier: Modifier = Modifier, strokeDp: Float = 2f) {
    LucideGlyph(ChevronLeftOutline, color, modifier, strokeDp = strokeDp)
}

@Composable
internal fun ChevronRightGlyph(color: Color, modifier: Modifier = Modifier, strokeDp: Float = 2f) {
    LucideGlyph(ChevronRightOutline, color, modifier, strokeDp = strokeDp)
}

// Play (Lucide "play"), filled so it keeps the solid look of the old triangle in the surah rows.

// Play (Lucide "play"), filled so it keeps the solid look of the old triangle in the surah rows.
@Composable
private fun PlayGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(PlayOutline, color, modifier, strokeDp = 1.5f, fillColor = color)
}

// معلومات (Lucide "info"): دائرة و خط و نقطة. نفس سمك باقي الأيقونات.
private val InfoPaths = lucidePaths(
    "M12 2a10 10 0 1 0 0 20 10 10 0 1 0 0-20",
    "M12 16v-4",
    "M12 8h.01",
)

@Composable
private fun InfoGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(InfoPaths, color, modifier, strokeDp = 1.8f)
}

internal fun westernNumber(number: Int): String = number.toString()

// Arabic-Indic digits (٠١٢٣٤٥٦٧٨٩) for the reading-tracking sheet.

// Arabic-Indic digits (٠١٢٣٤٥٦٧٨٩) for the reading-tracking sheet.
private fun arabicIndic(number: Int): String = number.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")

private val MadaniSurahs = setOf(2, 3, 4, 5, 8, 9, 13, 22, 24, 33, 47, 48, 49, 55, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 76, 98, 99, 110)

private val HizbOrdinals = listOf(
    "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر",
    "الحادي عشر", "الثاني عشر", "الثالث عشر", "الرابع عشر", "الخامس عشر", "السادس عشر", "السابع عشر", "الثامن عشر", "التاسع عشر", "العشرون",
    "الحادي والعشرون", "الثاني والعشرون", "الثالث والعشرون", "الرابع والعشرون", "الخامس والعشرون", "السادس والعشرون", "السابع والعشرون", "الثامن والعشرون", "التاسع والعشرون", "الثلاثون",
    "الحادي والثلاثون", "الثاني والثلاثون", "الثالث والثلاثون", "الرابع والثلاثون", "الخامس والثلاثون", "السادس والثلاثون", "السابع والثلاثون", "الثامن والثلاثون", "التاسع والثلاثون", "الأربعون",
    "الحادي والأربعون", "الثاني والأربعون", "الثالث والأربعون", "الرابع والأربعون", "الخامس والأربعون", "السادس والأربعون", "السابع والأربعون", "الثامن والأربعون", "التاسع والأربعون", "الخمسون",
    "الحادي والخمسون", "الثاني والخمسون", "الثالث والخمسون", "الرابع والخمسون", "الخامس والخمسون", "السادس والخمسون", "السابع والخمسون", "الثامن والخمسون", "التاسع والخمسون", "الستون"
)

internal fun hizbOrdinal(number: Int): String = HizbOrdinals.getOrNull(number - 1) ?: "الحزب $number"

/** Time of every window and sheet move (open and close), in ms. Short, and it starts at once. */
private const val WINDOW_MOTION_MS = 240

/**
 * Motion of one window or sheet, as a vertical offset in pixels: 0 is its place, the screen height is below the
 * screen (where it starts when it opens and where it leaves when it closes). It is never negative.
 */

/**
 * Motion of one window or sheet, as a vertical offset in pixels: 0 is its place, the screen height is below the
 * screen (where it starts when it opens and where it leaves when it closes). It is never negative.
 */
internal class DragDismissState(val scope: CoroutineScope, val screenPx: Float) {
    /** Current vertical offset of the window in pixels. Read by the window's layout; written by the drag and the motions. */
    var offsetPx by mutableFloatStateOf(screenPx)
    private var motion: Job? = null
    /** المسافة التي تصعد منها النافذة: ارتفاعها هي، لا ارتفاع الشاشة، فالصعود يبان كامل من الحد السفلي. */
    var enterDistance = screenPx
        private set
    private var entered = false
    /** Height of the dialog area in pixels, measured. A closing window leaves by this much, so it is fully below the edge. */
    var travelPx = 0f
    /** Height of the window itself in pixels, measured. A drag past a third of it closes the window. */
    var windowPx = 0f
    /** Top and bottom of the window itself in the dialog's own coordinates, measured. A drag may start only inside them. */
    var windowTop = -1f
    var windowBottom = -1f
    /** What a drag-close does; set on every composition so it always runs the latest close action. */
    var dismiss: () -> Unit = {}
    var closing = false
        private set

    val leaveDistance: Float get() = if (travelPx > 0f) travelPx else screenPx

    /** Runs one motion from the current offset to [target]; a new motion replaces the one still running. */
    private fun moveTo(target: Float, spec: AnimationSpec<Float>, then: () -> Unit = {}) {
        motion?.cancel()
        motion = scope.launch {
            animate(initialValue = offsetPx, targetValue = target, animationSpec = spec) { value, _ -> offsetPx = value }
            then()
        }
    }

    /** Rises from the bottom to its place. */
    fun rise() = moveTo(0f, tween(WINDOW_MOTION_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))

    /**
     * الصعود الحقيقي: يبدأ من تحت مكانه بمسافة ارتفاعه نفسه، لا من تحت الشاشة كلها.
     * بلا هذا، على شاشة طويلة، الجزء الأكبر من الحركة يقع خارج الشاشة و النافذة كتبان كأنها ظهرت فجأة.
     * يُستدعى مرة واحدة، عندما تُقاس النافذة.
     */
    fun startEnter(heightPx: Float) {
        if (entered || heightPx <= 0f) return
        entered = true
        enterDistance = heightPx
        motion?.cancel()
        offsetPx = heightPx
        moveTo(0f, tween(WINDOW_MOTION_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }

    /** Follows the finger: called on every touch move, so it is a plain state write and not a suspend call. */
    fun dragTo(y: Float) {
        motion?.cancel()
        offsetPx = y.coerceAtLeast(0f)
    }

    /** Springs back to its place after a short drag. */
    fun springBack() = moveTo(0f, spring())

    /** Moves the window down and off the bottom of the screen, then runs [then]. A second close while it moves is ignored. */
    fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        moveTo(leaveDistance, tween(WINDOW_MOTION_MS), then)
    }
}

@Composable
internal fun rememberDragDismiss(): DragDismissState {
    val scope = rememberCoroutineScope()
    val screenPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    return remember { DragDismissState(scope, screenPx) }
}

/**
 * The height of the one real bar, measured as it is laid out. This is layout information the app needs in release, not
 * a harness probe: the windows and the layer they rise in both stop at the bar's top.
 */

/**
 * The height of the one real bar, measured as it is laid out. This is layout information the app needs in release, not
 * a harness probe: the windows and the layer they rise in both stop at the bar's top.
 */
internal object BarMetrics {
    @Volatile var heightPx: Float = 0f
}

/**
 * A window in the middle of the screen: it rises from the bottom. Leaving it (button, Back, outside tap or a drag down
 * on the window) moves it down. The drag gesture sits on the dialog area itself, which does not move, so the finger is
 * followed exactly.
 */

/**
 * A window in the middle of the screen: it rises from the bottom. Leaving it (button, Back, outside tap or a drag down
 * on the window) moves it down. The drag gesture sits on the dialog area itself, which does not move, so the finger is
 * followed exactly.
 */
@Composable
internal fun SlideWindow(onDismiss: () -> Unit, windowTab: String = "", content: @Composable (DragDismissState) -> Unit) {
    val drag = rememberDragDismiss()
    drag.dismiss = onDismiss
    Dialog(
        onDismissRequest = { drag.close(drag.dismiss) },
        // The window covers the whole screen and draws under the navigation bar, so the window's own colour reaches the
        // bottom edge and the bar area reads as part of it.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Start the rise only once the dialog window is on screen and measured, so the motion is seen.
        LaunchedEffect(Unit) {
            withFrameNanos { }
            drag.rise()
        }
        val nested = remember(drag) { dragNestedScroll(drag) }
        Box(
            Modifier.fillMaxSize()
                .onSizeChanged { drag.travelPx = it.height.toFloat() }
                .nestedScroll(nested)
                .handleDragToDismiss(drag),
            // Every window rises from the bottom edge, not the middle of the screen.
            contentAlignment = Alignment.BottomCenter,
        ) {
            // A tap on the dimmed area outside the window closes it.
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
            content(drag)
        }
    }
}

/**
 * A window rising inside the reader's own window, under the bar. The bar is the reader's own composable, a sibling of
 * this layer inside the Scaffold and drawn after it, so it is above the layer for both paint and touch: the bar keeps
 * every tap in its band while a window is open, and a tab tap changes which window the layer shows without the layer,
 * the scrim or the bar re-mounting. The layer covers the page only - its caller insets it by the bar's height - so the
 * dim can never fall on the bar.
 */

/**
 * A window rising inside the reader's own window, under the bar. The bar is the reader's own composable, a sibling of
 * this layer inside the Scaffold and drawn after it, so it is above the layer for both paint and touch: the bar keeps
 * every tap in its band while a window is open, and a tab tap changes which window the layer shows without the layer,
 * the scrim or the bar re-mounting. The layer covers the page only - its caller insets it by the bar's height - so the
 * dim can never fall on the bar.
 */
@Composable
internal fun WindowLayer(onDismiss: () -> Unit, onLightTap: (() -> Unit)? = null, content: @Composable (DragDismissState) -> Unit) {
    val drag = rememberDragDismiss()
    drag.dismiss = onDismiss
    LaunchedEffect(Unit) {
        withFrameNanos { }
        drag.rise()
    }
    val nested = remember(drag) { dragNestedScroll(drag) }
    Box(
        Modifier.fillMaxSize().onSizeChanged { drag.travelPx = it.height.toFloat() }
            .nestedScroll(nested).handleDragToDismiss(drag),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // The dim, and a tap outside the window closes it. Both stop where the bar begins.
        // التعتيم يتلاشى بتناسب مع نسبة السحب: كامل في مكانه، ويخف كلما نزلت النافذة، ويرجع إذا رجعت.
        val dragFraction = (drag.offsetPx / drag.enterDistance.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val scrimAlpha = ScrimColor.alpha * (1f - dragFraction)
        Box(Modifier.matchParentSize().background(ScrimColor.copy(alpha = scrimAlpha)).pointerInput(Unit) {
            detectTapGestures {
                // A light tap on the dimmed page is the reader's own light tap: it closes the window and toggles the
                // chrome, exactly as a light tap on the page does when nothing is open (her rule for the light tap).
                if (onLightTap != null) onLightTap() else onDismiss()
            }
        })
        content(drag)
    }
}

/**
 * One shape for every window in the app: full width, rounded at the top corners only, square at the bottom, running to
 * the bottom edge and drawing under the navigation bar, with its usable content padded clear of that bar.
 */

/**
 * One shape for every window in the app: full width, rounded at the top corners only, square at the bottom, running to
 * the bottom edge and drawing under the navigation bar, with its usable content padded clear of that bar.
 */
@Composable
internal fun WindowSurface(drag: DragDismissState, windowTab: String = "", bottomPad: Dp? = null,
                            heightFraction: Float? = null, wrapContent: Boolean = false, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    val insets = WindowInsets.navigationBars
    val bottomInset = insets.getBottom(LocalDensity.current)
    if (com.temzit.quran.BuildConfig.DEBUG) WindowProbe.navInset = bottomInset
    val density = LocalDensity.current
    // The sheet ends where the one real bar begins: the bar is drawn once, by the reader, and stays visible behind the
    // window for the whole open and close animation (her request: no second bar inside a window, so nothing to flash).
    val barHeight = bottomPad ?: with(density) {
        val forced = if (WindowProbe.forcedNavInsetDp >= 0) WindowProbe.forcedNavInsetDp * density.density else 0f
        (BarMetrics.heightPx + forced).toDp()
    }
    Box(Modifier.fillMaxSize()) {
        // A tag the harness can look for, so it can tell an open window from a closed one now that windows are no
        // longer dialogs. Debug only: the release build carries neither the tag nor the lookup.
        val windowTag = if (com.temzit.quran.BuildConfig.DEBUG) Modifier.testTag("window-surface") else Modifier
        Surface(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = barHeight).then(windowTag)
                .then(if (heightFraction != null) Modifier.fillMaxHeight(heightFraction) else Modifier)
                .onGloballyPositioned { WindowProbe.noteSurface(it.positionInRoot().x, it.size.width.toFloat(), windowTab) }
                .dragWindowOffset(drag)
                .onGloballyPositioned { coords ->
                    if (com.temzit.quran.BuildConfig.DEBUG) {
                        WindowProbe.surfaceBottom = coords.positionInRoot().y + coords.size.height
                        WindowProbe.surfaceHeight = coords.size.height.toFloat()
                    }
                },
            shape = RoundedCornerShape(topStart = WindowCorner, topEnd = WindowCorner),
            color = pal.surface,
        ) {
            Column(Modifier.fillMaxWidth().then(if (wrapContent) Modifier else Modifier.fillMaxHeight())) {
                Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 44.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(pal.divider))
                }
                // محتوى النافذة محاذى للأسفل داخل سطحها.
                Box(Modifier.fillMaxWidth().then(if (wrapContent) Modifier else Modifier.weight(1f)),
                    contentAlignment = Alignment.BottomCenter) { content() }
            }
        }
    }
}

/** A bottom sheet: it rises from the bottom and leaves toward the bottom. A drag down on it (from its top, or its content when at the top) also closes it. */

/** A bottom sheet: it rises from the bottom and leaves toward the bottom. A drag down on it (from its top, or its content when at the top) also closes it. */
@Composable
internal fun SlideSheet(color: Color, onDismiss: () -> Unit, windowTab: String = "", content: @Composable (DragDismissState) -> Unit) {
    SlideWindow(onDismiss, windowTab) { drag -> WindowSurface(drag, windowTab) { content(drag) } }
}

/**
 * Lists and scrolling content consume the drag, so the window gets it through nested scrolling instead: a drag down
 * that the content cannot use (list at its top) moves the window with the finger; a drag back up first returns the window.
 * On release the window closes (past a third of its height, or a fast fling) or springs back.
 */

/**
 * Lists and scrolling content consume the drag, so the window gets it through nested scrolling instead: a drag down
 * that the content cannot use (list at its top) moves the window with the finger; a drag back up first returns the window.
 * On release the window closes (past a third of its height, or a fast fling) or springs back.
 */
private fun dragNestedScroll(state: DragDismissState) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (state.closing || source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y < 0f && state.offsetPx > 0f) {
            val used = maxOf(available.y, -state.offsetPx)
            state.dragTo(state.offsetPx + used)
            return Offset(0f, used)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (state.closing || source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y > 0f) {
            state.dragTo(state.offsetPx + available.y)
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (state.closing || state.offsetPx <= 0f) return Velocity.Zero
        val windowHeight = if (state.windowPx > 0f) state.windowPx else state.leaveDistance
        if (state.offsetPx > windowHeight / 3f || available.y > 1500f) state.close(state.dismiss) else state.springBack()
        return available
    }
}

/** Moves the window with the finger (applied to the window's surface), and records its height and place on the dialog. */

/** Moves the window with the finger (applied to the window's surface), and records its height and place on the dialog. */
private fun Modifier.dragWindowOffset(state: DragDismissState): Modifier =
    this.onSizeChanged {
        state.windowPx = it.height.toFloat()
        // أول قياس للنافذة هو لحظة صعودها: من تحت مكانها، بمسافة ارتفاعها.
        state.startEnter(it.height.toFloat())
    }
        .onGloballyPositioned { coords ->
            state.windowTop = coords.positionInRoot().y
            state.windowBottom = state.windowTop + coords.size.height
        }
        .graphicsLayer { translationY = state.offsetPx }

/**
 * A drag that starts anywhere on the window (not only on its handle). It is read after the content has had its chance:
 * a list or text that can still scroll takes the move, and only the part it does not use moves the window. So a drag down
 * from the top of a list closes or moves the window, while a drag in a list that is scrolled down scrolls the list.
 * Releasing past about a third of the window's height, or on a quick downward fling, closes it downward; a small drag
 * springs back to its place. A touch that does not move stays a tap for the buttons.
 */

/**
 * A drag that starts anywhere on the window (not only on its handle). It is read after the content has had its chance:
 * a list or text that can still scroll takes the move, and only the part it does not use moves the window. So a drag down
 * from the top of a list closes or moves the window, while a drag in a list that is scrolled down scrolls the list.
 * Releasing past about a third of the window's height, or on a quick downward fling, closes it downward; a small drag
 * springs back to its place. A touch that does not move stays a tap for the buttons.
 */
private fun Modifier.handleDragToDismiss(state: DragDismissState): Modifier = pointerInput(Unit) {
    val slop = 8.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        val top = state.windowTop
        val bottom = state.windowBottom
        if (state.closing || top < 0f || down.position.y < top || down.position.y > bottom) return@awaitEachGesture
        val velocity = VelocityTracker()
        velocity.addPosition(down.uptimeMillis, down.position)
        var lastX = down.position.x
        var lastY = down.position.y
        var totalX = 0f
        var totalY = 0f
        var dragging = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val stepX = change.position.x - lastX
            val stepY = change.position.y - lastY
            lastX = change.position.x
            lastY = change.position.y
            velocity.addPosition(change.uptimeMillis, change.position)
            if (change.isConsumed) {
                // The content used this move (it is scrolling), so the window does not move with it.
                if (!dragging) { totalX = 0f; totalY = 0f }
                continue
            }
            if (!dragging) {
                totalX += stepX
                totalY += stepY
                val upward = totalY < 0f && state.offsetPx <= 0f
                if (abs(totalY) <= slop || abs(totalY) < abs(totalX) || upward) continue
                dragging = true
                state.dragTo(state.offsetPx + totalY)
            } else {
                state.dragTo(state.offsetPx + stepY)
            }
        }
        if (!dragging) return@awaitEachGesture
        val fling = velocity.calculateVelocity().y > 1500f
        val windowHeight = if (state.windowPx > 0f) state.windowPx else state.leaveDistance
        if (state.offsetPx > windowHeight / 3f || (fling && state.offsetPx > 0f)) {
            state.close(state.dismiss)
        } else {
            state.springBack()
        }
    }
}

// The last read position, kept in preferences so the app reopens where she stopped.

// منقول حرفيا من التطبيق السابق (QuranRepository.kt, سطر 9): نوع الآية الذي تستعمله نوافذ الاختيار.
data class Ayah(val surah: Int, val surahName: String, val number: Int, val text: String, val page: Int, val hizb: Int)

// ============================================================================================
// نافذة الإعدادات: منقولة من التطبيق السابق (quran v105)
//   - GearOutline / GearGlyph: MainActivity.kt L2738-2743 و L4477-4481
//   - SettingsSection / SettingsRow / SettingsChoice / SettingsAction / SettingsSwitch: L4582-4638 (private -> internal)
//   - الرأس (العنوان + زر الإغلاق) و التمرير: من نافذة الإعدادات نفسها L2226-2234
// الجديد الوحيد هو الغلاف: النافذة تُعرض داخل مساحة الصفحة مثل نوافذ سور/أحزاب/صفحة، لا في Dialog.
// ============================================================================================

// Gear (Lucide "settings"): نفس المسار الموجود فوق (GearOutline)، هنا الغلاف فقط.
@Composable
internal fun GearGlyph(color: Color, modifier: Modifier = Modifier) {
    LucideGlyph(GearOutline, color, modifier)
}

@Composable
internal fun SettingsSection(title: String, pal: Palette, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 20.dp, bottom = 6.dp))
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = pal.surfaceHigh) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content)
    }
}

@Composable
internal fun SettingsRow(title: String, pal: Palette, description: String = "", onClick: (() -> Unit)? = null,
                         control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = pal.ink, fontSize = 16.sp, fontFamily = AppType.ui)
            if (description.isNotBlank()) {
                Text(description, color = pal.muted, fontSize = 12.5.sp, lineHeight = 18.sp, fontFamily = AppType.ui,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        control()
    }
}

// The value side of a row: the options side by side, the chosen one in the accent colour.
@Composable
internal fun SettingsChoice(value: String, options: List<Pair<String, String>>, pal: Palette, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (key, label) ->
            val chosen = key == value
            Surface(shape = RoundedCornerShape(12.dp), color = if (chosen) pal.accent else pal.surface,
                modifier = Modifier.height(32.dp).clickable { if (!chosen) onPick(key) }) {
                Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (chosen) pal.onAccent else pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
                }
            }
        }
    }
}

// An action on the value side, such as opening the phone's speech settings.
@Composable
internal fun SettingsAction(label: String, pal: Palette, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = pal.surface, modifier = Modifier.height(32.dp).clickable(onClick = onClick)) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(label, color = pal.accent, fontSize = 13.sp, fontFamily = AppType.ui)
        }
    }
}

@Composable
internal fun SettingsSwitch(on: Boolean, pal: Palette, onChange: (Boolean) -> Unit) {
    Switch(checked = on, onCheckedChange = onChange)
}

/** نافذة الإعدادات. المظهر (فاتح/داكن/حسب الجهاز) هو أول صف، وهو الذي يطبّق DarkPalette على التطبيق كله. */
@Composable
internal fun SettingsWindow(
    themeMode: String,
    onThemeMode: (String) -> Unit,
    onOpenLicences: () -> Unit,
    reciterName: String,
    downloadsCount: Int,
    downloadsSize: String,
    tafsirRows: List<Triple<String, String, String>>,
    tafsirBusyTitle: String?,
    tafsirProgress: Int,
    onTafsirPack: (String) -> Unit,
    onOpenGestures: () -> Unit,
    bookmarksCount: Int,
    onOpenBookmarks: () -> Unit,
    packLine: String,
    onReinstallPack: () -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOn: (Boolean) -> Unit,
    wifiOnly: Boolean,
    onWifiOnly: (Boolean) -> Unit,
    onOpenReciters: () -> Unit,
    onOpenDownloads: () -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        // The handle stays at the top; only the settings below it scroll.
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            Text("الإعدادات", Modifier.align(Alignment.Center), color = pal.gold, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = AppType.ui)
            // زر الإغلاق بلا خلفية، كيما باقي النوافذ.
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).clickable { onClose() }.semantics { contentDescription = "إغلاق" }, contentAlignment = Alignment.Center) {
                CloseGlyph(pal.strong, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            SettingsSection("المظهر والقراءة", pal) {
                SettingsRow("المظهر", pal, "فاتح أو داكن أو تابع للهاتف.",
                    control = {
                        SettingsChoice(themeMode, listOf(THEME_LIGHT to "فاتح", THEME_DARK to "داكن", THEME_SYSTEM to "حسب الجهاز"), pal) { onThemeMode(it) }
                    })
                // المقترح 10: لائحة الصفحات المحفوظة.
                SettingsRow("العلامات", pal, "الصفحات المحفوظة: الاسم وأول سطر ورقم الصفحة.",
                    control = { SettingsAction(if (bookmarksCount == 0) "عرض" else "عرض (${westernNumber(bookmarksCount)})", pal) { onOpenBookmarks() } })
                // المقترح 9: وضع القراءة. التكبير (المقترح 11) ما تبناش، فالصف كيقول الوضع
                // الحالي بلا ما يخترع خيار ما كاينش.
                SettingsRow("وضع القراءة", pal, "الوضع الحالي: صفحة كاملة.",
                    control = { })
                // المقترح 9: إبقاء الشاشة مضاءة أثناء القراءة.
                SettingsRow("إبقاء الشاشة مضاءة", pal, "الشاشة ما تنطفاش و أنت كتقرا.",
                    control = { SettingsSwitch(keepScreenOn, pal) { onKeepScreenOn(it) } })
                // المقترح 3: البطاقة اللي كتشرح الإيماءات كتتعاود تتفتح من هنا.
                SettingsRow("إيماءات القارئ", pal, "شرح اللمس والسحب والضغط المطول.",
                    control = { SettingsAction("عرض", pal) { onOpenGestures() } })
            }
            Spacer(Modifier.height(18.dp))
            // المقترح 9: صف حزمة المصحف. كان المسار الوحيد لتثبيت الحزمة هو أول تشغيل،
            // و رسالة البحث كانت تطالب بحزمة جديدة و ما كاينش منين تجيبها بعد التثبيت.
            SettingsSection("حزمة المصحف", pal) {
                SettingsRow("حزمة المصحف", pal, packLine,
                    control = { SettingsAction("إعادة التثبيت", pal) { onReinstallPack() } })
            }
            Spacer(Modifier.height(18.dp))
            // الاستماع: القارئ و ما نُزّل من تلاوات. السورة كاملة، بلا اختيار مدى.
            SettingsSection("الاستماع", pal) {
                SettingsRow("القارئ", pal, reciterName,
                    control = { SettingsAction("تغيير", pal) { onOpenReciters() } })
                // المقترح 8: «التنزيل على Wi-Fi فقط».
                SettingsRow("التنزيل على Wi-Fi فقط", pal, "التلاوات ما تتنزّلش على بيانات الهاتف.",
                    control = { SettingsSwitch(wifiOnly, pal) { onWifiOnly(it) } })
                SettingsRow("التلاوات المنزلة", pal,
                    if (downloadsCount == 0) "لا شيء محفوظ بعد. تشغيل سورة مرة واحدة يحفظها."
                    else "$downloadsCount سورة · $downloadsSize",
                    control = { SettingsAction("عرض", pal) { onOpenDownloads() } })
            }
            Spacer(Modifier.height(18.dp))
            // التفسير: حزمة محلية تُنزَّل من داخل التطبيق، بلا منتقي ملفات. النص ما كيدخلش للـAPK.
            SettingsSection("التفسير", pal) {
                // كل حزمة بصفها: العنوان، المدى و حالة التثبيت، و الزر (تنزيل / حذف).
                tafsirRows.forEach { row ->
                    val busyHere = tafsirBusyTitle == row.first
                    SettingsRow(row.first, pal, row.second,
                        control = {
                            if (busyHere) {
                                Text(
                                    if (tafsirProgress > 0) "جارٍ التنزيل… $tafsirProgress%" else "جارٍ التنزيل…",
                                    color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
                            } else if (tafsirBusyTitle != null) {
                                Text("…", color = pal.muted, fontSize = 13.sp, fontFamily = AppType.ui)
                            } else {
                                SettingsAction(row.third, pal) { onTafsirPack(row.first) }
                            }
                        })
                }
                // الخطأ كيبان ف صف الحزمة بوحدو (تحت العنوان، حدا الزر). كان هنا سطر زايد
                // كيتعاود و كيخرج على عرض البطاقة، فتحيد.
            }
            Spacer(Modifier.height(18.dp))
            // التراخيص: نص اتفاقية مجمع الملك فهد الذي يجيء مع خطوط المصحف، كما في التطبيق السابق.
            SettingsSection("عن التطبيق", pal) {
                // الإصدار ظاهر هنا حتى يُعرف أي بناء مثبّت على الهاتف من الشاشة نفسها.
                SettingsRow("الإصدار", pal,
                    com.temzit.quran.BuildConfig.VERSION_NAME + " (" + com.temzit.quran.BuildConfig.VERSION_CODE + ")",
                    control = {})
                SettingsRow("التراخيص", pal, "خطوط المصحف واتفاقية استخدامها.",
                    control = { SettingsAction("عرض", pal) { onOpenLicences() } })
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

// مفاتيح المظهر: نفس المفاتيح والقيم التي يستعملها التطبيق السابق (quran_settings / theme_mode).
internal const val THEME_SYSTEM = "system"
internal const val THEME_LIGHT = "light"
internal const val THEME_DARK = "dark"
internal const val THEME_KEY = "theme_mode"
