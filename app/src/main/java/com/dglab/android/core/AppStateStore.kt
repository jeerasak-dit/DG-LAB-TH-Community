package com.dglab.android.core

import android.content.Context
import com.dglab.android.ble.CivetConfig
import com.dglab.android.ble.LoveSpouseConfig
import com.dglab.android.ble.OpossumConfig
import com.dglab.android.ble.PawPrintRule
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PersistedAppState(
    val waves: List<Wave>? = null,
    val sequenceA: List<SequenceSegment>? = null,
    val sequenceB: List<SequenceSegment>? = null,
    val abSettingsA: ChannelSettings? = null,
    val abSettingsB: ChannelSettings? = null,
    val civetConfig: CivetConfig? = null,
    val loveConfig: LoveSpouseConfig? = null,
    val opossumConfig: OpossumConfig? = null,
    val pawRule: PawPrintRule? = null,
    val offlineRules: List<OfflineRule>? = null,
    val modeName: String? = null,
    val limitA: Int? = null,
    val limitB: Int? = null,
    val targetA: Int? = null,
    val targetB: Int? = null,
    val enabledA: Boolean? = null,
    val enabledB: Boolean? = null,
    val waveIndexA: Int? = null,
    val waveIndexB: Int? = null,
    val manualRangeA: RangeProfile? = null,
    val manualRangeB: RangeProfile? = null,
    val durationMinutes: Int? = null,
    val rampMs: Int? = null,
    val freqBalA: Int? = null,
    val freqBalB: Int? = null,
    val pwBalA: Int? = null,
    val pwBalB: Int? = null,
    val funscriptMapping: ScriptMapping? = null,
    val funscriptPhoneAudioSync: Boolean? = null,
    val funscriptSilenceThreshold: Int? = null,
    val audioSourceMode: String? = null,
    val audioMonitor: Boolean? = null,
    val audioConfigA: AudioChannelConfig? = null,
    val audioConfigB: AudioChannelConfig? = null,
    val showAllBle: Boolean? = null
)

object AppStateStore {
    private const val FILE_NAME = "dglab_autosave_v24.json"

    private fun rangeToJson(r: RangeProfile): JSONObject = JSONObject().apply {
        put("enabled", r.enabled)
        put("low", r.low)
        put("high", r.high)
        put("stepMs", r.stepMs)
        put("mode", r.mode)
    }

    private fun rangeFromJson(o: JSONObject?): RangeProfile? {
        if (o == null) return null
        return RangeProfile(
            enabled = o.optBoolean("enabled", false),
            low = o.optInt("low", 15).coerceIn(0, 200),
            high = o.optInt("high", 40).coerceIn(0, 200),
            stepMs = o.optInt("stepMs", 1500).coerceIn(100, 60000),
            mode = o.optString("mode", "triangle")
        )
    }

    private fun audioCfgToJson(c: AudioChannelConfig): JSONObject = JSONObject().apply {
        put("band", c.band)
        put("mapMode", c.mapMode)
        put("gain", c.gain)
        put("gatePercent", c.gatePercent)
        put("releaseMs", c.releaseMs)
        put("quietPeriodMs", c.quietPeriodMs)
        put("loudPeriodMs", c.loudPeriodMs)
    }

    private fun audioCfgFromJson(o: JSONObject?): AudioChannelConfig? {
        if (o == null) return null
        return AudioChannelConfig(
            band = o.optInt("band", 0).coerceIn(0, 3),
            mapMode = o.optInt("mapMode", 0).coerceIn(0, 2),
            gain = o.optDouble("gain", 1.5).coerceIn(0.2, 10.0),
            gatePercent = o.optInt("gatePercent", 5).coerceIn(0, 50),
            releaseMs = o.optInt("releaseMs", 250).coerceIn(50, 2000),
            quietPeriodMs = o.optInt("quietPeriodMs", 100).coerceIn(10, 1000),
            loudPeriodMs = o.optInt("loudPeriodMs", 10).coerceIn(10, 1000)
        )
    }

