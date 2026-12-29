package com.pally.playfootball

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.accessibility.AccessibilityManager
import java.util.Locale

/**
 * Arabic (and other language) match commentator built on Android TextToSpeech.
 *
 * Robustness notes:
 *  - waits for the engine init callback before speaking; retries on a second
 *    engine (Google TTS) when the default engine has no Arabic voice data;
 *  - reports availability through [initDone] / [arabicAvailable] so the UI can
 *    show a clear Arabic message when the phone has no Arabic speech data;
 *  - every utterance has an id and completion is reported through
 *    [onUtteranceFinished] so the caller can queue lines in sync with speech.
 */
class Speaker(context: Context) {

    private val appContext: Context = context.applicationContext
    private var ttsAr: TextToSpeech? = null
    private var ttsOther: TextToSpeech? = null
    private var readyAr = false
    private var readyOther = false
    private var arabicOk = false
    private var otherOk = false
    private var otherLang = "en"
    private var currentLang = "ar"
    private var triedGoogle = false
    private var lastUtteranceId = ""
    var initFailed = false
    var ttsEnabled = true
    var onAnnounce: ((String) -> Unit)? = null
    var onUtteranceFinished: (() -> Unit)? = null

    private val am = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val speechAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    val talkBackOn: Boolean
        get() = try {
            am.isEnabled && am.isTouchExplorationEnabled
        } catch (e: Exception) {
            false
        }

    /** True once the Arabic engine finished initialising (successfully or not). */
    val initDone: Boolean
        get() = readyAr || initFailed

    val arabicAvailable: Boolean
        get() = readyAr && arabicOk

    val otherAvailable: Boolean
        get() = readyOther && otherOk

    fun init() {
        readyAr = false
        arabicOk = false
        initFailed = false
        triedGoogle = false
        try {
            ttsAr?.shutdown()
        } catch (e: Exception) {
        }
        ttsAr = null
        try {
            ttsAr = TextToSpeech(appContext) { status ->
                mainHandler.post { handleInit(status, false) }
            }
        } catch (e: Exception) {
            ttsAr = null
            markFailed()
        }
    }

    /** Re-run engine initialisation when the user installed voice data meanwhile. */
    fun retryInit() {
        if (arabicAvailable) return
        init()
    }

    private fun handleInit(status: Int, google: Boolean) {
        if (status != TextToSpeech.SUCCESS) {
            if (!google && !triedGoogle) {
                startGoogleEngine()
            } else {
                markFailed()
            }
            return
        }
        configureAr()
    }

    private fun startGoogleEngine() {
        triedGoogle = true
        try {
            ttsAr?.shutdown()
        } catch (e: Exception) {
        }
        ttsAr = null
        try {
            ttsAr = TextToSpeech(appContext, { status ->
                mainHandler.post { handleInit(status, true) }
            }, "com.google.android.tts")
        } catch (e: Exception) {
            ttsAr = null
            markFailed()
        }
    }

