package com.dglab.android.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OpossumConfig(
    val source: String = "manual",
    val levelA: Int = 50,
    val levelB: Int = 50,
    val pulseScaleA: Int = 100,
    val pulseScaleB: Int = 100,
    val homeStopsAll: Boolean = true
)

@SuppressLint("MissingPermission")
class OpossumBleManager(
    private val context: Context,
    private val onLog: (String) -> Unit,
    private val onButtonsChanged: (Set<String>) -> Unit,
    private val onHomeEmergencyStop: () -> Unit
) {
    companion object {
        private val BUTTON_BITS = mapOf(
            0 to "SEL 1", 1 to "SEL 2", 2 to "HOME",
            8 to "Up", 9 to "Down", 10 to "Left", 11 to "Right",
            12 to "B", 13 to "A", 14 to "G", 15 to "D"
        )
    }

    private val prefs = context.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter

    private val _lastSavedDevice = MutableStateFlow<Pair<String, String>?>(loadSaved())
    val lastSavedDevice: StateFlow<Pair<String, String>?> = _lastSavedDevice.asStateFlow()

    private val scanner = BleScannerHelper(
        context = context,
        tag = "Opossum",
        matchPredicate = { name, _, _ ->
            name.startsWith(BleConstants.PREFIX_OPOSSUM, ignoreCase = true) ||
                name.contains("47L127", ignoreCase = true) ||
                name.contains("OPOSSUM", ignoreCase = true)
        },
        getLastSavedMac = { _lastSavedDevice.value },
        onLog = onLog
    )

    val scanned: StateFlow<List<ScannedBleDevice>> = scanner.scanned
    val isScanning: StateFlow<Boolean> = scanner.isScanning
    val scanWarning: StateFlow<String?> = scanner.warning

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var homeDown: Boolean = false
    var homeStopsAll: Boolean = true

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _pressedButtons = MutableStateFlow<Set<String>>(emptySet())
    val pressedButtons: StateFlow<Set<String>> = _pressedButtons.asStateFlow()

    private fun loadSaved(): Pair<String, String>? {
        val mac = prefs.getString("last_mac_opossum", null)?.trim()
        if (mac.isNullOrBlank()) return null
        val name = prefs.getString("last_name_opossum", "Opossum V1") ?: "Opossum V1"
        return mac to name
    }

    private fun saveLast(address: String, name: String) {
        val clean = name.ifBlank { "Opossum V1" }
        prefs.edit().putString("last_mac_opossum", address).putString("last_name_opossum", clean).apply()
        _lastSavedDevice.value = address to clean
    }

    fun startScan(showAll: Boolean = false) = scanner.start(showAll)
    fun stopScan() = scanner.stop()

    fun connectLastSaved() {
        val saved = _lastSavedDevice.value ?: return
        connect(saved.first, saved.second)
    }

    fun connect(address: String, knownName: String = "Opossum V1") {
        stopScan()
        disconnect()
        val dev = runCatching { adapter?.getRemoteDevice(address.trim().uppercase()) }.getOrNull() ?: return
        saveLast(dev.address, knownName)
        onLog("Opossum: กำลังเชื่อมต่อไปยัง ${dev.address}")
        runCatching { gatt = dev.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE) }
    }

    fun disconnect() {
        stopScan()
        if (_connected.value) sendStop()
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
        homeDown = false
        _connected.value = false
        _pressedButtons.value = emptySet()
    }

    fun setButtonReports(enabled: Boolean) {
        writeRaw(byteArrayOf(0x50, 0x01, if (enabled) 0x01 else 0x00))
    }

    fun sendOutput(levelA: Int, levelB: Int, pulseA: IntArray, pulseB: IntArray) {
        if (!_connected.value) return
        writeRaw(byteArrayOf(0xB3.toByte(), levelA.coerceIn(0, 200).toByte(), levelB.coerceIn(0, 200).toByte()))
        val b0 = ByteArray(20)
        b0[0] = 0xB0.toByte()
        for (i in 0 until 4) b0[8 + i] = pulseA.getOrElse(i) { 0 }.coerceIn(0, 100).toByte()
        for (i in 0 until 4) b0[16 + i] = pulseB.getOrElse(i) { 0 }.coerceIn(0, 100).toByte()
        writeRaw(b0)
    }

    fun sendStop() {
        sendOutput(0, 0, intArrayOf(0, 0, 0, 0), intArrayOf(0, 0, 0, 0))
    }

    private fun writeRaw(bytes: ByteArray) {
        val g = gatt ?: return
        val ch = writeChar ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, bytes, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                ch.value = bytes
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _connected.value = false
                homeDown = false
                _pressedButtons.value = emptySet()
                onLog("Opossum: ตัดการเชื่อมต่อ")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            for (svc in g.services) {
                svc.getCharacteristic(BleConstants.WRITE_UUID)?.let { writeChar = it }
                svc.getCharacteristic(BleConstants.NOTIFY_UUID)?.let { notifyChar = it }
            }
            notifyChar?.let { c ->
                g.setCharacteristicNotification(c, true)
                c.getDescriptor(BleConstants.CCCD_UUID)?.let { d ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(d)
                    }
                }
            }
            _connected.value = writeChar != null && notifyChar != null
            if (_connected.value) {
                setButtonReports(true)
                onLog("Opossum: เชื่อมต่อสำเร็จ (เปิดปุ่ม HOME หยุดฉุกเฉินแล้ว)")
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            handleNotify(c.value)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handleNotify(value)
        }
    }

    private fun handleNotify(data: ByteArray?) {
        if (data == null || data.size < 4) return
        val header = data[0].toInt() and 0xFF
        if (header == 0x51 || header == 0x50) {
            val mask = (data[2].toInt() and 0xFF) or ((data[3].toInt() and 0xFF) shl 8)
            val pressed = BUTTON_BITS.filter { (bit, _) -> (mask and (1 shl bit)) != 0 }.values.toSet()
            _pressedButtons.value = pressed
            onButtonsChanged(pressed)
            val isHome = "HOME" in pressed
            if (isHome && !homeDown && homeStopsAll) {
                onLog("Opossum: กดปุ่ม HOME — สั่งหยุดทุกอุปกรณ์!")
                onHomeEmergencyStop()
            }
            homeDown = isHome
        }
    }
}
