package com.pally.playfootball

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.accessibility.AccessibilityManager
import java.util.Locale

/**
 * Match commentator built on Android TextToSpeech.
 *
 * Works alongside TalkBack: all lines are spoken by this app's own TTS engine
 * with media audio attributes + audio focus, never routed through
 * AccessibilityManager/announceForAccessibility.
 *
 * Robustness:
 *  - discovers every installed TTS engine (system default, Google TTS, vendor
 *    engines) and uses the first one that really has Arabic voice data;
 *  - 8 s init timeout per engine and automatic fallback to the next engine;
 *  - queues lines while initialising and flushes them when ready;
 *  - exposes diagnostics (engine, init status, setLanguage/setVoice results,
 *    last speak result, error text) for the Arabic Settings screen.
 */
class Speaker(context: Context) {

    companion object {
        const val GOOGLE_TTS = "com.google.android.tts"
    }

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val am = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var engine: TextToSpeech? = null
    private var ttsOther: TextToSpeech? = null

    private var ready = false
    private var arabicOk = false
    private var readyOther = false
    private var otherOk = false
    private var otherLang = "en"
    private var currentLang = "ar"

    private var initializing = false
    private var initFailed = false
    private var enginesToTry: List<String?> = listOf(null)
    private var attemptIndex = 0
    private var initToken = 0
    private var utteranceSeq = 0
    private var lastUtteranceId = ""

    private data class PendingLine(val text: String, val flush: Boolean)
    private val pending = mutableListOf<PendingLine>()

    var ttsEnabled = true
    var onAnnounce: ((String) -> Unit)? = null
    var onUtteranceFinished: (() -> Unit)? = null

    // ---- diagnostics shown in Settings ----
    var diagEngine: String = "غير محدد"
    var diagInitStatus: String = "لم يبدأ"
    var diagLanguageResult: Int = -99
    var diagVoiceResult: Int = -99
    var diagVoiceName: String = ""
    var diagSpeakResult: Int = -99
    var diagError: String = ""

    private val speechAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var focusRequest: AudioFocusRequest? = null

    private val initTimeoutRunnable = Runnable {
        if (!ready) nextAttempt("انتهت مهلة تهيئة المحرك")
    }

    val talkBackOn: Boolean
        get() = try {
            val a = am
            a != null && a.isEnabled && a.isTouchExplorationEnabled
        } catch (e: Exception) {
            false
        }

    val initDone: Boolean
        get() = ready || initFailed

    val isInitializing: Boolean
        get() = initializing

    val arabicAvailable: Boolean
        get() = ready && arabicOk

    val otherAvailable: Boolean
        get() = readyOther && otherOk

