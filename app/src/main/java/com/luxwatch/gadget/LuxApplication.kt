// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.app.Application
import com.luxwatch.gadget.config.ProxyProfile
import com.luxwatch.gadget.noise.LuxNetwork
import java.io.File
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.Locale

class LuxApplication : Application() {
    private var bridge: HttpsProxyBridge? = null

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(LanguageSettings.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        LuxNetwork.routeDiagnostic = { android.util.Log.i("MuseRoute", it) }
        reloadConfiguration()
        val probe = File(noBackupFilesDir, "probe.request")
        if (probe.delete()) {
            Thread {
                val result = runCatching {
                    val client = LuxNetwork.builder().callTimeout(25, java.util.concurrent.TimeUnit.SECONDS).build()
                    client.newCall(okhttp3.Request.Builder().url("https://api.muse.ai/").head().build())
                        .execute().use { "HTTP " + it.code }
                }.getOrElse { it.javaClass.simpleName }
                File(noBackupFilesDir, "probe.result").writeText(result)
            }.start()
        }
    }

    fun reloadConfiguration() {
        val configuration = LanguageSettings.wrap(this).resources.configuration
        Locale.setDefault(configuration.locales[0])
        @Suppress("DEPRECATION")
        resources.updateConfiguration(configuration, resources.displayMetrics)
        bridge?.close()
        bridge = null
        Authenticator.setDefault(null)
        LuxNetwork.proxy = null
        LuxNetwork.authentication = okhttp3.Authenticator.NONE
        LuxNetwork.configurationError = false
        val file = File(noBackupFilesDir, "socks.json")
        if (!file.exists()) return
        val profile = runCatching { ProxyProfile.parse(file.readText()) }.getOrElse {
            LuxNetwork.configurationError = true
            return
        }
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                if (!"SOCKS5".equals(requestingProtocol, true) ||
                    !profile.host.equals(requestingHost, true) || requestingPort != profile.port) return null
                return PasswordAuthentication(profile.username, profile.password.toCharArray())
            }
        })
        LuxNetwork.proxy = when (profile.type) {
            "http" -> Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(profile.host, profile.port))
            "https" -> {
                val tunnel = HttpsProxyBridge(profile.host, profile.port, profile.username, profile.password)
                bridge = tunnel
                Proxy(Proxy.Type.HTTP, tunnel.address)
            }
            else -> Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(profile.host, profile.port))
        }
        if (profile.type == "http" && profile.username.isNotEmpty()) {
            LuxNetwork.authentication = okhttp3.Authenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) null
                else response.request.newBuilder().header("Proxy-Authorization",
                    okhttp3.Credentials.basic(profile.username, profile.password)).build()
            }
        }
    }
}
