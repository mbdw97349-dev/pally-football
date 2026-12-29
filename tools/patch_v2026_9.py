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

s = rep(s,
        '    private var pendingInviteFriend = ""\n',
        '    private var pendingInviteFriend = ""\n'
        '    private var pendingInviteFrom = ""\n'
        '    private var pendingInviteCode = ""\n',
        "pending invite fields")

s = rep(s,
        '                    onlineClient?.send(inv)\n'
        '                    sayNow("تم إرسال الدعوة إلى $inviteTo")\n'
        '                }\n'
        '                onlinePhase = "lobby"\n'
        '                showOnlineLobby()\n'
        '                val spelled = roomCode.toCharArray().joinToString(" ")\n'
        '                sayNow("رمز الغرفة هو $spelled")',
        '                    onlineClient?.send(inv)\n'
        '                }\n'
        '                onlinePhase = "lobby"\n'
        '                showOnlineLobby()\n'
        '                val spelled = roomCode.toCharArray().joinToString(" ")\n'
        '                if (inviteTo.isNotEmpty()) sayNow("تم إرسال الدعوة إلى $inviteTo. رمز الغرفة هو $spelled. بانتظار قبوله")\n'
        '                else sayNow("رمز الغرفة هو $spelled")',
        "room invite speech")

old_invite = '''            "invite" -> {
                val from = msg.optString("from", "")
                val code = msg.optString("code", "")
                if (code.isNotEmpty()) {
                    val spelled = code.toCharArray().joinToString(" ")
                    sayNow("دعوة من $from للعب. رمز الغرفة $spelled. جاري الانضمام")
                    joinCode = code
                    pendingOnlineAction = "join"
                    val o = JSONObject()
                    o.put("type", "join")
                    o.put("code", code)
                    o.put("name", myName())
                    onlineClient?.send(o)
                }
            }'''
new_invite = '''            "invite" -> {
                val from = msg.optString("from", "")
                val code = msg.optString("code", "").uppercase()
                if (code.isNotEmpty()) {
                    pendingInviteFrom = from
                    pendingInviteCode = code
                    if (onlinePhase == "match" || onlinePhase == "lobby") {
                        val busyText = if (onlinePhase == "match") "مباراة" else "غرفة"
                        val o = JSONObject()
                        o.put("type", "invite_reply")
                        o.put("from", myName())
                        o.put("to", from)
                        o.put("accept", false)
                        onlineClient?.send(o)
                        sayNow("وصلك دعوة من $from لكنك مشغول حالياً في $busyText")
                    } else {
                        showInviteScreen(from, code)
                        sayNow("دعوة من $from للعب معك. اضغط قبول للانضمام أو رفض")
                    }
                }
            }
            "invite_reply" -> {
                val from = msg.optString("from", "")
                val accepted = msg.optBoolean("accept", false)
                if (accepted) sayNow("$from قبل الدعوة وسينضم للغرفة")
                else sayNow("$from رفض الدعوة")
            }'''
s = rep(s, old_invite, new_invite, "invite accept/decline handler")

old_friends = '''    private fun showFriendsScreen() {
        setScreen {
            addHeader("الأصدقاء", 24f)
            addInfo("حسابك: ${myName()}")
            if (friends.isEmpty()) addInfo("لا يوجد أصدقاء بعد. أضف خصمك بعد مباراة أونلاين")
            for (f in friends) {
                addButton(f, "صديق: $f. اضغط للدردشة") { showChatScreen(f, null) }
            }
            addButton("تحديث القائمة", "تحديث قائمة الأصدقاء") {
                val o = JSONObject()
                o.put("type", "get_friends")
                o.put("name", myName())
                onlineClient?.send(o)
            }
            addButton("رجوع", "رجوع") { showOnlineMenu() }
        }
        sayNow("قائمة الأصدقاء: " + if (friends.isEmpty()) "لا يوجد أصدقاء" else friends.joinToString("، "))
    }'''
