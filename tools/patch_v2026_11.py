#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
PKG = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball")
MA = os.path.join(PKG, "MainActivity.kt")
SP = os.path.join(PKG, "Speaker.kt")
BG = os.path.join(ROOT, "app", "build.gradle.kts")

missing = []


def rep(s, old, new, label):
    if old not in s:
        missing.append(label)
        print("MISS " + label)
        return s
    s = s.replace(old, new, 1)
    print("OK   " + label)
    return s


s = open(MA, encoding="utf-8").read()

# 1. imports for the Telegram button + Language engine
s = rep(s,
        'import android.content.SharedPreferences\n',
        'import android.content.Intent\n'
        'import android.content.SharedPreferences\n'
        'import android.net.Uri\n',
        "imports")

# 2. field for the interface language
s = rep(s,
        '    private var accountName = ""\n',
        '    private var uiLang = "ar"\n'
        '    private var accountName = ""\n',
        "uiLang field")

# 3. load the interface language in onCreate
s = rep(s,
        '        commentaryLang = prefs.getString("lang", "ar") ?: "ar"\n',
        '        commentaryLang = prefs.getString("lang", "ar") ?: "ar"\n'
        '        uiLang = prefs.getString("ui_lang", "ar") ?: "ar"\n'
        '        Lang.code = uiLang\n',
        "onCreate ui language")

# 4. layout direction follows the interface language
s = rep(s,
        '        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL\n',
        '',
        "remove fixed rtl direction")
s = rep(s,
        '        setContentView(scroll)\n',
        '        setContentView(scroll)\n'
        '        applyUiDirection()\n',
        "apply ui direction")

# 5. speaker knows the interface language
s = rep(s,
        '        speaker.setCommentaryLanguage(commentaryLang)\n        speaker.onAnnounce = null\n',
        '        speaker.setCommentaryLanguage(commentaryLang)\n'
        '        speaker.setUiLanguage(uiLang)\n'
        '        speaker.onAnnounce = null\n',
        "speaker ui language")

# 6. translate everything drawn through the display helpers
s = rep(s,
        '        tv.text = text\n        tv.textSize = size\n',
        '        tv.text = Lang.tr(text)\n        tv.textSize = size\n',
        "addHeader translate")
s = rep(s,
        '        tv.text = text\n        tv.textSize = 18f\n',
        '        tv.text = Lang.tr(text)\n        tv.textSize = 18f\n',
        "addInfo translate")
s = rep(s,
        '        tv.text = text\n        tv.textSize = 17f\n',
        '        tv.text = Lang.tr(text)\n        tv.textSize = 17f\n',
        "addRowText translate")
s = rep(s,
        '        val b = Button(this)\n        b.text = label\n',
        '        val b = Button(this)\n        b.text = Lang.tr(label)\n',
        "addButton translate")
s = rep(s,
        '        b.contentDescription = if (description.isNullOrBlank()) label else description\n',
        '        b.contentDescription = Lang.tr(if (description.isNullOrBlank()) label else description)\n',
        "addButton description translate")
s = rep(s,
        '        speaker.say(text, flush = true)\n',
        '        speaker.say(Lang.tr(text), flush = true)\n',
        "sayNow translate")
s = rep(s,
        '    private fun enqueueSpeech(text: String, cue: SoundCue = SoundCue.NONE) {\n'
        '        if (text.isBlank()) return\n'
        '        speechQueue.addLast(SpeechItem(text, cue))\n',
        '    private fun enqueueSpeech(text: String, cue: SoundCue = SoundCue.NONE) {\n'
        '        val spoken = Lang.tr(text)\n'
        '        if (spoken.isBlank()) return\n'
        '        speechQueue.addLast(SpeechItem(spoken, cue))\n',
        "enqueueSpeech translate")

