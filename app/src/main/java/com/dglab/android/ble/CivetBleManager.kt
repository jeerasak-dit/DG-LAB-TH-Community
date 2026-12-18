package com.dglab.android.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

@SuppressLint("MissingPermission")
class CivetBleManager(
    private val context: Context,
    private val onLog: (String) -> Unit,
    private val onPressure: (Double) -> Unit
) {
    private val prefs = context.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _lastSavedDevice = MutableStateFlow<Pair<String, String>?>(loadSaved())
    val lastSavedDevice: StateFlow<Pair<String, String>?> = _lastSavedDevice.asStateFlow()

    private val scanner = BleScannerHelper(
        context = context,
        tag = "Civet",
        matchPredicate = { name, _, _ ->
            name.startsWith(BleConstants.PREFIX_CIVET, ignoreCase = true) ||
                name.contains("47L124", ignoreCase = true) ||
                name.contains("CIVET", ignoreCase = true)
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
    private var batteryChar: BluetoothGattCharacteristic? = null
    private var deviceNameChar: BluetoothGattCharacteristic? = null

    private val gattQueue = ArrayDeque<() -> Boolean>()
    private var gattOpBusy = false
    private val gattTimeout = Runnable { gattOpBusy = false; runNextOp() }

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _battery = MutableStateFlow<Int?>(null)
    val battery: StateFlow<Int?> = _battery.asStateFlow()

    private val _pressureKpa = MutableStateFlow<Double?>(null)
    val pressureKpa: StateFlow<Double?> = _pressureKpa.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private fun loadSaved(): Pair<String, String>? {
        val mac = prefs.getString("last_mac_civet", null)?.trim()
        if (mac.isNullOrBlank()) return null
        val name = prefs.getString("last_name_civet", "Civet") ?: "Civet"
        return mac to name
    }

    private fun saveLast(address: String, name: String) {
        val clean = name.ifBlank { "Civet" }
        prefs.edit().putString("last_mac_civet", address).putString("last_name_civet", clean).apply()
        _lastSavedDevice.value = address to clean
    }

    fun startScan(showAll: Boolean = false) = scanner.start(showAll)
    fun stopScan() = scanner.stop()

    fun connectLastSaved() {
        val saved = _lastSavedDevice.value ?: return
        connect(saved.first, saved.second)
    }

    fun connect(address: String, knownName: String = "Civet") {
        stopScan()
        disconnect()
        val dev = runCatching { adapter?.getRemoteDevice(address.trim().uppercase()) }.getOrNull() ?: return
        onLog("Civet: กำลังเชื่อมต่อไปยัง ${dev.address}")
        saveLast(dev.address, knownName)
        runCatching { gatt = dev.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE) }
    }

    fun disconnect() {
        stopScan()
        clearQueue()
        if (_connected.value) setStreaming(false)
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
        batteryChar = null
        deviceNameChar = null
        _connected.value = false
        _streaming.value = false
        _battery.value = null
        _pressureKpa.value = null
    }

    fun setStreaming(start: Boolean) {
        val pkt = ByteArray(17)
        pkt[0] = 0x50
        pkt[1] = 0x01
        pkt[2] = if (start) 0xD0.toByte() else 0x00
        writePacket(pkt)
        _streaming.value = start
        if (!start) _pressureKpa.value = null
        onLog(if (start) "Civet: เริ่มรายงานแรงดันสด (kPa)" else "Civet: หยุดรายงานแรงดัน")
    }

    fun zeroPressure() {
        val pkt = ByteArray(13)
        pkt[0] = 0x66
        pkt[12] = 0x02
        writePacket(pkt)
        onLog("Civet: ส่งคำสั่งตั้งแรงดันเป็นศูนย์")
    }

    fun setScreenOrientation(flipped: Boolean) {
        val pkt = ByteArray(13)
        pkt[0] = 0x66
        pkt[10] = if (flipped) 0x03 else 0x01
        writePacket(pkt)
        onLog(if (flipped) "Civet: กลับหน้าจอ" else "Civet: ตั้งจอปกติ")
    }

    private fun writePacket(bytes: ByteArray) {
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

    private fun enqueueOp(op: () -> Boolean) {
        synchronized(gattQueue) { gattQueue.addLast(op) }
        runNextOp()
    }

    private fun finishOp() {
        mainHandler.removeCallbacks(gattTimeout)
        gattOpBusy = false
        runNextOp()
    }

    private fun clearQueue() {
        mainHandler.removeCallbacks(gattTimeout)
        synchronized(gattQueue) { gattQueue.clear() }
        gattOpBusy = false
    }

    private fun runNextOp() {
        if (gattOpBusy) return
        val next = synchronized(gattQueue) { gattQueue.pollFirst() } ?: return
        gattOpBusy = true
        mainHandler.postDelayed(gattTimeout, 1500L)
        if (!runCatching { next() }.getOrDefault(false)) {
            mainHandler.removeCallbacks(gattTimeout)
            gattOpBusy = false
            runNextOp()
        }
    }

    private fun enableNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(BleConstants.CCCD_UUID) ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(d)
            }
        }.getOrDefault(false)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                clearQueue()
                _connected.value = false
                _streaming.value = false
                _pressureKpa.value = null
                onLog("Civet: ตัดการเชื่อมต่อ")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            var stdBat: BluetoothGattCharacteristic? = null
            for (svc in g.services) {
                svc.getCharacteristic(BleConstants.WRITE_UUID)?.let { writeChar = it }
                svc.getCharacteristic(BleConstants.NOTIFY_UUID)?.let { notifyChar = it }
                svc.getCharacteristic(BleConstants.BATTERY_UUID)?.let { batteryChar = it }
                svc.getCharacteristic(BleConstants.STD_BATTERY_UUID)?.let { stdBat = it }
                svc.getCharacteristic(BleConstants.DEVICE_NAME_UUID)?.let { deviceNameChar = it }
            }
            if (batteryChar == null) batteryChar = stdBat
            _connected.value = writeChar != null && notifyChar != null
            if (_connected.value) {
                notifyChar?.let { nc -> enqueueOp { enableNotify(g, nc) } }
                batteryChar?.let { bc ->
                    if ((bc.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                        enqueueOp { enableNotify(g, bc) }
                    }
                    enqueueOp { runCatching { g.readCharacteristic(bc) }.getOrDefault(false) }
                }
                deviceNameChar?.let { dnc -> enqueueOp { runCatching { g.readCharacteristic(dnc) }.getOrDefault(false) } }
                onLog("Civet: เชื่อมต่อสำเร็จ")
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            finishOp()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION")
            handleRead(g, c, c.value)
            finishOp()
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            handleRead(g, c, value)
            finishOp()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            handleNotify(c, c.value)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handleNotify(c, value)
        }
    }

    private fun handleRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, data: ByteArray?) {
        if (data == null || data.isEmpty()) return
        when (c.uuid) {
            BleConstants.BATTERY_UUID, BleConstants.STD_BATTERY_UUID -> {
                _battery.value = (data[0].toInt() and 0xFF).coerceIn(0, 100)
            }
            BleConstants.DEVICE_NAME_UUID -> {
                val n = String(data, Charsets.UTF_8).trim { it <= ' ' || it == ' ' }
                if (n.isNotEmpty()) saveLast(g.device.address, n)
            }
        }
    }

    private fun handleNotify(c: BluetoothGattCharacteristic, data: ByteArray?) {
        if (data == null || data.isEmpty()) return
        if (c.uuid == BleConstants.BATTERY_UUID || c.uuid == BleConstants.STD_BATTERY_UUID) {
            _battery.value = (data[0].toInt() and 0xFF).coerceIn(0, 100)
            return
        }
        if (data.size == 17 && (data[0].toInt() and 0xFF) == 0xD0) {
            val lo = data[8].toInt() and 0xFF
            val hi = data[9].toInt()
            val signed = (hi shl 8) or lo
            val kpa = signed / 100.0
            _pressureKpa.value = kpa
            onPressure(kpa)
        }
    }
}