new_friends = '''    private fun showFriendsScreen() {
        setScreen {
            addHeader("الأصدقاء", 24f)
            addInfo("حسابك: ${myName()}")
            if (friends.isEmpty()) addInfo("لا يوجد أصدقاء بعد. أضف صديقاً بالاسم أو بعد مباراة أونلاين")
            for (f in friends) {
                addRowText(f)
                addButton("العب معه", "العب مع $f: إنشاء غرفة وإرسال دعوة له") { inviteFriend(f) }
                addButton("دردشة مع $f", "دردشة نصية وصوتية مع $f") { showChatScreen(f, null) }
            }
            addButton("إضافة صديق بالاسم", "إضافة صديق بكتابة اسمه") { showAddFriendScreen() }
            addButton("تحديث القائمة", "تحديث قائمة الأصدقاء") { refreshFriends() }
            addButton("رجوع", "رجوع") { showOnlineMenu() }
        }
        sayNow("قائمة الأصدقاء: " + if (friends.isEmpty()) "لا يوجد أصدقاء. أضف صديقاً بالاسم" else friends.joinToString("، "))
    }

    private fun refreshFriends() {
        if (serverUrl.isEmpty()) {
            sayNow("حدد عنوان الخادم أولاً")
            return
        }
        val o = JSONObject()
        o.put("type", "get_friends")
        o.put("name", myName())
        val sent = onlineClient?.send(o) ?: false
        if (!sent) {
            pendingOnlineAction = "friends"
            joinCode = ""
            connectOnline()
        } else {
            sayNow("جاري تحديث قائمة الأصدقاء")
        }
    }

    private fun showAddFriendScreen() {
        setScreen {
            addHeader("إضافة صديق", 24f)
            addInfo("اكتب اسم صديقك كما هو في اللعبة")
            val edit = EditText(this@MainActivity)
            edit.hint = "اسم الصديق"
            edit.contentDescription = "اسم الصديق"
            content.addView(edit)
            addButton("أضف الصديق", "إضافة هذا الاسم إلى قائمة الأصدقاء") {
                val name = edit.text.toString().trim()
                if (name.isEmpty()) {
                    sayNow("اكتب اسم الصديق أولاً")
                } else if (name == myName()) {
                    sayNow("لا يمكن إضافة نفسك")
                } else {
                    val o = JSONObject()
                    o.put("type", "add_friend")
                    o.put("name", myName())
                    o.put("friend", name)
                    onlineClient?.send(o)
                    sayNow("جاري إضافة $name إلى الأصدقاء")
                }
            }
            addButton("رجوع", "رجوع") { openFriends() }
        }
    }

    private fun showInviteScreen(from: String, code: String) {
        setScreen {
            addHeader("دعوة للعب", 24f)
            addInfo("$from يدعوك للعب معه")
            addButton("قبول", "قبول الدعوة والانضمام لغرفة $from") { acceptInvite(from, code) }
            addButton("رفض", "رفض الدعوة") { declineInvite(from, code) }
        }
    }

    private fun acceptInvite(from: String, code: String) {
        pendingInviteFrom = ""
        pendingInviteCode = ""
        val o = JSONObject()
        o.put("type", "join")
        o.put("code", code)
        o.put("name", myName())
        val sent = onlineClient?.send(o) ?: false
        if (sent) {
            sayNow("تم قبول الدعوة، جاري الدخول للغرفة")
        } else {
            joinCode = code
            pendingOnlineAction = "join"
            connectOnline()
        }
    }

    private fun declineInvite(from: String, code: String) {
        pendingInviteFrom = ""
        pendingInviteCode = ""
        val o = JSONObject()
        o.put("type", "invite_reply")
        o.put("from", myName())
        o.put("to", from)
        o.put("accept", false)
        onlineClient?.send(o)
        sayNow("تم رفض الدعوة")
        openFriends()
    }'''
s = rep(s, old_friends, new_friends, "friends screen + invite screens")

old_inv = '''    private fun inviteFriend(friend: String) {
        pendingInviteFriend = friend
        val o = JSONObject()
        o.put("type", "create")
        o.put("name", myName())
        val sent = onlineClient?.send(o) ?: false
        if (!sent) {
            pendingOnlineAction = "create"
            connectOnline()
        }
    }'''
new_inv = '''    private fun inviteFriend(friend: String) {
        pendingInviteFriend = friend
        sayNow("جاري إنشاء غرفة وإرسال دعوة إلى $friend")
        val o = JSONObject()
        o.put("type", "create")
        o.put("name", myName())
        val sent = onlineClient?.send(o) ?: false
        if (!sent) {
            pendingOnlineAction = "create"
            connectOnline()
        }
    }'''
s = rep(s, old_inv, new_inv, "invite friend announce")

open(MA, "w", encoding="utf-8").write(s)

g = open(BG, encoding="utf-8").read()
g, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 9', g)
g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.9"', g)
if n1 != 1 or n2 != 1:
    missing.append("version bump")
    print("MISS version bump", n1, n2)
else:
    print("OK   version bump 2026.9 (9)")
open(BG, "w", encoding="utf-8").write(g)

if missing:
    print("PATCH v2026.9 FAILED, missing anchors: " + ", ".join(missing))
    sys.exit(1)
print("v2026.9 patch applied")
