// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.noise

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.*
import org.junit.Test

class NoiseTransportLifecycleTest {
    private fun tls(server: MockWebServer): OkHttpClient {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverCertificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        server.useHttps(serverCertificates.sslSocketFactory(), false)
        val clientCertificates = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        return OkHttpClient.Builder().sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager).build()
    }

    @Test fun rejectedUpgradeCompletesTheWaitingConnection() = runBlocking {
        MockWebServer().use { server ->
            val client = tls(server)
            server.enqueue(MockResponse().setResponseCode(401))
            server.start()
            val transport = NoiseTransport(client)
            try {
                withTimeout(5000) { transport.connect("localhost:${server.port}", "test-vm", "test-token") }
                fail("A rejected upgrade must fail the connection")
            } catch (_: NoiseTransport.TransportError) {
                assertNotNull(server.takeRequest())
            } finally {
                transport.close()
                client.dispatcher.executorService.shutdownNow()
                client.connectionPool.evictAll()
            }
        }
    }

    @Test fun silentServerCannotLeaveTheConnectionWaitingIndefinitely() = runBlocking {
        MockWebServer().use { server ->
            val client = tls(server)
            server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {}))
            server.start()
            val transport = NoiseTransport(client, openingTimeoutMillis = 300)
            val started = System.nanoTime()
            try {
                withTimeout(5000) { transport.connect("localhost:${server.port}", "test-vm", "test-token") }
                fail("A silent server must time out")
            } catch (_: TimeoutCancellationException) {
                assertTrue("The connection must use its own deadline", (System.nanoTime() - started) / 1_000_000 < 3500)
            } finally {
                transport.close()
                client.dispatcher.executorService.shutdownNow()
                client.connectionPool.evictAll()
            }
        }
    }
}
