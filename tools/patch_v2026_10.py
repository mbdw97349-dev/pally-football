#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
MA = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")
BG = os.path.join(ROOT, "app", "build.gradle.kts")

missing = []
report = []


def rep(s, old, new, label):
    if old not in s:
        missing.append(label)
        report.append("MISS " + label)
        print("MISS " + label)
        return s
    s = s.replace(old, new, 1)
    report.append("OK   " + label)
    print("OK   " + label)
    return s


s = open(MA, encoding="utf-8").read()

# 1. fields
s = rep(s,
        '    private var myGuestName = ""\n',
        '    private var myGuestName = ""\n'
        '    private var accountName = ""\n'
        '    private var accountPassword = ""\n'
        '    private var pendingAuthType = ""\n'
        '    private var pendingAuthName = ""\n'
        '    private var pendingAuthPassword = ""\n',
        "account fields")

# 2. load saved account in onCreate
s = rep(s,
        '        myGuestName = prefs.getString("guest_name", "") ?: ""\n'
        '        if (myGuestName.isEmpty()) {\n'
        '            myGuestName = "لاعب" + Random.nextInt(1000, 9999)\n'
        '            prefs.edit().putString("guest_name", myGuestName).apply()\n'
        '        }\n',
        '        myGuestName = prefs.getString("guest_name", "") ?: ""\n'
        '        if (myGuestName.isEmpty()) {\n'
        '            myGuestName = "لاعب" + Random.nextInt(1000, 9999)\n'
        '            prefs.edit().putString("guest_name", myGuestName).apply()\n'
        '        }\n'
        '        accountName = prefs.getString("account_name", "") ?: ""\n'
        '        accountPassword = prefs.getString("account_password", "") ?: ""\n',
        "onCreate load account")

# 3. myName uses the account
s = rep(s,
        '    private fun myName(): String = if (googleName.isNotEmpty()) googleName else myGuestName',
        '    private fun myName(): String = if (accountName.isNotEmpty()) accountName else myGuestName',
        "myName uses account")

# 4. home button replaces the Google sign-in button
s = rep(s,
        '            val g = googleName\n'
        '            if (g.isEmpty()) addButton("تسجيل الدخول بحساب جوجل", "تسجيل الدخول بجوجل") { tryGoogleSignIn() }\n'
        '            else addButton("الحساب: $g — تسجيل الخروج", "الحساب الحالي $g. اضغط لتسجيل الخروج") { signOutGoogle() }\n',
        '            if (accountName.isEmpty()) addButton("تسجيل الدخول / إنشاء حساب", "تسجيل الدخول أو إنشاء حساب جديد للعب أونلاين") { showAccountScreen() }\n'
        '            else addButton("الحساب: $accountName", "الحساب الحالي $accountName. اضغط لإدارة الحساب أو تسجيل الخروج") { showAccountScreen() }\n',
        "home account button")

# 5. online menu shows the account and opens the account screen
s = rep(s,
        '            addInfo("عنوان الخادم الحالي: ${if (serverUrl.isEmpty()) "غير محدد" else serverUrl}")\n',
        '            addInfo("عنوان الخادم الحالي: ${if (serverUrl.isEmpty()) "غير محدد" else serverUrl}")\n'
        '            addInfo("الحساب: " + if (accountName.isEmpty()) "ضيف (${myGuestName})" else accountName)\n',
        "online menu account info")

s = rep(s,
        '            addButton("تغيير عنوان الخادم", "تعديل عنوان خادم اللعب أونلاين") { showServerUrlScreen() }\n'
        '            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }\n',
        '            addButton("الحساب وتسجيل الدخول", "تسجيل حساب جديد أو تسجيل الدخول أو اللعب كضيف") { showAccountScreen() }\n'
        '            addButton("تغيير عنوان الخادم", "تعديل عنوان خادم اللعب أونلاين") { showServerUrlScreen() }\n'
        '            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }\n',
        "online menu account button")