    private fun mappingToJson(m: ScriptMapping): JSONObject = JSONObject().apply {
        put("scale", m.scale)
        put("motion", m.motion)
        put("pan", m.pan)
        put("window", m.window)
        put("energy", m.energy)
        put("direction", m.direction)
        put("flip", m.flip)
        put("normalize", m.normalize)
        put("lowHz", m.lowHz)
        put("highHz", m.highHz)
        put("speed", m.speed)
        put("offset", m.offset)
        put("startAt", m.startAt)
    }

    private fun mappingFromJson(o: JSONObject?): ScriptMapping? {
        if (o == null) return null
        return ScriptMapping(
            scale = o.optDouble("scale", 2.5),
            motion = o.optDouble("motion", 0.6),
            pan = o.optDouble("pan", 0.0),
            window = o.optDouble("window", 0.12),
            energy = o.optDouble("energy", 0.15),
            direction = o.optDouble("direction", 0.10),
            flip = o.optBoolean("flip", false),
            normalize = o.optBoolean("normalize", false),
            lowHz = o.optDouble("lowHz", 15.0),
            highHz = o.optDouble("highHz", 100.0),
            speed = o.optDouble("speed", 1.0),
            offset = o.optDouble("offset", 0.0),
            startAt = o.optDouble("startAt", 0.0)
        )
    }

    private fun civetToJson(c: CivetConfig): JSONObject = JSONObject().apply {
        put("source", c.source)
        put("simulatedKpa", c.simulatedKpa)
        put("blueLineKpa", c.blueLineKpa)
        put("redLineKpa", c.redLineKpa)
        put("minGapKpa", c.minGapKpa)
        put("suddenRisePercent", c.suddenRisePercent)
        put("redHoldSeconds", c.redHoldSeconds)
        put("minCooldownSeconds", c.minCooldownSeconds)
        put("recoveryHoldSeconds", c.recoveryHoldSeconds)
        put("redDropAfterCooldownPercent", c.redDropAfterCooldownPercent)
        put("blueFollowPercent", c.blueFollowPercent)
        put("leakPerHourKpa", c.leakPerHourKpa)
        put("targetChannels", c.targetChannels)
        put("restLevelAPercent", c.restLevelAPercent)
        put("restLevelBPercent", c.restLevelBPercent)
        put("finalLevelAPercent", c.finalLevelAPercent)
        put("finalLevelBPercent", c.finalLevelBPercent)
        put("finalCountMin", c.finalCountMin)
        put("finalCountMax", c.finalCountMax)
        put("finalAfterSeconds", c.finalAfterSeconds)
        put("stopAfterFinalSeconds", c.stopAfterFinalSeconds)
    }

    private fun civetFromJson(o: JSONObject?): CivetConfig? {
        if (o == null) return null
        return CivetConfig(
            source = o.optString("source", "off"),
            simulatedKpa = o.optDouble("simulatedKpa", 10.0),
            blueLineKpa = o.optDouble("blueLineKpa", 15.0),
            redLineKpa = o.optDouble("redLineKpa", 17.0),
            minGapKpa = o.optDouble("minGapKpa", 0.3),
            suddenRisePercent = o.optInt("suddenRisePercent", 0),
            redHoldSeconds = o.optDouble("redHoldSeconds", 0.0),
            minCooldownSeconds = o.optDouble("minCooldownSeconds", 15.0),
            recoveryHoldSeconds = o.optDouble("recoveryHoldSeconds", 2.0),
            redDropAfterCooldownPercent = o.optDouble("redDropAfterCooldownPercent", 0.0),
            blueFollowPercent = o.optDouble("blueFollowPercent", 0.0),
            leakPerHourKpa = o.optDouble("leakPerHourKpa", 0.0),
            targetChannels = o.optString("targetChannels", "A+B"),
            restLevelAPercent = o.optInt("restLevelAPercent", 0),
            restLevelBPercent = o.optInt("restLevelBPercent", 0),
            finalLevelAPercent = o.optInt("finalLevelAPercent", 100),
            finalLevelBPercent = o.optInt("finalLevelBPercent", 100),
            finalCountMin = o.optInt("finalCountMin", 0),
            finalCountMax = o.optInt("finalCountMax", 0),
            finalAfterSeconds = o.optDouble("finalAfterSeconds", 0.0),
            stopAfterFinalSeconds = o.optDouble("stopAfterFinalSeconds", 0.0)
        )
    }

