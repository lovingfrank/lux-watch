// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.noise
import java.net.Proxy
import okhttp3.OkHttpClient
import okhttp3.Authenticator
object LuxNetwork {
    @Volatile var configurationError = false
    var proxy: Proxy? = null
    var authentication: Authenticator = Authenticator.NONE
    // Fixed categories only. Never pass URLs, addresses, or exception messages.
    @Volatile var routeDiagnostic: ((String) -> Unit)? = null

    fun builder(): OkHttpClient.Builder = OkHttpClient.Builder().apply {
        val configuredProxy = LuxNetwork.proxy
        val route = configuredProxy?.type()?.name ?: "SYSTEM"
        addInterceptor { chain ->
            if (configurationError) throw java.io.IOException("Invalid proxy configuration")
            val request = chain.request()
            val kind = if (request.header("Upgrade").equals("websocket", ignoreCase = true)) "WS" else "HTTP"
            try {
                chain.proceed(request).also { response ->
                    routeDiagnostic?.invoke("kind=$kind configuredRoute=$route status=${response.code}")
                }
            } catch (error: java.io.IOException) {
                val outcome = when (error) {
                    is java.net.UnknownHostException -> "DNS"
                    is java.net.SocketTimeoutException -> "TIMEOUT"
                    is java.net.ConnectException -> "CONNECT"
                    is javax.net.ssl.SSLException -> "TLS"
                    else -> "IO"
                }
                routeDiagnostic?.invoke("kind=$kind configuredRoute=$route outcome=$outcome")
                throw error
            }
        }
        configuredProxy?.let { proxy(it) }
        proxyAuthenticator(authentication)
    }
}