# 7. Telegram button on the home menu
s = rep(s,
        '            addButton("مساعدة", "شرح طريقة اللعب") { showHelp() }\n',
        '            addButton("انضم إلينا عبر تلغرام", "فتح قناة اللعبة على تلغرام في المتصفح") { openTelegram() }\n'
        '            addButton("مساعدة", "شرح طريقة اللعب") { showHelp() }\n',
        "home telegram button")

# 8. interface language setting + Telegram button in Settings
s = rep(s,
        '            addButton("لغة المعلق: ${langLabel()}", "لغة المعلق الحالية ${langLabel()}. اضغط للتغيير") { cycleLanguage() }\n',
        '            addButton("لغة المعلق: ${langLabel()}", "لغة المعلق الحالية ${langLabel()}. اضغط للتغيير") { cycleLanguage() }\n'
        '            addButton("لغة الواجهة: ${Lang.label()}", "لغة الواجهة الحالية ${Lang.label()}. اضغط للتغيير") { cycleUiLanguage() }\n',
        "settings language button")
s = rep(s,
        '            addButton("عنوان خادم أونلاين: $serverUrl", "تغيير عنوان خادم اللعب أونلاين") { showServerUrlScreen() }\n'
        '            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }\n',
        '            addButton("عنوان خادم أونلاين: $serverUrl", "تغيير عنوان خادم اللعب أونلاين") { showServerUrlScreen() }\n'
        '            addButton("انضم إلينا عبر تلغرام", "فتح قناة اللعبة على تلغرام في المتصفح") { openTelegram() }\n'
        '            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }\n',
        "settings telegram button")

# 9. new functions: cycle language, apply direction, open Telegram
new_funcs = '''
    private fun cycleUiLanguage() {
        uiLang = when (uiLang) {
            "ar" -> "en"
            "en" -> "es"
            "es" -> "fr"
            else -> "ar"
        }
        Lang.code = uiLang
        prefs.edit().putString("ui_lang", uiLang).apply()
        speaker.setUiLanguage(uiLang)
        applyUiDirection()
        showSettings()
        sayNow(Lang.tr("لغة الواجهة: ") + Lang.label())
    }

    private fun applyUiDirection() {
        val dir = if (Lang.isRtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        window.decorView.layoutDirection = dir
        content.layoutDirection = dir
    }

    private fun openTelegram() {
        val url = "https://t.me/PlayFootball2026syria"
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            val msg = Lang.pick(
                "تعذر فتح تلغرام على هذا الجهاز. انسخ الرابط وافتحه في المتصفح: " + url,
                "Could not open Telegram on this device. Copy the link and open it in the browser: " + url,
                "No se pudo abrir Telegram en este dispositivo. Copia el enlace y \\u00e1brelo en el navegador: " + url,
                "Impossible d'ouvrir Telegram sur cet appareil. Copie le lien et ouvre-le dans le navigateur : " + url
            )
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            sayNow(msg)
        }
    }
'''
s = rep(s,
        '        prefs.edit().putString("lang", commentaryLang).apply()\n'
        '        showSettings()\n'
        '        sayNow("لغة المعلق: ${langLabel()}")\n'
        '    }\n',
        '        prefs.edit().putString("lang", commentaryLang).apply()\n'
        '        showSettings()\n'
        '        sayNow("لغة المعلق: ${langLabel()}")\n'
        '    }\n' + new_funcs,
        "new language and telegram functions")

# 10. spoken set-piece prompt follows the interface language
old_prompt = '''        if (sp != null) {
            val tk = chosenTaker ?: eng.selectedTaker
            if (sp != SetPiece.GOAL_KICK && tk == null) {
                return setPiecePromptText(sp) + ". اختر اللاعب المنفذ"
            }
            val takerPart = if (tk != null) " المنفذ: $tk." else ""
            return setPiecePromptText(sp) + "." + takerPart + " اختر: " + setPieceOptions(sp).joinToString(" أو ")
        }'''
