package com.dglab.android

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dglab.android.ble.*
import com.dglab.android.core.*
import com.dglab.android.service.FloatingControlBridge
import com.dglab.android.service.FloatingControllerService
import com.dglab.android.service.FloatingUiSnapshot
import com.dglab.android.service.PlaybackForegroundService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.min
import kotlin.math.roundToInt

enum class PlayMode(val labelTh: String, val labelEn: String, val pcIndex: Int) {
    MANUAL("คลื่นพื้นฐาน", "Basic Wave", 0),
    SEQUENCE("ลำดับ", "Sequence", 1),
    FUNSCRIPT("Funscript", "Funscript", 2),
    AUDIO_FILE("โหมดเสียง", "Audio Mode", 13);

    val label: String get() = labelTh
    fun title(isEn: Boolean): String = if (isEn) labelEn else labelTh
}

data class LiveWavePoint(
    val ampA: Float = 0f,
    val ampB: Float = 0f,
    val hzA: Int = 0,
    val hzB: Int = 0,
    val levelA: Float = 0f,
    val levelB: Float = 0f,
    val heatA: Float = 0f,
    val heatB: Float = 0f
)

data class PlaybackUiState(
    val darkMode: Boolean = true,
    val isEnglish: Boolean = false,
    val playing: Boolean = false,
    val paused: Boolean = false,
    val mode: PlayMode = PlayMode.MANUAL,
    val graphViewMode: Int = 0, // 0 = คลื่นสด, 1 = ระดับ & ความร้อน
    val limitA: Int = 50,
    val limitB: Int = 50,
    val targetA: Int = 20,
    val targetB: Int = 0,
    val enabledA: Boolean = true,
    val enabledB: Boolean = true,
    val mutedA: Boolean = false,
    val mutedB: Boolean = false,
    val waveIndexA: Int = 6,
    val waveIndexB: Int = 6,
    val manualRangeA: RangeProfile = RangeProfile(enabled = false, low = 15, high = 40, stepMs = 1500, mode = "triangle"),
    val manualRangeB: RangeProfile = RangeProfile(enabled = false, low = 15, high = 40, stepMs = 1500, mode = "triangle"),
    val durationMinutes: Int = 20,
    val rampMs: Int = 150,
    val freqBalA: Int = 0,
    val freqBalB: Int = 0,
    val pwBalA: Int = 0,
    val pwBalB: Int = 0,
    val funscriptName: String = "ยังไม่ได้เลือกไฟล์ Funscript",
    val funscriptAxesInfo: String = "—",
    val funscriptMapping: ScriptMapping = ScriptMapping(),
    val funscriptPhoneAudioSync: Boolean = false,
    val funscriptSilenceThreshold: Int = 8,
    val funscriptWaitingAudio: Boolean = false,
    val sequenceLabel: String = "สร้างเองในแอป หรือกดเลือกลำดับ .JSON",
    val audioSourceMode: String = "file", // "file" or "phone"
    val audioFileName: String = "ยังไม่ได้เลือกไฟล์เสียง",
    val audioFileInfo: String = "รองรับ WAV, MP3, FLAC, OGG, M4A",
    val audioLoading: Boolean = false,
    val audioMonitor: Boolean = true,
    val audioConfigA: AudioChannelConfig = AudioChannelConfig(),
    val audioConfigB: AudioChannelConfig = AudioChannelConfig(),
    val showAllBle: Boolean = false,
    val elapsedSec: Double = 0.0,
    val remainingSec: Double = 1200.0,
    val commandA: Int = 0,
    val commandB: Int = 0,
    val currentHzA: Int = 0,
    val currentHzB: Int = 0,
    val liveWaveHistory: List<LiveWavePoint> = List(60) { LiveWavePoint() },
    val civetHistory: List<Double> = emptyList(),
    val civetPhase: String = "กำลังเล่น",
    val heatA: Int = 0,
    val heatB: Int = 0,
    val warmA: Int = 100,
    val autoSavedReady: Boolean = true,
    val toastMessage: String? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    private val prefs = ctx.getSharedPreferences("dglab_prefs", Context.MODE_PRIVATE)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _logs = MutableStateFlow<List<String>>(listOf("โปรแกรมพร้อมใช้งาน"))
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _bleLogs = MutableStateFlow<List<String>>(emptyList())
    val bleLogs: StateFlow<List<String>> = _bleLogs.asStateFlow()

    private val _waves = MutableStateFlow<List<Wave>>(AndroidWave.defaultPresets())
    val waves: StateFlow<List<Wave>> = _waves.asStateFlow()

    private val _sequenceA = MutableStateFlow<List<SequenceSegment>>(emptyList())
    val sequenceA: StateFlow<List<SequenceSegment>> = _sequenceA.asStateFlow()

    private val _sequenceB = MutableStateFlow<List<SequenceSegment>>(emptyList())
    val sequenceB: StateFlow<List<SequenceSegment>> = _sequenceB.asStateFlow()

    private val _abSettingsA = MutableStateFlow(ChannelSettings.androidDefault(0).copy(warmup = false, cooldown = false))
    val abSettingsA: StateFlow<ChannelSettings> = _abSettingsA.asStateFlow()

    private val _abSettingsB = MutableStateFlow(ChannelSettings.androidDefault(1).copy(warmup = false, cooldown = false))
    val abSettingsB: StateFlow<ChannelSettings> = _abSettingsB.asStateFlow()

    private val _civetConfig = MutableStateFlow(CivetConfig())
    val civetConfig: StateFlow<CivetConfig> = _civetConfig.asStateFlow()

    private val _loveConfig = MutableStateFlow(LoveSpouseConfig())
    val loveConfig: StateFlow<LoveSpouseConfig> = _loveConfig.asStateFlow()

    private val _opossumConfig = MutableStateFlow(OpossumConfig())
    val opossumConfig: StateFlow<OpossumConfig> = _opossumConfig.asStateFlow()

    private val _pawRule = MutableStateFlow(PawPrintRule())
    val pawRule: StateFlow<PawPrintRule> = _pawRule.asStateFlow()

    private val _offlineRules = MutableStateFlow<List<OfflineRule>>(
        listOf(
            OfflineRule(
                id = 1L,
                name = "ปุ่ม HOME หยุดทุกอุปกรณ์",
                event = "Opossum HOME",
                action = "STOP",
                channel = "A+B",
                priority = 100,
                enabled = true
            )
        )
    )
    val offlineRules: StateFlow<List<OfflineRule>> = _offlineRules.asStateFlow()

    private val _ui = MutableStateFlow(
        PlaybackUiState(
            darkMode = prefs.getBoolean("dark_mode", true),
            isEnglish = prefs.getBoolean("lang_en", false)
        )
    )
    val ui: StateFlow<PlaybackUiState> = _ui.asStateFlow()

    val phoneAudio = PhoneAudioSyncManager(ctx, ::appendLog)
    val floatingRunning: StateFlow<Boolean> = FloatingControlBridge.running

    private val rulesEngine = OfflineRulesEngine()
    private val civetRules = CivetRulesEngine(_civetConfig.value)
    private var funscriptActions: Map<String, List<Pair<Double, Double>>>? = null
    private var audioTrack: AudioEnvelopeTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var playJob: Job? = null
    private var testWaveJob: Job? = null
    private var autoSaveJob: Job? = null
    private var pausedElapsedSec: Double = 0.0
    private var rampCurrentA: Double = 0.0
    private var rampCurrentB: Double = 0.0

    private val waveHistoryDeque = ArrayDeque<LiveWavePoint>(64).apply {
        repeat(60) { addLast(LiveWavePoint()) }
    }
    private val civetHistoryDeque = ArrayDeque<Double>(80)

    val coyote = CoyoteBleManager(
        context = ctx,
        onLog = ::appendLog,
        onBlePacket = ::appendBleLog,
        onWheelZeroStop = { ch ->
            appendLog("COYOTE: ล้อหมุนช่อง ${if (ch == 0) "A" else "B"} ลดเป็น 0")
            fireOfflineEvent(if (ch == 0) "COYOTE หยุด A" else "COYOTE หยุด B")
        },
        onLinkLost = { stopAll("Bluetooth หลุด") }
    )

    val civet = CivetBleManager(
        context = ctx,
        onLog = ::appendLog,
        onPressure = { kpa ->
            pushCivetPressure(kpa)
            fireOfflineEvent("Civet ↑", kpa)
            fireOfflineEvent("Civet ↓", kpa)
        }
    )

    val loveSpouse = LoveSpouseAdvertiser(ctx, ::appendLog)

    val opossum = OpossumBleManager(
        context = ctx,
        onLog = ::appendLog,
        onButtonsChanged = { btns ->
            if ("A" in btns) fireOfflineEvent("Opossum A")
            if ("B" in btns) fireOfflineEvent("Opossum B")
            if ("HOME" in btns) fireOfflineEvent("Opossum HOME")
        },
        onHomeEmergencyStop = { stopAll("ปุ่ม HOME บน Opossum") }
    )

    val pawPrint = PawPrintBleManager(
        context = ctx,
        onLog = ::appendLog,
        onTriggerEvent = { ev, active ->
            fireOfflineEvent(if (active) "PawPrint กด" else "PawPrint ปล่อย")
            val r = _pawRule.value
            if (r.armed && r.stopAll && active && (r.eventId == 0 || r.eventId == ev)) {
                stopAll("กติกา PawPrint เหตุการณ์ #$ev")
            }
        },
        onLinkLostWhileArmed = { stopAll("PawPrint หลุดขณะเปิดกติกา") }
    )

    init {
        restorePersistedState()

        PlaybackForegroundService.onEmergencyStopRequested = {
            viewModelScope.launch { stopAll("ปุ่มหยุดฉุกเฉินบนแถบแจ้งเตือน") }
        }

        FloatingControlBridge.onDeltaA = { delta ->
            viewModelScope.launch { setTargetA(_ui.value.targetA + delta) }
        }
        FloatingControlBridge.onDeltaB = { delta ->
            viewModelScope.launch { setTargetB(_ui.value.targetB + delta) }
        }
        FloatingControlBridge.onTogglePlayPause = {
            viewModelScope.launch { togglePlayPause() }
        }
        FloatingControlBridge.onToggleMuteBoth = {
            viewModelScope.launch { toggleMuteBoth() }
        }
        FloatingControlBridge.onEmergencyStop = {
            viewModelScope.launch { stopAll("ปุ่มหยุดฉุกเฉินบนหน้าต่างลอย") }
        }

        publishFloatingState()
    }

    private fun restorePersistedState() {
        val loaded = AppStateStore.load(ctx, _waves.value) ?: return
        loaded.waves?.let { if (it.isNotEmpty()) _waves.value = it }
        loaded.sequenceA?.let { _sequenceA.value = it }
        loaded.sequenceB?.let { _sequenceB.value = it }
        loaded.abSettingsA?.let { _abSettingsA.value = it }
        loaded.abSettingsB?.let { _abSettingsB.value = it }
        loaded.civetConfig?.let {
            _civetConfig.value = it
            civetRules.config = it
        }
        loaded.loveConfig?.let { _loveConfig.value = it }
        loaded.opossumConfig?.let {
            _opossumConfig.value = it
            opossum.homeStopsAll = it.homeStopsAll
        }
        loaded.pawRule?.let {
            _pawRule.value = it
            pawPrint.rule = it
        }
        loaded.offlineRules?.let { _offlineRules.value = it }

        val maxWaveIdx = _waves.value.lastIndex.coerceAtLeast(0)
        _ui.update { st ->
            val mode = loaded.modeName?.let { mn -> PlayMode.entries.firstOrNull { it.name == mn } } ?: st.mode
            val limA = (loaded.limitA ?: st.limitA).coerceIn(0, 200)
            val limB = (loaded.limitB ?: st.limitB).coerceIn(0, 200)
            val dur = (loaded.durationMinutes ?: st.durationMinutes).coerceIn(1, 60)
            st.copy(
                mode = mode,
                limitA = limA,
                limitB = limB,
                targetA = (loaded.targetA ?: st.targetA).coerceIn(0, limA),
                targetB = (loaded.targetB ?: st.targetB).coerceIn(0, limB),
                enabledA = loaded.enabledA ?: st.enabledA,
                enabledB = loaded.enabledB ?: st.enabledB,
                waveIndexA = (loaded.waveIndexA ?: st.waveIndexA).coerceIn(0, maxWaveIdx),
                waveIndexB = (loaded.waveIndexB ?: st.waveIndexB).coerceIn(0, maxWaveIdx),
                manualRangeA = loaded.manualRangeA ?: st.manualRangeA,
                manualRangeB = loaded.manualRangeB ?: st.manualRangeB,
                durationMinutes = dur,
                remainingSec = dur * 60.0,
                rampMs = (loaded.rampMs ?: st.rampMs).coerceIn(10, 5000),
                freqBalA = (loaded.freqBalA ?: st.freqBalA).coerceIn(0, 255),
                freqBalB = (loaded.freqBalB ?: st.freqBalB).coerceIn(0, 255),
                pwBalA = (loaded.pwBalA ?: st.pwBalA).coerceIn(0, 255),
                pwBalB = (loaded.pwBalB ?: st.pwBalB).coerceIn(0, 255),
                funscriptMapping = loaded.funscriptMapping ?: st.funscriptMapping,
                funscriptPhoneAudioSync = loaded.funscriptPhoneAudioSync ?: st.funscriptPhoneAudioSync,
                funscriptSilenceThreshold = (loaded.funscriptSilenceThreshold ?: st.funscriptSilenceThreshold).coerceIn(1, 50),
                audioSourceMode = loaded.audioSourceMode ?: st.audioSourceMode,
                audioMonitor = loaded.audioMonitor ?: st.audioMonitor,
                audioConfigA = loaded.audioConfigA ?: st.audioConfigA,
                audioConfigB = loaded.audioConfigB ?: st.audioConfigB,
                showAllBle = loaded.showAllBle ?: st.showAllBle
            )
        }
        if (_sequenceA.value.isNotEmpty() || _sequenceB.value.isNotEmpty()) {
            refreshSequenceLabel("โหลดจากบันทึกอัตโนมัติ")
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300)
            val st = _ui.value
            AppStateStore.save(
                ctx,
                PersistedAppState(
                    waves = _waves.value,
                    sequenceA = _sequenceA.value,
                    sequenceB = _sequenceB.value,
                    abSettingsA = _abSettingsA.value,
                    abSettingsB = _abSettingsB.value,
                    civetConfig = _civetConfig.value,
                    loveConfig = _loveConfig.value,
                    opossumConfig = _opossumConfig.value,
                    pawRule = _pawRule.value,
                    offlineRules = _offlineRules.value,
                    modeName = st.mode.name,
                    limitA = st.limitA,
                    limitB = st.limitB,
                    targetA = st.targetA,
                    targetB = st.targetB,
                    enabledA = st.enabledA,
                    enabledB = st.enabledB,
                    waveIndexA = st.waveIndexA,
                    waveIndexB = st.waveIndexB,
                    manualRangeA = st.manualRangeA,
                    manualRangeB = st.manualRangeB,
                    durationMinutes = st.durationMinutes,
                    rampMs = st.rampMs,
                    freqBalA = st.freqBalA,
                    freqBalB = st.freqBalB,
                    pwBalA = st.pwBalA,
                    pwBalB = st.pwBalB,
                    funscriptMapping = st.funscriptMapping,
                    funscriptPhoneAudioSync = st.funscriptPhoneAudioSync,
                    funscriptSilenceThreshold = st.funscriptSilenceThreshold,
                    audioSourceMode = st.audioSourceMode,
                    audioMonitor = st.audioMonitor,
                    audioConfigA = st.audioConfigA,
                    audioConfigB = st.audioConfigB,
                    showAllBle = st.showAllBle
                )
            )
        }
    }

    private fun publishFloatingState() {
        val st = _ui.value
        val badge = when {
            st.playing && phoneAudio.isCapturing.value -> if (st.isEnglish) "Phone Sync" else "ซิงก์เสียงมือถือ"
            st.playing -> formatMMSS(st.elapsedSec)
            st.paused -> if (st.isEnglish) "Paused" else "หยุดชั่วคราว"
            else -> if (st.isEnglish) "Ready" else "พร้อม"
        }
        FloatingControlBridge.publish(
            FloatingUiSnapshot(
                playing = st.playing,
                paused = st.paused,
                targetA = st.targetA,
                targetB = st.targetB,
                limitA = st.limitA,
                limitB = st.limitB,
                mutedBoth = st.mutedA && st.mutedB,
                statusBadge = badge,
                isEnglish = st.isEnglish
            )
        )
    }

    fun startPhoneAudioWithProjection(resultCode: Int, data: Intent) {
        PlaybackForegroundService.startForMediaProjection(ctx, "กำลังซิงก์เสียงจากมือถือ") {
            val ok = phoneAudio.startWithProjection(resultCode, data)
            if (ok) {
                notifyUser("ซิงก์เสียงจากมือถือ: เริ่มดักจับเสียงระบบแล้ว")
                publishFloatingState()
            } else {
                notifyUser("เริ่มซิงก์เสียงจากมือถือไม่สำเร็จ")
            }
        }
    }

    fun stopPhoneAudioSync() {
        phoneAudio.stop()
        if (!_ui.value.playing && !_ui.value.paused) {
            PlaybackForegroundService.stop(ctx)
        }
        publishFloatingState()
    }

    private fun pushCivetPressure(kpa: Double) {
        val snap = synchronized(civetHistoryDeque) {
            if (civetHistoryDeque.size >= 60) civetHistoryDeque.removeFirst()
            civetHistoryDeque.addLast(kpa)
            civetHistoryDeque.toList()
        }
        _ui.update { it.copy(civetHistory = snap) }
    }

    fun toggleDarkMode() {
        val next = !_ui.value.darkMode
        prefs.edit().putBoolean("dark_mode", next).apply()
        _ui.update { it.copy(darkMode = next) }
    }

    fun toggleLanguage() {
        val next = !_ui.value.isEnglish
        prefs.edit().putBoolean("lang_en", next).apply()
        _ui.update { it.copy(isEnglish = next) }
        publishFloatingState()
    }

    fun setGraphViewMode(m: Int) = _ui.update { it.copy(graphViewMode = m.coerceIn(0, 1)) }

    fun clearToast() = _ui.update { it.copy(toastMessage = null) }
    private fun notifyUser(msg: String) {
        appendLog(msg)
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun appendLog(msg: String) {
        val line = "[${timeFmt.format(Date())}] $msg"
        _logs.update { (it + line).takeLast(200) }
    }

    private fun appendBleLog(msg: String) {
        val line = "[${timeFmt.format(Date())}] $msg"
        _bleLogs.update { (it + line).takeLast(250) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
        _bleLogs.value = emptyList()
    }

    private fun resolveDisplayName(uri: Uri, fallback: String): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast("/")?.ifBlank { fallback } ?: fallback
    }

    private fun ensureWaveInLibrary(wave: Wave): Int {
        val current = _waves.value
        val existingIdx = current.indexOfFirst { it.name == wave.name && it.frames.size == wave.frames.size }
        if (existingIdx >= 0) return existingIdx
        _waves.value = current + wave
        scheduleAutoSave()
        return _waves.value.lastIndex
    }

    fun setShowAllBle(show: Boolean) {
        _ui.update { it.copy(showAllBle = show) }
        scheduleAutoSave()
    }

    fun setMode(m: PlayMode) {
        _ui.update { it.copy(mode = m) }
        scheduleAutoSave()
        if (_ui.value.playing) {
            rampCurrentA = 0.0
            rampCurrentB = 0.0
            appendLog("สลับโหมดระหว่างเล่น → ${m.label}")
        }
    }

    fun setAudioSourceMode(src: String) {
        _ui.update { it.copy(audioSourceMode = src) }
        scheduleAutoSave()
    }

    fun setFunscriptPhoneAudioSync(enabled: Boolean) {
        _ui.update { it.copy(funscriptPhoneAudioSync = enabled) }
        scheduleAutoSave()
    }

    fun setFunscriptSilenceThreshold(pct: Int) {
        _ui.update { it.copy(funscriptSilenceThreshold = pct.coerceIn(1, 50)) }
        scheduleAutoSave()
    }

    fun setLimitA(v: Int) {
        val lim = v.coerceIn(0, 200)
        _ui.update { it.copy(limitA = lim, targetA = min(it.targetA, lim)) }
        syncBf()
        publishFloatingState()
        scheduleAutoSave()
    }

    fun setLimitB(v: Int) {
        val lim = v.coerceIn(0, 200)
        _ui.update { it.copy(limitB = lim, targetB = min(it.targetB, lim)) }
        syncBf()
        publishFloatingState()
        scheduleAutoSave()
    }

    fun setTargetA(v: Int) {
        _ui.update {
            val lim = if (it.limitA == 0 && v > 0) 50 else it.limitA
            it.copy(limitA = lim, targetA = v.coerceIn(0, lim), enabledA = if (v > 0) true else it.enabledA)
        }
        publishFloatingState()
        scheduleAutoSave()
    }

    fun setTargetB(v: Int) {
        _ui.update {
            val lim = if (it.limitB == 0 && v > 0) 50 else it.limitB
            it.copy(limitB = lim, targetB = v.coerceIn(0, lim), enabledB = if (v > 0) true else it.enabledB)
        }
        publishFloatingState()
        scheduleAutoSave()
    }

    fun toggleEnabledA(e: Boolean) {
        _ui.update {
            val nextLim = if (e && it.limitA == 0) 50 else it.limitA
            it.copy(enabledA = e, limitA = nextLim, targetA = if (e) it.targetA else 0)
        }
        syncBf()
        publishFloatingState()
        scheduleAutoSave()
    }

    fun toggleEnabledB(e: Boolean) {
        _ui.update {
            val nextLim = if (e && it.limitB == 0) 50 else it.limitB
            it.copy(enabledB = e, limitB = nextLim, targetB = if (e) it.targetB else 0)
        }
        syncBf()
        publishFloatingState()
        scheduleAutoSave()
    }

    fun toggleMuteA() {
        _ui.update { it.copy(mutedA = !it.mutedA) }
        publishFloatingState()
    }

    fun toggleMuteB() {
        _ui.update { it.copy(mutedB = !it.mutedB) }
        publishFloatingState()
    }

    fun toggleMuteBoth() {
        _ui.update {
            val bothMuted = it.mutedA && it.mutedB
            it.copy(mutedA = !bothMuted, mutedB = !bothMuted)
        }
        publishFloatingState()
    }

    fun setWaveA(index: Int) {
        _ui.update { it.copy(waveIndexA = index.coerceIn(0, _waves.value.lastIndex)) }
        scheduleAutoSave()
    }

    fun setWaveB(index: Int) {
        _ui.update { it.copy(waveIndexB = index.coerceIn(0, _waves.value.lastIndex)) }
        scheduleAutoSave()
    }

    fun setManualRangeA(r: RangeProfile) {
        _ui.update { it.copy(manualRangeA = r) }
        scheduleAutoSave()
    }

    fun setManualRangeB(r: RangeProfile) {
        _ui.update { it.copy(manualRangeB = r) }
        scheduleAutoSave()
    }

    fun setDurationMinutes(minVal: Int) {
        _ui.update {
            val m = minVal.coerceIn(1, 60)
            it.copy(durationMinutes = m, remainingSec = if (it.playing || it.paused) it.remainingSec else m * 60.0)
        }
        scheduleAutoSave()
    }

    fun setRampMs(ms: Int) {
        _ui.update { it.copy(rampMs = ms.coerceIn(10, 5000)) }
        scheduleAutoSave()
    }

    fun updateBalance(fa: Int, fb: Int, pa: Int, pb: Int) {
        _ui.update {
            it.copy(
                freqBalA = fa.coerceIn(0, 255),
                freqBalB = fb.coerceIn(0, 255),
                pwBalA = pa.coerceIn(0, 255),
                pwBalB = pb.coerceIn(0, 255)
            )
        }
        syncBf()
        scheduleAutoSave()
    }

    private fun syncBf() {
        val s = _ui.value
        if (coyote.isReady) coyote.sendBf(s.limitA, s.limitB, s.freqBalA, s.freqBalB, s.pwBalA, s.pwBalB)
    }

    fun updateFunscriptMapping(m: ScriptMapping) {
        _ui.update { it.copy(funscriptMapping = m) }
        scheduleAutoSave()
    }

    fun setAudioMonitor(on: Boolean) {
        _ui.update { it.copy(audioMonitor = on) }
        scheduleAutoSave()
    }

    fun updateAudioConfigA(c: AudioChannelConfig) {
        _ui.update { it.copy(audioConfigA = c) }
        scheduleAutoSave()
    }

    fun updateAudioConfigB(c: AudioChannelConfig) {
        _ui.update { it.copy(audioConfigB = c) }
        scheduleAutoSave()
    }

    fun updateAbSettings(ch: Int, s: ChannelSettings) {
        if (ch == 0) _abSettingsA.value = s else _abSettingsB.value = s
        scheduleAutoSave()
    }

    fun resetAbDefaults() {
        _abSettingsA.value = ChannelSettings.androidDefault(0)
        _abSettingsB.value = ChannelSettings.androidDefault(1)
        scheduleAutoSave()
        notifyUser("ตั้งค่า A/B: คืนค่าเริ่มต้น Android แล้ว")
    }

    fun updateCivetConfig(c: CivetConfig) {
        _civetConfig.value = c
        civetRules.config = c
        if (c.source == "sim") {
            pushCivetPressure(c.simulatedKpa)
        }
        scheduleAutoSave()
    }

    fun updateLoveConfig(c: LoveSpouseConfig) {
        _loveConfig.value = c
        scheduleAutoSave()
    }

    fun addLoveCustomModel(rawCode: String) {
        val added = loveSpouse.addCustomModel(rawCode)
        if (added != null) {
            _loveConfig.update { it.copy(modelCode = added) }
            scheduleAutoSave()
            notifyUser("Love Spouse: เพิ่มและเลือกรหัสรุ่น $added แล้ว")
        }
    }

    fun removeLoveCustomModel(code: String) {
        loveSpouse.removeCustomModel(code)
        if (_loveConfig.value.modelCode == code) {
            _loveConfig.update { it.copy(modelCode = LoveSpouseAdvertiser.DEFAULT_MODELS.first()) }
        }
        scheduleAutoSave()
    }

    fun updateOpossumConfig(c: OpossumConfig) {
        _opossumConfig.value = c
        opossum.homeStopsAll = c.homeStopsAll
        scheduleAutoSave()
    }

    fun updatePawRule(r: PawPrintRule) {
        _pawRule.value = r
        pawPrint.rule = r
        scheduleAutoSave()
    }

    fun addOfflineRule(r: OfflineRule) {
        _offlineRules.update { it + r }
        scheduleAutoSave()
    }

    fun removeOfflineRule(id: Long) {
        _offlineRules.update { it.filterNot { r -> r.id == id } }
        scheduleAutoSave()
    }

    fun toggleOfflineRule(id: Long) {
        _offlineRules.update { list -> list.map { if (it.id == id) it.copy(enabled = !it.enabled) else it } }
        scheduleAutoSave()
    }

    fun simulateOfflineRule(rule: OfflineRule) {
        appendLog("จำลองกฎ: ${rule.name}")
        applyRuleAction(rule)
    }

    fun testWavePreview(wave: Wave) {
        if (!coyote.isReady) {
            notifyUser("กรุณาเชื่อมต่อ COYOTE 3.0 หรือเปิดโหมดทดลองก่อนทดสอบคลื่น")
            return
        }
        if (_ui.value.playing) {
            notifyUser("กรุณากดหยุดก่อนทดสอบคลื่นเดี่ยว")
            return
        }
        testWaveJob?.cancel()
        val st = _ui.value
        val lvlA = if (st.enabledA) st.targetA.coerceAtMost(st.limitA).coerceAtLeast(10.coerceAtMost(st.limitA)) else 0
        val lvlB = if (st.enabledB) st.targetB.coerceAtMost(st.limitB) else 0
        notifyUser("ทดสอบคลื่น '${wave.name}' (2 วิ)…")
        testWaveJob = viewModelScope.launch(Dispatchers.Default) {
            syncBf()
            for (t in 0 until 20) {
                val frame = wave.sample(t)
                coyote.sendB0(lvlA, lvlB, if (lvlA > 0) frame else CoreProtocol.SILENT, if (lvlB > 0) frame else CoreProtocol.SILENT, change = (t == 0))
                delay(100)
            }
            coyote.sendB0(0, 0, CoreProtocol.SILENT, CoreProtocol.SILENT, change = true)
        }
    }

    fun addWave(wave: Wave) {
        _waves.update { it + wave }
        scheduleAutoSave()
        notifyUser("สร้างคลื่น '${wave.name}' ลงคลังแล้ว")
    }

    fun updateWave(index: Int, wave: Wave) {
        if (index !in _waves.value.indices) return
        val oldName = _waves.value[index].name
        _waves.update { list -> list.mapIndexed { i, w -> if (i == index) wave else w } }
        _sequenceA.update { list -> list.map { seg -> if (seg.wave.name == oldName) seg.copy(wave = wave) else seg } }
        _sequenceB.update { list -> list.map { seg -> if (seg.wave.name == oldName) seg.copy(wave = wave) else seg } }
        scheduleAutoSave()
        notifyUser("บันทึกการแก้ไขคลื่น '${wave.name}' เรียบร้อย")
    }

    fun duplicateWave(index: Int) {
        val orig = _waves.value.getOrNull(index) ?: return
        val copy = orig.copy(name = "${orig.name} (สำเนา)")
        _waves.update { it + copy }
        scheduleAutoSave()
        notifyUser("คัดลอกคลื่น '${copy.name}' แล้ว")
    }

    fun deleteWave(index: Int) {
        if (_waves.value.size <= 1) {
            notifyUser("ต้องมีคลื่นอย่างน้อย 1 คลื่นในคลัง")
            return
        }
        val target = _waves.value.getOrNull(index) ?: return
        _waves.update { list -> list.filterIndexed { i, _ -> i != index } }
        val maxIdx = _waves.value.lastIndex.coerceAtLeast(0)
        _ui.update { st ->
            st.copy(
                waveIndexA = st.waveIndexA.coerceIn(0, maxIdx),
                waveIndexB = st.waveIndexB.coerceIn(0, maxIdx)
            )
        }
        scheduleAutoSave()
        notifyUser("ลบคลื่น '${target.name}' ออกจากคลังแล้ว")
    }

    fun exportWaveJsonToUri(uri: Uri, wave: Wave) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val out = wave.toJsonObject().toString(2)
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(out) }
                    ?: error("ไม่สามารถเขียนไฟล์ได้")
                withContext(Dispatchers.Main) { notifyUser("ส่งออกคลื่น '${wave.name}' (.json) แล้ว") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("ส่งออกคลื่นไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun importWaveTextOrJson(name: String, raw: String) {
        runCatching {
            val trimmed = raw.trim()
            val w = if (trimmed.startsWith("{")) {
                Wave.fromJsonObject(JSONObject(trimmed), _waves.value)
            } else {
                AndroidWave.parse(trimmed, name.ifBlank { "คลื่นนำเข้า" }).compile()
            }
            addWave(w)
        }.onFailure { err -> notifyUser("นำเข้าคลื่นไม่สำเร็จ: ${err.message}") }
    }

    fun importWaveFileFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri, "wave").substringBeforeLast(".")
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                val trimmed = text.trim()
                val w = if (trimmed.startsWith("{")) {
                    Wave.fromJsonObject(JSONObject(trimmed), _waves.value)
                } else {
                    AndroidWave.parse(trimmed, fileName).compile()
                }
                withContext(Dispatchers.Main) { addWave(w) }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("เปิดไฟล์คลื่นไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    private fun refreshSequenceLabel(prefix: String = "สร้างเองในแอป") {
        val a = _sequenceA.value
        val b = _sequenceB.value
        val dA = a.sumOf { it.durationSeconds }.roundToInt()
        val dB = b.sumOf { it.durationSeconds }.roundToInt()
        _ui.update {
            it.copy(sequenceLabel = "$prefix • A:${a.size} ช่วง (${dA}s) • B:${b.size} ช่วง (${dB}s)")
        }
    }

    fun addSequenceSegment(ch: Int, wave: Wave, seconds: Double, range: RangeProfile) {
        val targetList = if (ch == 0) _sequenceA else _sequenceB
        if (targetList.value.size >= 100) {
            notifyUser("ช่อง ${if (ch == 0) "A" else "B"} ครบสูงสุด 100 ช่วงแล้ว")
            return
        }
        val seg = SequenceSegment(wave, seconds.coerceIn(0.1, 3600.0), range)
        targetList.update { it + seg }
        refreshSequenceLabel()
        scheduleAutoSave()
    }

    fun updateSequenceSegment(ch: Int, index: Int, wave: Wave, seconds: Double, range: RangeProfile) {
        val targetList = if (ch == 0) _sequenceA else _sequenceB
        if (index !in targetList.value.indices) return
        val updated = SequenceSegment(wave, seconds.coerceIn(0.1, 3600.0), range)
        targetList.update { list -> list.mapIndexed { i, s -> if (i == index) updated else s } }
        refreshSequenceLabel()
        scheduleAutoSave()
    }

    fun moveSequenceSegment(ch: Int, index: Int, delta: Int) {
        val targetList = if (ch == 0) _sequenceA else _sequenceB
        val list = targetList.value.toMutableList()
        val to = index + delta
        if (index !in list.indices || to !in list.indices) return
        val item = list.removeAt(index)
        list.add(to, item)
        targetList.value = list
        scheduleAutoSave()
    }

    fun removeSequenceSegment(ch: Int, index: Int) {
        val targetList = if (ch == 0) _sequenceA else _sequenceB
        targetList.update { it.filterIndexed { i, _ -> i != index } }
        refreshSequenceLabel()
        scheduleAutoSave()
    }

    fun clearSequence(ch: Int? = null) {
        if (ch == null || ch == 0) _sequenceA.value = emptyList()
        if (ch == null || ch == 1) _sequenceB.value = emptyList()
        refreshSequenceLabel("ล้างลำดับแล้ว")
        scheduleAutoSave()
    }

    fun loadSequenceJsonFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri, "sequence.json")
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                val root = JSONObject(text.trim().removePrefix("\uFEFF"))
                val (trackA, trackB) = IntensityTracks.readTracksJson(root, _waves.value)
                withContext(Dispatchers.Main) {
                    _sequenceA.value = trackA
                    _sequenceB.value = trackB
                    _ui.update { it.copy(mode = PlayMode.SEQUENCE) }
                    refreshSequenceLabel(fileName)
                    scheduleAutoSave()
                    notifyUser("โหลดลำดับ .JSON สำเร็จ: $fileName")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("โหลดลำดับ .JSON ไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun saveSequenceJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = IntensityTracks.exportTracksJson(_sequenceA.value, _sequenceB.value).toString(2)
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    ?: error("ไม่สามารถเขียนไฟล์ได้")
                withContext(Dispatchers.Main) { notifyUser("บันทึกลำดับ .JSON เรียบร้อย") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("บันทึกลำดับไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun loadSessionJsonFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri, "session.json")
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                val parsed = SessionJsonCodec.parseSessionJson(text, _waves.value)
                withContext(Dispatchers.Main) {
                    parsed.waveA?.let { w -> setWaveA(ensureWaveInLibrary(w)) }
                    parsed.waveB?.let { w -> setWaveB(ensureWaveInLibrary(w)) }
                    parsed.trackA?.let { _sequenceA.value = it }
                    parsed.trackB?.let { _sequenceB.value = it }
                    parsed.settingsA?.let { _abSettingsA.value = it }
                    parsed.settingsB?.let { _abSettingsB.value = it }
                    _ui.update { st ->
                        val nextLimA = parsed.limitA ?: st.limitA
                        val nextLimB = parsed.limitB ?: st.limitB
                        val nextMode = when (parsed.modeName) {
                            "SEQUENCE" -> PlayMode.SEQUENCE
                            "FUNSCRIPT" -> PlayMode.FUNSCRIPT
                            "AUDIO_FILE" -> PlayMode.AUDIO_FILE
                            "MANUAL" -> PlayMode.MANUAL
                            else -> st.mode
                        }
                        val nextDur = parsed.durationMinutes ?: st.durationMinutes
                        st.copy(
                            mode = nextMode,
                            limitA = nextLimA,
                            limitB = nextLimB,
                            targetA = min(st.targetA, nextLimA),
                            targetB = min(st.targetB, nextLimB),
                            freqBalA = parsed.freqBalA ?: st.freqBalA,
                            freqBalB = parsed.freqBalB ?: st.freqBalB,
                            pwBalA = parsed.pwBalA ?: st.pwBalA,
                            pwBalB = parsed.pwBalB ?: st.pwBalB,
                            durationMinutes = nextDur,
                            remainingSec = if (st.playing || st.paused) st.remainingSec else nextDur * 60.0,
                            rampMs = parsed.rampMs ?: st.rampMs,
                            manualRangeA = parsed.profileA ?: st.manualRangeA,
                            manualRangeB = parsed.profileB ?: st.manualRangeB,
                            funscriptMapping = parsed.funscriptMapping ?: st.funscriptMapping,
                            audioConfigA = parsed.audioConfigA ?: st.audioConfigA,
                            audioConfigB = parsed.audioConfigB ?: st.audioConfigB,
                            audioMonitor = parsed.audioMonitor ?: st.audioMonitor
                        )
                    }
                    if (parsed.trackA != null || parsed.trackB != null) refreshSequenceLabel(fileName)
                    if (parsed.civetBlueKpa != null || parsed.civetRedKpa != null || parsed.civetCooldownSec != null) {
                        val c = _civetConfig.value
                        updateCivetConfig(
                            c.copy(
                                blueLineKpa = parsed.civetBlueKpa ?: c.blueLineKpa,
                                redLineKpa = parsed.civetRedKpa ?: c.redLineKpa,
                                minCooldownSeconds = parsed.civetCooldownSec ?: c.minCooldownSeconds
                            )
                        )
                    }
                    syncBf()
                    publishFloatingState()
                    scheduleAutoSave()
                    notifyUser("โหลดชุดตั้งค่าการเล่น (JSON) สำเร็จ: $fileName")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("โหลดชุดเล่น JSON ไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun saveSessionJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val st = _ui.value
                val civ = _civetConfig.value
                val wA = _waves.value.getOrElse(st.waveIndexA) { _waves.value.first() }
                val wB = _waves.value.getOrElse(st.waveIndexB) { _waves.value.first() }
                val doc = SessionJsonCodec.exportSessionJson(
                    modeIndexPc = st.mode.pcIndex,
                    limitA = st.limitA,
                    limitB = st.limitB,
                    freqBalA = st.freqBalA,
                    freqBalB = st.freqBalB,
                    pwBalA = st.pwBalA,
                    pwBalB = st.pwBalB,
                    durationMinutes = st.durationMinutes,
                    rampMs = st.rampMs,
                    waveA = wA,
                    waveB = wB,
                    profileA = st.manualRangeA,
                    profileB = st.manualRangeB,
                    trackA = _sequenceA.value,
                    trackB = _sequenceB.value,
                    settingsA = _abSettingsA.value,
                    settingsB = _abSettingsB.value,
                    funscriptMapping = st.funscriptMapping,
                    audioA = st.audioConfigA,
                    audioB = st.audioConfigB,
                    audioMonitor = st.audioMonitor,
                    civetBlueKpa = civ.blueLineKpa,
                    civetRedKpa = civ.redLineKpa,
                    civetCooldownSec = civ.minCooldownSeconds
                ).toString(2)
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(doc) }
                    ?: error("ไม่สามารถเขียนไฟล์ได้")
                withContext(Dispatchers.Main) { notifyUser("บันทึกชุดตั้งค่าการเล่น (session.json) แล้ว") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("บันทึกชุดเล่นไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    // Toast updated: removed "จากคอม" -> "โหลดตั้งค่า A/B สำเร็จ: $fileName"
    fun loadAbSettingsJsonFromUri(uri: Uri, selectedChannel: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri, "settings.json")
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                val (nextA, nextB) = SessionJsonCodec.parseChannelSettingsJson(
                    rawJson = text,
                    library = _waves.value,
                    currentA = _abSettingsA.value,
                    currentB = _abSettingsB.value,
                    selectedChannel = selectedChannel
                )
                withContext(Dispatchers.Main) {
                    _abSettingsA.value = nextA
                    _abSettingsB.value = nextB
                    scheduleAutoSave()
                    notifyUser("โหลดตั้งค่า A/B สำเร็จ: $fileName")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("โหลดตั้งค่า A/B ไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun saveAbSettingsJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val doc = SessionJsonCodec.exportChannelSettingsJson(_abSettingsA.value, _abSettingsB.value).toString(2)
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(doc) }
                    ?: error("ไม่สามารถเขียนไฟล์ได้")
                withContext(Dispatchers.Main) { notifyUser("บันทึกตั้งค่า A/B (settings.json) แล้ว") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("บันทึกตั้งค่า A/B ไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun loadFunscriptFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri, "script.funscript")
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                val parsed = FunscriptPlayer.parseJson(text)
                funscriptActions = parsed
                val dur = parsed.values.maxOf { it.last().first }
                withContext(Dispatchers.Main) {
                    _ui.update {
                        it.copy(
                            mode = PlayMode.FUNSCRIPT,
                            funscriptName = fileName,
                            funscriptAxesInfo = "${"%.1f".format(dur)} วิ • แกน: ${parsed.keys.joinToString(", ")}"
                        )
                    }
                    scheduleAutoSave()
                    notifyUser("โหลด Funscript สำเร็จ: $fileName")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { notifyUser("เปิด Funscript ไม่สำเร็จ: ${err.message}") }
            }
        }
    }

    fun loadAudioFileFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = resolveDisplayName(uri, "audio")
            withContext(Dispatchers.Main) {
                _ui.update { it.copy(audioLoading = true, audioFileName = "กำลังวิเคราะห์ $fileName…") }
            }
            runCatching {
                val decoded = AudioFileDecoder.decodeFile(ctx, uri, fileName)
                audioTrack = decoded
                withContext(Dispatchers.Main) {
                    _ui.update {
                        it.copy(
                            mode = PlayMode.AUDIO_FILE,
                            audioSourceMode = "file",
                            audioLoading = false,
                            audioFileName = fileName,
                            audioFileInfo = "${formatMMSS(decoded.durationSeconds)} • ${decoded.sampleRate} Hz • พร้อมเล่น"
                        )
                    }
                    scheduleAutoSave()
                    notifyUser("โหลดไฟล์เสียงสำเร็จ: $fileName (${formatMMSS(decoded.durationSeconds)})")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    _ui.update {
                        it.copy(
                            audioLoading = false,
                            audioFileName = "โหลดไฟล์เสียงไม่สำเร็จ",
                            audioFileInfo = err.message ?: "ไม่รองรับรูปแบบไฟล์นี้"
                        )
                    }
                    notifyUser("โหลดไฟล์เสียงไม่สำเร็จ: ${err.message}")
                }
            }
        }
    }

    private fun startAudioMonitor(uri: Uri, seekMs: Int = 0) {
        stopAudioMonitor()
        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(ctx, uri)
            mp.prepare()
            if (seekMs > 0) mp.seekTo(seekMs)
            mp.start()
            mediaPlayer = mp
        }.onFailure { err -> appendLog("Monitor เสียงเปิดไม่ได้: ${err.message}") }
    }

    private fun pauseAudioMonitor() {
        runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
    }

    private fun stopAudioMonitor() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun testLoveSpouse1Sec() {
        val cfg = _loveConfig.value
        viewModelScope.launch {
            appendLog("Love Spouse (${cfg.modelCode} • ${LoveSpouseAdvertiser.formatHexPreview(1, cfg)}): ทดสอบสั่น 1 วิ…")
            loveSpouse.sendPattern(1, cfg)
            delay(1000)
            loveSpouse.sendStop(cfg)
            notifyUser("Love Spouse: ส่งทดสอบ 1 วิ + STOP แล้ว")
        }
    }

    fun startLoveSolo() {
        val cfg = _loveConfig.value
        if (!loveSpouse.isVerified(cfg.modelCode, cfg.demoMode)) {
            notifyUser("Love Spouse: กรุณาทดสอบ 1 วิ และกดยืนยันผูกโปรไฟล์ก่อน")
            return
        }
        val pat = loveSpouse.mapPercentToPattern(cfg.strengthPercent, cfg)
        loveSpouse.sendPattern(pat, cfg)
        notifyUser("Love Spouse: เริ่มเล่นเดี่ยว (รูปแบบ $pat)")
    }

    fun stopLoveSpouse() {
        loveSpouse.sendStop(_loveConfig.value)
        appendLog("Love Spouse: STOP")
    }

    private fun clearLiveWaveHistory() {
        synchronized(waveHistoryDeque) {
            waveHistoryDeque.clear()
            repeat(60) { waveHistoryDeque.addLast(LiveWavePoint()) }
        }
    }

    fun togglePlayPause() {
        val st = _ui.value
        when {
            st.playing && !st.paused -> pausePlayback()
            st.paused -> resumePlayback()
            else -> startFromZero()
        }
    }

    fun pausePlayback() {
        if (!_ui.value.playing) return
        pausedElapsedSec = _ui.value.elapsedSec
        playJob?.cancel()
        playJob = null
        pauseAudioMonitor()
        rampCurrentA = 0.0
        rampCurrentB = 0.0
        if (coyote.isReady) {
            coyote.sendB0(0, 0, CoreProtocol.SILENT, CoreProtocol.SILENT, change = true)
        }
        if (opossum.connected.value) opossum.sendStop()
        loveSpouse.sendStop(_loveConfig.value)
        _ui.update {
            it.copy(
                playing = false,
                paused = true,
                funscriptWaitingAudio = false,
                commandA = 0,
                commandB = 0,
                currentHzA = 0,
                currentHzB = 0
            )
        }
        publishFloatingState()
        PlaybackForegroundService.update(ctx, "หยุดชั่วคราวที่ ${formatMMSS(pausedElapsedSec)}")
        appendLog("⏸ หยุดชั่วคราวที่ ${formatMMSS(pausedElapsedSec)} (ส่งระดับ 0 ชั่วคราว)")
    }

    fun resumePlayback() {
        if (!_ui.value.paused) return
        startEngine(resumeFromSec = pausedElapsedSec)
    }

    fun startFromZero() {
        pausedElapsedSec = 0.0
        startEngine(resumeFromSec = 0.0)
    }

    private fun startEngine(resumeFromSec: Double) {
        if (!coyote.isReady) {
            notifyUser("กรุณาเชื่อมต่อ COYOTE 3.0 หรือเปิดโหมดทดลอง (Demo) ก่อน")
            return
        }
        val startUi = _ui.value
        if (startUi.mode == PlayMode.FUNSCRIPT && funscriptActions == null) {
            notifyUser("กรุณาโหลดไฟล์ Funscript ก่อนเริ่มเล่น")
            return
        }
        if (startUi.mode == PlayMode.AUDIO_FILE && startUi.audioSourceMode == "file" && audioTrack == null) {
            notifyUser("กรุณาเลือกไฟล์เสียง หรือสลับไปโหมดซิงก์เสียงจากมือถือ")
            return
        }
        if (startUi.mode == PlayMode.AUDIO_FILE && startUi.audioSourceMode == "phone" && !phoneAudio.isCapturing.value) {
            notifyUser("กรุณากด 'เริ่มจับเสียงมือถือ' ก่อนเริ่มเล่นในโหมดซิงก์เสียงจากมือถือ")
            return
        }
        if (startUi.mode == PlayMode.SEQUENCE && _sequenceA.value.isEmpty() && _sequenceB.value.isEmpty()) {
            notifyUser("กรุณาเลือกลำดับ .JSON หรือเพิ่มช่วงคลื่นในโหมดลำดับก่อน")
            return
        }

        testWaveJob?.cancel()
        val isResume = resumeFromSec > 0.0
        playJob?.cancel()
        playJob = null

        coyote.resetWheelStops()
        syncBf()
        if (!isResume) {
            clearLiveWaveHistory()
            civetRules.reset(_civetConfig.value)
        }

        val totalSec = startUi.durationMinutes * 60.0
        val rtA = ChannelRuntime(_abSettingsA.value, startUi.limitA)
        val rtB = ChannelRuntime(_abSettingsB.value, startUi.limitB)
        val fsPlayer = if (startUi.mode == PlayMode.FUNSCRIPT && funscriptActions != null) {
            FunscriptPlayer(startUi.funscriptName, funscriptActions!!, startUi.funscriptMapping)
        } else null
        val curAudioTrack = audioTrack
        val audRtA = AudioChannelRuntime(startUi.audioConfigA)
        val audRtB = AudioChannelRuntime(startUi.audioConfigB)

        if (startUi.mode == PlayMode.AUDIO_FILE && startUi.audioSourceMode == "file" && curAudioTrack != null && startUi.audioMonitor) {
            if (isResume && mediaPlayer != null) {
                runCatching {
                    mediaPlayer?.seekTo((resumeFromSec * 1000.0).toInt())
                    mediaPlayer?.start()
                }.onFailure { startAudioMonitor(curAudioTrack.uri, (resumeFromSec * 1000.0).toInt()) }
            } else {
                startAudioMonitor(curAudioTrack.uri, (resumeFromSec * 1000.0).toInt())
            }
        }

        rampCurrentA = 0.0
        rampCurrentB = 0.0

        _ui.update {
            it.copy(
                playing = true,
                paused = false,
                funscriptWaitingAudio = false,
                elapsedSec = resumeFromSec,
                remainingSec = (totalSec - resumeFromSec).coerceAtLeast(0.0),
                liveWaveHistory = synchronized(waveHistoryDeque) { waveHistoryDeque.toList() }
            )
        }
        publishFloatingState()
        PlaybackForegroundService.start(ctx, "กำลังเล่น (${startUi.mode.label})")
        if (isResume) {
            appendLog("▶ เล่นต่อจาก ${formatMMSS(resumeFromSec)} (${startUi.mode.label})")
        } else {
            appendLog("▶ เริ่มเล่นจากศูนย์: ${startUi.mode.label} • ${startUi.durationMinutes} นาที")
        }

        val loveCfg = _loveConfig.value
        if (loveCfg.startWithAb && loveSpouse.isVerified(loveCfg.modelCode, loveCfg.demoMode)) {
            val initPat = if (loveCfg.syncSource == "parallel") loveSpouse.mapPercentToPattern(loveCfg.strengthPercent, loveCfg) else 0
            if (initPat > 0) loveSpouse.sendPattern(initPat, loveCfg)
        }

        playJob = viewModelScope.launch(Dispatchers.Default) {
            var lastNano = System.nanoTime()
            var elapsed = resumeFromSec
            var fsTime = resumeFromSec
            var silentHoldSec = 0.0
            var tick = (resumeFromSec * 10.0).toInt()
            var lastCmdA = -1
            var lastCmdB = -1

            while (isActive) {
                val nowNano = System.nanoTime()
                val dt = ((nowNano - lastNano) / 1_000_000_000.0).coerceIn(0.01, 0.25)
                lastNano = nowNano

                val st = _ui.value
                val sessionDur = st.durationMinutes * 60.0

                var waitingForPhoneAudio = false
                if (st.mode == PlayMode.FUNSCRIPT && st.funscriptPhoneAudioSync && phoneAudio.isCapturing.value) {
                    val lvlPct = phoneAudio.meters.value.overall * 100f
                    if (lvlPct < st.funscriptSilenceThreshold) {
                        silentHoldSec += dt
                        if (silentHoldSec >= 0.6) {
                            waitingForPhoneAudio = true
                        }
                    } else {
                        silentHoldSec = 0.0
                    }
                } else {
                    silentHoldSec = 0.0
                }

                if (!waitingForPhoneAudio) {
                    elapsed += dt
                    fsTime += dt
                }

                if (elapsed >= sessionDur) {
                    withContext(Dispatchers.Main) { stopAll("ครบเวลาหยุดอัตโนมัติ") }
                    break
                }
                if (st.mode == PlayMode.FUNSCRIPT && fsPlayer != null && fsTime >= fsPlayer.duration) {
                    withContext(Dispatchers.Main) { stopAll("เล่นจบไฟล์ Funscript") }
                    break
                }
                if (st.mode == PlayMode.AUDIO_FILE && st.audioSourceMode == "file" && curAudioTrack != null && elapsed >= curAudioTrack.durationSeconds) {
                    withContext(Dispatchers.Main) { stopAll("เล่นจบไฟล์เสียง") }
                    break
                }

                rtA.settings = _abSettingsA.value
                rtB.settings = _abSettingsB.value
                rtA.hardLimit = st.limitA
                rtB.hardLimit = st.limitB
                audRtA.config = st.audioConfigA
                audRtB.config = st.audioConfigB

                val civCfg = _civetConfig.value
                val liveP = when (civCfg.source) {
                    "live" -> civet.pressureKpa.value
                    "sim" -> civCfg.simulatedKpa
                    else -> null
                }
                if (civCfg.source != "off" && liveP != null) {
                    if (civCfg.source == "sim" && tick % 5 == 0) pushCivetPressure(liveP)
                    civetRules.update(liveP, elapsed, elapsed)
                    if (civetRules.isFinished(elapsed)) {
                        withContext(Dispatchers.Main) { stopAll("จบช่วงสุดท้ายของ Civet") }
                        break
                    }
                }

                var rawFrameA = _waves.value.getOrElse(st.waveIndexA) { _waves.value.first() }.sample(tick)
                var rawFrameB = _waves.value.getOrElse(st.waveIndexB) { _waves.value.first() }.sample(tick)
                var desiredA = if (st.enabledA && !st.mutedA) st.targetA.toDouble() else 0.0
                var desiredB = if (st.enabledB && !st.mutedB) st.targetB.toDouble() else 0.0

                when (st.mode) {
                    PlayMode.MANUAL -> {
                        if (st.manualRangeA.enabled && desiredA > 0) desiredA = min(desiredA, st.manualRangeA.levelAt(elapsed))
                        if (st.manualRangeB.enabled && desiredB > 0) desiredB = min(desiredB, st.manualRangeB.levelAt(elapsed))
                    }
                    PlayMode.SEQUENCE -> {
                        IntensityTracks.sample(_sequenceA.value, elapsed)?.let { (w, ph, rp) ->
                            rawFrameA = w.sample((ph * 10.0).toInt())
                            if (rp.enabled && desiredA > 0) desiredA = min(desiredA, rp.levelAt(ph))
                        } ?: run { desiredA = 0.0; rawFrameA = CoreProtocol.SILENT }

                        IntensityTracks.sample(_sequenceB.value, elapsed)?.let { (w, ph, rp) ->
                            rawFrameB = w.sample((ph * 10.0).toInt())
                            if (rp.enabled && desiredB > 0) desiredB = min(desiredB, rp.levelAt(ph))
                        } ?: run { desiredB = 0.0; rawFrameB = CoreProtocol.SILENT }
                    }
                    PlayMode.FUNSCRIPT -> {
                        if (waitingForPhoneAudio) {
                            desiredA = 0.0
                            desiredB = 0.0
                            rawFrameA = CoreProtocol.SILENT
                            rawFrameB = CoreProtocol.SILENT
                        } else if (fsPlayer != null) {
                            val (fA, fB) = fsPlayer.frameAt(fsTime)
                            rawFrameA = fA
                            rawFrameB = fB
                        }
                    }
                    PlayMode.AUDIO_FILE -> {
                        if (st.audioSourceMode == "phone") {
                            val m = phoneAudio.meters.value
                            val (scA, fA) = audRtA.stepLive(m.overall.toDouble(), m.bass.toDouble(), m.mid.toDouble(), m.high.toDouble(), rawFrameA)
                            val (scB, fB) = audRtB.stepLive(m.overall.toDouble(), m.bass.toDouble(), m.mid.toDouble(), m.high.toDouble(), rawFrameB)
                            rawFrameA = fA
                            rawFrameB = fB
                            desiredA *= scA
                            desiredB *= scB
                        } else if (curAudioTrack != null) {
                            val (scA, fA) = audRtA.step(curAudioTrack, elapsed, rawFrameA)
                            val (scB, fB) = audRtB.step(curAudioTrack, elapsed, rawFrameB)
                            rawFrameA = fA
                            rawFrameB = fB
                            desiredA *= scA
                            desiredB *= scB
                        }
                    }
                }

                desiredA *= civetRules.channelFactor(0)
                desiredB *= civetRules.channelFactor(1)
                val (pawGateA, pawGateB) = pawPrint.coyoteGate(civet.pressureKpa.value)
                if (pawGateA) desiredA = 0.0
                if (pawGateB) desiredB = 0.0

                val maxStep = 100.0 / st.rampMs.coerceAtLeast(10)
                rampCurrentA = if (desiredA > rampCurrentA) min(desiredA, rampCurrentA + maxStep) else desiredA
                rampCurrentB = if (desiredB > rampCurrentB) min(desiredB, rampCurrentB + maxStep) else desiredB

                val resA = rtA.step(rawFrameA, rampCurrentA.roundToInt(), elapsed, dt)
                val resB = rtB.step(rawFrameB, rampCurrentB.roundToInt(), elapsed, dt)

                val outA = if (st.mutedA || !st.enabledA) 0 else resA.level
                val outB = if (st.mutedB || !st.enabledB) 0 else resB.level
                val outFrameA = if (outA == 0) CoreProtocol.SILENT else resA.frame
                val outFrameB = if (outB == 0) CoreProtocol.SILENT else resB.frame

                val changed = (outA != lastCmdA || outB != lastCmdB)
                lastCmdA = outA
                lastCmdB = outB
                coyote.sendB0(outA, outB, outFrameA, outFrameB, change = changed)

                val pulseA = ((outFrameA[4].toInt() and 0xFF) + (outFrameA[5].toInt() and 0xFF) +
                    (outFrameA[6].toInt() and 0xFF) + (outFrameA[7].toInt() and 0xFF)) / 400f
                val pulseB = ((outFrameB[4].toInt() and 0xFF) + (outFrameB[5].toInt() and 0xFF) +
                    (outFrameB[6].toInt() and 0xFF) + (outFrameB[7].toInt() and 0xFF)) / 400f
                val lvlNormA = if (outA == 0) 0f else (outA.toFloat() / st.limitA.coerceAtLeast(1)).coerceIn(0f, 1f)
                val lvlNormB = if (outB == 0) 0f else (outB.toFloat() / st.limitB.coerceAtLeast(1)).coerceIn(0f, 1f)
                val normA = (lvlNormA * pulseA).coerceIn(0f, 1f)
                val normB = (lvlNormB * pulseB).coerceIn(0f, 1f)
                val hzA = if (normA <= 0f) 0 else (1000.0 / CoreProtocol.periodMsFromCode(outFrameA[0].toInt() and 0xFF)).roundToInt()
                val hzB = if (normB <= 0f) 0 else (1000.0 / CoreProtocol.periodMsFromCode(outFrameB[0].toInt() and 0xFF)).roundToInt()

                val snapshot = synchronized(waveHistoryDeque) {
                    if (waveHistoryDeque.size >= 60) waveHistoryDeque.removeFirst()
                    waveHistoryDeque.addLast(
                        LiveWavePoint(
                            ampA = normA,
                            ampB = normB,
                            hzA = hzA,
                            hzB = hzB,
                            levelA = lvlNormA,
                            levelB = lvlNormB,
                            heatA = (resA.heatPercent / 100f).coerceIn(0f, 1f),
                            heatB = (resB.heatPercent / 100f).coerceIn(0f, 1f)
                        )
                    )
                    waveHistoryDeque.toList()
                }

                val oppCfg = _opossumConfig.value
                if (opossum.connected.value && oppCfg.source == "coyote") {
                    val pA = IntArray(4) { ((outFrameA[4 + it].toInt() and 0xFF) * oppCfg.pulseScaleA / 100).coerceIn(0, 100) }
                    val pB = IntArray(4) { ((outFrameB[4 + it].toInt() and 0xFF) * oppCfg.pulseScaleB / 100).coerceIn(0, 100) }
                    opossum.sendOutput(min(outA, oppCfg.levelA), min(outB, oppCfg.levelB), pA, pB)
                }

                val lc = _loveConfig.value
                if (lc.startWithAb && lc.syncSource in listOf("a", "b", "max") && loveSpouse.isVerified(lc.modelCode, lc.demoMode)) {
                    val pctA = if (st.limitA > 0) (outA * 100 / st.limitA) else 0
                    val pctB = if (st.limitB > 0) (outB * 100 / st.limitB) else 0
                    val basePct = when (lc.syncSource) {
                        "a" -> pctA
                        "b" -> pctB
                        else -> maxOf(pctA, pctB)
                    }
                    val scaled = (basePct * lc.strengthPercent / 100).coerceIn(0, 100)
                    loveSpouse.sendPattern(loveSpouse.mapPercentToPattern(scaled, lc), lc)
                }

                val rem = when {
                    st.mode == PlayMode.FUNSCRIPT && fsPlayer != null -> min(sessionDur - elapsed, fsPlayer.duration - fsTime)
                    st.mode == PlayMode.AUDIO_FILE && st.audioSourceMode == "file" && curAudioTrack != null -> min(sessionDur - elapsed, curAudioTrack.durationSeconds - elapsed)
                    else -> sessionDur - elapsed
                }.coerceAtLeast(0.0)

                _ui.update {
                    it.copy(
                        elapsedSec = elapsed,
                        remainingSec = rem,
                        funscriptWaitingAudio = waitingForPhoneAudio,
                        commandA = outA,
                        commandB = outB,
                        currentHzA = hzA,
                        currentHzB = hzB,
                        liveWaveHistory = snapshot,
                        civetPhase = civetRules.phase,
                        heatA = resA.heatPercent,
                        heatB = resB.heatPercent,
                        warmA = resA.warmPercent
                    )
                }
                if (tick % 10 == 0) {
                    PlaybackForegroundService.update(ctx, "A=$outA  B=$outB • ${formatMMSS(elapsed)} / เหลือ ${formatMMSS(rem)}")
                    publishFloatingState()
                }
                if (tick % 150 == 0 && coyote.connectionMode.value == "BLE") {
                    coyote.refreshBattery()
                }
                tick++
                delay(100)
            }
        }
    }

    fun stopAll(reason: String = "ผู้ใช้กดหยุด") {
        testWaveJob?.cancel()
        testWaveJob = null
        playJob?.cancel()
        playJob = null
        stopAudioMonitor()
        pausedElapsedSec = 0.0
        rampCurrentA = 0.0
        rampCurrentB = 0.0
        clearLiveWaveHistory()
        if (coyote.isReady) {
            coyote.sendB0(0, 0, CoreProtocol.SILENT, CoreProtocol.SILENT, change = true)
        }
        if (opossum.connected.value) opossum.sendStop()
        loveSpouse.sendStop(_loveConfig.value)
        if (!phoneAudio.isCapturing.value) {
            PlaybackForegroundService.stop(ctx)
        }
        val wasActive = _ui.value.playing || _ui.value.paused
        _ui.update {
            it.copy(
                playing = false,
                paused = false,
                funscriptWaitingAudio = false,
                elapsedSec = 0.0,
                remainingSec = it.durationMinutes * 60.0,
                commandA = 0,
                commandB = 0,
                currentHzA = 0,
                currentHzB = 0,
                heatA = 0,
                heatB = 0,
                liveWaveHistory = synchronized(waveHistoryDeque) { waveHistoryDeque.toList() }
            )
        }
        publishFloatingState()
        if (wasActive) appendLog("■ หยุดทั้งหมด: $reason")
    }

    private fun fireOfflineEvent(eventName: String, civetKpa: Double? = null) {
        if (!_ui.value.playing) return
        val fired = rulesEngine.evaluate(_offlineRules.value, eventName, _ui.value.mode.name, civetKpa)
        for (rule in fired) {
            appendLog("กฎออฟไลน์: ${rule.name} (${rule.event} → ${rule.action})")
            applyRuleAction(rule)
        }
    }

    private fun applyRuleAction(rule: OfflineRule) {
        when (rule.action) {
            "STOP" -> stopAll("กฎออฟไลน์: ${rule.name}")
            "เงียบ", "Mute" -> when (rule.channel) {
                "A" -> _ui.update { it.copy(mutedA = true) }
                "B" -> _ui.update { it.copy(mutedB = true) }
                else -> _ui.update { it.copy(mutedA = true, mutedB = true) }
            }
            "เปลี่ยนคลื่นจากคลัง" -> {
                val idx = _waves.value.indexOfFirst { it.name == rule.waveName }
                if (idx >= 0) {
                    if (rule.channel == "A" || rule.channel == "A+B") setWaveA(idx)
                    if (rule.channel == "B" || rule.channel == "A+B") setWaveB(idx)
                }
            }
            "ใช้ลำดับ A/B" -> setMode(PlayMode.SEQUENCE)
            "ใช้การเล่นปกติ" -> setMode(PlayMode.MANUAL)
        }
        publishFloatingState()
    }

    override fun onCleared() {
        stopAll("ปิดแอป")
        phoneAudio.release()
        FloatingControllerService.stop(ctx)
        coyote.disconnect()
        civet.disconnect()
        opossum.disconnect()
        pawPrint.disconnect()
        loveSpouse.stopAdvertisingInternal()
        super.onCleared()
    }
}

fun formatMMSS(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%02d:%02d".format(total / 60, total % 60)
}
