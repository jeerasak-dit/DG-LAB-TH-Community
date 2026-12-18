package com.dglab.android.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.dglab.android.core.CoreProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LoveSpouseConfig(
    val modelCode: String = "YCHT005",
    val demoMode: Boolean = false,
    val syncSource: String = "solo", // "solo", "parallel", "a", "b", "max"
    val startWithAb: Boolean = false,
    val customMapping: Boolean = false,
    val standardPattern: Int = 1,
    val strengthPercent: Int = 35,
    val midThreshold: Int = 34,
    val highThreshold: Int = 67,
    val lowPattern: Int = 1,
    val midPattern: Int = 4,
    val highPattern: Int = 9,
    val prefixMode: String = "classic", // "classic", "alt_7d", "custom"
    val customPrefixHex: String = LoveSpouseAdvertiser.PREFIX_CLASSIC_HEX,
    val companyIdHex: String = LoveSpouseAdvertiser.DEFAULT_COMPANY_ID_HEX
)

@SuppressLint("MissingPermission")
class LoveSpouseAdvertiser(
    private val context: Context,
    private val onLog: (String) -> Unit
) {
    companion object {
        val DEFAULT_MODELS = listOf("YCHT005", "AATD688", "AAGS080")
        const val PREFIX_CLASSIC_HEX = "6D B6 43 CE 97 FE 42 7C"
        const val PREFIX_ALT_7D_HEX = "6D B6 43 CE 97 FE 42 7D"
        const val DEFAULT_COMPANY_ID_HEX = "FFF0"

        private val PREFIX_CLASSIC = CoreProtocol.fromHex(PREFIX_CLASSIC_HEX)
        private val PREFIX_ALT_7D = CoreProtocol.fromHex(PREFIX_ALT_7D_HEX)
        private val COMMANDS = listOf(
            "e5 15 7d", "e4 9c 6c", "e7 07 5e", "e6 8e 4f", "e1 31 3b",
            "e0 b8 2a", "e3 23 18", "e2 aa 09", "ed 5d f1", "ec d4 e0"
        ).map { CoreProtocol.fromHex(it) }

        fun parseHexBytesOrNull(raw: String): ByteArray? {
            val cleaned = raw
                .replace("0x", "", ignoreCase = true)
                .filterNot { it.isWhitespace() || it == ':' || it == '-' || it == '_' }
                .trim()
            if (cleaned.length < 2 || cleaned.length > 40 || cleaned.length % 2 != 0) return null
            if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
            return runCatching { CoreProtocol.fromHex(cleaned) }.getOrNull()
        }

        fun parseCompanyIdOrNull(raw: String): Int? {
            val cleaned = raw
                .replace("0x", "", ignoreCase = true)
                .filterNot { it.isWhitespace() || it == ':' || it == '-' || it == '_' }
                .trim()
            if (cleaned.isEmpty() || cleaned.length > 4) return null
            return cleaned.toIntOrNull(16)?.takeIf { it in 0x0000..0xFFFF }
        }

        fun resolvePrefixBytes(cfg: LoveSpouseConfig): ByteArray = when (cfg.prefixMode) {
            "alt_7d" -> PREFIX_ALT_7D
            "custom" -> parseHexBytesOrNull(cfg.customPrefixHex) ?: PREFIX_CLASSIC
            else -> PREFIX_CLASSIC
        }

        fun resolveCompanyId(cfg: LoveSpouseConfig): Int =
            parseCompanyIdOrNull(cfg.companyIdHex) ?: BleConstants.LOVE_SPOUSE_MANUFACTURER_ID

        fun payloadFor(command: Int, cfg: LoveSpouseConfig = LoveSpouseConfig()): ByteArray =
            resolvePrefixBytes(cfg) + COMMANDS[command.coerceIn(0, 9)]

        fun formatHexPreview(command: Int, cfg: LoveSpouseConfig): String {
            val cid = resolveCompanyId(cfg)
            val payload = payloadFor(command, cfg)
            return "ID 0x%04X • %s".format(cid, CoreProtocol.toHex(payload))
        }

        fun describeAdvError(code: Int): String = when (code) {
            AdvertisingSetCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "ข้อมูลแพ็กเก็ตเกินขนาด Legacy BLE (1)"
            AdvertisingSetCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "ช่อง BLE Advertiser เต็ม (2)"
            AdvertisingSetCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "กำลังส่งสัญญาณอยู่แล้ว (3)"
            AdvertisingSetCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "ระบบ Bluetooth ขัดข้องภายใน (4)"
            AdvertisingSetCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "เครื่องไม่รองรับโหมดส่งนี้ (5)"
            else -> "รหัสข้อผิดพลาด ($code)"
        }
    }

    private val prefs = context.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _customModels = MutableStateFlow<List<String>>(loadCustomModels())
    val customModels: StateFlow<List<String>> = _customModels.asStateFlow()

    private val _allModels = MutableStateFlow<List<String>>(DEFAULT_MODELS + _customModels.value)
    val allModels: StateFlow<List<String>> = _allModels.asStateFlow()

    private val _verifiedModels = MutableStateFlow<Set<String>>(loadVerifiedModels())
    val verifiedModels: StateFlow<Set<String>> = _verifiedModels.asStateFlow()

    private val _lastCommand = MutableStateFlow("STOP")
    val lastCommand: StateFlow<String> = _lastCommand.asStateFlow()

    private val _lastPacketHex = MutableStateFlow(formatHexPreview(0, LoveSpouseConfig()))
    val lastPacketHex: StateFlow<String> = _lastPacketHex.asStateFlow()

    private val _transmitterStatus = MutableStateFlow("พร้อมส่ง (Legacy AdvSet • Android 8–15)")
    val transmitterStatus: StateFlow<String> = _transmitterStatus.asStateFlow()

    // Modern AdvertisingSet state (accessed exclusively on mainHandler)
    private var activeSet: AdvertisingSet? = null
    private var activeSetCallback: AdvertisingSetCallback? = null
    private var isStartingSet: Boolean = false
    private var pendingData: AdvertiseData? = null
    private var pendingCmdLabel: String = "STOP"

    // Automatic Legacy AdvertiseCallback fallback for OEMs that reject AdvertisingSet
    private var useLegacyFallback: Boolean = false
    private var legacyCallback: AdvertiseCallback? = null
    private var legacyRestartRunnable: Runnable? = null

    // Timed STOP release runnable (keeps STOP broadcasting ~750 ms so toy catches it, then frees radio)
    private var stopReleaseRunnable: Runnable? = null

    @Volatile
    private var lastSentSignature: String = ""

    private fun loadCustomModels(): List<String> {
        val raw = prefs.getString("love_custom_models", "") ?: ""
        return raw.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() && it !in DEFAULT_MODELS }.distinct()
    }

    private fun loadVerifiedModels(): Set<String> {
        val raw = prefs.getString("love_verified_models", "") ?: ""
        return raw.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
    }

    fun addCustomModel(rawCode: String): String? {
        val code = rawCode.trim().uppercase().replace(",", "")
        if (code.isEmpty()) return null
        if (code !in DEFAULT_MODELS && code !in _customModels.value) {
            val next = _customModels.value + code
            _customModels.value = next
            _allModels.value = DEFAULT_MODELS + next
            prefs.edit().putString("love_custom_models", next.joinToString(",")).apply()
            onLog("Love Spouse: เพิ่มรหัสรุ่น $code แล้ว")
        }
        return code
    }

    fun removeCustomModel(code: String) {
        if (code in DEFAULT_MODELS) return
        val next = _customModels.value.filterNot { it == code }
        _customModels.value = next
        _allModels.value = DEFAULT_MODELS + next
        prefs.edit().putString("love_custom_models", next.joinToString(",")).apply()
        onLog("Love Spouse: ลบรหัสรุ่น $code แล้ว")
    }

    fun isVerified(modelCode: String, demoMode: Boolean): Boolean =
        demoMode || modelCode in _verifiedModels.value

    fun markVerified(modelCode: String) {
        val next = _verifiedModels.value + modelCode
        _verifiedModels.value = next
        prefs.edit().putString("love_verified_models", next.joinToString(",")).apply()
        onLog("Love Spouse ($modelCode): ยืนยันผูกโปรไฟล์เรียบร้อย")
    }

    fun mapPercentToPattern(percent: Int, cfg: LoveSpouseConfig): Int {
        if (percent <= 0) return 0
        if (!cfg.customMapping) return cfg.standardPattern.coerceIn(1, 9)
        return when {
            percent >= cfg.highThreshold -> cfg.highPattern.coerceIn(1, 9)
            percent >= cfg.midThreshold -> cfg.midPattern.coerceIn(1, 9)
            else -> cfg.lowPattern.coerceIn(1, 9)
        }
    }

    private fun hasAdvertisePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_ADVERTISE
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun sendPattern(pattern: Int, cfg: LoveSpouseConfig) {
        val cmd = pattern.coerceIn(0, 9)
        val companyId = resolveCompanyId(cfg)
        val payload = payloadFor(cmd, cfg)
        val payloadCompact = CoreProtocol.toCompactHex(payload)
        val signature = "$cmd|$companyId|$payloadCompact"
        val cmdLabel = if (cmd == 0) "STOP" else "รูปแบบ $cmd"
        val packetHex = "ID 0x%04X • %s".format(companyId, CoreProtocol.toHex(payload))

        if (cmd != 0 && signature == lastSentSignature && (activeSet != null || isStartingSet || legacyCallback != null)) {
            return
        }
        lastSentSignature = signature
        _lastCommand.value = cmdLabel
        _lastPacketHex.value = packetHex

        if (cfg.demoMode) {
            _transmitterStatus.value = "จำลองสำเร็จ (Demo) • $cmdLabel"
            return
        }
        if (!hasAdvertisePermission()) {
            _transmitterStatus.value = "ไม่มีสิทธิ์ BLUETOOTH_ADVERTISE (เปิดในตั้งค่าแอป)"
            onLog("Love Spouse: ขาดสิทธิ์ BLUETOOTH_ADVERTISE")
            return
        }
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            _transmitterStatus.value = "Bluetooth ปิดอยู่ กรุณาเปิด Bluetooth ก่อน"
            return
        }
        val advertiser = bt.bluetoothLeAdvertiser
        if (advertiser == null) {
            _transmitterStatus.value = "มือถือเครื่องนี้ไม่รองรับ BLE Advertiser"
            onLog("Love Spouse: bluetoothLeAdvertiser เป็น null (ไม่รองรับโหมดส่ง)")
            return
        }

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addManufacturerData(companyId, payload)
            .build()

        mainHandler.post {
            stopReleaseRunnable?.let { mainHandler.removeCallbacks(it) }
            stopReleaseRunnable = null
            pendingCmdLabel = cmdLabel

            if (useLegacyFallback) {
                sendViaLegacyFallback(advertiser, data, cmdLabel)
            } else {
                sendViaAdvertisingSet(advertiser, data, cmdLabel)
            }
        }
    }

    fun sendPattern(pattern: Int, demoMode: Boolean) {
        sendPattern(pattern, LoveSpouseConfig(demoMode = demoMode))
    }

    fun sendStop(cfg: LoveSpouseConfig) {
        lastSentSignature = ""
        sendPattern(0, cfg)
        if (!cfg.demoMode) {
            mainHandler.post {
                stopReleaseRunnable?.let { mainHandler.removeCallbacks(it) }
                val releaseTask = Runnable {
                    stopAdvertisingOnMain()
                    _transmitterStatus.value = "หยุดส่งแล้ว (STOP) • พร้อมใช้งาน"
                }
                stopReleaseRunnable = releaseTask
                // Keep STOP packet broadcasting for 750ms so hardware reliably captures multiple frames
                mainHandler.postDelayed(releaseTask, 750L)
            }
        }
    }

    fun sendStop(demoMode: Boolean) {
        sendStop(LoveSpouseConfig(demoMode = demoMode))
    }

    private fun sendViaAdvertisingSet(
        advertiser: BluetoothLeAdvertiser,
        data: AdvertiseData,
        cmdLabel: String
    ) {
        val currentSet = activeSet
        if (currentSet != null) {
            // In-place atomic update — zero stop/start collision!
            runCatching {
                currentSet.setAdvertisingData(data)
            }.onFailure { err ->
                onLog("Love Spouse: อัปเดตข้อมูลสดไม่สำเร็จ (${err.message}) — รีเซ็ตช่องส่ง")
                stopAdvertisingOnMain()
                startNewAdvertisingSet(advertiser, data, cmdLabel)
            }
            return
        }

        if (isStartingSet) {
            // Queue latest payload so it flushes immediately once onAdvertisingSetStarted fires
            pendingData = data
            return
        }

        startNewAdvertisingSet(advertiser, data, cmdLabel)
    }

    private fun startNewAdvertisingSet(
        advertiser: BluetoothLeAdvertiser,
        data: AdvertiseData,
        cmdLabel: String
    ) {
        val params = runCatching {
            AdvertisingSetParameters.Builder()
                .setLegacyMode(true)
                .setConnectable(true)
                .setScannable(true)
                .setInterval(AdvertisingSetParameters.INTERVAL_MIN)
                .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH)
                .build()
        }.getOrElse { err ->
            onLog("Love Spouse: สร้าง AdvertisingSetParameters ไม่ได้ (${err.message}) — สลับไปโหมดสำรอง")
            useLegacyFallback = true
            sendViaLegacyFallback(advertiser, data, cmdLabel)
            return
        }

        isStartingSet = true
        pendingData = null

        val cb = object : AdvertisingSetCallback() {
            override fun onAdvertisingSetStarted(advertisingSet: AdvertisingSet?, txPower: Int, status: Int) {
                mainHandler.post {
                    if (activeSetCallback !== this) {
                        // Stale callback from an already-stopped session
                        runCatching { advertiser.stopAdvertisingSet(this) }
                        return@post
                    }
                    isStartingSet = false
                    if (status == ADVERTISE_SUCCESS && advertisingSet != null) {
                        activeSet = advertisingSet
                        _transmitterStatus.value = "OK (Legacy AdvSet • ${txPower}dBm) • $pendingCmdLabel"
                        val queued = pendingData
                        pendingData = null
                        if (queued != null) {
                            runCatching { advertisingSet.setAdvertisingData(queued) }
                        }
                    } else {
                        val reason = describeAdvError(status)
                        activeSet = null
                        activeSetCallback = null
                        pendingData = null
                        onLog("Love Spouse: AdvSet ล้มเหลว [$reason] — สลับไปโหมดสำรอง Legacy Connectable")
                        useLegacyFallback = true
                        sendViaLegacyFallback(advertiser, data, pendingCmdLabel)
                    }
                }
            }

            override fun onAdvertisingDataSet(advertisingSet: AdvertisingSet?, status: Int) {
                mainHandler.post {
                    if (activeSetCallback !== this) return@post
                    if (status == ADVERTISE_SUCCESS) {
                        _transmitterStatus.value = "OK (Legacy AdvSet) • $pendingCmdLabel"
                    } else {
                        val reason = describeAdvError(status)
                        _transmitterStatus.value = "AdvSet Update Error: $reason"
                        onLog("Love Spouse: อัปเดตแพ็กเก็ต AdvSet ล้มเหลว [$reason]")
                    }
                }
            }

            override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) {
                mainHandler.post {
                    if (activeSetCallback === this) {
                        activeSet = null
                        activeSetCallback = null
                        isStartingSet = false
                    }
                }
            }
        }

        activeSetCallback = cb
        runCatching {
            advertiser.startAdvertisingSet(params, data, null, null, null, cb)
        }.onFailure { err ->
            isStartingSet = false
            activeSet = null
            activeSetCallback = null
            if (err is SecurityException) {
                _transmitterStatus.value = "ถูกปฏิเสธสิทธิ์ BLUETOOTH_ADVERTISE"
                onLog("Love Spouse: ถูกปฏิเสธสิทธิ์ BLUETOOTH_ADVERTISE (${err.message})")
            } else {
                onLog("Love Spouse: startAdvertisingSet ไม่รองรับ (${err.message}) — สลับไปโหมดสำรอง")
                useLegacyFallback = true
                sendViaLegacyFallback(advertiser, data, cmdLabel)
            }
        }
    }

    private fun sendViaLegacyFallback(
        advertiser: BluetoothLeAdvertiser,
        data: AdvertiseData,
        cmdLabel: String
    ) {
        legacyRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        legacyRestartRunnable = null

        val hadLegacy = legacyCallback != null
        legacyCallback?.let { prev ->
            runCatching { advertiser.stopAdvertising(prev) }
        }
        legacyCallback = null

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()

        val startTask = Runnable {
            val cb = object : AdvertiseCallback() {
                override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                    mainHandler.post {
                        if (legacyCallback !== this) return@post
                        _transmitterStatus.value = "OK (Legacy Connectable) • $cmdLabel"
                    }
                }

                override fun onStartFailure(errorCode: Int) {
                    mainHandler.post {
                        if (legacyCallback !== this) return@post
                        legacyCallback = null
                        val reason = describeAdvError(errorCode)
                        _transmitterStatus.value = "BLE Broadcast Error: $reason"
                        onLog("Love Spouse (Fallback): ส่ง BLE ล้มเหลว [$reason]")
                    }
                }
            }
            legacyCallback = cb
            runCatching {
                advertiser.startAdvertising(settings, data, cb)
            }.onFailure { err ->
                legacyCallback = null
                _transmitterStatus.value = "ไม่มีสิทธิ์ BLUETOOTH_ADVERTISE (${err.message})"
                onLog("Love Spouse (Fallback): ส่งไม่สำเร็จ (${err.message})")
            }
        }

        if (hadLegacy) {
            // Brief 60ms settle gap prevents Error (3) ALREADY_STARTED on Android 12-15 OEM stacks
            legacyRestartRunnable = startTask
            mainHandler.postDelayed(startTask, 60L)
        } else {
            startTask.run()
        }
    }

    fun stopAdvertisingInternal() {
        lastSentSignature = ""
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stopAdvertisingOnMain()
        } else {
            mainHandler.post { stopAdvertisingOnMain() }
        }
    }

    private fun stopAdvertisingOnMain() {
        stopReleaseRunnable?.let { mainHandler.removeCallbacks(it) }
        stopReleaseRunnable = null
        legacyRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        legacyRestartRunnable = null

        val adv = adapter?.bluetoothLeAdvertiser
        activeSetCallback?.let { cb ->
            runCatching { adv?.stopAdvertisingSet(cb) }
        }
        activeSet = null
        activeSetCallback = null
        isStartingSet = false
        pendingData = null

        legacyCallback?.let { cb ->
            runCatching { adv?.stopAdvertising(cb) }
        }
        legacyCallback = null
    }
}
