package com.pally.playfootball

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
