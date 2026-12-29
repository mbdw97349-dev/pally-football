#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""One-shot source patch applied by the Android build workflow, then removed.

v2026.3 fix:
- commentary never falls back to announceForAccessibility (TalkBack) anymore;
- voice pref forced ON once for v2026.3 (voice_v3 migration);
- Settings shows full TTS diagnostics (engine, init, setLanguage, setVoice,
  arabicOk, ttsEnabled, voiceEnabled, last speak result, error) + test/retry;
- speaker is re-initialised before a match and on resume when needed.
"""
import os
import sys

PATH = os.path.join("app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")

NEW_ONCREATE = '''        if (!prefs.contains("voice_v3")) {
            // force commentary ON once for v2026.3 (older builds could leave it off)
            voiceEnabled = true
            prefs.edit().putBoolean("voice", true).putBoolean("voice_v2", true).putBoolean("voice_v3", true).apply()
        } else {
            voiceEnabled = prefs.getBoolean("voice", true)
        }
        speaker.ttsEnabled = voiceEnabled
        speaker.setCommentaryLanguage(commentaryLang)
        speaker.onAnnounce = null
        speaker.onUtteranceFinished = { onSpeechUtteranceDone() }
        speaker.init()'''

NEW_STATUS = '''    private fun voiceStatusText(): String {
        if (!voiceEnabled || !speaker.ttsEnabled) {
            return "التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله."
        }
        if (!speaker.initDone) return "جاري تجهيز صوت التعليق..."
        val head = if (commentaryLang == "ar") {
            if (speaker.arabicAvailable) "صوت التعليق العربي جاهز." else "صوت التعليق العربي غير متوفر على هذا الجهاز."
        } else {
            if (speaker.otherAvailable) "صوت التعليق بلغة ${langLabel()} جاهز." else "صوت التعليق بلغة ${langLabel()} غير متوفر على هذا الجهاز."
        }
        val diag = "التشخيص: المحرك ${speaker.diagEngine}، التهيئة ${speaker.diagInitStatus}، العربية ${speaker.arabicAvailable}، نتيجة اللغة ${speaker.diagLanguageResult}، نتيجة الصوت ${speaker.diagVoiceResult}، اسم الصوت ${speaker.diagVoiceName.ifEmpty { "غير محدد" }}، النطق ${speaker.diagSpeakResult}، مفعل ${voiceEnabled}، الصوت مفعل ${speaker.ttsEnabled}، الخطأ ${speaker.diagError.ifEmpty { "لا يوجد" }}"
        return "$head $diag"
    }

    private fun voiceProblemMessage(): String? {
        if (!voiceEnabled) return null
        if (!speaker.initDone) return null
        if (commentaryLang == "ar" && !speaker.arabicAvailable) {
            return "تنبيه: صوت التعليق العربي غير مثبت على الجهاز. افتح إعدادات الهاتف، ثم اللغة والإدخال، ثم تحويل النص إلى كلام، ثم تثبيت بيانات الصوت، واختر العربية، ثم اضغط إعادة تشغيل محرك الصوت في الإعدادات."
        }
        return null
    }
'''

NEW_TEST = '''    private fun testVoice() {
        if (!voiceEnabled) {
            Toast.makeText(this, "التعليق الصوتي متوقف من الإعدادات", Toast.LENGTH_SHORT).show()
            sayNow("التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله")
            return
        }
        val ok = speaker.say("تجربة صوت التعليق. هذا هو صوت المعلق في المباراة", true)
        if (ok) {
            val msg = "تم إرسال صوت الاختبار إلى محرك الصوت: ${speaker.diagEngine}"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            handler.postDelayed({
                if (!speaker.arabicAvailable) {
                    val problem = voiceStatusText()
                    Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
                    content.announceForAccessibility(problem)
                }
            }, 3000L)
        } else {
            val msg = "تعذر تشغيل صوت التعليق. ${voiceStatusText()}"
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            content.announceForAccessibility(msg)
        }
    }'''


def main():
    if not os.path.exists(PATH):
        print("MainActivity.kt not found")
        return 1
    with open(PATH, "r", encoding="utf-8") as f:
        s = f.read()
    if "voice_v3" in s and "speaker.onAnnounce = null" in s and "التشخيص:" in s:
        print("speech patch v3 already applied")
        return 0

    # 1) onCreate: voice_v3 migration + no TalkBack commentary fallback
    start = s.find('        if (!prefs.contains("voice_v2")) {')
    if start < 0:
        print("anchor onCreate start not found")
        return 1
    end_marker = '        speaker.init()'
    end = s.find(end_marker, start)
    if end < 0:
        print("anchor onCreate end not found")
        return 1
    end += len(end_marker)
    s = s[:start] + NEW_ONCREATE + s[end:]

    # 2) voiceStatusText + voiceProblemMessage
    start = s.find('    private fun voiceStatusText(): String {')
    end = s.find('    private fun testVoice() {')
    if start < 0 or end < 0 or end <= start:
        print("anchor voiceStatus/testVoice not found")
        return 1
    s = s[:start] + NEW_STATUS + "\n" + s[end:]

    # 3) testVoice
    start = s.find('    private fun testVoice() {')
    end = s.find('    private fun langLabel(): String')
    if start < 0 or end < 0 or end <= start:
        print("anchor testVoice/langLabel not found")
        return 1
    s = s[:start] + NEW_TEST + "\n\n" + s[end:]

    # 4) retry button shows whenever Arabic voice is unavailable
    old_cond = 'if (voiceEnabled && commentaryLang == "ar" && !speaker.arabicAvailable) {'
    if old_cond in s:
        s = s.replace(old_cond, 'if (voiceEnabled && !speaker.arabicAvailable) {', 1)

    # 5) ensure speaker ready before a match starts
    old_match = '        engine = eng\n        matchFinishedHandler = onFinished\n        stopSpeech()'
    if old_match not in s:
        print("anchor startMatchScreen not found")
        return 1
    new_match = '        engine = eng\n        matchFinishedHandler = onFinished\n        if (!speaker.initDone && !speaker.isInitializing) speaker.init()\n        stopSpeech()'
    s = s.replace(old_match, new_match, 1)

    # 6) onResume retry + keep ttsEnabled in sync
    old_resume = '        if (speaker.initFailed) speaker.retryInit()'
    if old_resume not in s:
        print("anchor onResume not found")
        return 1
    new_resume = '        speaker.ttsEnabled = voiceEnabled\n        if (speaker.initFailed || (!speaker.initDone && !speaker.isInitializing)) speaker.retryInit()'
    s = s.replace(old_resume, new_resume, 1)

    with open(PATH, "w", encoding="utf-8") as f:
        f.write(s)
    print("MainActivity.kt patched for v2026.3, %d chars" % len(s))
    return 0


if __name__ == "__main__":
    sys.exit(main())
