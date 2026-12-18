package com.dglab.android.ble

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class CivetConfig(
    val source: String = "off", // "off", "live", "sim"
    val simulatedKpa: Double = 10.0,
    val blueLineKpa: Double = 15.0,
    val redLineKpa: Double = 17.0,
    val minGapKpa: Double = 0.3,
    val suddenRisePercent: Int = 0,
    val redHoldSeconds: Double = 0.0,
    val minCooldownSeconds: Double = 15.0,
    val recoveryHoldSeconds: Double = 2.0,
    val redDropAfterCooldownPercent: Double = 0.0,
    val blueFollowPercent: Double = 0.0,
    val leakPerHourKpa: Double = 0.0,
    val targetChannels: String = "A+B",
    val restLevelAPercent: Int = 0,
    val restLevelBPercent: Int = 0,
    val finalLevelAPercent: Int = 100,
    val finalLevelBPercent: Int = 100,
    val finalCountMin: Int = 0,
    val finalCountMax: Int = 0,
    val finalAfterSeconds: Double = 0.0,
    val stopAfterFinalSeconds: Double = 0.0
)

class CivetRulesEngine(var config: CivetConfig) {
    var low: Double = config.blueLineKpa
        private set
    var high: Double = config.redLineKpa
        private set
    var phase: String = "กำลังเล่น"
        private set
    var cooldownCount: Int = 0
        private set
    private var phaseSince: Double = 0.0
    private var crossedAt: Double? = null
    private var prevStamp: Double? = null
    private var prevPressure: Double? = null
    private var compensatedAt: Double = 0.0
    private var targetFinalCount: Int = pickFinalCount(config)

    private fun pickFinalCount(c: CivetConfig): Int {
        if (c.finalCountMax > 0 && c.finalCountMax >= c.finalCountMin && c.finalCountMin >= 1) {
            return Random.nextInt(c.finalCountMin, c.finalCountMax + 1)
        }
        return c.finalCountMin
    }

    fun reset(newConfig: CivetConfig = config) {
        config = newConfig
        low = newConfig.blueLineKpa
        high = max(low + newConfig.minGapKpa, newConfig.redLineKpa)
        phase = "กำลังเล่น"
        cooldownCount = 0
        phaseSince = 0.0
        crossedAt = null
        prevStamp = null
        prevPressure = null
        compensatedAt = 0.0
        targetFinalCount = pickFinalCount(newConfig)
    }

    fun isFinished(elapsed: Double): Boolean =
        phase == "ช่วงสุดท้าย" && config.stopAfterFinalSeconds > 0.0 && (elapsed - phaseSince) >= config.stopAfterFinalSeconds

    fun update(pressure: Double, stamp: Double, elapsed: Double) {
        val lastT = prevStamp
        if (lastT != null && stamp <= lastT) return
        val lastP = prevPressure
        val change = if (lastP == null) 0.0 else pressure - lastP
        prevStamp = stamp
        prevPressure = pressure

        val mins = ((elapsed - compensatedAt) / 60.0).toInt()
        if (config.leakPerHourKpa > 0.0 && mins > 0) {
            val corr = mins * config.leakPerHourKpa / 60.0
            low = max(0.0, low - corr)
            high = max(low + config.minGapKpa, high - corr)
            compensatedAt += mins * 60.0
        }

        if (phase == "พัก") {
            if (elapsed - phaseSince < config.minCooldownSeconds) return
            if (held(pressure <= low, stamp, config.recoveryHoldSeconds)) {
                enterPhase("กำลังเล่น", elapsed)
            }
            return
        }
        if (phase == "ช่วงสุดท้าย") return

        val spike = config.suddenRisePercent > 0 && pressure >= low &&
            change >= (high - low) * config.suddenRisePercent / 100.0
        val above = held(pressure >= high, stamp, config.redHoldSeconds)
        if (!(above || spike)) return

        val byCount = targetFinalCount > 0 && cooldownCount >= targetFinalCount
        val byTime = config.finalAfterSeconds > 0.0 && elapsed >= config.finalAfterSeconds
        if (byCount || byTime) {
            enterPhase("ช่วงสุดท้าย", elapsed)
        } else {
            cooldownCount += 1
            if (config.redDropAfterCooldownPercent > 0.0) {
                val drop = min(high - config.minGapKpa, high * config.redDropAfterCooldownPercent / 100.0)
                high -= drop
                low = max(0.0, min(high - config.minGapKpa, low - drop * config.blueFollowPercent / 100.0))
            }
            enterPhase("พัก", elapsed)
        }
    }

    fun channelFactor(channelIndex: Int): Double {
        if (config.source == "off") return 1.0
        val affected = (config.targetChannels == "A+B") ||
            (channelIndex == 0 && config.targetChannels == "A") ||
            (channelIndex == 1 && config.targetChannels == "B")
        if (!affected) return 1.0
        return when (phase) {
            "พัก" -> (if (channelIndex == 0) config.restLevelAPercent else config.restLevelBPercent) / 100.0
            "ช่วงสุดท้าย" -> (if (channelIndex == 0) config.finalLevelAPercent else config.finalLevelBPercent) / 100.0
            else -> 1.0
        }
    }

    private fun held(cond: Boolean, stamp: Double, reqSeconds: Double): Boolean {
        if (!cond) { crossedAt = null; return false }
        val start = crossedAt ?: stamp.also { crossedAt = it }
        return (stamp - start) >= reqSeconds
    }

    private fun enterPhase(next: String, elapsed: Double) {
        phase = next
        phaseSince = elapsed
        crossedAt = null
    }
}
