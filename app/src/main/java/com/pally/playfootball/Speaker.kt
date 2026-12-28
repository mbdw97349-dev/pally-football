package com.pally.playfootball

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import java.util.Locale

class Speaker(context: Context) {

    private val appContext: Context = context.applicationContext
    private var ttsAr: TextToSpeech? = null
    private var ttsOther: TextToSpeech? = null
    private var readyAr = false
    private var readyOther = false
    private var arabicOk = false
    private var otherOk = false
    private var otherLang = "en"
    var ttsEnabled = true
    var commentaryLanguage = "ar"
    var onAnnounce: ((String) -> Unit)? = null

    private val am = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    val talkBackOn: Boolean
        get() = try {
            am.isEnabled && am.isTouchExplorationEnabled
        } catch (e: Exception) {
            false
        }

    fun init() {
        try {
            ttsAr = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    mainHandler.post { configureAr() }
                }
            }
        } catch (e: Exception) {
            ttsAr = null
        }
    }

    private fun configureAr() {
        val e = ttsAr ?: return
        val candidates = listOf(
            Locale("ar", "SY"), Locale("ar", "SA"), Locale("ar", "EG"),
            Locale("ar", "AE"), Locale("ar", "MA"), Locale("ar")
        )
        for (loc in candidates) {
            val r = e.setLanguage(loc)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                arabicOk = true
                break
            }
        }
        if (!arabicOk) e.setLanguage(Locale.getDefault())
        e.setSpeechRate(1.02f)
        e.setPitch(1.0f)
        readyAr = true
    }

    fun setCommentaryLanguage(lang: String) {
        commentaryLanguage = lang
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
        e.setSpeechRate(1.02f)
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

    fun say(text: String) {
        if (text.isBlank()) return
        val wantsOther = commentaryLanguage != "ar" && !hasArabic(text)
        if (wantsOther) {
            if (ttsEnabled && readyOther && otherOk) {
                ttsOther?.speak(text, TextToSpeech.QUEUE_ADD, params(), "k" + System.nanoTime())
            } else {
                onAnnounce?.invoke(text)
            }
            return
        }
        if (ttsEnabled && readyAr && arabicOk) {
            ttsAr?.speak(text, TextToSpeech.QUEUE_ADD, params(), "k" + System.nanoTime())
        } else {
            onAnnounce?.invoke(text)
        }
    }

    fun stop() {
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
    }
}
