#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""One-shot source patch applied by the Android build workflow, then removed.

Keeps MainActivity.kt in step with the robust commentary pipeline in Speaker.kt:
- commentary is ON by default even when TalkBack is enabled (and older prefs migrated),
- the speech queue waits for the TTS completion callback instead of fixed delays,
- Settings and the match screen show a clear Arabic message + test button when the
  phone has no Arabic speech data.
"""
import os
import sys

PATH = os.path.join("app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")

PAIRS = [
    (
        'import android.widget.TextView\nimport androidx.credentials.CredentialManager',
        'import android.widget.TextView\nimport android.widget.Toast\nimport androidx.credentials.CredentialManager',
    ),
    (
        '        Commentary.language = commentaryLang\n        speaker = Speaker(this)\n        voiceEnabled = prefs.getBoolean("voice", !speaker.talkBackOn)\n        speaker.ttsEnabled = voiceEnabled\n        speaker.setCommentaryLanguage(commentaryLang)\n        speaker.onAnnounce = { text -> content.announceForAccessibility(text) }\n        speaker.init()',
        '        Commentary.language = commentaryLang\n        speaker = Speaker(this)\n        if (!prefs.contains("voice_v2")) {\n            // older builds switched commentary off whenever TalkBack was on\n            voiceEnabled = true\n            prefs.edit().putBoolean("voice", true).putBoolean("voice_v2", true).apply()\n        } else {\n            voiceEnabled = prefs.getBoolean("voice", true)\n        }\n        speaker.ttsEnabled = voiceEnabled\n        speaker.setCommentaryLanguage(commentaryLang)\n        speaker.onAnnounce = { text -> content.announceForAccessibility(text) }\n        speaker.onUtteranceFinished = { onSpeechUtteranceDone() }\n        speaker.init()',
    ),
    (
        '    private val speechQueue = ArrayDeque<SpeechItem>()\n    private var speechRunning = false\n    private var onSpeechIdle: (() -> Unit)? = null',
        '    private val speechQueue = ArrayDeque<SpeechItem>()\n    private var speechRunning = false\n    private var awaitingTts = false\n    private var onSpeechIdle: (() -> Unit)? = null\n    private val ttsTimeoutRunnable = Runnable {\n        if (awaitingTts) {\n            awaitingTts = false\n            runNextSpeech()\n        }\n    }',
    ),
    (
        '    private fun stopSpeech() {\n        handler.removeCallbacksAndMessages(null)\n        speechQueue.clear()\n        speechRunning = false\n        onSpeechIdle = null\n        speaker.stop()\n        sound.setDucked(false)\n    }',
        '    private fun stopSpeech() {\n        handler.removeCallbacksAndMessages(null)\n        speechQueue.clear()\n        speechRunning = false\n        awaitingTts = false\n        onSpeechIdle = null\n        speaker.stop()\n        sound.setDucked(false)\n    }',
    ),
    (
        '    private fun runNextSpeech() {\n        val item = speechQueue.removeFirstOrNull()\n        if (item == null) {\n            speechRunning = false\n            sound.setDucked(false)\n            val cb = onSpeechIdle\n            onSpeechIdle = null\n            cb?.invoke()\n            return\n        }\n        sound.playCue(item.cue)\n        speaker.say(item.text)\n        var delay = 850L + item.text.length * 70L\n        if (item.cue == SoundCue.ROAR) delay += 500L\n        handler.postDelayed({ runNextSpeech() }, delay)\n    }',
        '    private fun estimateSpeechMs(item: SpeechItem): Long {\n        var delay = 600L + item.text.length * 65L\n        if (item.cue == SoundCue.ROAR) delay += 500L\n        return delay.coerceIn(700L, 30000L)\n    }\n\n    private fun runNextSpeech() {\n        val item = speechQueue.removeFirstOrNull()\n        if (item == null) {\n            speechRunning = false\n            awaitingTts = false\n            sound.setDucked(false)\n            val cb = onSpeechIdle\n            onSpeechIdle = null\n            cb?.invoke()\n            return\n        }\n        sound.playCue(item.cue)\n        val est = estimateSpeechMs(item)\n        val started = speaker.say(item.text)\n        if (started) {\n            // wait for the engine to finish the line; the timeout is only a safety net\n            awaitingTts = true\n            handler.removeCallbacks(ttsTimeoutRunnable)\n            handler.postDelayed(ttsTimeoutRunnable, est * 2 + 4000L)\n        } else {\n            awaitingTts = false\n            handler.postDelayed({ runNextSpeech() }, est)\n        }\n    }\n\n    private fun onSpeechUtteranceDone() {\n        if (!awaitingTts) return\n        awaitingTts = false\n        handler.removeCallbacks(ttsTimeoutRunnable)\n        handler.postDelayed({ runNextSpeech() }, 120L)\n    }',
    ),
    (
        '    private fun sayNow(text: String) {\n        speaker.say(text)\n    }',
        '    private fun sayNow(text: String) {\n        speaker.say(text, flush = true)\n    }\n\n    private fun voiceStatusText(): String {\n        if (!voiceEnabled) return "التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله."\n        if (!speaker.initDone) return "جاري تجهيز صوت التعليق..."\n        if (commentaryLang == "ar") {\n            if (speaker.arabicAvailable) return "صوت التعليق العربي جاهز."\n            return "صوت التعليق العربي غير متوفر على هذا الجهاز. حمّل بيانات الصوت العربي: الإعدادات في الهاتف، ثم اللغة والإدخال، ثم تحويل النص إلى كلام، ثم تثبيت بيانات الصوت، واختر العربية، ثم اضغط إعادة المحاولة."\n        }\n        return if (speaker.otherAvailable) "صوت التعليق بلغة ${langLabel()} جاهز." else "صوت التعليق بلغة ${langLabel()} غير متوفر على هذا الجهاز."\n    }\n\n    private fun voiceProblemMessage(): String? {\n        if (!voiceEnabled) return null\n        if (!speaker.initDone) return null\n        if (commentaryLang == "ar" && !speaker.arabicAvailable) {\n            return "تنبيه: صوت التعليق العربي غير مثبت على الجهاز. افتح إعدادات الهاتف، ثم اللغة والإدخال، ثم تحويل النص إلى كلام، ثم تثبيت بيانات الصوت، واختر العربية، ثم أعد فتح اللعبة."\n        }\n        return null\n    }\n\n    private fun testVoice() {\n        if (!voiceEnabled) {\n            Toast.makeText(this, "التعليق الصوتي متوقف من الإعدادات", Toast.LENGTH_SHORT).show()\n            sayNow("التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله")\n            return\n        }\n        val ok = speaker.say("تجربة صوت التعليق. هذا هو صوت المعلق في المباراة", true)\n        if (!ok) {\n            val msg = voiceStatusText()\n            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()\n            content.announceForAccessibility(msg)\n        }\n    }',
    ),
    (
        '            addHeader("الإعدادات", 26f)\n            addButton("مستوى الصعوبة: ${difficulty.label}", "مستوى الصعوبة الحالي ${difficulty.label}. اضغط للتغيير") { cycleDifficulty() }',
        '            addHeader("الإعدادات", 26f)\n            val voiceStatus = voiceStatusText()\n            addInfo(voiceStatus)\n            addButton("مستوى الصعوبة: ${difficulty.label}", "مستوى الصعوبة الحالي ${difficulty.label}. اضغط للتغيير") { cycleDifficulty() }',
    ),
    (
        '                showSettings()\n                sayNow("التعليق الصوتي ${if (voiceEnabled) "مفعل" else "متوقف"}")\n            }\n            addButton("المؤثرات الصوتية: ${if (sfxEnabled) "مفعلة" else "مطفأة"}", "تبديل المؤثرات الصوتية") {',
        '                showSettings()\n                sayNow("التعليق الصوتي ${if (voiceEnabled) "مفعل" else "متوقف"}")\n            }\n            addButton("فحص صوت التعليق", "تجربة صوت المعلق والتأكد من توفر الصوت العربي على الجهاز") { testVoice() }\n            if (voiceEnabled && commentaryLang == "ar" && !speaker.arabicAvailable) {\n                addButton("إعادة محاولة تشغيل صوت التعليق", "البحث من جديد عن صوت عربي على الجهاز") {\n                    speaker.retryInit()\n                    sayNow("جاري إعادة المحاولة")\n                }\n            }\n            addButton("المؤثرات الصوتية: ${if (sfxEnabled) "مفعلة" else "مطفأة"}", "تبديل المؤثرات الصوتية") {',
    ),
    (
        '        status.text = statusText(eng)\n        content.addView(status)\n        matchStatusView = status\n',
        '        status.text = statusText(eng)\n        content.addView(status)\n        matchStatusView = status\n        val voiceProblem = voiceProblemMessage()\n        if (voiceProblem != null) addInfo(voiceProblem)\n',
    ),
    (
        '    override fun onResume() {\n        super.onResume()\n        val inMatch = engine != null || shootout != null || onlinePhase == "match"',
        '    override fun onResume() {\n        super.onResume()\n        if (speaker.initFailed) speaker.retryInit()\n        val inMatch = engine != null || shootout != null || onlinePhase == "match"',
    ),
    (
        '        onSpeechIdle = {\n            preMatchPhase = false\n            enqueueSpeech(promptLine(eng))\n            onSpeechIdle = { setActionButtonsEnabled(true) }\n        }\n        enqueueEvents(startEvents)\n    }',
        '        onSpeechIdle = {\n            preMatchPhase = false\n            enqueueSpeech(promptLine(eng))\n            onSpeechIdle = { setActionButtonsEnabled(true) }\n        }\n        enqueueEvents(startEvents)\n        if (!speechRunning) {\n            val cb = onSpeechIdle\n            onSpeechIdle = null\n            cb?.invoke()\n        }\n    }',
    ),
]


def main():
    if not os.path.exists(PATH):
        print("MainActivity.kt not found")
        return 1
    with open(PATH, "r", encoding="utf-8") as f:
        s = f.read()
    if "voice_v2" in s and "onSpeechUtteranceDone" in s:
        print("speech patch already applied")
        return 0
    for old, new in PAIRS:
        n = s.count(old)
        if n != 1:
            print("anchor found %d times: %r" % (n, old[:90]))
            return 1
        s = s.replace(old, new)
    with open(PATH, "w", encoding="utf-8") as f:
        f.write(s)
    print("MainActivity.kt patched, %d chars" % len(s))
    return 0


if __name__ == "__main__":
    sys.exit(main())
