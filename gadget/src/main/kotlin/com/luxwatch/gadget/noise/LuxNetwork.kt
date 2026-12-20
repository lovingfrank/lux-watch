// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.noise
import java.net.Proxy
import okhttp3.OkHttpClient
import okhttp3.Authenticator
object LuxNetwork {
    var proxy: Proxy? = null
    var authentication: Authenticator = Authenticator.NONE
    fun builder(): OkHttpClient.Builder = OkHttpClient.Builder().apply {
        LuxNetwork.proxy?.let { proxy(it) }
        proxyAuthenticator(authentication)
    }
}
