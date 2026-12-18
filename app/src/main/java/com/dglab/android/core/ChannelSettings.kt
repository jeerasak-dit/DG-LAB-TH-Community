package com.dglab.android.core

import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class ChannelSettings(
    val mode: String = "complex",
    val comfort: Int = 80,
    val absolute: Int = 100,
    val heatUp: Int = 20,
    val heatDown: Int = 10,
    val heatDelay: Int = 3,
    val heatHold: Int = 60,
    val adaptive: Boolean = false,
    val adaptiveMax: Int = 20,
    val adaptiveScope: Int = 3,
    val adaptiveUp: Int = 20,
    val adaptiveDown: Int = 20,
    val warmup: Boolean = true,
    val warmLow: Int = 10,
    val warmHigh: Int = 60,
    val cooldown: Boolean = true,
    val coolDelay: Int = 10,
    val coolLow: Int = 60,
    val coolHigh: Int = 10,
    val auto: Boolean = false,
    val autoMax: Int = 10,
    val autoMinTime: Int = 20,
    val autoMaxTime: Int = 40,
    val autoRandom: Boolean = false,
    val restore: Boolean = false,
    val restoreTime: Int = 60,
    val variation: Boolean = false,
    val variationMode: String = "classic",
    val variationMin: Int = 1,
    val variationMax: Int = 10,
    val intervalMin: Int = 20,
    val intervalMax: Int = 40,
    val intervalRandom: Boolean = true,
    val variationDurationMin: Int = 30,
    val variationDurationMax: Int = 180,
    val durationRandom: Boolean = false,
    val variationCurve: String = "0,25,50,75,100,75,50,25,0",
    val overrideWave: Wave? = null,
    val delay: Boolean = false,
    val delaySeconds: Int = 60,
    val stopTimer: Boolean = false,
    val stopSeconds: Int = 60,
    val intermittent: Boolean = false,
    val workMin: Int = 10,
    val workMax: Int = 30,
    val workRandom: Boolean = true,
    val pauseMin: Int = 10,
    val pauseMax: Int = 30,
    val pauseRandom: Boolean = true
) {
    fun parsedCurve(): List<Int> {
        val vals = variationCurve.split(",").mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 100) }
        return if (vals.size >= 2) vals else listOf(0, 50, 100, 50, 0)
    }

    fun toPcJson(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("comfort", comfort)
        put("absolute", absolute)
        put("heat_up", heatUp)
        put("heat_down", heatDown)
        put("heat_delay", heatDelay)
        put("heat_hold", heatHold)
        put("adaptive", adaptive)
        put("adaptive_max", adaptiveMax)
        put("adaptive_scope", adaptiveScope)
        put("adaptive_up", adaptiveUp)
        put("adaptive_down", adaptiveDown)
        put("warmup", warmup)
        put("warm_low", warmLow)
        put("warm_high", warmHigh)
        put("cooldown", cooldown)
        put("cool_delay", coolDelay)
        put("cool_low", coolLow)
        put("cool_high", coolHigh)
        put("auto", auto)
        put("auto_max", autoMax)
        put("auto_min_time", autoMinTime)
        put("auto_max_time", autoMaxTime)
        put("auto_random", autoRandom)
        put("restore", restore)
        put("restore_time", restoreTime)
        put("variation", variation)
        put("variation_mode", variationMode)
        put("variation_min", variationMin)
        put("variation_max", variationMax)
        put("interval_min", intervalMin)
        put("interval_max", intervalMax)
        put("interval_random", intervalRandom)
        put("variation_duration_min", variationDurationMin)
        put("variation_duration_max", variationDurationMax)
        put("duration_random", durationRandom)
        put("variation_curve", variationCurve)
        if (overrideWave != null) put("override_wave", overrideWave.toJsonObject()) else put("override_wave", JSONObject.NULL)
        put("delay", delay)
        put("delay_seconds", delaySeconds)
        put("stop_timer", stopTimer)
        put("stop_seconds", stopSeconds)
        put("intermittent", intermittent)
        put("work_min", workMin)
        put("work_max", workMax)
        put("work_random", workRandom)
        put("pause_min", pauseMin)
        put("pause_max", pauseMax)
        put("pause_random", pauseRandom)
    }

    companion object {
        fun androidDefault(channel: Int): ChannelSettings =
            if (channel == 1) ChannelSettings(comfort = 100, absolute = 200, heatUp = 10, heatDelay = 1, heatHold = 30)
            else ChannelSettings()

        fun fromJson(obj: JSONObject, library: List<Wave> = emptyList(), fallback: ChannelSettings = ChannelSettings()): ChannelSettings {
            fun str(snake: String, camel: String, def: String) =
                when {
                    obj.has(snake) && !obj.isNull(snake) -> obj.optString(snake, def)
                    obj.has(camel) && !obj.isNull(camel) -> obj.optString(camel, def)
                    else -> def
                }
            fun num(snake: String, camel: String, def: Int) =
                when {
                    obj.has(snake) && !obj.isNull(snake) -> obj.optInt(snake, def)
                    obj.has(camel) && !obj.isNull(camel) -> obj.optInt(camel, def)
                    else -> def
                }
            fun flag(snake: String, camel: String, def: Boolean) =
                when {
                    obj.has(snake) && !obj.isNull(snake) -> obj.optBoolean(snake, def)
                    obj.has(camel) && !obj.isNull(camel) -> obj.optBoolean(camel, def)
                    else -> def
                }

            val rawOverride = when {
                obj.has("override_wave") && !obj.isNull("override_wave") -> obj.get("override_wave")
                obj.has("overrideWave") && !obj.isNull("overrideWave") -> obj.get("overrideWave")
                else -> null
            }
            val ovWave = rawOverride?.let { runCatching { Wave.fromJsonAny(it, library) }.getOrNull() }

            val absLim = num("absolute", "absolute", fallback.absolute).coerceIn(1, 200)
            val comfLim = num("comfort", "comfort", fallback.comfort).coerceIn(1, absLim)
            val warmLo = num("warm_low", "warmLow", fallback.warmLow).coerceIn(5, 120)
            val warmHi = num("warm_high", "warmHigh", fallback.warmHigh).coerceIn(warmLo, 120)
            val coolHi = num("cool_high", "coolHigh", fallback.coolHigh).coerceIn(5, 120)
            val coolLo = num("cool_low", "coolLow", fallback.coolLow).coerceIn(coolHi, 120)
            val autoLo = num("auto_min_time", "autoMinTime", fallback.autoMinTime).coerceIn(1, 1200)
            val autoHi = num("auto_max_time", "autoMaxTime", fallback.autoMaxTime).coerceIn(autoLo, 1200)
            val varMin = num("variation_min", "variationMin", fallback.variationMin).coerceIn(1, 50)
            val varMax = num("variation_max", "variationMax", fallback.variationMax).coerceIn(varMin, 50)
            val intMin = num("interval_min", "intervalMin", fallback.intervalMin).coerceIn(1, 3600)
            val intMax = num("interval_max", "intervalMax", fallback.intervalMax).coerceIn(intMin, 3600)
            val vdMin = num("variation_duration_min", "variationDurationMin", fallback.variationDurationMin).coerceIn(1, 3600)
            val vdMax = num("variation_duration_max", "variationDurationMax", fallback.variationDurationMax).coerceIn(vdMin, 3600)
            val wMin = num("work_min", "workMin", fallback.workMin).coerceIn(1, 3600)
            val wMax = num("work_max", "workMax", fallback.workMax).coerceIn(wMin, 3600)
            val pMin = num("pause_min", "pauseMin", fallback.pauseMin).coerceIn(1, 3600)
            val pMax = num("pause_max", "pauseMax", fallback.pauseMax).coerceIn(pMin, 3600)

            val modeStr = str("mode", "mode", fallback.mode).let { if (it in listOf("simple", "complex")) it else "complex" }
            val vModeStr = str("variation_mode", "variationMode", fallback.variationMode).let { if (it in listOf("classic", "rhythm")) it else "classic" }

            return ChannelSettings(
                mode = modeStr,
                comfort = comfLim,
                absolute = absLim,
                heatUp = num("heat_up", "heatUp", fallback.heatUp).coerceIn(1, 3600),
                heatDown = num("heat_down", "heatDown", fallback.heatDown).coerceIn(1, 3600),
                heatDelay = num("heat_delay", "heatDelay", fallback.heatDelay).coerceIn(1, 3600),
                heatHold = num("heat_hold", "heatHold", fallback.heatHold).coerceIn(1, 3600),
                adaptive = flag("adaptive", "adaptive", fallback.adaptive),
                adaptiveMax = num("adaptive_max", "adaptiveMax", fallback.adaptiveMax).coerceIn(0, 200),
                adaptiveScope = num("adaptive_scope", "adaptiveScope", fallback.adaptiveScope).coerceIn(1, 3),
                adaptiveUp = num("adaptive_up", "adaptiveUp", fallback.adaptiveUp).coerceIn(1, 3600),
                adaptiveDown = num("adaptive_down", "adaptiveDown", fallback.adaptiveDown).coerceIn(1, 3600),
                warmup = flag("warmup", "warmup", fallback.warmup),
                warmLow = warmLo,
                warmHigh = warmHi,
                cooldown = flag("cooldown", "cooldown", fallback.cooldown),
                coolDelay = num("cool_delay", "coolDelay", fallback.coolDelay).coerceIn(1, 120),
                coolLow = coolLo,
                coolHigh = coolHi,
                auto = flag("auto", "auto", fallback.auto),
                autoMax = num("auto_max", "autoMax", fallback.autoMax).coerceIn(1, 200),
                autoMinTime = autoLo,
                autoMaxTime = autoHi,
                autoRandom = flag("auto_random", "autoRandom", fallback.autoRandom),
                restore = flag("restore", "restore", fallback.restore),
                restoreTime = num("restore_time", "restoreTime", fallback.restoreTime).coerceIn(1, 1200),
                variation = flag("variation", "variation", fallback.variation),
                variationMode = vModeStr,
                variationMin = varMin,
                variationMax = varMax,
                intervalMin = intMin,
                intervalMax = intMax,
                intervalRandom = flag("interval_random", "intervalRandom", fallback.intervalRandom),
                variationDurationMin = vdMin,
                variationDurationMax = vdMax,
                durationRandom = flag("duration_random", "durationRandom", fallback.durationRandom),
                variationCurve = str("variation_curve", "variationCurve", fallback.variationCurve),
                overrideWave = ovWave,
                delay = flag("delay", "delay", fallback.delay),
                delaySeconds = num("delay_seconds", "delaySeconds", fallback.delaySeconds).coerceIn(1, 86400),
                stopTimer = flag("stop_timer", "stopTimer", fallback.stopTimer),
                stopSeconds = num("stop_seconds", "stopSeconds", fallback.stopSeconds).coerceIn(1, 86400),
                intermittent = flag("intermittent", "intermittent", fallback.intermittent),
                workMin = wMin,
                workMax = wMax,
                workRandom = flag("work_random", "workRandom", fallback.workRandom),
                pauseMin = pMin,
                pauseMax = pMax,
                pauseRandom = flag("pause_random", "pauseRandom", fallback.pauseRandom)
            )
        }
    }
}

