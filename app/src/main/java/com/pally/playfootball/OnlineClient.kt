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
    private var listener: Listener? = null

    fun connect(serverUrl: String, roomCode: String, roomRole: String, l: Listener) {
        url = serverUrl
        code = roomCode
        role = roomRole
        listener = l
        wantOpen = true
        attempts = 0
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

    private fun openSocket() {
        closeSocket()
        if (!wantOpen || url.isEmpty()) return
        try {
            val c = object : WebSocketClient(URI(url)) {
                override fun onOpen(handshakedata: ServerHandshake?) {
                    attempts = 0
                    if (code.isNotEmpty() && role.isNotEmpty()) {
                        try {
                            send(JSONObject().put("type", "rejoin").put("code", code).put("role", role).toString())
                        } catch (e: Exception) {
                        }
                    }
                    mainHandler.post { listener?.onOpen() }
                }

                override fun onMessage(message: String?) {
                    if (message == null) return
                    val json = try {
                        JSONObject(message)
                    } catch (e: Exception) {
                        return
                    }
                    mainHandler.post { listener?.onMessage(json) }
                }

                override fun onClose(c: Int, reason: String?, remote: Boolean) {
                    val self = this
                    mainHandler.post {
                        if (client === self) {
                            listener?.onClosed(reason ?: "")
                            scheduleReconnect()
                        }
                    }
                }

                override fun onError(ex: Exception?) {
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
        if (attempts >= 40) return
        attempts++
        mainHandler.postDelayed({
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
        closeSocket()
    }
}