# 6. account screens inserted before showJoinRoomScreen
account_screens = '''    private fun showAccountScreen() {
        onlinePhase = "none"
        setScreen {
            addHeader("الحساب", 25f)
            if (accountName.isEmpty()) addInfo("أنت تلعب كضيف باسم ${myGuestName}. أنشئ حساباً لتحفظ اسمك وأصدقاءك")
            else addInfo("مسجل الدخول باسم: $accountName")
            addButton("تسجيل حساب جديد", "تسجيل حساب جديد: اكتب اسماً ثم كلمة سر") { showAccountForm(false) }
            addButton("تسجيل الدخول", "تسجيل الدخول: اكتب الاسم ثم كلمة السر") { showAccountForm(true) }
            addButton("العب كضيف", "العب بدون حساب كضيف") { playAsGuest() }
            if (accountName.isNotEmpty()) addButton("تسجيل الخروج", "تسجيل الخروج من الحساب") { signOutAccount() }
            addButton("رجوع", "العودة إلى قائمة اللعب أونلاين") { showOnlineMenu() }
        }
        sayNow(if (accountName.isEmpty()) "شاشة الحساب. أنت ضيف باسم ${myGuestName}" else "شاشة الحساب. مسجل الدخول باسم $accountName")
    }

    private fun showAccountForm(isLogin: Boolean) {
        val title = if (isLogin) "تسجيل الدخول" else "تسجيل حساب جديد"
        setScreen {
            addHeader(title, 24f)
            addInfo(if (isLogin) "الخطوة 1 من 2: اكتب اسم الحساب ثم اضغط التالي" else "الخطوة 1 من 2: اكتب الاسم الذي تريد ثم اضغط التالي")
            val editName = EditText(this@MainActivity)
            editName.hint = "الاسم"
            editName.contentDescription = "اسم الحساب"
            editName.inputType = InputType.TYPE_CLASS_TEXT
            editName.filters = arrayOf(InputFilter.LengthFilter(20))
            content.addView(editName)
            addButton("التالي", "التالي: حفظ الاسم والانتقال لكتابة كلمة السر") {
                val n = editName.text.toString().trim()
                if (n.length < 2) {
                    sayNow("اكتب اسماً من حرفين على الأقل")
                } else {
                    showAccountPasswordStep(isLogin, n)
                }
            }
            addButton("رجوع", "العودة إلى شاشة الحساب") { showAccountScreen() }
        }
        sayNow("$title. الخطوة الأولى: اكتب الاسم ثم اضغط التالي")
    }

    private fun showAccountPasswordStep(isLogin: Boolean, name: String) {
        val title = if (isLogin) "تسجيل الدخول" else "تسجيل حساب جديد"
        val confirm = if (isLogin) "تسجيل الدخول" else "إنشاء الحساب"
        setScreen {
            addHeader(title, 24f)
            addInfo("الاسم: $name")
            addInfo("الخطوة 2 من 2: اكتب كلمة السر ثم اضغط $confirm")
            val editPass = EditText(this@MainActivity)
            editPass.hint = "كلمة السر"
            editPass.contentDescription = "كلمة السر"
            editPass.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            editPass.filters = arrayOf(InputFilter.LengthFilter(40))
            content.addView(editPass)
            addButton(confirm, "الخطوة الثانية: $confirm بالاسم وكلمة السر") {
                val p = editPass.text.toString().trim()
                if (p.length < 4) {
                    sayNow("كلمة السر يجب أن تكون 4 أحرف أو أكثر")
                } else {
                    startAccountAuth(if (isLogin) "login" else "register", name, p)
                }
            }
            addButton("رجوع", "العودة إلى شاشة الحساب") { showAccountScreen() }
        }
        sayNow("الخطوة الثانية: اكتب كلمة السر ثم اضغط $confirm")
    }

    private fun startAccountAuth(type: String, name: String, password: String) {
        if (serverUrl.isEmpty()) {
            sayNow("حدد عنوان الخادم أولاً من تغيير عنوان الخادم")
            return
        }
        pendingAuthType = type
        pendingAuthName = name
        pendingAuthPassword = password
        pendingOnlineAction = if (type == "login") "login" else "register"
        joinCode = ""
        connectOnline()
    }

    private fun playAsGuest() {
        accountName = ""
        accountPassword = ""
        prefs.edit().remove("account_name").remove("account_password").apply()
        sayNow("أنت الآن ضيف باسم ${myGuestName}")
        showOnlineMenu()
    }

    private fun signOutAccount() {
        if (onlineClient?.isConnected() == true) {
            val o = JSONObject()
            o.put("type", "logout")
            onlineClient?.send(o)
        }
        accountName = ""
        accountPassword = ""
        prefs.edit().remove("account_name").remove("account_password").apply()
        sayNow("تم تسجيل الخروج. أنت الآن ضيف باسم ${myGuestName}")
        showAccountScreen()
    }

'''
s = rep(s,
        '    private fun showJoinRoomScreen() {\n',
        account_screens + '    private fun showJoinRoomScreen() {\n',
        "account screens")

