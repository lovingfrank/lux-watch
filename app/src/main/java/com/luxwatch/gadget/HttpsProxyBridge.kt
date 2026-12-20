// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import java.net.*
import java.io.*
import java.util.concurrent.Executors
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import android.util.Base64

/** Local CONNECT bridge to a TLS-protected upstream HTTP proxy. */
class HttpsProxyBridge(private val host: String, private val port: Int,
                       private val username: String, private val password: String) : Closeable {
    private val listener = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
    private val workers = Executors.newCachedThreadPool()
    private val sockets = java.util.Collections.synchronizedSet(mutableSetOf<Socket>())
    val address = InetSocketAddress(InetAddress.getLoopbackAddress(), listener.localPort)
    init {
        workers.execute {
            while (!listener.isClosed) {
                val client = try { listener.accept() } catch (_: SocketException) { break }
                sockets.add(client)
                workers.execute {
                    try { client.use { runCatching { tunnel(client) } } }
                    finally { sockets.remove(client) }
                }
            }
        }
    }

    override fun close() {
        listener.close()
        synchronized(sockets) { sockets.toList() }.forEach { runCatching { it.close() } }
        workers.shutdownNow()
    }
    private fun header(input: InputStream): String {
        val bytes = ByteArrayOutputStream()
        var end = 0
        while (bytes.size() < 16384) {
            val b = input.read()
            if (b < 0) throw EOFException()
            bytes.write(b)
            end = (end shl 8) or b
            if (end == 0x0d0a0d0a) return bytes.toString("ISO-8859-1")
        }
        throw IOException("Proxy header too large")
    }
    private fun tunnel(client: Socket) {
        client.soTimeout = 20000
        val request = header(client.getInputStream()).lineSequence().first().split(' ')
        require(request.size == 3 && request[0] == "CONNECT")
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 15000)
        raw.soTimeout = 20000
        val upstream = (SSLSocketFactory.getDefault() as SSLSocketFactory)
            .createSocket(raw, host, port, true) as SSLSocket
        sockets.add(upstream)
        try {
            upstream.use {
                val parameters = upstream.sslParameters
                parameters.endpointIdentificationAlgorithm = "HTTPS"
                upstream.sslParameters = parameters
                upstream.startHandshake()
                val auth = if (username.isNotEmpty()) {
                    val encoded = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    "Proxy-Authorization: Basic $encoded\r\n"
                } else ""
                val connect = "CONNECT ${request[1]} HTTP/1.1\r\nHost: ${request[1]}\r\n" + auth + "\r\n"
                upstream.getOutputStream().write(connect.toByteArray(Charsets.ISO_8859_1))
                val response = header(upstream.getInputStream())
                val status = response.lineSequence().first().split(' ').getOrNull(1)?.toIntOrNull()
                    ?.takeIf { it in 100..599 }
                android.util.Log.i("MuseRoute", "kind=PROXY_CONNECT status=$status")
                if (status != 200) throw IOException("Proxy refused CONNECT")
                client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                client.soTimeout = 0
                upstream.soTimeout = 0
                val upload = workers.submit {
                    runCatching { client.getInputStream().copyTo(upstream.getOutputStream()) }
                    runCatching { upstream.shutdownOutput() }
                }
                try {
                    upstream.getInputStream().copyTo(client.getOutputStream())
                } finally {
                    client.close()
                    upstream.close()
                    upload.cancel(true)
                }
            }
        } finally {
            sockets.remove(upstream)
        }
    }
}
