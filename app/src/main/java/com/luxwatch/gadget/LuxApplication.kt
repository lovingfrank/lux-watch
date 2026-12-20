// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.app.Application
import java.io.File
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import org.json.JSONObject

class LuxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val language = getSharedPreferences("lux_configuration", MODE_PRIVATE).getString("language", "")!!
        if (language.isNotEmpty()) {
            val locale = java.util.Locale.forLanguageTag(language)
            java.util.Locale.setDefault(locale)
            val config = android.content.res.Configuration(resources.configuration)
            config.setLocale(locale)
            @Suppress("DEPRECATION")
            resources.updateConfiguration(config, resources.displayMetrics)
        }
        val profile = File(noBackupFilesDir, "socks.json")
        if (!profile.exists()) return
        val settings = JSONObject(profile.readText())
        val host = settings.getString("host")
        val port = settings.getInt("port")
        require(port in 1..65535 && host.isNotBlank())
        val user = settings.getString("username")
        val password = settings.getString("password").toCharArray()
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                if (!"SOCKS5".equals(requestingProtocol, true) ||
                    !host.equals(requestingHost, true) || requestingPort != port) return null
                return PasswordAuthentication(user, password)
            }
        })
        val type = settings.optString("type", "socks5")
        val network = com.luxwatch.gadget.noise.LuxNetwork
        network.proxy = when (type) {
            "http" -> Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(host, port))
            "https" -> Proxy(Proxy.Type.HTTP, HttpsProxyBridge(host, port, user, String(password)).address)
            else -> Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(host, port))
        }
        if (type == "http" && user.isNotEmpty()) {
            network.authentication = okhttp3.Authenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) null
                else response.request.newBuilder().header("Proxy-Authorization",
                    okhttp3.Credentials.basic(user, String(password))).build()
            }
        }
        val probe = File(noBackupFilesDir, "probe.request")
        if (probe.delete()) {
            Thread {
                val result = runCatching {
                    val client = com.luxwatch.gadget.noise.LuxNetwork.builder()
                        .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS).build()
                    val request = okhttp3.Request.Builder().url("https://api.muse.ai/").head().build()
                    client.newCall(request).execute().use { "HTTP " + it.code }
                }.getOrElse { it.javaClass.simpleName + ": " + it.message }
                File(noBackupFilesDir, "probe.result").writeText(result)
            }.start()
        }
    }
}
