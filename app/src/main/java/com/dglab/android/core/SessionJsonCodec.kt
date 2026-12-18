package com.dglab.android.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class LoadedPcSession(
    val modeName: String?, // "MANUAL", "SEQUENCE", "FUNSCRIPT", "AUDIO_FILE"
    val limitA: Int?,
    val limitB: Int?,
    val freqBalA: Int?,
    val freqBalB: Int?,
    val pwBalA: Int?,
    val pwBalB: Int?,
    val durationMinutes: Int?,
    val rampMs: Int?,
    val waveA: Wave?,
    val waveB: Wave?,
    val profileA: RangeProfile?,
    val profileB: RangeProfile?,
    val trackA: List<SequenceSegment>?,
    val trackB: List<SequenceSegment>?,
    val settingsA: ChannelSettings?,
    val settingsB: ChannelSettings?,
    val funscriptMapping: ScriptMapping?,
    val audioConfigA: AudioChannelConfig?,
    val audioConfigB: AudioChannelConfig?,
    val audioMonitor: Boolean?,
    val civetBlueKpa: Double?,
    val civetRedKpa: Double?,
    val civetCooldownSec: Double?
)

object SessionJsonCodec {

    fun parseChannelSettingsJson(
        rawJson: String,
        library: List<Wave>,
        currentA: ChannelSettings,
        currentB: ChannelSettings,
        selectedChannel: Int
    ): Pair<ChannelSettings, ChannelSettings> {
        val root = JSONObject(rawJson.trim().removePrefix("\uFEFF"))

        // Format A: PC settings.json or session.json with "channels": [chA, chB]
        if (root.has("channels") && root.optJSONArray("channels") != null) {
            val arr = root.getJSONArray("channels")
            val nextA = if (arr.length() > 0 && arr.optJSONObject(0) != null) {
                ChannelSettings.fromJson(arr.getJSONObject(0), library, currentA)
            } else currentA
            val nextB = if (arr.length() > 1 && arr.optJSONObject(1) != null) {
                ChannelSettings.fromJson(arr.getJSONObject(1), library, currentB)
            } else currentB
            return nextA to nextB
        }

        // Format B: { "a": {...}, "b": {...} }
        if (root.has("a") || root.has("b")) {
            val nextA = root.optJSONObject("a")?.let { ChannelSettings.fromJson(it, library, currentA) } ?: currentA
            val nextB = root.optJSONObject("b")?.let { ChannelSettings.fromJson(it, library, currentB) } ?: currentB
            return nextA to nextB
        }

        // Format C: Single ChannelSettings object -> apply to selected channel
        val single = ChannelSettings.fromJson(root, library, if (selectedChannel == 0) currentA else currentB)
        return if (selectedChannel == 0) single to currentB else currentA to single
    }

    fun exportChannelSettingsJson(a: ChannelSettings, b: ChannelSettings): JSONObject =
        JSONObject().apply {
            put("format", "coyote-th-channel-settings")
            put("version", 1)
            put("channels", JSONArray().apply {
                put(a.toPcJson())
                put(b.toPcJson())
            })
        }