# 7. onOpen: send auth first (register/login or auto-login), then the pending action
s = rep(s,
        '                handler.removeCallbacks(connectWatchRunnable)\n'
        '                connectTries = 0\n'
        '                when (pendingOnlineAction) {\n',
        '                handler.removeCallbacks(connectWatchRunnable)\n'
        '                connectTries = 0\n'
        '                val action = pendingOnlineAction\n'
        '                if (action == "login" || action == "register") {\n'
        '                    val a = JSONObject()\n'
        '                    a.put("type", if (action == "login") "login" else "register")\n'
        '                    a.put("name", pendingAuthName)\n'
        '                    a.put("password", pendingAuthPassword)\n'
        '                    onlineClient?.send(a)\n'
        '                    return\n'
        '                }\n'
        '                if (accountName.isNotEmpty() && accountPassword.isNotEmpty()) {\n'
        '                    val a = JSONObject()\n'
        '                    a.put("type", "login")\n'
        '                    a.put("name", accountName)\n'
        '                    a.put("password", accountPassword)\n'
        '                    onlineClient?.send(a)\n'
        '                }\n'
        '                when (action) {\n',
        "onOpen auth handshake")

# 8. handle auth replies
s = rep(s,
        '            "error" -> {\n'
        '                val m = msg.optString("message", "")\n',
        '            "auth_ok" -> {\n'
        '                val n = msg.optString("name", pendingAuthName)\n'
        '                val pw = if (pendingAuthPassword.isNotEmpty()) pendingAuthPassword else accountPassword\n'
        '                accountName = n\n'
        '                accountPassword = pw\n'
        '                prefs.edit().putString("account_name", accountName).putString("account_password", accountPassword).apply()\n'
        '                pendingAuthType = ""\n'
        '                pendingAuthName = ""\n'
        '                pendingAuthPassword = ""\n'
        '                pendingOnlineAction = ""\n'
        '                sayNow("تم تسجيل الدخول باسم $accountName")\n'
        '                showOnlineMenu()\n'
        '            }\n'
        '            "auth_error" -> {\n'
        '                val r = msg.optString("reason", "")\n'
        '                val t = when (r) {\n'
        '                    "name_taken" -> "هذا الاسم مستخدم، اختر اسماً آخر أو سجل الدخول"\n'
        '                    "no_account" -> "لا يوجد حساب بهذا الاسم، أنشئ حساباً جديداً"\n'
        '                    "wrong_password" -> "كلمة السر غير صحيحة"\n'
        '                    "bad_name" -> "الاسم يجب أن يكون بين حرفين و20 حرفاً"\n'
        '                    "bad_password" -> "كلمة السر يجب أن تكون 4 أحرف أو أكثر"\n'
        '                    else -> "تعذر تسجيل الدخول"\n'
        '                }\n'
        '                val wasAuthFlow = pendingAuthType.isNotEmpty()\n'
        '                pendingAuthType = ""\n'
        '                pendingAuthName = ""\n'
        '                pendingAuthPassword = ""\n'
        '                if (wasAuthFlow) {\n'
        '                    pendingOnlineAction = ""\n'
        '                    sayNow(t)\n'
        '                    showAccountScreen()\n'
        '                } else {\n'
        '                    if (r == "no_account") sayNow("حسابك غير موجود على السيرفر حالياً، أنشئ حساباً جديداً من شاشة الحساب")\n'
        '                    else sayNow("تعذر تسجيل الدخول التلقائي: $t")\n'
        '                }\n'
        '            }\n'
        '            "logged_out" -> sayNow("تم تسجيل الخروج")\n'
        '            "error" -> {\n'
        '                val m = msg.optString("message", "")\n',
        "auth replies")

open(MA, "w", encoding="utf-8").write(s)

g = open(BG, encoding="utf-8").read()
g, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 10', g)
g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.10"', g)
if n1 != 1 or n2 != 1:
    missing.append("version bump")
    print("MISS version bump", n1, n2)
else:
    print("OK   version bump 2026.10 (10)")
open(BG, "w", encoding="utf-8").write(g)

if missing:
    print("PATCH v2026.10 FAILED, missing anchors: " + ", ".join(missing))
    sys.exit(1)
print("v2026.10 patch applied")
