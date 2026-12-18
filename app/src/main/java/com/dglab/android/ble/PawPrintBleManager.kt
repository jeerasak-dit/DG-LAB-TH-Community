package com.dglab.android.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PawPrintRule(
    val armed: Boolean = false,
    val eventId: Int = 0,
    val pauseCoyoteA: Boolean = false,
    val pauseCoyoteB: Boolean = false,
    val stopAll: Boolean = false,
    val civetCondition: Int = 0,
    val civetThresholdKpa: Double = 17.0
)

@SuppressLint("MissingPermission")
class PawPrintBleManager(
    private val context: Context,
    private val onLog: (String) -> Unit,
    private val onTriggerEvent: (Int, Boolean) -> Unit,
    private val onLinkLostWhileArmed: () -> Unit
) {
    private val prefs = context.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter

    private val _lastSavedDevice = MutableStateFlow<Pair<String, String>?>(loadSaved())
    val lastSavedDevice: StateFlow<Pair<String, String>?> = _lastSavedDevice.asStateFlow()

    private val scanner = BleScannerHelper(
        context = context,
        tag = "PawPrint",
        matchPredicate = { name, _, _ ->
            name.startsWith(BleConstants.PREFIX_PAWPRINT, ignoreCase = true) ||
                name.contains("47L120", ignoreCase = true) ||
                name.contains("PAW", ignoreCase = true)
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

    var rule: PawPrintRule = PawPrintRule()
    private val activeEvents = HashSet<Int>()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _battery = MutableStateFlow<Int?>(null)
    val battery: StateFlow<Int?> = _battery.asStateFlow()

    private val _liveReading = MutableStateFlow("ยังไม่มีข้อมูล D0")
    val liveReading: StateFlow<String> = _liveReading.asStateFlow()

    private fun loadSaved(): Pair<String, String>? {
        val mac = prefs.getString("last_mac_pawprint", null)?.trim()
        if (mac.isNullOrBlank()) return null
        val name = prefs.getString("last_name_pawprint", "PawPrint V1.1") ?: "PawPrint V1.1"
        return mac to name
    }

    private fun saveLast(address: String, name: String) {
        val clean = name.ifBlank { "PawPrint V1.1" }
        prefs.edit().putString("last_mac_pawprint", address).putString("last_name_pawprint", clean).apply()
        _lastSavedDevice.value = address to clean
    }

    fun startScan(showAll: Boolean = false) = scanner.start(showAll)
    fun stopScan() = scanner.stop()

    fun connectLastSaved() {
        val saved = _lastSavedDevice.value ?: return
        connect(saved.first, saved.second)
    }

    fun connect(address: String, knownName: String = "PawPrint V1.1") {
        stopScan()
        disconnect()
        val dev = runCatching { adapter?.getRemoteDevice(address.trim().uppercase()) }.getOrNull() ?: return
        saveLast(dev.address, knownName)
        onLog("PawPrint: กำลังเชื่อมต่อไปยัง ${dev.address}")
        runCatching { gatt = dev.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE) }
    }

    fun disconnect() {
        stopScan()
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
        activeEvents.clear()
        _connected.value = false
        _battery.value = null
    }

    fun sendModeOff(mainColor: Int = 1) {
        val pkt = ByteArray(17)
        pkt[0] = 0x50
        pkt[1] = mainColor.coerceIn(1, 6).toByte()
        pkt[2] = 0x00
        writeRaw(pkt)
        onLog("PawPrint: ปิดทริกเกอร์")
    }

    fun sendModeLiveD0(mainColor: Int = 1) {
        val pkt = ByteArray(17)
        pkt[0] = 0x50
        pkt[1] = mainColor.coerceIn(1, 6).toByte()
        pkt[2] = 0xD0.toByte()
        pkt[3] = 0x01
        writeRaw(pkt)
        onLog("PawPrint: เปิดโหมดอ่านสด D0")
    }

    fun coyoteGate(civetPressure: Double?): Pair<Boolean, Boolean> {
        val r = rule
        if (!r.armed) return false to false
        if (!_connected.value) return r.pauseCoyoteA to r.pauseCoyoteB
        val matched = if (r.eventId == 0) activeEvents.isNotEmpty() else r.eventId in activeEvents
        if (!matched) return false to false
        val civetOk = when (r.civetCondition) {
            1 -> civetPressure == null || civetPressure <= r.civetThresholdKpa
            2 -> civetPressure == null || civetPressure >= r.civetThresholdKpa
            else -> true
        }
        return if (civetOk) r.pauseCoyoteA to r.pauseCoyoteB else false to false
    }

    private fun writeRaw(bytes: ByteArray) {
        val g = gatt ?: return
        val ch = writeChar ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            } else {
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
                val wasArmed = rule.armed && (rule.pauseCoyoteA || rule.pauseCoyoteB || rule.stopAll)
                _connected.value = false
                activeEvents.clear()
                onLog("PawPrint: ตัดการเชื่อมต่อ")
                if (wasArmed) onLinkLostWhileArmed()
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
            onLog("PawPrint: เชื่อมต่อสำเร็จ")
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
        if (data == null || data.isEmpty()) return
        val kind = data[0].toInt() and 0xFF
        when {
            kind == 0x51 && data.size == 4 && (data[2].toInt() and 0xFF) == 3 -> {
                _battery.value = (data[3].toInt() and 0xFF).coerceIn(0, 100)
            }
            (kind == 0x5A || kind == 0x5B) && data.size >= 3 -> {
                val ev = data[2].toInt() and 0xFF
                val active = kind == 0x5A
                if (active) activeEvents.add(ev) else activeEvents.remove(ev)
                onTriggerEvent(ev, active)
            }
            kind == 0xD0 && data.size == 9 -> {
                val btn = (data[3].toInt() and 0xFF) != 0
                val acc = data[4].toInt() and 0xFF
                val x = data[5].toInt()
                val y = data[6].toInt()
                val z = data[7].toInt()
                val v = minOf(2.1, (((data[8].toInt() and 0xFF) + 4) / 8) * 0.07)
                _liveReading.value = "ปุ่ม=${if (btn) "กด" else "ปล่อย"} • Acc=$acc • XYZ=($x,$y,$z) • ${"%.2f".format(v)}V"
                val prev = 0 in activeEvents
                if (btn) activeEvents.add(0) else activeEvents.remove(0)
                if (btn != prev) onTriggerEvent(0, btn)
            }
        }
    }
}
