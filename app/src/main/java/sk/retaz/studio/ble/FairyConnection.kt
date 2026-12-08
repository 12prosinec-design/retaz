package sk.retaz.studio.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import sk.retaz.studio.core.Fairy
import java.util.UUID

/** One GATT connection to a Hello Fairy light. All operations are suspend functions and serialized. */
@SuppressLint("MissingPermission")
class FairyConnection(
    private val context: Context,
    val device: BluetoothDevice,
    private val onDisconnected: () -> Unit,
) {
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    private var mtu = 23
    val currentMtu: Int get() = mtu
    private val opLock = Mutex()

    @Volatile private var pConnect: CompletableDeferred<Boolean>? = null
    @Volatile private var pMtu: CompletableDeferred<Int>? = null
    @Volatile private var pServices: CompletableDeferred<Boolean>? = null
    @Volatile private var pDescriptor: CompletableDeferred<Int>? = null
    @Volatile private var pWrite: CompletableDeferred<Int>? = null
    @Volatile private var pRssi: CompletableDeferred<Int>? = null
    @Volatile var connected = false
        private set

    private val _notifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val notifications: SharedFlow<ByteArray> = _notifications

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            Log.d(TAG, "state status=$status new=$newState")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                pConnect?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                val wasConnected = connected
                connected = false
                pConnect?.complete(false)
                pMtu?.complete(-1); pServices?.complete(false); pDescriptor?.complete(-1); pWrite?.complete(-1)
                try { g.close() } catch (_: Exception) {}
                if (gatt === g) gatt = null
                if (wasConnected) onDisconnected()
            }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            pRssi?.complete(if (status == BluetoothGatt.GATT_SUCCESS) rssi else Int.MIN_VALUE)
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            pMtu?.complete(newMtu)
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            pServices?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            pDescriptor?.complete(status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            pWrite?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            _notifications.tryEmit(value.copyOf())
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                c.value?.let { _notifications.tryEmit(it.copyOf()) }
            }
        }
    }

    /** Connects, negotiates MTU, discovers the light characteristics and enables notifications. */
    /**
     * [background] = Android keeps waiting in the background until the panel shows up (no timeout,
     * low power) – used for automatic reconnection when the phone comes back in range.
     */
    suspend fun connect(background: Boolean = false): Boolean = opLock.withLock {
        val connectWait = CompletableDeferred<Boolean>()
        pConnect = connectWait
        gatt = device.connectGatt(context, background, callback, BluetoothDevice.TRANSPORT_LE)
        val ok = try {
            if (background) connectWait.await() else withTimeoutOrNull(15_000) { connectWait.await() } ?: false
        } catch (e: kotlinx.coroutines.CancellationException) {
            closeQuietly(); throw e
        }
        if (!ok) { closeQuietly(); return false }
        delay(300)
        val g = gatt ?: return false

        val mtuWait = CompletableDeferred<Int>(); pMtu = mtuWait
        if (g.requestMtu(517)) withTimeoutOrNull(3_000) { mtuWait.await() }

        val svcWait = CompletableDeferred<Boolean>(); pServices = svcWait
        if (!g.discoverServices()) { closeQuietly(); return false }
        if (withTimeoutOrNull(10_000) { svcWait.await() } != true) { closeQuietly(); return false }

        val writeUuid = UUID.fromString(Fairy.WRITE_UUID)
        val notifyUuid = UUID.fromString(Fairy.NOTIFY_UUID)
        var notifyChar: BluetoothGattCharacteristic? = null
        for (s in g.services) for (c in s.characteristics) {
            if (c.uuid == writeUuid) writeChar = c
            if (c.uuid == notifyUuid) notifyChar = c
        }
        val wc = writeChar
        if (wc == null) {
            Log.w(TAG, "write characteristic not found")
            closeQuietly(); return false
        }
        writeType = if (wc.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0)
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE

        notifyChar?.let { nc ->
            g.setCharacteristicNotification(nc, true)
            nc.getDescriptor(UUID.fromString(Fairy.CCCD_UUID))?.let { d ->
                val dWait = CompletableDeferred<Int>(); pDescriptor = dWait
                val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    d.value = value
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(d)
                }
                if (started) withTimeoutOrNull(3_000) { dWait.await() }
            }
        }
        connected = true
        Log.d(TAG, "connected mtu=$mtu writeType=$writeType")
        true
    }

    /** Writes [data] split into GATT-sized chunks. */
    suspend fun write(data: ByteArray): Boolean = opLock.withLock {
        val g = gatt ?: return false
        val c = writeChar ?: return false
        val chunk = minOf(512, mtu - 3).coerceAtLeast(20)
        var pos = 0
        while (pos < data.size) {
            val end = minOf(pos + chunk, data.size)
            if (!writeChunk(g, c, data.copyOfRange(pos, end))) return false
            pos = end
        }
        true
    }

    private suspend fun writeChunk(g: BluetoothGatt, c: BluetoothGattCharacteristic, bytes: ByteArray): Boolean {
        repeat(60) { attempt ->
            val wait = CompletableDeferred<Int>(); pWrite = wait
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, bytes, writeType) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                c.writeType = writeType
                @Suppress("DEPRECATION")
                c.value = bytes
                @Suppress("DEPRECATION")
                g.writeCharacteristic(c)
            }
            if (!started) {
                if (!connected) return false
                delay(if (attempt < 10) 5L else 25L)
                return@repeat
            }
            val status = withTimeoutOrNull(4_000) { wait.await() } ?: return false
            return status == BluetoothGatt.GATT_SUCCESS
        }
        return false
    }

    /** Signal strength in dBm, or null if it could not be read. */
    suspend fun readRssi(): Int? {
        val g = gatt ?: return null
        val wait = CompletableDeferred<Int>(); pRssi = wait
        if (!g.readRemoteRssi()) return null
        return withTimeoutOrNull(2_000) { wait.await() }?.takeIf { it != Int.MIN_VALUE }
    }

    fun close() {
        connected = false
        closeQuietly()
    }

    @SuppressLint("MissingPermission")
    private fun closeQuietly() {
        try { gatt?.disconnect() } catch (_: Exception) {}
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
    }

    companion object { private const val TAG = "FairyConnection" }
}