    fun parseSessionJson(rawJson: String, library: List<Wave>): LoadedPcSession {
        val root = JSONObject(rawJson.trim().removePrefix("\uFEFF"))
        val controls = root.optJSONObject("controls")

        var durationMin: Int? = null
        var rampMs: Int? = null
        var modeName: String? = null
        var limA: Int? = null
        var limB: Int? = null
        var fBalA: Int? = null
        var fBalB: Int? = null
        var pBalA: Int? = null
        var pBalB: Int? = null
        var civLow: Double? = null
        var civHigh: Double? = null
        var civWait: Double? = null
        var audA: AudioChannelConfig? = null
        var audB: AudioChannelConfig? = null

        if (controls != null) {
            if (controls.has("duration_ms")) {
                durationMin = (controls.optLong("duration_ms", 1200_000L) / 60_000L).toInt().coerceIn(1, 60)
            } else if (controls.has("minutes")) {
                durationMin = controls.optInt("minutes", 20).coerceIn(1, 60)
            }
            if (controls.has("ramp_ms")) {
                rampMs = controls.optInt("ramp_ms", 150).coerceIn(10, 5000)
            } else if (controls.has("ramp")) {
                val r = controls.optDouble("ramp", 5.0).coerceAtLeast(1.0)
                rampMs = (1000.0 / r).roundToInt().coerceIn(10, 5000)
            }
            if (controls.has("mode")) {
                val pcMode = controls.optInt("mode", 0)
                // PC modes: 0=Manual, 1=Sequence, 2=Funscript, 3..12=Auto (removed), 13=Audio, 14=Axiom (removed)
                modeName = when (pcMode) {
                    0 -> "MANUAL"
                    1 -> "SEQUENCE"
                    2 -> "FUNSCRIPT"
                    13 -> "AUDIO_FILE"
                    else -> "MANUAL"
                }
            }
            if (controls.has("control_0")) limA = controls.optInt("control_0").coerceIn(0, 200)
            if (controls.has("control_1")) limB = controls.optInt("control_1").coerceIn(0, 200)
            if (controls.has("control_2")) fBalA = controls.optInt("control_2").coerceIn(0, 255)
            if (controls.has("control_3")) fBalB = controls.optInt("control_3").coerceIn(0, 255)
            if (controls.has("control_4")) pBalA = controls.optInt("control_4").coerceIn(0, 255)
            if (controls.has("control_5")) pBalB = controls.optInt("control_5").coerceIn(0, 255)
            if (controls.has("edge_low")) civLow = controls.optDouble("edge_low")
            if (controls.has("edge_high")) civHigh = controls.optDouble("edge_high")
            if (controls.has("edge_wait")) civWait = controls.optDouble("edge_wait")

            fun readAudioCh(idx: Int): AudioChannelConfig? {
                val p = "audio_${idx}_"
                if (!controls.has("${p}gain") && !controls.has("${p}band")) return null
                return AudioChannelConfig(
                    band = controls.optInt("${p}band", 0).coerceIn(0, 3),
                    mapMode = controls.optInt("${p}map", controls.optInt("${p}mode", 0)).coerceIn(0, 2),
                    gain = controls.optDouble("${p}gain", 1.5).coerceIn(0.2, 10.0),
                    gatePercent = controls.optInt("${p}gate", 5).coerceIn(0, 50),
                    releaseMs = controls.optInt("${p}release", 250).coerceIn(50, 2000),
                    quietPeriodMs = controls.optInt("${p}quiet", 100).coerceIn(10, 1000),
                    loudPeriodMs = controls.optInt("${p}loud", 10).coerceIn(10, 1000)
                )
            }
            audA = readAudioCh(0)
            audB = readAudioCh(1)
        }

        var waveA: Wave? = null
        var waveB: Wave? = null
        root.optJSONArray("waves")?.let { arr ->
            if (arr.length() > 0 && !arr.isNull(0)) waveA = runCatching { Wave.fromJsonAny(arr.get(0), library) }.getOrNull()
            if (arr.length() > 1 && !arr.isNull(1)) waveB = runCatching { Wave.fromJsonAny(arr.get(1), library) }.getOrNull()
        }

        var profA: RangeProfile? = null
        var profB: RangeProfile? = null
        root.optJSONArray("profiles")?.let { arr ->
            if (arr.length() > 0) profA = RangeProfile.fromJson(arr.optJSONObject(0))
            if (arr.length() > 1) profB = RangeProfile.fromJson(arr.optJSONObject(1))
        }

        var trackA: List<SequenceSegment>? = null
        var trackB: List<SequenceSegment>? = null
        if (root.has("tracks") || root.has("segments")) {
            runCatching { IntensityTracks.readTracksJson(root, library) }.getOrNull()?.let { (a, b) ->
                trackA = a
                trackB = b
            }
        }

        var setA: ChannelSettings? = null
        var setB: ChannelSettings? = null
        root.optJSONArray("channels")?.let { arr ->
            if (arr.length() > 0 && arr.optJSONObject(0) != null) {
                setA = ChannelSettings.fromJson(arr.getJSONObject(0), library)
            }
            if (arr.length() > 1 && arr.optJSONObject(1) != null) {
                setB = ChannelSettings.fromJson(arr.getJSONObject(1), library)
            }
        }

        val fsMap = root.optJSONObject("funscript")?.optJSONObject("options")?.let { ScriptMapping.fromJson(it) }
        val monitor = if (root.has("audio_monitor")) root.optBoolean("audio_monitor") else null

        return LoadedPcSession(
            modeName = modeName,
            limitA = limA,
            limitB = limB,
            freqBalA = fBalA,
            freqBalB = fBalB,
            pwBalA = pBalA,
            pwBalB = pBalB,
            durationMinutes = durationMin,
            rampMs = rampMs,
            waveA = waveA,
            waveB = waveB,
            profileA = profA,
            profileB = profB,
            trackA = trackA,
            trackB = trackB,
            settingsA = setA,
            settingsB = setB,
            funscriptMapping = fsMap,
            audioConfigA = audA,
            audioConfigB = audB,
            audioMonitor = monitor,
            civetBlueKpa = civLow,
            civetRedKpa = civHigh,
            civetCooldownSec = civWait
        )
    }