    fun init() {
        mainHandler.removeCallbacks(initTimeoutRunnable)
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
        }
        engine = null
        ready = false
        arabicOk = false
        initFailed = false
        initializing = true
        diagError = ""
        diagLanguageResult = -99
        diagVoiceResult = -99
        diagVoiceName = ""
        diagSpeakResult = -99
        diagInitStatus = "جاري تجهيز المحركات"
        attemptIndex = 0
        enginesToTry = buildEngineList()
        startAttempt()
    }

    fun retryInit() {
        if (arabicAvailable) return
        init()
    }

    private fun buildEngineList(): List<String?> {
        val list = mutableListOf<String?>()
        list.add(null) // system default first
        try {
            val pm = appContext.packageManager
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            val services = pm.queryIntentServices(intent, 0)
            if (services != null) {
                for (si in services) {
                    val pkg = si.serviceInfo?.packageName ?: continue
                    if (!list.contains(pkg)) list.add(pkg)
                }
            }
        } catch (e: Exception) {
        }
        try {
            for (e in TextToSpeech.getEngines()) {
                if (!list.contains(e)) list.add(e)
            }
        } catch (e: Exception) {
        }
        if (list.contains(GOOGLE_TTS)) {
            list.remove(GOOGLE_TTS)
            list.add(1, GOOGLE_TTS)
        }
        return list
    }

    private fun startAttempt() {
        if (attemptIndex >= enginesToTry.size) {
            markFailed("لا يوجد محرك صوت على الجهاز")
            return
        }
        val pkg = enginesToTry[attemptIndex]
        val seq = ++initToken
        diagEngine = pkg ?: "المحرك الافتراضي"
        diagInitStatus = "جاري تهيئة المحرك"
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
        }
        engine = null
        try {
            val listener = TextToSpeech.OnInitListener { status ->
                mainHandler.post {
                    if (seq != initToken) return@post
                    if (status == TextToSpeech.SUCCESS) {
                        diagInitStatus = "تمت تهيئة المحرك"
                        configureArabic()
                    } else {
                        nextAttempt("فشل بدء المحرك")
                    }
                }
            }
            engine = if (pkg == null) {
                TextToSpeech(appContext, listener)
            } else {
                TextToSpeech(appContext, listener, pkg)
            }
        } catch (e: Exception) {
            engine = null
            nextAttempt("تعذر بدء المحرك")
            return
        }
        mainHandler.removeCallbacks(initTimeoutRunnable)
        mainHandler.postDelayed(initTimeoutRunnable, 8000L)
    }

    private fun nextAttempt(reason: String) {
        mainHandler.removeCallbacks(initTimeoutRunnable)
        if (reason.isNotEmpty()) {
            diagError = reason
            diagInitStatus = reason
        }
        initToken++
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
        }
        engine = null
        ready = false
        arabicOk = false
        attemptIndex++
        if (attemptIndex >= enginesToTry.size) {
            markFailed(reason)
        } else {
            startAttempt()
        }
    }

    private fun markFailed(reason: String) {
        mainHandler.removeCallbacks(initTimeoutRunnable)
        ready = false
        arabicOk = false
        otherOk = false
        readyOther = false
        initializing = false
        initFailed = true
        diagInitStatus = "فشل: $reason"
        if (diagError.isBlank()) diagError = reason
    }

    private fun attachListener(e: TextToSpeech) {
        try {
            e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                }

                override fun onDone(utteranceId: String?) {
                    finished(utteranceId)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    finished(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    diagError = "خطأ نطق $errorCode"
                    finished(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    finished(utteranceId)
                }
            })
        } catch (e: Exception) {
        }
    }

    private fun finished(utteranceId: String?) {
        if (utteranceId == null || utteranceId.isEmpty()) return
        mainHandler.post {
            if (utteranceId == lastUtteranceId) {
                lastUtteranceId = ""
                onUtteranceFinished?.invoke()
            }
        }
    }

    private fun configureArabic() {
        val e = engine
        if (e == null) {
            nextAttempt("المحرك غير متاح")
            return
        }
        attachListener(e)
        try {
            e.setAudioAttributes(speechAttrs)
        } catch (ex: Exception) {
        }

        var best: Voice? = null
        var bestScore = -1
        try {
            val voices = e.voices
            if (voices != null) {
                val pref = listOf("SY", "SA", "EG", "AE", "JO", "LB", "IQ", "MA", "DZ", "TN", "LY")
                for (v in voices) {
                    val loc: Locale? = v.locale
                    if (loc == null || loc.language != "ar") continue
                    var score = 1
                    val idx = pref.indexOf(loc.country.uppercase(Locale.US))
                    if (idx >= 0) score += (pref.size - idx)
                    if (!v.isNetworkConnectionRequired) score += 100
                    score += v.quality.coerceIn(0, 400) / 100
                    if (score > bestScore) {
                        bestScore = score
                        best = v
                    }
                }
            }
        } catch (ex: Exception) {
            diagError = "تعذر قراءة الأصوات"
        }

        var voiceRes = -99
        val chosen = best
        if (chosen != null) {
            try {
                voiceRes = e.setVoice(chosen)
                if (voiceRes == TextToSpeech.SUCCESS) {
                    arabicOk = true
                    diagVoiceName = chosen.name
                }
            } catch (ex: Exception) {
                voiceRes = -99
            }
        }
        diagVoiceResult = voiceRes

        if (!arabicOk) {
            val candidates = listOf(
                Locale("ar", "SY"), Locale("ar", "SA"), Locale("ar", "EG"),
                Locale("ar", "AE"), Locale("ar", "MA"), Locale("ar", "DZ"),
                Locale("ar", "TN"), Locale("ar")
            )
            for (loc in candidates) {
                try {
                    val r = e.setLanguage(loc)
                    diagLanguageResult = r
                    if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED && r >= 0) {
                        arabicOk = true
                        break
                    }
                } catch (ex: Exception) {
                    diagLanguageResult = -99
                }
            }
        } else {
            diagLanguageResult = 0
        }

        if (!arabicOk) {
            nextAttempt("المحرك لا يدعم العربية")
            return
        }

        try {
            e.setAudioAttributes(speechAttrs)
            e.setSpeechRate(1.05f)
            e.setPitch(1.0f)
        } catch (ex: Exception) {
        }
        mainHandler.removeCallbacks(initTimeoutRunnable)
        ready = true
        initializing = false
        initFailed = false
        diagInitStatus = "جاهز"
        flushPending()
    }

    fun setCommentaryLanguage(lang: String) {
        currentLang = lang
        if (lang == "en" || lang == "fr" || lang == "es") {
            otherLang = lang
            ensureOther()
        }
    }

    private fun ensureOther() {
        if (ttsOther != null) {
            applyOtherLocale()
            return
        }
        try {
            ttsOther = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    mainHandler.post { applyOtherLocale() }
                }
            }
        } catch (e: Exception) {
            ttsOther = null
        }
    }

    private fun applyOtherLocale() {
        val e = ttsOther ?: return
        attachListener(e)
        try {
            e.setAudioAttributes(speechAttrs)
        } catch (ex: Exception) {
        }
        val loc = when (otherLang) {
            "fr" -> Locale.FRANCE
            "es" -> Locale("es", "ES")
            else -> Locale.US
        }
        var r = -99
        try {
            r = e.setLanguage(loc)
        } catch (ex: Exception) {
        }
        otherOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED && r >= 0
        if (!otherOk) {
            val fallback = when (otherLang) {
                "fr" -> Locale.FRENCH
                "es" -> Locale("es")
                else -> Locale.ENGLISH
            }
            try {
                val r2 = e.setLanguage(fallback)
                otherOk = r2 != TextToSpeech.LANG_MISSING_DATA && r2 != TextToSpeech.LANG_NOT_SUPPORTED && r2 >= 0
            } catch (ex: Exception) {
            }
        }
        try {
            e.setSpeechRate(1.05f)
            e.setPitch(1.0f)
        } catch (ex: Exception) {
        }
        readyOther = true
    }

    private fun hasArabic(text: String): Boolean {
        for (ch in text) {
            if (ch.code in 0x0600..0x06FF) return true
        }
        return false
    }

    private fun params(): Bundle {
        val b = Bundle()
        b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_PAN, 0.0f)
        return b
    }

    @Suppress("DEPRECATION")
    private fun requestFocus() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                var req = focusRequest
                if (req == null) {
                    req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(speechAttrs)
                        .setAcceptsDelayedFocusGain(false)
                        .setOnAudioFocusChangeListener { _ -> }
                        .build()
                    focusRequest = req
                }
                if (req != null) audioManager.requestAudioFocus(req)
            } else {
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (e: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                audioManager.abandonAudioFocus(null)
            }
        } catch (e: Exception) {
        }
    }

    private fun addPending(text: String, flush: Boolean) {
        if (pending.size >= 6) pending.removeAt(0)
        pending.add(PendingLine(text, flush))
    }

    private fun flushPending() {
        if (pending.isEmpty()) return
        val copy = pending.toList()
        pending.clear()
        for (p in copy) speakNow(p.text, p.flush)
    }

    /**
     * Speaks [text]. Returns true when the line was accepted (now or queued
     * while the engine is still initialising); false when speech is off or no
     * engine is ready. Never falls back to AccessibilityManager announcements.
     */
    fun say(text: String, flush: Boolean = false): Boolean {
        if (text.isBlank()) return false
        if (!ttsEnabled) return false
        if (!ready) {
            if (!initializing) {
                init()
                if (!initializing && initFailed) return false
            }
            addPending(text, flush)
            return true
        }
        return speakNow(text, flush)
    }

    private fun speakNow(text: String, flush: Boolean): Boolean {
        val wantsOther = currentLang != "ar" && !hasArabic(text)
        val e = if (wantsOther) ttsOther else engine
        val langReady = if (wantsOther) (readyOther && otherOk) else (ready && arabicOk)
        if (e == null || !langReady) {
            diagSpeakResult = -100
            return false
        }
        return try {
            requestFocus()
            val id = "p" + (++utteranceSeq)
            lastUtteranceId = id
            val res = e.speak(
                text,
                if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                params(),
                id
            )
            diagSpeakResult = res
            if (res != TextToSpeech.SUCCESS) {
                lastUtteranceId = ""
                diagError = "رفض المحرك أمر النطق"
            }
            res == TextToSpeech.SUCCESS
        } catch (ex: Exception) {
            diagSpeakResult = -99
            diagError = "خطأ في النطق"
            lastUtteranceId = ""
            false
        }
    }

    fun stop() {
        lastUtteranceId = ""
        pending.clear()
        try {
            engine?.stop()
        } catch (e: Exception) {
        }
        try {
            ttsOther?.stop()
        } catch (e: Exception) {
        }
        abandonFocus()
    }

    fun release() {
        mainHandler.removeCallbacks(initTimeoutRunnable)
        lastUtteranceId = ""
        pending.clear()
        initToken++
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
        }
        try {
            ttsOther?.stop()
            ttsOther?.shutdown()
        } catch (e: Exception) {
        }
        engine = null
        ttsOther = null
        ready = false
        readyOther = false
        arabicOk = false
        otherOk = false
        initializing = false
        abandonFocus()
    }
}