new_prompt = '''        if (sp != null) {
            val tk = chosenTaker ?: eng.selectedTaker
            if (sp != SetPiece.GOAL_KICK && tk == null) {
                return Lang.tr(setPiecePromptText(sp)) + ". " + Lang.pick("اختر اللاعب المنفذ", "Choose the taker", "Elige el lanzador", "Choisis le tireur")
            }
            val joiner = Lang.pick(" أو ", " or ", " o ", " ou ")
            val opts = setPieceOptions(sp).joinToString(joiner) { Lang.tr(it) }
            val takerPart = if (tk != null) Lang.pick(" المنفذ: ", " Taker: ", " Lanzador: ", " Tireur : ") + tk + "." else ""
            return Lang.tr(setPiecePromptText(sp)) + "." + takerPart + " " + Lang.pick("اختر: ", "Choose: ", "Elige: ", "Choisis : ") + opts
        }'''
s = rep(s, old_prompt, new_prompt, "promptLine translate")

# 11. status lines and dialogs
s = rep(s,
        '        matchStatusView?.text = statusText(eng)\n',
        '        matchStatusView?.text = Lang.tr(statusText(eng))\n',
        "updateStatus translate")
s = rep(s,
        '        status.text = statusText(eng)\n        status.importantForAccessibility',
        '        status.text = Lang.tr(statusText(eng))\n        status.importantForAccessibility',
        "match status translate")
s = rep(s,
        '        status.text = "الدقيقة $oMinute | $onlineHostTeam $oHs - $oGs $onlineGuestTeam"\n',
        '        status.text = Lang.tr("الدقيقة $oMinute | $onlineHostTeam $oHs - $oGs $onlineGuestTeam")\n',
        "online status translate")
s = rep(s, '.setTitle("هل تريد الخروج؟")', '.setTitle(Lang.tr("هل تريد الخروج؟"))', "dialog title translate")
s = rep(s, '.setMessage("سيتم إيقاف المباراة والموسيقى وكل الأصوات.")',
        '.setMessage(Lang.tr("سيتم إيقاف المباراة والموسيقى وكل الأصوات."))', "dialog message translate")
s = rep(s, '.setPositiveButton("نعم")', '.setPositiveButton(Lang.tr("نعم"))', "dialog yes translate")
s = rep(s, '.setNegativeButton("لا", null)', '.setNegativeButton(Lang.tr("لا"), null)', "dialog no translate")

# 12. connecting screen texts
s = rep(s,
        '            tv.text = "جاري الاتصال بالسيرفر..."\n',
        '            tv.text = Lang.tr("جاري الاتصال بالسيرفر...")\n',
        "connecting text translate")
s = rep(s,
        '            connectFailed -> "تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة"\n'
        '            connectTries >= 2 -> "السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة..."\n'
        '            else -> "جاري الاتصال بالسيرفر..."\n',
        '            connectFailed -> Lang.tr("تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة")\n'
        '            connectTries >= 2 -> Lang.tr("السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة...")\n'
        '            else -> Lang.tr("جاري الاتصال بالسيرفر...")\n',
        "connecting status translate")

# 13. input hints and descriptions
for old, new, label in [
    ('            edit.contentDescription = "عنوان خادم أونلاين"\n',
     '            edit.contentDescription = Lang.tr("عنوان خادم أونلاين")\n', "server url desc"),
    ('            editName.hint = "الاسم"\n',
     '            editName.hint = Lang.tr("الاسم")\n', "account name hint"),
    ('            editName.contentDescription = "اسم الحساب"\n',
     '            editName.contentDescription = Lang.tr("اسم الحساب")\n', "account name desc"),
    ('            editPass.hint = "كلمة السر"\n',
     '            editPass.hint = Lang.tr("كلمة السر")\n', "password hint"),
    ('            editPass.contentDescription = "كلمة السر"\n',
     '            editPass.contentDescription = Lang.tr("كلمة السر")\n', "password desc"),
    ('            edit.contentDescription = "رمز الغرفة"\n',
     '            edit.contentDescription = Lang.tr("رمز الغرفة")\n', "room code desc"),
    ('            edit.hint = "اسم الصديق"\n',
     '            edit.hint = Lang.tr("اسم الصديق")\n', "friend name hint"),
    ('            edit.contentDescription = "اسم الصديق"\n',
     '            edit.contentDescription = Lang.tr("اسم الصديق")\n', "friend name desc"),
    ('            edit.hint = "اكتب رسالة"\n',
     '            edit.hint = Lang.tr("اكتب رسالة")\n', "chat hint"),
    ('            edit.contentDescription = "نص الرسالة"\n',
     '            edit.contentDescription = Lang.tr("نص الرسالة")\n', "chat desc"),
]:
    s = rep(s, old, new, label)