    fun exportSessionJson(
        modeIndexPc: Int,
        limitA: Int,
        limitB: Int,
        freqBalA: Int,
        freqBalB: Int,
        pwBalA: Int,
        pwBalB: Int,
        durationMinutes: Int,
        rampMs: Int,
        waveA: Wave,
        waveB: Wave,
        profileA: RangeProfile,
        profileB: RangeProfile,
        trackA: List<SequenceSegment>,
        trackB: List<SequenceSegment>,
        settingsA: ChannelSettings,
        settingsB: ChannelSettings,
        funscriptMapping: ScriptMapping,
        audioA: AudioChannelConfig,
        audioB: AudioChannelConfig,
        audioMonitor: Boolean,
        civetBlueKpa: Double,
        civetRedKpa: Double,
        civetCooldownSec: Double
    ): JSONObject {
        val controls = JSONObject().apply {
            put("duration_ms", durationMinutes * 60_000L)
            put("ramp_ms", rampMs)
            put("mode", modeIndexPc)
            put("edge_mode", 0)
            put("edge_low", civetBlueKpa)
            put("edge_high", civetRedKpa)
            put("edge_wait", civetCooldownSec)
            put("audio_mode", 1) // 1 = file mode
            put("control_0", limitA)
            put("control_1", limitB)
            put("control_2", freqBalA)
            put("control_3", freqBalB)
            put("control_4", pwBalA)
            put("control_5", pwBalB)
            for ((idx, cfg) in listOf(audioA, audioB).withIndex()) {
                put("audio_${idx}_band", cfg.band)
                put("audio_${idx}_map", cfg.mapMode)
                put("audio_${idx}_gain", cfg.gain)
                put("audio_${idx}_gate", cfg.gatePercent)
                put("audio_${idx}_release", cfg.releaseMs)
                put("audio_${idx}_quiet", cfg.quietPeriodMs)
                put("audio_${idx}_loud", cfg.loudPeriodMs)
            }
        }
        val seqDoc = IntensityTracks.exportTracksJson(trackA, trackB)
        return JSONObject().apply {
            put("format", "coyote-th-session")
            put("version", 1)
            put("controls", controls)
            put("waves", JSONArray().apply {
                put(waveA.toJsonObject())
                put(waveB.toJsonObject())
            })
            put("tracks", seqDoc.getJSONObject("tracks"))
            put("profiles", JSONArray().apply {
                put(profileA.toPcJsonOrNull())
                put(profileB.toPcJsonOrNull())
            })
            put("channels", JSONArray().apply {
                put(settingsA.toPcJson())
                put(settingsB.toPcJson())
            })
            put("audio_monitor", audioMonitor)
            put("audio_mode_separate", true)
            put("funscript", JSONObject().apply {
                put("path", "")
                put("options", funscriptMapping.toPcJson())
            })
        }
    }
}
