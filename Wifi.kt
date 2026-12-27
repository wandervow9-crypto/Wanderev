package com.example.wandervv

import android.app.Activity
import android.util.Base64
import android.widget.Toast
import okhttp3.*
import java.net.*
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.*
import kotlin.concurrent.thread

private fun Activity.say(text: String) = runOnUiThread {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}

// Ищет телевизор Samsung в вашей сети Wi-Fi
private fun findTv(): String? {
    val my = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.name.startsWith("wlan") }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .firstOrNull()?.hostAddress ?: return null
    val base = my.substringBeforeLast('.')
    val pool = Executors.newFixedThreadPool(32)
    val tasks = (1..254).map { n ->
        pool.submit<String?> {
            try {
                val c = URL("http://$base.$n:8001/api/v2/").openConnection() as HttpURLConnection
                c.connectTimeout = 700
                c.readTimeout = 700
                if (c.responseCode == 200) "$base.$n" else null
            } catch (e: Exception) { null }
        }
    }
    val found = tasks.mapNotNull { it.get() }.firstOrNull()
    pool.shutdown()
    return found
}

// Телевизор использует самодельный сертификат, поэтому принимаем его только для этого адреса
private fun client(ip: String): OkHttpClient {
    val trust = object : X509TrustManager {
        override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}
        override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
        override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
    }
    val ssl = SSLContext.getInstance("TLS")
    ssl.init(null, arrayOf<TrustManager>(trust), SecureRandom())
    return OkHttpClient.Builder()
        .sslSocketFactory(ssl.socketFactory, trust)
        .hostnameVerifier { host, _ -> host == ip }
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}

fun Activity.wifiOff() {
    say("Ищу телевизор...")
    thread {
        val ip = findTv()
        if (ip == null) {
            say("Телевизор Samsung не найден")
            return@thread
        }
        val prefs = getSharedPreferences("tv", Activity.MODE_PRIVATE)
        val name = Base64.encodeToString("wanderVV".toByteArray(), Base64.NO_WRAP)
        var url = "wss://$ip:8002/api/v2/channels/samsung.remote.control?name=$name"
        prefs.getString("token", null)?.let { url += "&token=$it" }
        say("Нашёл $ip. Если телевизор спросит, нажмите «Разрешить»")

        client(ip).newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("ms.channel.connect")) {
                    Regex("\"token\"\\s*:\\s*\"(\\d+)\"").find(text)?.let {
                        prefs.edit().putString("token", it.groupValues[1]).apply()
                    }
                    webSocket.send("""{"method":"ms.remote.control","params":{"Cmd":"Click","DataOfCmd":"KEY_POWER","Option":"false","TypeOfRemote":"SendRemoteKey"}}""")
                    webSocket.close(1000, null)
                    say("Команда выключения отправлена")
                } else if (text.contains("ms.channel.unauthorized")) {
                    say("Телевизор не разрешил подключение")
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                say("Ошибка: ${t.message}")
            }
        })
    }
}
