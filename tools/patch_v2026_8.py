#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import os, re, sys, subprocess, shutil

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
MA = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")
OC = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "OnlineClient.kt")
BG = os.path.join(ROOT, "app", "build.gradle.kts")

DEFAULT_URL = "wss://pally-football-online.onrender.com"
report = []
missing = []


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
        "class MainActivity : Activity() {",
        'private const val DEFAULT_SERVER_URL = "' + DEFAULT_URL + '"\n\nclass MainActivity : Activity() {',
        "default server url constant")

s = rep(s,
        '        serverUrl = prefs.getString("server_url", "") ?: ""',
        '        serverUrl = prefs.getString("server_url", DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL\n'
        '        if (serverUrl.isBlank()) serverUrl = DEFAULT_SERVER_URL',
        "onCreate default server url")

s = rep(s,
        '            addInfo("أدخل عنوان الخادم الذي نشرته، ويبدأ بـ wss://")\n'
        '            val edit = EditText(this@MainActivity)\n'
        '            edit.setText(serverUrl)\n'
        '            edit.hint = "wss://example.up.railway.app"',
        '            addInfo("عنوان الخادم الافتراضي هو خادم اللعبة الرسمي. غيّره فقط إذا طلب ذلك")\n'
        '            val edit = EditText(this@MainActivity)\n'
        '            edit.setText(serverUrl)\n'
        '            edit.hint = DEFAULT_SERVER_URL',
        "server url screen text")

s = rep(s,
        '            addButton("رجوع", "العودة للإعدادات") { showSettings() }',
        '            addButton("استعادة العنوان الافتراضي", "استعادة عنوان خادم اللعبة الافتراضي") {\n'
        '                serverUrl = DEFAULT_SERVER_URL\n'
        '                prefs.edit().putString("server_url", DEFAULT_SERVER_URL).apply()\n'
        '                sayNow("تمت استعادة العنوان الافتراضي")\n'
        '                showSettings()\n'
        '            }\n'
        '            addButton("رجوع", "العودة للإعدادات") { showSettings() }',
        "reset default url button")

fields = '''
    private var connectTries = 0
    private var connectFailed = false
    private var connectStatusView: TextView? = null
    private val connectWatchRunnable = object : Runnable {
        override fun run() {
            if (onlinePhase != "connecting") return
            val c = onlineClient
            if (c != null && c.isConnected()) {
                connectTries = 0
                return
            }
            connectTries++
            if (connectTries == 2) sayNow("السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة. انتظر من فضلك")
            if (connectTries >= 2 && connectTries % 2 == 0) c?.retryNow()
            if (connectTries >= 14) {
                connectFailed = true
                updateConnectingText()
                sayNow("تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة")
                return
            }
            updateConnectingText()
            handler.postDelayed(this, 6000L)
        }
    }'''

s = rep(s, "    private var recording = false", "    private var recording = false\n" + fields, "connecting fields")

fn_block = '''    private fun showConnectingScreen() {
        onlinePhase = "connecting"
        connectFailed = false
        connectTries = 0
        setScreen {
            addHeader("اللعب أونلاين", 24f)
            val tv = TextView(this)
            tv.textSize = 19f
            tv.setTextColor(Color.WHITE)
            tv.setPadding(0, dp(6), 0, dp(10))
            tv.text = "جاري الاتصال بالسيرفر..."
            content.addView(tv)
            connectStatusView = tv
            addButton("إعادة المحاولة", "إعادة المحاولة في الاتصال بالسيرفر") { restartConnecting() }
            addButton("إلغاء", "إلغاء الاتصال والعودة للقائمة الرئيسية") {
                stopConnectingWatch()
                leaveOnline()
            }
        }
    }

    private fun updateConnectingText() {
        val tv = connectStatusView ?: return
        tv.text = when {
            connectFailed -> "تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة"
            connectTries >= 2 -> "السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة..."
            else -> "جاري الاتصال بالسيرفر..."
        }
    }

    private fun startConnectingWatch() {
        stopConnectingWatch()
        connectTries = 0
        connectFailed = false
        handler.postDelayed(connectWatchRunnable, 6000L)
    }

    private fun stopConnectingWatch() {
        handler.removeCallbacks(connectWatchRunnable)
    }

    private fun restartConnecting() {
        stopConnectingWatch()
        connectTries = 0
        connectFailed = false
        sayNow("جاري إعادة المحاولة في الاتصال")
        connectOnline()
    }

'''
s = rep(s, "    private fun handleOnlineMessage(msg: JSONObject) {", fn_block + "    private fun handleOnlineMessage(msg: JSONObject) {", "connecting functions")

