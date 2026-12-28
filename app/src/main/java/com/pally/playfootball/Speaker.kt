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
    private var tts: TextToSpeech? = null
    private var ready = false
    private var arabicOk = false
    var ttsEnabled: Boolean = true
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
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    mainHandler.post { configure() }
                }
            }
        } catch (e: Exception) {
            tts = null
        }
    }

    private fun configure() {
        val engine = tts ?: return
        val candidates = listOf(
            Locale("ar", "SY"), Locale("ar", "SA"), Locale("ar", "EG"),
            Locale("ar", "AE"), Locale("ar", "MA"), Locale("ar")
        )
        for (loc in candidates) {
            val r = engine.setLanguage(loc)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                arabicOk = true
                break
            }
        }
        if (!arabicOk) {
            engine.setLanguage(Locale.getDefault())
        }
        engine.setSpeechRate(1.02f)
        engine.setPitch(1.0f)
        ready = true
    }

    fun say(text: String) {
        if (text.isBlank()) return
        if (ttsEnabled && ready && arabicOk) {
            val params = Bundle()
            params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            tts?.speak(text, TextToSpeech.QUEUE_ADD, params, "k" + System.nanoTime())
        } else {
            onAnnounce?.invoke(text)
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
        }
        tts = null
        ready = false
    }
}
