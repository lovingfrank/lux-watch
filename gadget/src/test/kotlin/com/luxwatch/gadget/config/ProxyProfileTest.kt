// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.config

import org.junit.Assert.*
import org.junit.Test

class ProxyProfileTest {
    @Test fun legacyFilesKeepSocksAndOptionalCredentials() {
        val profile = ProxyProfile.parse("""{"host":"proxy.example.com","port":1080}""")
        assertEquals("socks5", profile.type)
        assertEquals("", profile.username)
        assertEquals("", profile.password)
    }

    @Test fun unicodeCredentialsAndIpv6SurviveStorage() {
        val original = ProxyProfile("https", "2001:db8::1", 443, "测试", "p:@ss")
        val restored = ProxyProfile.parse(original.toJson())
        assertEquals(original.host, restored.host)
        assertEquals(original.username, restored.username)
        assertEquals(original.password, restored.password)
        assertFalse(original.toString().contains("p:@ss"))
    }

    @Test fun invalidPortsAndHostsAreRejectedBeforeSaving() {
        for (payload in listOf(
            """{"host":"proxy.example.com","port":1.5}""",
            """{"host":"proxy.example.com","port":0}""",
            """{"host":"proxy.example.com","port":65536}""",
            """{"host":"user@proxy.example.com","port":1080}""",
            """{"host":"proxy.example.com/path","port":1080}""",
        )) {
            assertThrows(IllegalArgumentException::class.java) { ProxyProfile.parse(payload) }
        }
    }

    @Test fun lineBreakCredentialsAndUnknownProtocolsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ProxyProfile("http", "proxy.example.com", 80, "a\nb") }
        assertThrows(IllegalArgumentException::class.java) { ProxyProfile("ftp", "proxy.example.com", 80) }
    }
}