    private fun loveToJson(c: LoveSpouseConfig): JSONObject = JSONObject().apply {
        put("modelCode", c.modelCode)
        put("demoMode", c.demoMode)
        put("syncSource", c.syncSource)
        put("startWithAb", c.startWithAb)
        put("customMapping", c.customMapping)
        put("standardPattern", c.standardPattern)
        put("strengthPercent", c.strengthPercent)
        put("midThreshold", c.midThreshold)
        put("highThreshold", c.highThreshold)
        put("lowPattern", c.lowPattern)
        put("midPattern", c.midPattern)
        put("highPattern", c.highPattern)
        put("prefixMode", c.prefixMode)
        put("customPrefixHex", c.customPrefixHex)
        put("companyIdHex", c.companyIdHex)
    }

    private fun loveFromJson(o: JSONObject?): LoveSpouseConfig? {
        if (o == null) return null
        return LoveSpouseConfig(
            modelCode = o.optString("modelCode", "YCHT005"),
            demoMode = o.optBoolean("demoMode", false),
            syncSource = o.optString("syncSource", "solo"),
            startWithAb = o.optBoolean("startWithAb", false),
            customMapping = o.optBoolean("customMapping", false),
            standardPattern = o.optInt("standardPattern", 1),
            strengthPercent = o.optInt("strengthPercent", 35),
            midThreshold = o.optInt("midThreshold", 34),
            highThreshold = o.optInt("highThreshold", 67),
            lowPattern = o.optInt("lowPattern", 1),
            midPattern = o.optInt("midPattern", 4),
            highPattern = o.optInt("highPattern", 9),
            prefixMode = o.optString("prefixMode", "classic"),
            customPrefixHex = o.optString("customPrefixHex", com.dglab.android.ble.LoveSpouseAdvertiser.PREFIX_CLASSIC_HEX),
            companyIdHex = o.optString("companyIdHex", com.dglab.android.ble.LoveSpouseAdvertiser.DEFAULT_COMPANY_ID_HEX)
        )
    }

    private fun opossumToJson(c: OpossumConfig): JSONObject = JSONObject().apply {
        put("source", c.source)
        put("levelA", c.levelA)
        put("levelB", c.levelB)
        put("pulseScaleA", c.pulseScaleA)
        put("pulseScaleB", c.pulseScaleB)
        put("homeStopsAll", c.homeStopsAll)
    }

    private fun opossumFromJson(o: JSONObject?): OpossumConfig? {
        if (o == null) return null
        return OpossumConfig(
            source = o.optString("source", "manual"),
            levelA = o.optInt("levelA", 50),
            levelB = o.optInt("levelB", 50),
            pulseScaleA = o.optInt("pulseScaleA", 100),
            pulseScaleB = o.optInt("pulseScaleB", 100),
            homeStopsAll = o.optBoolean("homeStopsAll", true)
        )
    }

    private fun pawToJson(r: PawPrintRule): JSONObject = JSONObject().apply {
        put("armed", r.armed)
        put("eventId", r.eventId)
        put("pauseCoyoteA", r.pauseCoyoteA)
        put("pauseCoyoteB", r.pauseCoyoteB)
        put("stopAll", r.stopAll)
        put("civetCondition", r.civetCondition)
        put("civetThresholdKpa", r.civetThresholdKpa)
    }

    private fun pawFromJson(o: JSONObject?): PawPrintRule? {
        if (o == null) return null
        return PawPrintRule(
            armed = o.optBoolean("armed", false),
            eventId = o.optInt("eventId", 0),
            pauseCoyoteA = o.optBoolean("pauseCoyoteA", false),
            pauseCoyoteB = o.optBoolean("pauseCoyoteB", false),
            stopAll = o.optBoolean("stopAll", false),
            civetCondition = o.optInt("civetCondition", 0),
            civetThresholdKpa = o.optDouble("civetThresholdKpa", 17.0)
        )
    }

