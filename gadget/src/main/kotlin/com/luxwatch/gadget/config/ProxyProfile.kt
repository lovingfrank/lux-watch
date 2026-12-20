// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.config

import org.json.JSONObject

/** The same validated profile is used for legacy files, watch input and phone transfer. */
class ProxyProfile(
    val type: String,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
) {
    init {
        require(type in TYPES) { "proxy_type_invalid" }
        require(host.isNotBlank() && host.length <= 253 &&
            host.none { it.isWhitespace() || it in "/\\@?#" || it.code < 32 }) { "proxy_host_invalid" }
        require(port in 1..65535) { "proxy_port_invalid" }
        require(username.none { it == '\r' || it == '\n' } &&
            password.none { it == '\r' || it == '\n' }) { "proxy_credentials_invalid" }
    }

    fun toJson(): String = JSONObject()
        .put("type", type).put("host", host).put("port", port)
        .put("username", username).put("password", password).toString()

    override fun toString(): String = "ProxyProfile(type=$type, credentials=redacted)"

    companion object {
        val TYPES = listOf("http", "https", "socks5")

        fun parse(payload: String): ProxyProfile {
            require(payload.toByteArray(Charsets.UTF_8).size <= 4096) { "proxy_profile_too_large" }
            val json = JSONObject(payload)
            val port = json.get("port")
            require(port is Number && port.toDouble() == port.toInt().toDouble()) { "proxy_port_invalid" }
            return ProxyProfile(
                type = json.optString("type", "socks5"),
                host = json.getString("host").trim().removeSurrounding("[", "]"),
                port = port.toInt(),
                username = json.optString("username", ""),
                password = json.optString("password", ""),
            )
        }
    }
}
