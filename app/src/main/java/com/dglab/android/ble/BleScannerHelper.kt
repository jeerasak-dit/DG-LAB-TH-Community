package com.dglab.android.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

@SuppressLint("MissingPermission")
class BleScannerHelper(
    private val context: Context,
    private val tag: String,
    private val matchPredicate: (name: String, serviceUuids: List<UUID>, shortUuids16: List<Int>) -> Boolean,
    private val getLastSavedMac: () -> Pair<String, String>? = { null },
    private val onLog: (String) -> Unit
) {
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private var scanCb: ScanCallback? = null
    private var timeoutRunnable: Runnable? = null
    private var discoveryReceiver: BroadcastReceiver? = null

    private val _scanned = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val scanned: StateFlow<List<ScannedBleDevice>> = _scanned.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _warning = MutableStateFlow<String?>(null)
    val warning: StateFlow<String?> = _warning.asStateFlow()

    private val foundMap = LinkedHashMap<String, ScannedBleDevice>()
    private var showAllMode: Boolean = false

    fun hasPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isLocationOn(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return true
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    private fun readSystemBtName(dev: BluetoothDevice): String {
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { dev.alias?.trim().orEmpty() }.getOrDefault("")
        } else ""
        val name = runCatching { dev.name?.trim().orEmpty() }.getOrDefault("")
        return alias.ifEmpty { name }
    }

    fun start(showAll: Boolean, timeoutMs: Long = 18_000L) {
        stop()
        showAllMode = showAll
        foundMap.clear()
        _scanned.value = emptyList()
        _warning.value = null

        if (!hasPermissions()) {
            val msg = "ยังไม่ได้อนุญาตสิทธิ์ Bluetooth / อุปกรณ์ใกล้เคียง (กดปุ่มขอสิทธิ์ด้านบน)"
            _warning.value = msg
            onLog("$tag: $msg")
            return
        }

        val bt = adapter
        if (bt == null) {
            val msg = "ไม่พบชิป Bluetooth ในเครื่องนี้"
            _warning.value = msg
            onLog("$tag: $msg")
            return
        }
        if (!bt.isEnabled) {
            val msg = "Bluetooth ปิดอยู่ กรุณาเปิด Bluetooth ก่อนค้นหา"
            _warning.value = msg
            onLog("$tag: $msg")
            return
        }
        val scanner = bt.bluetoothLeScanner
        if (scanner == null) {
            val msg = "ตัวสแกน BLE ยังไม่พร้อม กรุณาปิดแล้วเปิด Bluetooth ใหม่"
            _warning.value = msg
            onLog("$tag: $msg")
            return
        }

        if (!isLocationOn()) {
            _warning.value = "คำแนะนำ: ตำแหน่งที่ตั้ง (GPS) ปิดอยู่ — มือถือบางรุ่นต้องเปิด GPS จึงจะพบอุปกรณ์ BLE"
        }

        // Seed already-bonded devices with real Bluetooth alias/name
        val lastSaved = getLastSavedMac()
        runCatching {
            bt.bondedDevices?.forEach { dev ->
                val sysName = readSystemBtName(dev)
                val isLast = lastSaved != null && dev.address.equals(lastSaved.first, ignoreCase = true)
                if (isLast || (sysName.isNotBlank() && matchPredicate(sysName, emptyList(), emptyList()))) {
                    val display = sysName.ifBlank { lastSaved?.second.orEmpty() }.ifBlank { dev.address }
                    foundMap[dev.address] = ScannedBleDevice(
                        name = display,
                        address = dev.address,
                        rssi = -50,
                        isPreferredMatch = true,
                        isLastSaved = isLast
                    )
                }
            }
            publish()
        }

        // Register BroadcastReceiver to capture real Bluetooth names resolved by system discovery
        registerDiscoveryReceiver()

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                ingest(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { ingest(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                _isScanning.value = false
                val desc = when (errorCode) {
                    SCAN_FAILED_ALREADY_STARTED -> "กำลังสแกนอยู่แล้ว"
                    SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "ระบบ BLE ไม่ตอบสนอง (ลองปิด-เปิด Bluetooth ใหม่)"
                    SCAN_FAILED_FEATURE_UNSUPPORTED -> "เครื่องไม่รองรับโหมดสแกนนี้"
                    SCAN_FAILED_INTERNAL_ERROR -> "ข้อผิดพลาดภายใน Bluetooth"
                    else -> "รหัสข้อผิดพลาด $errorCode"
                }
                _warning.value = "สแกน BLE ไม่สำเร็จ: $desc"
                onLog("$tag: onScanFailed($errorCode) — $desc")
            }
        }

        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setReportDelay(0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settingsBuilder.setLegacy(true)
        }
        val settings = settingsBuilder.build()

        try {
            scanCb = cb
            _isScanning.value = true
            // Pass emptyList() instead of null so OEM stacks actively send SCAN_REQ for SCAN_RSP names
            scanner.startScan(emptyList(), settings, cb)
            // Also trigger a brief classic discovery pass to resolve Bluetooth names from system stack
            runCatching {
                if (!bt.isDiscovering) bt.startDiscovery()
            }
            onLog("$tag: เริ่มค้นหา BLE (Active Low-Latency${if (showAll) " • แสดงทั้งหมด" else ""})")
            val r = Runnable {
                stop()
                if (foundMap.isEmpty()) {
                    onLog("$tag: สแกนครบ ${timeoutMs / 1000} วิ ยังไม่พบเครื่อง — ลองเปิด 'แสดงอุปกรณ์ BLE ทั้งหมด' หรือใช้ปุ่มเชื่อมล่าสุด")
                }
            }
            timeoutRunnable = r
            handler.postDelayed(r, timeoutMs)
        } catch (se: SecurityException) {
            _isScanning.value = false
            unregisterDiscoveryReceiver()
            val msg = "ถูกปฏิเสธสิทธิ์ Bluetooth (${se.message})"
            _warning.value = msg
            onLog("$tag: $msg")
        } catch (e: Exception) {
            _isScanning.value = false
            unregisterDiscoveryReceiver()
            val msg = "เริ่มสแกนไม่สำเร็จ: ${e.message}"
            _warning.value = msg
            onLog("$tag: $msg")
        }
    }

    private fun registerDiscoveryReceiver() {
        unregisterDiscoveryReceiver()
        val rx = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action != BluetoothDevice.ACTION_FOUND && action != BluetoothDevice.ACTION_NAME_CHANGED) return
                val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (dev == null) return
                val extraName = intent.getStringExtra(BluetoothDevice.EXTRA_NAME)?.trim().orEmpty()
                val sysName = extraName.ifEmpty { readSystemBtName(dev) }
                if (sysName.isEmpty()) return

                val prev = foundMap[dev.address]
                val lastSaved = getLastSavedMac()
                val isLast = lastSaved != null && dev.address.equals(lastSaved.first, ignoreCase = true)
                val matched = isLast || matchPredicate(sysName, emptyList(), emptyList())

                if (prev != null) {
                    foundMap[dev.address] = prev.copy(
                        name = sysName,
                        isPreferredMatch = prev.isPreferredMatch || matched
                    )
                    publish()
                } else if (matched || showAllMode) {
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, (-60).toShort()).toInt()
                    foundMap[dev.address] = ScannedBleDevice(
                        name = sysName,
                        address = dev.address,
                        rssi = rssi,
                        isPreferredMatch = matched,
                        isLastSaved = isLast
                    )
                    publish()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(rx, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(rx, filter)
            }
            discoveryReceiver = rx
        }
    }

    private fun unregisterDiscoveryReceiver() {
        discoveryReceiver?.let { rx ->
            runCatching { context.unregisterReceiver(rx) }
        }
        discoveryReceiver = null
        runCatching {
            if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
        }
    }

    private data class ParsedAd(
        val localName: String,
        val uuids16: List<Int>,
        val uuids128: List<UUID>
    )

    private fun parseRawAdBytes(bytes: ByteArray?): ParsedAd {
        if (bytes == null || bytes.isEmpty()) return ParsedAd("", emptyList(), emptyList())
        var name = ""
        val u16 = ArrayList<Int>()
        val u128 = ArrayList<UUID>()
        var idx = 0
        while (idx < bytes.size) {
            val len = bytes[idx].toInt() and 0xFF
            if (len == 0) break
            val next = idx + 1 + len
            if (next > bytes.size) break
            val type = bytes[idx + 1].toInt() and 0xFF
            val dataStart = idx + 2
            val dataLen = len - 1
            when (type) {
                0x08, 0x09 -> { // Shortened / Complete Local Name
                    if (dataLen > 0) {
                        val candidate = String(bytes, dataStart, dataLen, Charsets.UTF_8)
                            .trim { it <= ' ' || it == ' ' }
                        if (candidate.isNotEmpty() && (type == 0x09 || name.isEmpty())) {
                            name = candidate
                        }
                    }
                }
                0x02, 0x03 -> { // 16-bit Service Class UUIDs
                    var p = dataStart
                    while (p + 1 < dataStart + dataLen) {
                        val v = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
                        u16.add(v)
                        p += 2
                    }
                }
                0x06, 0x07 -> { // 128-bit Service Class UUIDs
                    var p = dataStart
                    while (p + 15 < dataStart + dataLen) {
                        val bb = ByteBuffer.wrap(bytes, p, 16).order(ByteOrder.LITTLE_ENDIAN)
                        val lsb = bb.long
                        val msb = bb.long
                        u128.add(UUID(msb, lsb))
                        p += 16
                    }
                }
            }
            idx = next
        }
        return ParsedAd(name, u16, u128)
    }

    private fun ingest(result: ScanResult) {
        val dev = result.device ?: return
        val rawParsed = parseRawAdBytes(result.scanRecord?.bytes)
        val recordName = result.scanRecord?.deviceName?.trim().orEmpty()
        val sysName = readSystemBtName(dev)
        val resolvedName = rawParsed.localName
            .ifEmpty { recordName }
            .ifEmpty { sysName }

        val stdUuids = result.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
        val allUuids = (stdUuids + rawParsed.uuids128).distinct()
        val lastSaved = getLastSavedMac()
        val isLast = lastSaved != null && dev.address.equals(lastSaved.first, ignoreCase = true)

        val matched = isLast || matchPredicate(resolvedName, allUuids, rawParsed.uuids16)
        if (!matched && !showAllMode) return

        val prev = foundMap[dev.address]
        val finalName = when {
            resolvedName.isNotEmpty() -> resolvedName
            prev != null && !prev.name.startsWith("(") && prev.name != dev.address -> prev.name
            isLast && !lastSaved?.second.isNullOrBlank() -> lastSaved!!.second
            0x180C in rawParsed.uuids16 || BleConstants.COYOTE_SERVICE_UUID in allUuids -> "$tag (UUID 180C)"
            else -> "(ไม่ระบุชื่อ)"
        }
        val hint = if (rawParsed.uuids16.isNotEmpty()) {
            "UUID " + rawParsed.uuids16.joinToString(",") { "%04X".format(it) }
        } else if (BleConstants.COYOTE_SERVICE_UUID in allUuids) {
            "UUID 180C"
        } else ""

        val entry = ScannedBleDevice(
            name = finalName,
            address = dev.address,
            rssi = result.rssi,
            isPreferredMatch = matched || (prev?.isPreferredMatch == true),
            isLastSaved = isLast,
            uuidHint = hint.ifEmpty { prev?.uuidHint ?: "" }
        )
        foundMap[dev.address] = entry
        publish()
    }

    private fun publish() {
        _scanned.value = foundMap.values
            .sortedWith(
                compareByDescending<ScannedBleDevice> { it.isLastSaved }
                    .thenByDescending { it.isPreferredMatch }
                    .thenByDescending { it.rssi }
            )
    }

    fun stop() {
        timeoutRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable = null
        scanCb?.let { cb ->
            runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
        }
        scanCb = null
        unregisterDiscoveryReceiver()
        _isScanning.value = false
    }
}
