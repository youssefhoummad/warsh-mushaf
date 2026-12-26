package com.temzit.quran.oldui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** A note that must be shown once per app run and then not again until the app is restarted. */
internal object SpeechNoticeOnce {
    private val shown = mutableSetOf<String>()
    fun firstTime(message: String): Boolean = shown.add(message)
}

/**
 * Lets the on-device Arabic pack be asked about once per process. The question is a support check, and asking it again
 * on every recomposition is what made the speech service's own dialog come back each time it was closed.
 */
internal object ArabicPackProbe {
    private var claimed = false
    fun claim(): Boolean {
        if (claimed) return false
        claimed = true
        return true
    }
}

// The request the recognizer is given. With [offline] it carries EXTRA_PREFER_OFFLINE (the on-device model); without it the
// engine is free to use the network. A session starts with the on-device attempt and falls back to the network once, only
// when the engine reports a real failure (see ArabicSpeech.onError). On a phone with a connection but without the downloaded
// Arabic pack the on-device attempt answers ERROR_LANGUAGE_UNAVAILABLE, which is what triggers that fallback.
internal fun recognitionIntent(context: Context, offline: Boolean, languageTag: String = "ar"): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

// The notes she can see. Kept here so the decision below and the text she reads are the same thing.
internal const val SPEECH_NO_CONNECTION =
    "لا يوجد اتصال بالإنترنت، والتعرف على الكلام يحتاجه. المراجعة تعمل بدون ميكروفون من الشاشة نفسها."
// Said once, plainly: this phone cannot do Arabic speech, and the review runs without the microphone.
internal const val SPEECH_NO_ARABIC =
    "خدمة الكلام في هذا الهاتف لا تتعرف على العربية. المراجعة تعمل بدون ميكروفون من الشاشة نفسها."
internal const val SPEECH_NO_PACK = SPEECH_NO_ARABIC
internal const val SPEECH_NO_CONNECTION_NO_PACK = SPEECH_NO_ARABIC
// The phone has a connection and the network attempt still failed, and the on-device pack is not installed either.
// Saying "no internet" there is simply untrue, so she is told which of the two actually failed.
// Every Arabic tag the service refused: this phone's speech service cannot do Arabic at all, which is not a connection
// problem and must not be reported as one.
internal const val SPEECH_PACK_MISSING_ONLINE = SPEECH_NO_ARABIC
internal const val SPEECH_GAVE_UP = "تعذر التعرف على الكلام بعد عدة محاولات. تحقق من الاتصال ثم أعد المحاولة"
internal const val SPEECH_BUSY_WAIT = "الخدمة مشغولة، ننتظر لحظة…"
internal const val SPEECH_NETWORK_WAIT = "مشكلة في الشبكة للتعرف على الكلام، ننتظر لحظة…"
internal const val SPEECH_OTHER_WAIT = "تعذر التعرف على الكلام، ننتظر لحظة…"
internal const val SPEECH_NO_PERMISSION = "لا يوجد إذن للميكروفون. فعّله من إعدادات الهاتف ثم أعد المحاولة"
internal const val SPEECH_NO_AUDIO = "تعذر قراءة الصوت من الميكروفون"
internal const val SPEECH_OFFLINE_FALLBACK = "تعذر الوصول إلى خدمة الكلام عبر الشبكة، نجرّب التعرف على الجهاز…"
internal const val SPEECH_NETWORK_FALLBACK = "تعذر التعرف على الجهاز، نجرّب عبر الشبكة…"

/** What to do after the speech service reports an error. */
internal sealed interface SpeechRecovery {
    /** Silence or no match: listen again, nothing went wrong. */
    object Restart : SpeechRecovery
    /** The network attempt failed: try once on the device's own model. */
    object Offline : SpeechRecovery
    /** Listen again after a short wait. */
    data class Again(val message: String) : SpeechRecovery
    /** Stop and tell her why. */
    data class Stop(val message: String) : SpeechRecovery
}

/**
 * Decides what happens after an error, in one place and without Android, so both speech paths can be checked off-device.
 *
 * [offlineAttempt] is true when the failed attempt asked for the on-device model; [offlineTried] is true once the
 * on-device model has been tried in this session; [online] is whether the phone has a network right now; [triesLeft] is
 * false when the quick retries are used up; [sdk] is Build.VERSION.SDK_INT, passed in so this stays testable.
 *
 * The rule for the language message: it is shown only when the service really says Arabic is not supported or not
 * available, and only on the network attempt. If the on-device attempt is the one that lacks the pack, the real cause is
 * the failed connection, so she is told that instead.
 */