# 14. start the update check on app start
s = rep(s,
        '        sound.startMusic()\n'
        '        showHome(speak = false)\n'
        '    }\n',
        '        sound.startMusic()\n'
        '        showHome(speak = false)\n'
        '        handler.postDelayed({ checkForUpdates() }, 3000L)\n'
        '    }\n',
        "update check on start")

update_funcs = '''
    private fun checkForUpdates() {
        Thread {
            var newer = false
            try {
                val urls = listOf(
                    "https://api.github.com/repos/mbdw97349-dev/pally-football/releases/tags/latest",
                    "https://api.github.com/repos/mbdw97349-dev/pally-football/releases/latest"
                )
                val installed = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
                for (u in urls) {
                    var body: String? = null
                    try {
                        val conn = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 8000
                        conn.readTimeout = 8000
                        conn.setRequestProperty("Accept", "application/vnd.github+json")
                        conn.setRequestProperty("User-Agent", "PlayFootball2026")
                        if (conn.responseCode in 200..299) {
                            body = conn.inputStream.bufferedReader().use { it.readText() }
                        }
                        conn.disconnect()
                    } catch (e: Exception) {
                        body = null
                    }
                    if (body != null) {
                        val json = JSONObject(body)
                        val arr = json.optJSONArray("assets")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val a = arr.optJSONObject(i) ?: continue
                                if (a.optString("name", "") == "PlayFootball2026.apk") {
                                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
                                    fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
                                    val t = try {
                                        fmt.parse(a.optString("updated_at", ""))?.time ?: 0L
                                    } catch (e: Exception) {
                                        0L
                                    }
                                    if (t > 0 && t > installed + 60000L) newer = true
                                }
                            }
                        }
                        if (newer) break
                    }
                }
            } catch (e: Exception) {
            }
            if (newer) {
                try {
                    handler.post { showUpdateDialog() }
                } catch (e: Exception) {
                }
            }
        }.start()
    }

    private fun showUpdateDialog() {
        if (isFinishing) return
        try {
            sayNow("يتوفر تحديث جديد")
        } catch (e: Exception) {
        }
        try {
            AlertDialog.Builder(this)
                .setTitle(Lang.tr("يتوفر تحديث جديد"))
                .setMessage(Lang.tr("يوجد إصدار أحدث من اللعبة. اضغط تحديث الآن لفتح رابط التنزيل في المتصفح"))
                .setPositiveButton(Lang.tr("تحديث الآن")) { _, _ -> openUpdateLink() }
                .setNegativeButton(Lang.tr("لاحقاً"), null)
                .show()
        } catch (e: Exception) {
        }
    }

    private fun openUpdateLink() {
        val url = "https://github.com/mbdw97349-dev/pally-football/releases/download/latest/PlayFootball2026.apk"
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            val msg = Lang.pick(
                "تعذر فتح المتصفح. انسخ الرابط: " + url,
                "Could not open the browser. Copy the link: " + url,
                "No se pudo abrir el navegador. Copia el enlace: " + url,
                "Impossible d'ouvrir le navigateur. Copie le lien : " + url
            )
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            sayNow(msg)
        }
    }
'''
s = rep(s,
        '        prefs.edit().putString("lang", commentaryLang).apply()\n'
        '        showSettings()\n'
        '        sayNow("لغة المعلق: ${langLabel()}")\n'
        '    }\n' + new_funcs,
        '        prefs.edit().putString("lang", commentaryLang).apply()\n'
        '        showSettings()\n'
        '        sayNow("لغة المعلق: ${langLabel()}")\n'
        '    }\n' + new_funcs + update_funcs,
        "update check functions")

