// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class GadgetStorageRaceTest {
    private lateinit var storage: GadgetStorage

    @Before fun createStorage() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("pairing-race-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        storage = GadgetStorage(context, preferences)
    }

    private fun pair(access: String, refresh: String) {
        storage.savePairing(access, refresh, "device", "test-user", "https://api.example.com",
            null, "relay.example.com", null)
    }

    @Test fun delayedRefreshCannotOverwriteANewPairing() {
        pair("access-old", "refresh-old")
        pair("access-new", "refresh-new")
        assertFalse(storage.updateTokensIfCurrent("refresh-old", "access-late", "refresh-late"))
        assertEquals("access-new", storage.pairing?.accessToken)
        assertEquals("refresh-new", storage.pairing?.refreshToken)
    }

    @Test fun delayedRevocationCannotDeleteANewPairing() {
        pair("access-old", "refresh-old")
        pair("access-new", "refresh-new")
        assertFalse(storage.clearPairingIfCurrent("refresh-old"))
        assertEquals("refresh-new", storage.pairing?.refreshToken)
        assertTrue(storage.clearPairingIfCurrent("refresh-new"))
        assertNull(storage.pairing)
    }

    @Test fun currentRefreshUpdatesTokensAndKeepsTheOtherPairingFields() {
        pair("access-old", "refresh-old")
        assertTrue(storage.updateTokensIfCurrent("refresh-old", "access-next", "refresh-next"))
        val pairing = storage.pairing!!
        assertEquals("access-next", pairing.accessToken)
        assertEquals("refresh-next", pairing.refreshToken)
        assertEquals("https://api.example.com", pairing.apiUrl)
        assertEquals("relay.example.com", pairing.noiseHost)
    }
}