data class ChannelStepResult(
    val level: Int,
    val frame: ByteArray,
    val activeLimit: Int,
    val heatPercent: Int,
    val warmPercent: Int,
    val extra: Int,
    val variation: Int,
    val gated: Boolean
)

class ChannelRuntime(
    var settings: ChannelSettings,
    var hardLimit: Int,
    private val rng: Random = Random.Default
) {
    private var scale: Double = if (settings.warmup) 0.0 else 1.0
    private var heat: Double = 0.0
    private var hold: Double = 0.0
    private var idle: Double = 0.0
    private var heatBelow: Double = 0.0
    private var adapt: Int = 0
    private var adaptUp: Double = 0.0
    private var adaptDown: Double = 0.0
    private var extra: Int = 0
    private var autoTime: Double = 0.0
    private var restoreTime: Double = 0.0
    private var autoNext: Int = pick(settings.autoMinTime, settings.autoMaxTime, settings.autoRandom)
    private var variationWait: Double = 0.0
    private var variationEnd: Double = 0.0
    private var variationStart: Double = 0.0
    private var variationValue: Int = 0
    private var variationNext: Int = pick(settings.intervalMin, settings.intervalMax, settings.intervalRandom)
    private var work: Boolean = true
    private var switchAt: Int? = null

    private fun pick(low: Int, high: Int, randomized: Boolean): Int {
        val lo = min(low, high).coerceAtLeast(1)
        val hi = max(low, high).coerceAtLeast(lo)
        return if (randomized && hi > lo) rng.nextInt(lo, hi + 1) else lo
    }

    fun step(inputFrame: ByteArray, target: Int, elapsed: Double, dt: Double = 0.1): ChannelStepResult {
        val s = settings
        val safeTarget = target.coerceIn(0, hardLimit.coerceIn(0, 200))
        val local = elapsed - if (s.delay) s.delaySeconds else 0
        var gated = local < 0 || (s.stopTimer && local >= s.stopSeconds)

        if (s.intermittent && local >= 0) {
            if (switchAt == null) switchAt = pick(s.workMin, s.workMax, s.workRandom)
            while (local >= (switchAt ?: 0)) {
                work = !work
                val add = if (work) pick(s.workMin, s.workMax, s.workRandom) else pick(s.pauseMin, s.pauseMax, s.pauseRandom)
                switchAt = (switchAt ?: 0) + add
            }
            gated = gated || !work
        }

        var frame = if (gated) CoreProtocol.SILENT else CoreProtocol.validateFrame(inputFrame)
        val hasPulse = (4..7).any { (frame[it].toInt() and 0xFF) > 0 }
        val emitting = hasPulse && safeTarget > 0 && !gated
        idle = if (emitting) 0.0 else idle + dt

        if (s.adaptive) {
            if (emitting) {
                adaptDown = 0.0
                adaptUp += dt
                while (adaptUp + 1e-9 >= s.adaptiveUp) {
                    adaptUp -= s.adaptiveUp
                    adapt = min(s.adaptiveMax, adapt + 1)
                }
            } else {
                adaptUp = 0.0
                adaptDown += dt
                while (adaptDown + 1e-9 >= s.adaptiveDown) {
                    adaptDown -= s.adaptiveDown
                    adapt = max(0, adapt - 1)
                }
            }
        }

        if (s.auto) {
            if (emitting) {
                restoreTime = 0.0
                autoTime += dt
                if (autoTime + 1e-9 >= autoNext && extra < s.autoMax) {
                    autoTime -= autoNext
                    extra += 1
                    autoNext = pick(s.autoMinTime, s.autoMaxTime, s.autoRandom)
                }
            } else if (s.restore && extra > 0) {
                restoreTime += dt
                if (restoreTime + 1e-9 >= s.restoreTime) {
                    restoreTime -= s.restoreTime
                    extra -= 1
                    autoTime = 0.0
                }
            }
        }

        var variation = 0
        if (s.variation && !gated && safeTarget > 0) {
            if (elapsed >= variationEnd) {
                if (emitting) variationWait += dt
                if (variationWait + 1e-9 >= variationNext) {
                    variationWait = 0.0
                    variationStart = elapsed
                    variationEnd = elapsed + pick(s.variationDurationMin, s.variationDurationMax, s.durationRandom)
                    val vmin = min(s.variationMin, s.variationMax)
                    val vmax = max(s.variationMin, s.variationMax)
                    variationValue = if (vmax > vmin) rng.nextInt(vmin, vmax + 1) else vmin
                    variationNext = pick(s.intervalMin, s.intervalMax, s.intervalRandom)
                }
            }
            if (elapsed < variationEnd) {
                val tick = max(0, ((elapsed - variationStart) * 10.0).toInt())
                variation = if (s.variationMode == "classic") {
                    variationValue
                } else {
                    val curve = s.parsedCurve()
                    val lo = curve.min()
                    val hi = curve.max()
                    val v = curve[tick % curve.size]
                    if (hi == lo) s.variationMax
                    else floor(s.variationMin + (v - lo).toDouble() / (hi - lo) * (s.variationMax - s.variationMin) + 0.5).toInt()
                }
                s.overrideWave?.let { frame = it.sample(tick) }
            }
        }

        val scope = if (s.mode == "simple") 2 else s.adaptiveScope
        val absLim = min(hardLimit, min(200, s.absolute + if ((scope and 2) != 0) adapt else 0))
        val comfLim = min(absLim, s.comfort + if ((scope and 1) != 0) adapt else 0)
        var requested = if (safeTarget > 0 && !gated) min(absLim, safeTarget + extra + variation) else 0

        if (s.mode == "complex") {
            if (hold > 0.0) {
                hold = max(0.0, hold - dt)
                heat = 100.0 * hold / s.heatHold.coerceAtLeast(1)
            } else if (emitting && requested > comfLim) {
                heatBelow = 0.0
                heat = min(100.0, heat + dt * 100.0 / s.heatUp.coerceAtLeast(1))
                if (heat >= 100.0 - 1e-7) hold = s.heatHold.toDouble()
            } else {
                heatBelow += dt
                if (heatBelow + 1e-9 >= s.heatDelay) {
                    heat = max(0.0, heat - dt * 100.0 / s.heatDown.coerceAtLeast(1))
                }
            }
        }

        val activeLimit = if (hold > 0.0 && s.mode == "complex") comfLim else absLim
        requested = min(requested, activeLimit)

        if (s.warmup) {
            if (emitting) {
                val secs = (s.warmLow + (s.warmHigh - s.warmLow) * requested / 200.0).coerceAtLeast(1.0)
                scale = min(1.0, scale + dt / secs)
            } else if (s.cooldown && idle >= s.coolDelay) {
                val secs = (s.coolHigh + (s.coolLow - s.coolHigh) * requested / 200.0).coerceAtLeast(1.0)
                scale = max(0.0, scale - dt / secs)
            }
        } else {
            scale = 1.0
        }

        val outFrame = if (requested == 0) {
            CoreProtocol.SILENT
        } else {
            ByteArray(8) { idx ->
                if (idx < 4) frame[idx]
                else ceil((frame[idx].toInt() and 0xFF) * scale).toInt().coerceIn(0, 100).toByte()
            }
        }

        return ChannelStepResult(
            level = requested,
            frame = outFrame,
            activeLimit = activeLimit,
            heatPercent = heat.toInt(),
            warmPercent = (scale * 100.0).toInt(),
            extra = extra,
            variation = variation,
            gated = gated
        )
    }
}