    private fun rulesToJson(list: List<OfflineRule>): JSONArray = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("event", r.event)
                put("civetThresholdKpa", r.civetThresholdKpa)
                put("action", if (r.action == "Mute") "เงียบ" else r.action)
                put("channel", r.channel)
                put("waveName", r.waveName)
                put("cooldownMs", r.cooldownMs)
                put("priority", r.priority)
                put("modeCondition", r.modeCondition)
                put("enabled", r.enabled)
            })
        }
    }

    private fun rulesFromJson(arr: JSONArray?): List<OfflineRule>? {
        if (arr == null) return null
        val out = ArrayList<OfflineRule>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val act = o.optString("action", "STOP")
            out.add(
                OfflineRule(
                    id = o.optLong("id", System.currentTimeMillis() + i),
                    name = o.optString("name", "กฎใหม่"),
                    event = o.optString("event", "Opossum HOME"),
                    civetThresholdKpa = o.optDouble("civetThresholdKpa", 18.0),
                    action = if (act == "Mute") "เงียบ" else act,
                    channel = o.optString("channel", "A+B"),
                    waveName = o.optString("waveName", "ร่มเงา"),
                    cooldownMs = o.optLong("cooldownMs", 500L),
                    priority = o.optInt("priority", 50),
                    modeCondition = o.optString("modeCondition", "ทุกโหมดขณะเล่น"),
                    enabled = o.optBoolean("enabled", true)
                )
            )
        }
        return out
    }

    fun save(context: Context, state: PersistedAppState) {
        runCatching {
            val root = JSONObject()
            state.waves?.let { list ->
                val arr = JSONArray()
                list.forEach { w -> arr.put(w.toJsonObject()) }
                root.put("waves", arr)
            }
            if (state.sequenceA != null || state.sequenceB != null) {
                root.put(
                    "tracks",
                    IntensityTracks.exportTracksJson(
                        state.sequenceA.orEmpty(),
                        state.sequenceB.orEmpty()
                    )
                )
            }
            state.abSettingsA?.let { root.put("abA", it.toPcJson()) }
            state.abSettingsB?.let { root.put("abB", it.toPcJson()) }
            state.civetConfig?.let { root.put("civet", civetToJson(it)) }
            state.loveConfig?.let { root.put("love", loveToJson(it)) }
            state.opossumConfig?.let { root.put("opossum", opossumToJson(it)) }
            state.pawRule?.let { root.put("paw", pawToJson(it)) }
            state.offlineRules?.let { root.put("offlineRules", rulesToJson(it)) }

            state.modeName?.let { root.put("modeName", it) }
            state.limitA?.let { root.put("limitA", it) }
            state.limitB?.let { root.put("limitB", it) }
            state.targetA?.let { root.put("targetA", it) }
            state.targetB?.let { root.put("targetB", it) }
            state.enabledA?.let { root.put("enabledA", it) }
            state.enabledB?.let { root.put("enabledB", it) }
            state.waveIndexA?.let { root.put("waveIndexA", it) }
            state.waveIndexB?.let { root.put("waveIndexB", it) }
            state.manualRangeA?.let { root.put("manualRangeA", rangeToJson(it)) }
            state.manualRangeB?.let { root.put("manualRangeB", rangeToJson(it)) }
            state.durationMinutes?.let { root.put("durationMinutes", it) }
            state.rampMs?.let { root.put("rampMs", it) }
            state.freqBalA?.let { root.put("freqBalA", it) }
            state.freqBalB?.let { root.put("freqBalB", it) }
            state.pwBalA?.let { root.put("pwBalA", it) }
            state.pwBalB?.let { root.put("pwBalB", it) }
            state.funscriptMapping?.let { root.put("funscriptMapping", mappingToJson(it)) }
            state.funscriptPhoneAudioSync?.let { root.put("funscriptPhoneAudioSync", it) }
            state.funscriptSilenceThreshold?.let { root.put("funscriptSilenceThreshold", it) }
            state.audioSourceMode?.let { root.put("audioSourceMode", it) }
            state.audioMonitor?.let { root.put("audioMonitor", it) }
            state.audioConfigA?.let { root.put("audioConfigA", audioCfgToJson(it)) }
            state.audioConfigB?.let { root.put("audioConfigB", audioCfgToJson(it)) }
            state.showAllBle?.let { root.put("showAllBle", it) }

            val target = File(context.filesDir, FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }
    }

    fun load(context: Context, fallbackWaves: List<Wave>): PersistedAppState? {
        val f = File(context.filesDir, FILE_NAME)
        if (!f.exists()) return null
        return runCatching {
            val root = JSONObject(f.readText(Charsets.UTF_8))
            val waves = root.optJSONArray("waves")?.let { arr ->
                val list = ArrayList<Wave>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    runCatching { Wave.fromJsonObject(obj, fallbackWaves) }.getOrNull()?.let { list.add(it) }
                }
                if (list.isNotEmpty()) list else null
            }
            val activeLib = waves ?: fallbackWaves
            val tracksPair = root.optJSONObject("tracks")?.let { tObj ->
                runCatching { IntensityTracks.readTracksJson(tObj, activeLib) }.getOrNull()
            }
            val abA = root.optJSONObject("abA")?.let { obj -> ChannelSettings.fromJson(obj, activeLib, ChannelSettings.androidDefault(0)) }
            val abB = root.optJSONObject("abB")?.let { obj -> ChannelSettings.fromJson(obj, activeLib, ChannelSettings.androidDefault(1)) }

            PersistedAppState(
                waves = waves,
                sequenceA = tracksPair?.first,
                sequenceB = tracksPair?.second,
                abSettingsA = abA,
                abSettingsB = abB,
                civetConfig = civetFromJson(root.optJSONObject("civet")),
                loveConfig = loveFromJson(root.optJSONObject("love")),
                opossumConfig = opossumFromJson(root.optJSONObject("opossum")),
                pawRule = pawFromJson(root.optJSONObject("paw")),
                offlineRules = rulesFromJson(root.optJSONArray("offlineRules")),
                modeName = if (root.has("modeName")) root.optString("modeName") else null,
                limitA = if (root.has("limitA")) root.optInt("limitA") else null,
                limitB = if (root.has("limitB")) root.optInt("limitB") else null,
                targetA = if (root.has("targetA")) root.optInt("targetA") else null,
                targetB = if (root.has("targetB")) root.optInt("targetB") else null,
                enabledA = if (root.has("enabledA")) root.optBoolean("enabledA") else null,
                enabledB = if (root.has("enabledB")) root.optBoolean("enabledB") else null,
                waveIndexA = if (root.has("waveIndexA")) root.optInt("waveIndexA") else null,
                waveIndexB = if (root.has("waveIndexB")) root.optInt("waveIndexB") else null,
                manualRangeA = rangeFromJson(root.optJSONObject("manualRangeA")),
                manualRangeB = rangeFromJson(root.optJSONObject("manualRangeB")),
                durationMinutes = if (root.has("durationMinutes")) root.optInt("durationMinutes") else null,
                rampMs = if (root.has("rampMs")) root.optInt("rampMs") else null,
                freqBalA = if (root.has("freqBalA")) root.optInt("freqBalA") else null,
                freqBalB = if (root.has("freqBalB")) root.optInt("freqBalB") else null,
                pwBalA = if (root.has("pwBalA")) root.optInt("pwBalA") else null,
                pwBalB = if (root.has("pwBalB")) root.optInt("pwBalB") else null,
                funscriptMapping = mappingFromJson(root.optJSONObject("funscriptMapping")),
                funscriptPhoneAudioSync = if (root.has("funscriptPhoneAudioSync")) root.optBoolean("funscriptPhoneAudioSync") else null,
                funscriptSilenceThreshold = if (root.has("funscriptSilenceThreshold")) root.optInt("funscriptSilenceThreshold") else null,
                audioSourceMode = if (root.has("audioSourceMode")) root.optString("audioSourceMode") else null,
                audioMonitor = if (root.has("audioMonitor")) root.optBoolean("audioMonitor") else null,
                audioConfigA = audioCfgFromJson(root.optJSONObject("audioConfigA")),
                audioConfigB = audioCfgFromJson(root.optJSONObject("audioConfigB")),
                showAllBle = if (root.has("showAllBle")) root.optBoolean("showAllBle") else null
            )
        }.getOrNull()
    }
}