# 15. season next-match line keeps the team name whole
s = rep(s,
        '            if (opp != null) {\n'
        '                val venue = if (s.userIsHome()) "على أرضك" else "خارج أرضك"\n'
        '                addInfo("المباراة القادمة: ضد ${opp.name} $venue — قوة الخصم ${opp.strength}")\n'
        '            }\n',
        '            if (opp != null) {\n'
        '                val venue = Lang.tr(if (s.userIsHome()) "على أرضك" else "خارج أرضك")\n'
        '                val matchLine = Lang.pick(\n'
        '                    "المباراة القادمة: ضد ${opp.name} $venue — قوة الخصم ${opp.strength}",\n'
        '                    "Next match: against ${opp.name}, $venue — opponent strength ${opp.strength}",\n'
        '                    "Próximo partido: contra ${opp.name}, $venue — fuerza del rival ${opp.strength}",\n'
        '                    "Prochain match : contre ${opp.name}, $venue — force de l\'adversaire ${opp.strength}"\n'
        '                )\n'
        '                addInfo(matchLine)\n'
        '            }\n',
        "season next match line")

open(MA, "w", encoding="utf-8").write(s)

# Speaker: follow the interface language for spoken UI prompts
sp = open(SP, encoding="utf-8").read()
sp = rep(sp,
         '    private var currentLang = "ar"\n',
         '    private var currentLang = "ar"\n'
         '    private var uiLang = "ar"\n',
         "speaker uiLang field")
sp = rep(sp,
         '    fun setCommentaryLanguage(lang: String) {\n'
         '        currentLang = lang\n'
         '        if (lang == "en" || lang == "fr" || lang == "es") {\n'
         '            otherLang = lang\n'
         '            ensureOther()\n'
         '        }\n'
         '    }\n',
         '    fun setCommentaryLanguage(lang: String) {\n'
         '        currentLang = lang\n'
         '        if (lang == "en" || lang == "fr" || lang == "es") {\n'
         '            otherLang = lang\n'
         '            ensureOther()\n'
         '        }\n'
         '    }\n'
         '\n'
         '    fun setUiLanguage(lang: String) {\n'
         '        uiLang = lang\n'
         '        if (lang == "en" || lang == "fr" || lang == "es") {\n'
         '            otherLang = lang\n'
         '            ensureOther()\n'
         '        }\n'
         '    }\n',
         "speaker setUiLanguage")
if '        val wantsOther = currentLang != "ar" && !hasArabic(text)\n' in sp:
    sp = sp.replace('        val wantsOther = currentLang != "ar" && !hasArabic(text)\n',
                    '        val wantsOther = (currentLang != "ar" || uiLang != "ar") && !hasArabic(text)\n', 1)
    print("OK   speaker uses other voice for ui language")
else:
    print("WARN speaker wantsOther anchor not found, ui voice selection left as is")
open(SP, "w", encoding="utf-8").write(sp)

g = open(BG, encoding="utf-8").read()
g, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 11', g)
g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.11"', g)
if n1 != 1 or n2 != 1:
    missing.append("version bump")
    print("MISS version bump", n1, n2)
else:
    print("OK   version bump 2026.11 (11)")
open(BG, "w", encoding="utf-8").write(g)

if missing:
    print("PATCH v2026.11 FAILED, missing anchors: " + ", ".join(missing))
    sys.exit(1)
print("v2026.11 patch applied")
