// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServerCallback
import android.os.Looper
import com.luxwatch.gadget.pairing.TokenTransfer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class TokenReceiverLifecycleTest {
    @Test fun companionDisconnectDoesNotCancelTheSendingPhone() {
        var disconnects = 0
        val receiver = TokenReceiver(RuntimeEnvironment.getApplication(), {}, {}, {},
            onDisconnected = { disconnects++ })
        val field = TokenReceiver::class.java.getDeclaredField("callback").apply { isAccessible = true }
        val callback = field.get(receiver) as BluetoothGattServerCallback
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val sender = adapter.getRemoteDevice("00:11:22:33:44:55")
        val companion = adapter.getRemoteDevice("00:11:22:33:44:66")
        val key = BluetoothGattCharacteristic(UUID.fromString(TokenTransfer.KEY_UUID),
            BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
        callback.onCharacteristicReadRequest(sender, 1, 0, key)
        callback.onConnectionStateChange(companion, BluetoothGatt.GATT_SUCCESS, BluetoothGatt.STATE_DISCONNECTED)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, disconnects)
        callback.onConnectionStateChange(sender, BluetoothGatt.GATT_SUCCESS, BluetoothGatt.STATE_DISCONNECTED)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, disconnects)
        receiver.stop()
    }
}