s = rep(s,
        '        if (onlineClient == null) onlineClient = OnlineClient()\n'
        '        onlineClient?.connect(serverUrl, "", "", object : OnlineClient.Listener {',
        '        if (onlineClient == null) onlineClient = OnlineClient()\n'
        '        showConnectingScreen()\n'
        '        startConnectingWatch()\n'
        '        onlineClient?.connect(serverUrl, "", "", object : OnlineClient.Listener {',
        "connectOnline shows connecting screen")

s = rep(s,
        '            override fun onOpen() {\n                when (pendingOnlineAction) {',
        '            override fun onOpen() {\n                handler.removeCallbacks(connectWatchRunnable)\n                connectTries = 0\n                when (pendingOnlineAction) {',
        "onOpen stops connect watch")

s = rep(s,
        '                if (onlinePhase != "none") sayNow("انقطع الاتصال بالخادم، جاري إعادة المحاولة")',
        '                if (onlinePhase == "lobby" || onlinePhase == "match" || onlinePhase == "queue") sayNow("انقطع الاتصال بالخادم، جاري إعادة المحاولة")',
        "onClosed no spam while connecting")

s = rep(s,
        '        sayNow("جاري الاتصال بالخادم")',
        '        sayNow("جاري الاتصال بالسيرفر")',
        "connectOnline speech")

s = rep(s,
        '                onlineClient?.rememberRoom(roomCode, role)\n                val inviteTo = pendingInviteFriend',
        '                onlineClient?.rememberRoom(roomCode, role)\n'
        '                pendingOnlineAction = ""\n'
        '                if (onlinePhase == "match") return\n'
        '                val inviteTo = pendingInviteFriend',
        "room: keep match on rejoin, clear pending action")

s = rep(s,
        '            "queue" -> sayNow("جاري البحث عن خصم منتظر")',
        '            "queue" -> {\n'
        '                pendingOnlineAction = ""\n'
        '                onlinePhase = "queue"\n'
        '                setScreen {\n'
        '                    addHeader("البحث عن خصم", 24f)\n'
        '                    addInfo("جاري البحث عن خصم منتظر... ستبدأ المباراة فور انضمام خصم")\n'
        '                    addButton("إلغاء البحث", "إلغاء البحث والعودة للقائمة الرئيسية") { leaveOnline() }\n'
        '                }\n'
        '                sayNow("جاري البحث عن خصم منتظر")\n'
        '            }',
        "queue screen")

s = rep(s,
        '            "friends" -> {\n                friends.clear()',
        '            "friends" -> {\n                pendingOnlineAction = ""\n                friends.clear()',
        "friends clears pending action")

s = rep(s,
        '                sayNow(t)\n            }\n            "opponent_offline"',
        '                if (onlinePhase == "connecting") showOnlineMenu()\n                sayNow(t)\n            }\n            "opponent_offline"',
        "error leaves connecting screen")

open(MA, "w", encoding="utf-8").write(s)