internal fun speechRecovery(
    error: Int,
    sdk: Int,
    offlineAttempt: Boolean,
    offlineTried: Boolean,
    online: Boolean,
    triesLeft: Boolean,
): SpeechRecovery = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechRecovery.Restart
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
        when {
            !offlineAttempt && !offlineTried -> SpeechRecovery.Offline
            !online -> SpeechRecovery.Stop(SPEECH_NO_CONNECTION)
            !triesLeft -> SpeechRecovery.Stop(SPEECH_GAVE_UP)
            else -> SpeechRecovery.Again(SPEECH_NETWORK_WAIT)
        }
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
        if (triesLeft) SpeechRecovery.Again(SPEECH_BUSY_WAIT) else SpeechRecovery.Stop(SPEECH_GAVE_UP)
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechRecovery.Stop(SPEECH_NO_PERMISSION)
    SpeechRecognizer.ERROR_AUDIO -> SpeechRecovery.Stop(SPEECH_NO_AUDIO)
    else -> when {
        !isLanguageError(error, sdk) ->
            if (triesLeft) SpeechRecovery.Again(SPEECH_OTHER_WAIT) else SpeechRecovery.Stop(SPEECH_GAVE_UP)
        // The on-device model has no Arabic pack; the connection was already the thing that failed.
        // If the phone is online, the connection is not the cause and must not be blamed.
        offlineAttempt -> SpeechRecovery.Stop(if (online) SPEECH_PACK_MISSING_ONLINE else SPEECH_NO_CONNECTION_NO_PACK)
        // The service itself does not offer Arabic, on the network attempt, after every tag was tried: that is the real
        // cause, and it is not the connection. On a phone with a network this is the honest message.
        else -> SpeechRecovery.Stop(if (online) SPEECH_NO_ARABIC else SPEECH_NO_PACK)
    }
}

// ERROR_LANGUAGE_* only exist from API 33, and only from 33 does the service report them.
internal fun isLanguageError(error: Int, sdk: Int): Boolean =
    sdk >= 33 && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)

// Thin wrapper over SpeechRecognizer for Arabic recitation.
// Everything runs on the main thread (SpeechRecognizer requires it). Call release() when the screen goes away.
class ArabicSpeech(
    context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onFatal: (String) -> Unit,
    private val isOnline: () -> Boolean = { true },
) {
    private val appContext = context.applicationContext
    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
        } else {
            null
        }
    private val main = Handler(Looper.getMainLooper())
    private var listening = false
    private var failures = 0
    private var stopped = false
    // The on-device model is asked for first; the network attempt is the fallback, tried once if the device model cannot
    // answer (and never for silence, a timeout, a busy service, a missing permission or an audio problem).
    private var preferOffline = true
    private var networkTried = false
    private val offlineAttempt: Boolean get() = preferOffline
    // Whether the on-device model has been tried already in this session, so it is never tried twice in a row.
    private var offlineTried = false

    val available: Boolean get() = recognizer != null

    // Starts one listening session. The caller restarts it after onFinal/onFatal while it still wants more.
    fun start() {
        val rec = recognizer ?: run {
            onFatal("خدمة التعرف على الكلام غير متوفرة على هذا الجهاز")
            return
        }
        if (listening) return
        // A session that was stopped and started again begins again with the on-device attempt.
        if (stopped) { preferOffline = true; networkTried = false; offlineTried = false }
        stopped = false
        rec.setRecognitionListener(listener)
        val intent = recognitionIntent(appContext, preferOffline)
        listening = true
        onStatus("جاري الاستماع…")
        runCatching { rec.startListening(intent) }.onFailure {
            listening = false
            onFatal("تعذر بدء الاستماع. أعد المحاولة بعد لحظات")
        }
    }

    // Cancel immediately so the microphone is released and partial/final results cannot update a stopped session.
    fun stop() {
        stopped = true
        listening = false
        main.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
    }

    fun release() {
        stopped = true
        listening = false
        main.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.setRecognitionListener(null) }
        runCatching { recognizer?.destroy() }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { if (!stopped) onStatus("جاري الاستماع…") }
        override fun onBeginningOfSpeech() { if (!stopped) onStatus("جاري الاستماع…") }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { if (!stopped) onStatus("جاري معالجة ما قلت…") }

        override fun onPartialResults(partialResults: Bundle?) {
            if (stopped) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) onPartial(text)
        }

        override fun onResults(results: Bundle?) {
            listening = false
            if (stopped) return
            failures = 0
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            onFinal(text)
        }

        override fun onError(error: Int) {
            listening = false
            if (stopped) return
            // If the on-device attempt fails for a real reason, the network is the fallback - once. Silence, no match, a
            // timeout, a busy service, a missing permission or an audio error say nothing about the on-device model, so they
            // go to the normal recovery below instead of switching the whole session to the network.
            if (preferOffline && !networkTried && error !in KEEP_ATTEMPT_ERRORS) {
                networkTried = true
                preferOffline = false
                failures = 0
                onStatus(SPEECH_NETWORK_FALLBACK)
                main.postDelayed({ if (!stopped) start() }, 300L)
                return
            }
            when (val action = speechRecovery(error, Build.VERSION.SDK_INT, offlineAttempt, offlineTried, isOnline(),
                    failures < MAX_FAILURES)) {
                SpeechRecovery.Restart -> { failures = 0; onFinal("") }
                SpeechRecovery.Offline -> {
                    // The network attempt failed: go back to the device's own model, which is the attempt that works on
                    // her phone when the Arabic pack is installed.
                    preferOffline = true
                    offlineTried = true
                    onStatus(SPEECH_OFFLINE_FALLBACK)
                    main.postDelayed({ if (!stopped) start() }, 400L)
                }
                is SpeechRecovery.Again -> retryLater(action.message)
                is SpeechRecovery.Stop -> { failures = 0; onFatal(action.message) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    // A few quick retries with a growing gap; the caller above decides when they are used up.
    private fun retryLater(message: String) {
        failures++
        onStatus(message)
        main.postDelayed({ if (!stopped) start() }, 800L * failures)
    }

    private companion object {
        const val MAX_FAILURES = 3
        val KEEP_ATTEMPT_ERRORS = setOf(
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, SpeechRecognizer.ERROR_AUDIO,
        )
    }
}