    private fun markFailed() {
        readyAr = false
        arabicOk = false
        initFailed = true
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

    private fun configureAr() {
        val e = ttsAr
        if (e == null) {
            markFailed()
            return
        }
        attachListener(e)
        try {
            e.setAudioAttributes(speechAttrs)
        } catch (ex: Exception) {
        }

        // 1) pick an explicit Arabic voice when the engine lists any
        var best: Voice? = null
        var bestScore = -1
        try {
            val voices = e.voices
            if (voices != null) {
                val pref = listOf("SY", "SA", "EG", "AE", "MA", "JO", "LB", "IQ", "DZ", "TN", "LY")
                for (v in voices) {
                    val loc: Locale? = v.locale
                    if (loc == null || loc.language != "ar") continue
                    var score = 1
                    val idx = pref.indexOf(loc.country.uppercase(Locale.US))
                    if (idx >= 0) score += (pref.size - idx)
                    if (!v.isNetworkConnectionRequired) score += 50
                    score += v.quality.coerceIn(0, 500) / 100
                    if (score > bestScore) {
                        bestScore = score
                        best = v
                    }
                }
            }
        } catch (ex: Exception) {
        }
        if (best != null) {
            try {
                val r = e.setVoice(best)
                if (r == TextToSpeech.SUCCESS) arabicOk = true
            } catch (ex: Exception) {
            }
        }

        // 2) otherwise try Arabic locales in order of preference
        if (!arabicOk) {
            val candidates = listOf(
                Locale("ar", "SY"), Locale("ar", "SA"), Locale("ar", "EG"),
                Locale("ar", "AE"), Locale("ar", "MA"), Locale("ar")
            )
            for (loc in candidates) {
                try {
                    val r = e.setLanguage(loc)
                    if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                        arabicOk = true
                        break
                    }
                } catch (ex: Exception) {
                }
            }
        }

        // 3) no Arabic in the default engine: try the Google TTS engine once
        if (!arabicOk && !triedGoogle) {
            startGoogleEngine()
            return
        }

        if (!arabicOk) {
            try {
                e.setLanguage(Locale.getDefault())
            } catch (ex: Exception) {
            }
        }
        try {
            e.setSpeechRate(1.05f)
            e.setPitch(1.0f)
        } catch (ex: Exception) {
        }
        readyAr = true
        initFailed = false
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
        val r = e.setLanguage(loc)
        otherOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        if (!otherOk) {
            val fallback = when (otherLang) {
                "fr" -> Locale.FRENCH
                "es" -> Locale("es")
                else -> Locale.ENGLISH
            }
            val r2 = e.setLanguage(fallback)
            otherOk = r2 != TextToSpeech.LANG_MISSING_DATA && r2 != TextToSpeech.LANG_NOT_SUPPORTED
        }
        e.setSpeechRate(1.05f)
        e.setPitch(1.0f)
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
        return b
    }

    /**
     * Speaks [text]. Returns true when the speech engine accepted the line
     * (its completion arrives later through [onUtteranceFinished]); returns
     * false when speech is unavailable and [onAnnounce] was used instead.
     */
    fun say(text: String, flush: Boolean = false): Boolean {
        if (text.isBlank()) return false
        val wantsOther = currentLang != "ar" && !hasArabic(text)
        val id = "p" + System.nanoTime()
        var accepted = false
        if (wantsOther) {
            val e = ttsOther
            if (ttsEnabled && readyOther && otherOk && e != null) {
                try {
                    lastUtteranceId = id
                    val res = e.speak(
                        text,
                        if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                        params(),
                        id
                    )
                    accepted = res == TextToSpeech.SUCCESS
                } catch (ex: Exception) {
                    accepted = false
                }
            }
        } else {
            val e = ttsAr
            if (ttsEnabled && readyAr && arabicOk && e != null) {
                try {
                    lastUtteranceId = id
                    val res = e.speak(
                        text,
                        if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                        params(),
                        id
                    )
                    accepted = res == TextToSpeech.SUCCESS
                } catch (ex: Exception) {
                    accepted = false
                }
            }
        }
        if (!accepted) {
            lastUtteranceId = ""
            onAnnounce?.invoke(text)
        }
        return accepted
    }

    fun stop() {
        lastUtteranceId = ""
        try {
            ttsAr?.stop()
        } catch (e: Exception) {
        }
        try {
            ttsOther?.stop()
        } catch (e: Exception) {
        }
    }

    fun release() {
        lastUtteranceId = ""
        try {
            ttsAr?.stop()
            ttsAr?.shutdown()
        } catch (e: Exception) {
        }
        try {
            ttsOther?.stop()
            ttsOther?.shutdown()
        } catch (e: Exception) {
        }
        ttsAr = null
        ttsOther = null
        readyAr = false
        readyOther = false
        arabicOk = false
        otherOk = false
    }
}
