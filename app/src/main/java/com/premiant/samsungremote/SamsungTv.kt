package com.premiant.samsungremote

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

sealed interface TvState {
    data object Idle : TvState
    data object Connecting : TvState
    data class Connected(val ip: String) : TvState
    data class Failed(val msg: String) : TvState
}

/** Samsung Tizen smart TV remote over the local network (WebSocket, port 8002 / 8001). */
class SamsungTv(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<TvState>(TvState.Idle)
    val state: StateFlow<TvState> = _state

    private var ws: WebSocket? = null
    private var gen = 0
    @Volatile private var isUp = false

    // The TV uses a self-signed certificate, so trust it. Only ever used to talk to the TV's LAN address.
    private val client: OkHttpClient by lazy {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), SecureRandom()) }
        OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, tm)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(6, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun connect(ip: String) {
        disconnect()
        isUp = false
        val g = ++gen
        _state.value = TvState.Connecting
        open(ip.trim(), secure = true, g = g)
    }

    private fun open(ip: String, secure: Boolean, g: Int) {
        val name = Uri.encode(Base64.encodeToString("Samsung Remote".toByteArray(), Base64.NO_WRAP))
        val token = prefs.getString("token_$ip", null)
        val url = if (secure) {
            "wss://$ip:8002/api/v2/channels/samsung.remote.control?name=$name" +
                (if (token != null) "&token=$token" else "")
        } else {
            "ws://$ip:8001/api/v2/channels/samsung.remote.control?name=$name"
        }
        ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (g != gen) return
                try {
                    val o = JSONObject(text)
                    when (o.optString("event")) {
                        "ms.channel.connect" -> {
                            val t = o.optJSONObject("data")?.optString("token").orEmpty()
                            if (t.isNotEmpty()) prefs.edit().putString("token_$ip", t).apply()
                            prefs.edit().putString("last_ip", ip).apply()
                            isUp = true
                            _state.value = TvState.Connected(ip)
                        }
                        "ms.channel.unauthorized" -> {
                            // Stale token (e.g. TV was reset): forget it so the next Connect asks the TV again.
                            prefs.edit().remove("token_$ip").apply()
                            _state.value = TvState.Failed("TV said no. Allow the popup on the TV, then Connect again.")
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (g != gen) return
                if (isUp) {
                    // Was connected, then the TV went away (turned off, Wi-Fi dropped).
                    isUp = false
                    _state.value = TvState.Failed("Connection lost. Turn the TV on and tap Connect.")
                } else if (secure) {
                    open(ip, secure = false, g = g)
                } else {
                    _state.value = TvState.Failed("Can't reach the TV. Is it on, same Wi-Fi, IP right?")
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (g == gen) {
                    isUp = false
                    _state.value = TvState.Idle
                }
            }
        })
    }

    fun sendKey(key: String) {
        val j = JSONObject().put("method", "ms.remote.control").put(
            "params",
            JSONObject()
                .put("Cmd", "Click")
                .put("DataOfCmd", key)
                .put("Option", "false")
                .put("TypeOfRemote", "SendRemoteKey"),
        )
        ws?.send(j.toString())
    }

    /** Types text into whatever text field is focused on the TV (search bar etc). */
    fun sendText(text: String) {
        val j = JSONObject().put("method", "ms.remote.control").put(
            "params",
            JSONObject()
                .put("Cmd", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
                .put("DataOfCmd", "base64")
                .put("Option", "false")
                .put("TypeOfRemote", "SendInputString"),
        )
        ws?.send(j.toString())
    }

    fun launchApp(appId: String) {
        val j = JSONObject().put("method", "ms.channel.emit").put(
            "params",
            JSONObject()
                .put("event", "ed.apps.launch")
                .put("to", "host")
                .put(
                    "data",
                    JSONObject().put("action_type", "DEEP_LINK").put("appId", appId),
                ),
        )
        ws?.send(j.toString())
    }

    fun disconnect() {
        gen++
        ws?.close(1000, null)
        ws = null
        _state.value = TvState.Idle
    }

    fun lastIp(): String = prefs.getString("last_ip", "") ?: ""

    /** Looks for Samsung TVs on the Wi-Fi using SSDP. Returns their IP addresses. */
    suspend fun scan(ctx: Context): List<String> = withContext(Dispatchers.IO) {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wm.createMulticastLock("samsung-remote").apply {
            setReferenceCounted(false)
            acquire()
        }
        val found = linkedSetOf<String>()
        try {
            DatagramSocket().use { sock ->
                sock.soTimeout = 1000
                val msg = (
                    "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                        "ST: urn:samsung.com:device:RemoteControlReceiver:1\r\n\r\n"
                    ).toByteArray()
                val group = InetAddress.getByName("239.255.255.250")
                repeat(2) { sock.send(DatagramPacket(msg, msg.size, group, 1900)) }
                val end = System.currentTimeMillis() + 3500
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        sock.receive(p)
                        p.address.hostAddress?.let { found.add(it) }
                    } catch (_: SocketTimeoutException) {
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            lock.release()
        }
        found.toList()
    }
}
