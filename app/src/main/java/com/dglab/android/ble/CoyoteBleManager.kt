package com.dglab.android.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.dglab.android.core.CoreProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

@SuppressLint("MissingPermission")
class CoyoteBleManager(
    private val context: Context,
    private val onLog: (String) -> Unit,
    private val onBlePacket: (String) -> Unit,
    private val onWheelZeroStop: (Int) -> Unit,
    private val onLinkLost: () -> Unit
) {
    private val prefs = context.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _lastSavedDevice = MutableStateFlow<Pair<String, String>?>(loadSavedDevice())
    val lastSavedDevice: StateFlow<Pair<String, String>?> = _lastSavedDevice.asStateFlow()

    private val _connectedName = MutableStateFlow<String?>(null)
    val connectedName: StateFlow<String?> = _connectedName.asStateFlow()

    private val _connectedAddress = MutableStateFlow<String?>(null)
    val connectedAddress: StateFlow<String?> = _connectedAddress.asStateFlow()

    private val scanner = BleScannerHelper(
        context = context,
        tag = "COYOTE",
        matchPredicate = { name, uuids, u16 ->
            name.startsWith(BleConstants.PREFIX_COYOTE, ignoreCase = true) ||
                name.contains("47L121", ignoreCase = true) ||
                name.contains("D-LAB", ignoreCase = true) ||
                name.contains("COYOTE", ignoreCase = true) ||
                BleConstants.COYOTE_SERVICE_UUID in uuids ||
                0x180C in u16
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
    private var seq: Int = 0
    private var wheelArmed: Boolean = false
    private val wheelStops = booleanArrayOf(false, false)

    // Sequential GATT operation queue so battery/name reads never collide with CCCD descriptor writes
    private val gattQueue = ArrayDeque<() -> Boolean>()
    private var gattOpBusy = false
    private val gattQueueTimeout = Runnable {
        gattOpBusy = false
        runNextGattOp()
    }

    private val _connectionMode = MutableStateFlow("DISCONNECTED") // DISCONNECTED, DEMO, BLE
    val connectionMode: StateFlow<String> = _connectionMode.asStateFlow()

    private val _statusText = MutableStateFlow("ยังไม่เชื่อมต่อ")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _battery = MutableStateFlow<Int?>(null)
    val battery: StateFlow<Int?> = _battery.asStateFlow()

    private val _actualLevels = MutableStateFlow(0 to 0)
    val actualLevels: StateFlow<Pair<Int, Int>> = _actualLevels.asStateFlow()

    val isReady: Boolean get() = _connectionMode.value != "DISCONNECTED"

    private fun loadSavedDevice(): Pair<String, String>? {
        val mac = prefs.getString("last_mac_coyote", null)?.trim()
        if (mac.isNullOrBlank()) return null
                val savedName = prefs.getString("last_name_coyote", null)?.trim().orEmpty()
        val liveBtName = runCatching {
            val d = adapter?.getRemoteDevice(mac)
            val al = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) d?.alias?.trim().orEmpty() else ""
            al.ifEmpty { d?.name?.trim().orEmpty() }
        }.getOrDefault("")
        val name = liveBtName.ifEmpty { savedName }.ifEmpty { mac }
        return mac to name
    }

    private fun saveLastDevice(address: String, name: String) {
        val cleanName = name.ifBlank { "COYOTE 3.0" }
        prefs.edit()
            .putString("last_mac_coyote", address)
            .putString("last_name_coyote", cleanName)
            .apply()
        _lastSavedDevice.value = address to cleanName
    }

    fun startScan(showAll: Boolean = false) = scanner.start(showAll)
    fun stopScan() = scanner.stop()

    fun connectLastSaved() {
        val saved = _lastSavedDevice.value
        if (saved == null) {
            onLog("COYOTE: ยังไม่มี MAC Address ที่บันทึกไว้")
            return
        }
        connectBle(saved.first, saved.second)
    }

    fun connectDemo() {
        disconnect()
        _connectionMode.value = "DEMO"
        _connectedName.value = "โหมดทดลอง"
        _statusText.value = "โหมดทดลอง (Demo)"
        _battery.value = 100
        _actualLevels.value = 0 to 0
        onLog("COYOTE: เปิดโหมดทดลอง (ไม่ส่งไปอุปกรณ์)")
    }

    fun connectBle(address: String, knownName: String = "") {
        val cleanAddr = address.trim().uppercase()
        if (!BluetoothAdapter.checkBluetoothAddress(cleanAddr)) {
            onLog("COYOTE: รูปแบบ MAC Address ไม่ถูกต้อง ($cleanAddr)")
            return
        }
        stopScan()
        disconnect()
        val device = runCatching { adapter?.getRemoteDevice(cleanAddr) }.getOrNull()
        if (device == null) {
            onLog("COYOTE: ไม่พบอุปกรณ์ที่อยู่ $cleanAddr")
            return
        }
        _connectedAddress.value = cleanAddr
        val btAlias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { device.alias?.trim().orEmpty() }.getOrDefault("") else ""
        val btName = runCatching { device.name?.trim().orEmpty() }.getOrDefault("")
        val cleanKnown = knownName.trim().takeUnless { it.startsWith("(") || it.equals("COYOTE 3.0", true) }.orEmpty()
        val resolvedInitName = btAlias.ifEmpty { btName }.ifEmpty { cleanKnown }.ifEmpty { cleanAddr }
        _connectedName.value = resolvedInitName
        _statusText.value = "กำลังเชื่อมต่อ…"
        onLog("COYOTE: กำลังเปิด GATT ไปยัง $cleanAddr")
        try {
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (se: SecurityException) {
            _statusText.value = "ไม่มีสิทธิ์เชื่อมต่อ Bluetooth"
            onLog("COYOTE: ถูกปฏิเสธสิทธิ์เชื่อมต่อ (${se.message})")
        }
    }

    fun disconnect() {
        stopScan()
        clearGattQueue()
        if (_connectionMode.value == "BLE") {
            sendB0(0, 0, CoreProtocol.SILENT, CoreProtocol.SILENT, change = true)
        }
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
        batteryChar = null
        deviceNameChar = null
        _connectionMode.value = "DISCONNECTED"
        _connectedName.value = null
        _connectedAddress.value = null
        _statusText.value = "ยังไม่เชื่อมต่อ"
        _battery.value = null
        _actualLevels.value = 0 to 0
    }

    fun refreshBattery() {
        val g = gatt ?: return
        val b = batteryChar ?: return
        if (_connectionMode.value != "BLE") return
        enqueueGattOp { runCatching { g.readCharacteristic(b) }.getOrDefault(false) }
    }

    fun resetWheelStops() {
        wheelStops[0] = false
        wheelStops[1] = false
        wheelArmed = true
    }

    fun sendBf(limA: Int, limB: Int, freqA: Int, freqB: Int, pwA: Int, pwB: Int) {
        val pkt = CoreProtocol.buildBf(limA, limB, freqA, freqB, pwA, pwB)
        if (_connectionMode.value == "DEMO") {
            onBlePacket("DEMO TX 150A ${CoreProtocol.toHex(pkt)}")
            return
        }
        writeRaw(pkt)
    }

    fun sendB0(a: Int, b: Int, frameA: ByteArray, frameB: ByteArray, change: Boolean = false) {
        val ga = if (wheelStops[0]) 0 else a
        val gb = if (wheelStops[1]) 0 else b
        if (change) seq = (seq % 15) + 1
        val pkt = CoreProtocol.buildB0(ga, gb, frameA, frameB, if (change) seq else 0, change)
        if (_connectionMode.value == "DEMO") {
            _actualLevels.value = ga to gb
            return
        }
        writeRaw(pkt)
    }

    private fun writeRaw(bytes: ByteArray) {
        val g = gatt ?: return
        val ch = writeChar ?: return
        onBlePacket("TX 150A ${CoreProtocol.toHex(bytes)}")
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

    private fun enqueueGattOp(op: () -> Boolean) {
        synchronized(gattQueue) {
            gattQueue.addLast(op)
        }
        runNextGattOp()
    }

    private fun finishGattOp() {
        mainHandler.removeCallbacks(gattQueueTimeout)
        gattOpBusy = false
        runNextGattOp()
    }

    private fun clearGattQueue() {
        mainHandler.removeCallbacks(gattQueueTimeout)
        synchronized(gattQueue) { gattQueue.clear() }
        gattOpBusy = false
    }

    private fun runNextGattOp() {
        if (gattOpBusy) return
        val next = synchronized(gattQueue) { gattQueue.pollFirst() } ?: return
        gattOpBusy = true
        mainHandler.postDelayed(gattQueueTimeout, 1500L)
        val started = runCatching { next() }.getOrDefault(false)
        if (!started) {
            mainHandler.removeCallbacks(gattQueueTimeout)
            gattOpBusy = false
            runNextGattOp()
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                onLog("COYOTE: เชื่อมต่อ GATT แล้ว กำลังค้นหาช่องสื่อสาร…")
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasBle = _connectionMode.value == "BLE"
                clearGattQueue()
                _connectionMode.value = "DISCONNECTED"
                _statusText.value = "ยังไม่เชื่อมต่อ"
                _battery.value = null
                _actualLevels.value = 0 to 0
                if (wasBle) {
                    onLog("COYOTE: Bluetooth ขาดการเชื่อมต่อ — หยุดอัตโนมัติ")
                    onLinkLost()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onLog("COYOTE: ค้นหา Service ไม่สำเร็จ (status=$status)")
                disconnect()
                return
            }
            var stdBat: BluetoothGattCharacteristic? = null
            for (svc in g.services) {
                svc.getCharacteristic(BleConstants.WRITE_UUID)?.let { writeChar = it }
                svc.getCharacteristic(BleConstants.NOTIFY_UUID)?.let { notifyChar = it }
                svc.getCharacteristic(BleConstants.BATTERY_UUID)?.let { batteryChar = it }
                svc.getCharacteristic(BleConstants.STD_BATTERY_UUID)?.let { stdBat = it }
                svc.getCharacteristic(BleConstants.DEVICE_NAME_UUID)?.let { deviceNameChar = it }
            }
            if (batteryChar == null) batteryChar = stdBat
            if (writeChar == null || notifyChar == null) {
                onLog("COYOTE: ไม่พบช่องสื่อสาร 150A / 150B (ไม่ใช่อุปกรณ์ COYOTE 3.0)")
                disconnect()
                return
            }

            val addr = g.device.address
            val sysAlias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { g.device.alias?.trim().orEmpty() }.getOrDefault("") else ""
            val sysName = runCatching { g.device.name?.trim().orEmpty() }.getOrDefault("")
            val curName = sysAlias.ifEmpty { sysName }.ifEmpty { _connectedName.value.orEmpty() }.ifEmpty { addr }
            _connectedName.value = curName
            saveLastDevice(addr, curName)

            _connectionMode.value = "BLE"
            _statusText.value = "BLE พร้อม • ศูนย์"
            onLog("COYOTE: เชื่อมต่อ BLE สำเร็จ ($addr) • บันทึก MAC ล่าสุดแล้ว")

            // Execute GATT setup sequentially so Battery & Device Name always succeed
            notifyChar?.let { nc ->
                enqueueGattOp { enableNotify(g, nc) }
            }
            batteryChar?.let { bc ->
                if ((bc.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    enqueueGattOp { enableNotify(g, bc) }
                }
                enqueueGattOp { runCatching { g.readCharacteristic(bc) }.getOrDefault(false) }
            }
            deviceNameChar?.let { dnc ->
                enqueueGattOp { runCatching { g.readCharacteristic(dnc) }.getOrDefault(false) }
            }

            mainHandler.postDelayed({
                if (_connectionMode.value == "BLE") {
                    sendBf(0, 0, 0, 0, 0, 0)
                    sendB0(0, 0, CoreProtocol.SILENT, CoreProtocol.SILENT, change = true)
                    // Second battery poll after link settles
                    if (_battery.value == null) refreshBattery()
                }
            }, 350L)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            finishGattOp()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION")
            handleRead(g, c, c.value)
            finishGattOp()
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            handleRead(g, c, value)
            finishGattOp()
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

    private fun enableNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        g.setCharacteristicNotification(c, true)
        val cccd = c.getDescriptor(BleConstants.CCCD_UUID) ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
        }.getOrDefault(false)
    }

    private fun handleRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, data: ByteArray?) {
        if (data == null || data.isEmpty()) return
        when (c.uuid) {
            BleConstants.BATTERY_UUID, BleConstants.STD_BATTERY_UUID -> {
                val pct = (data[0].toInt() and 0xFF).coerceIn(0, 100)
                _battery.value = pct
                onLog("COYOTE: แบตเตอรี่ = $pct%")
            }
            BleConstants.DEVICE_NAME_UUID -> {
                val parsedName = String(data, Charsets.UTF_8).trim { it <= ' ' || it == ' ' }
                if (parsedName.isNotEmpty()) {
                    _connectedName.value = parsedName
                    saveLastDevice(g.device.address, parsedName)
                    onLog("COYOTE: อ่านชื่อจาก GATT 2A00 = $parsedName")
                }
            }
        }
    }

    private fun handleNotify(c: BluetoothGattCharacteristic, data: ByteArray?) {
        if (data == null || data.isEmpty()) return
        if (c.uuid == BleConstants.BATTERY_UUID || c.uuid == BleConstants.STD_BATTERY_UUID) {
            _battery.value = (data[0].toInt() and 0xFF).coerceIn(0, 100)
            return
        }
        onBlePacket("RX 150B ${CoreProtocol.toHex(data)}")
        if (data.size >= 4 && (data[0].toInt() and 0xFF) == 0xB1) {
            val prev = _actualLevels.value
            val nextA = data[2].toInt() and 0xFF
            val nextB = data[3].toInt() and 0xFF
            _actualLevels.value = nextA to nextB
            val respSeq = data[1].toInt() and 0xFF
            if (wheelArmed && respSeq == 0) {
                if (prev.first > 0 && nextA == 0) {
                    wheelStops[0] = true
                    onWheelZeroStop(0)
                }
                if (prev.second > 0 && nextB == 0) {
                    wheelStops[1] = true
                    onWheelZeroStop(1)
                }
            }
        }
    }
}