new_client = '''package com.pally.playfootball

import android.os.Handler
import android.os.Looper
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import org.json.JSONObject
import java.net.URI

class OnlineClient {
    interface Listener {
        fun onOpen()
        fun onMessage(msg: JSONObject)
        fun onClosed(reason: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var client: WebSocketClient? = null
    private var url: String = ""
    private var code: String = ""
    private var role: String = ""
    private var wantOpen = false
    private var attempts = 0
    private var reconnectPending = false
    private var listener: Listener? = null

    fun connect(serverUrl: String, roomCode: String, roomRole: String, l: Listener) {
        url = serverUrl
        code = roomCode
        role = roomRole
        listener = l
        wantOpen = true
        attempts = 0
        reconnectPending = false
        openSocket()
    }

    fun rememberRoom(roomCode: String, roomRole: String) {
        code = roomCode
        role = roomRole
    }

    fun isConnected(): Boolean {
        val c = client
        return c != null && c.isOpen
    }

    fun retryNow() {
        if (!wantOpen || url.isEmpty()) return
        if (isConnected()) return
        attempts = 0
        reconnectPending = false
        mainHandler.removeCallbacksAndMessages(null)
        openSocket()
    }

    private fun openSocket() {
        closeSocket()
        if (!wantOpen || url.isEmpty()) return
        reconnectPending = false
        try {
            val c = object : WebSocketClient(URI(url)) {
                override fun onOpen(handshakedata: ServerHandshake?) {
                    if (client !== this) {
                        try {
                            close()
                        } catch (e: Exception) {
                        }
                        return
                    }
                    attempts = 0
                    reconnectPending = false
                    if (code.isNotEmpty() && role.isNotEmpty()) {
                        try {
                            send(JSONObject().put("type", "rejoin").put("code", code).put("role", role).toString())
                        } catch (e: Exception) {
                        }
                    }
                    mainHandler.post { if (client === this) listener?.onOpen() }
                }

                override fun onMessage(message: String?) {
                    if (client !== this) return
                    if (message == null) return
                    val json = try {
                        JSONObject(message)
                    } catch (e: Exception) {
                        return
                    }
                    mainHandler.post { if (client === this) listener?.onMessage(json) }
                }

                override fun onClose(c: Int, reason: String?, remote: Boolean) {
                    mainHandler.post {
                        if (client === this) {
                            listener?.onClosed(reason ?: "")
                            scheduleReconnect()
                        }
                    }
                }

                override fun onError(ex: Exception?) {
                    mainHandler.post {
                        if (client === this) scheduleReconnect()
                    }
                }
            }
            client = c
            c.connect()
        } catch (e: Exception) {
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (!wantOpen) return
        if (attempts >= 60) return
        if (reconnectPending) return
        reconnectPending = true
        attempts++
        mainHandler.postDelayed({
            reconnectPending = false
            if (wantOpen) openSocket()
        }, 3000)
    }

    private fun closeSocket() {
        val c = client
        client = null
        if (c != null) {
            try {
                c.close()
            } catch (e: Exception) {
            }
        }
    }

    fun send(obj: JSONObject): Boolean {
        val c = client ?: return false
        return try {
            if (c.isOpen) {
                c.send(obj.toString())
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun disconnect() {
        wantOpen = false
        code = ""
        role = ""
        listener = null
        reconnectPending = false
        mainHandler.removeCallbacksAndMessages(null)
        closeSocket()
    }
}
'''

oc_old = open(OC, encoding="utf-8").read() if os.path.exists(OC) else ""
open(OC, "w", encoding="utf-8").write(new_client)
report.append("OK   online client rewritten")
print("OK   online client rewritten")

g = open(BG, encoding="utf-8").read()
g, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 8', g)
g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.8"', g)
if n1 != 1 or n2 != 1:
    missing.append("version bump")
    report.append("MISS version bump %d %d" % (n1, n2))
    print("MISS version bump", n1, n2)
else:
    report.append("OK   version bump 2026.8 (8)")
    print("OK   version bump 2026.8 (8)")
open(BG, "w", encoding="utf-8").write(g)


def push_report():
    try:
        rd = os.path.join(ROOT, "patch-report")
        os.makedirs(rd, exist_ok=True)
        for src, name in ((MA, "MainActivity.kt"), (OC, "OnlineClient.kt"), (BG, "build.gradle.kts")):
            if os.path.exists(src):
                shutil.copy(src, os.path.join(rd, name))
        if oc_old:
            open(os.path.join(rd, "OnlineClient.before.kt"), "w", encoding="utf-8").write(oc_old)
        with open(os.path.join(rd, "report.txt"), "w", encoding="utf-8") as f:
            f.write("\n".join(report) + "\n")
            f.write("MISSING: " + ", ".join(missing) + "\n")

        def run(cmd):
            r = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
            print("$ " + " ".join(cmd))
            print((r.stdout or "")[-1500:])
            print((r.stderr or "")[-1500:])

        run(["git", "config", "user.email", "pally-bot@users.noreply.github.com"])
        run(["git", "config", "user.name", "pally-bot"])
        run(["git", "add", "-f", "patch-report"])
        run(["git", "commit", "-m", "v2026.8 patch report", "--", "patch-report"])
        run(["git", "push", "-f", "origin", "HEAD:refs/heads/patch-v8-report"])
    except Exception as e:
        print("report push failed:", e)


push_report()

if missing:
    print("PATCH v2026.8 FAILED, missing anchors: " + ", ".join(missing))
    sys.exit(1)
print("v2026.8 patch applied")
