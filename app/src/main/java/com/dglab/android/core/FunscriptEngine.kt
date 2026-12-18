package com.dglab.android.core

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ScriptMapping(
    val scale: Double = 2.50,
    val motion: Double = 0.60,
    val pan: Double = 0.00, // 0.00 safe for 1 CH; 1.00 for 2 CH
    val window: Double = 0.12,
    val energy: Double = 0.15,
    val direction: Double = 0.10,
    val flip: Boolean = false,
    val normalize: Boolean = false,
    val lowHz: Double = 15.0,
    val highHz: Double = 100.0,
    val speed: Double = 1.0,
    val offset: Double = 0.0,
    val startAt: Double = 0.0
) {
    fun toPcJson(): JSONObject = JSONObject().apply {
        put("scale", scale)
        put("motion", motion)
        put("pan", pan)
        put("window", window)
        put("energy", energy)
        put("direction", direction)
        put("flip", flip)
        put("normalize", normalize)
        put("low_hz", lowHz)
        put("high_hz", highHz)
        put("speed", speed)
        put("offset", offset)
        put("start_at", startAt)
    }

    companion object {
        fun fromJson(obj: JSONObject?): ScriptMapping {
            if (obj == null) return ScriptMapping()
            val loHz = obj.optDouble("low_hz", obj.optDouble("lowHz", 15.0)).coerceIn(1.0, 100.0)
            val hiHz = obj.optDouble("high_hz", obj.optDouble("highHz", 100.0)).coerceIn(loHz, 100.0)
            return ScriptMapping(
                scale = obj.optDouble("scale", 2.50).coerceIn(0.1, 5.0),
                motion = obj.optDouble("motion", 0.60).coerceIn(0.0, 1.0),
                pan = obj.optDouble("pan", 0.00).coerceIn(0.0, 1.0),
                window = obj.optDouble("window", 0.12).coerceIn(0.01, 0.5),
                energy = obj.optDouble("energy", 0.15).coerceIn(0.0, 1.0),
                direction = obj.optDouble("direction", 0.10).coerceIn(0.0, 1.0),
                flip = obj.optBoolean("flip", false),
                normalize = obj.optBoolean("normalize", false),
                lowHz = loHz,
                highHz = hiHz,
                speed = obj.optDouble("speed", 1.0).coerceIn(0.25, 3.0),
                offset = obj.optDouble("offset", 0.0).coerceIn(-60.0, 60.0),
                startAt = obj.optDouble("start_at", obj.optDouble("startAt", 0.0)).coerceIn(0.0, 21600.0)
            )
        }
    }
}

class MotionAxis(actions: List<Pair<Double, Double>>, normalize: Boolean, isMain: Boolean) {
    val times: DoubleArray = DoubleArray(actions.size) { actions[it].first }
    val positions: DoubleArray

    init {
        val raw = DoubleArray(actions.size) { actions[it].second }
        if (normalize && raw.isNotEmpty()) {
            if (isMain) {
                val lo = raw.min()
                val hi = raw.max()
                positions = if (hi > lo) DoubleArray(raw.size) { (raw[it] - lo) / (hi - lo) } else raw
            } else {
                val span = raw.maxOf { abs(it - 0.5) }
                positions = if (span > 0.0) DoubleArray(raw.size) { 0.5 + (raw[it] - 0.5) * 0.5 / span } else raw
            }
        } else {
            positions = raw
        }
    }

    fun state(t: Double, blend: Double): Pair<Double, Double> {
        if (times.isEmpty()) return 0.5 to 0.0
        if (t <= times.first()) return positions.first() to 0.0
        if (t >= times.last()) return positions.last() to 0.0
        var lo = 0
        var hi = times.size - 1
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= t) lo = mid else hi = mid
        }
        val dur = (times[lo + 1] - times[lo]).coerceAtLeast(1e-6)
        val u = ((t - times[lo]) / dur).coerceIn(0.0, 1.0)
        val delta = positions[lo + 1] - positions[lo]
        val frac = (1.0 - blend) * u + blend * u * u * (3.0 - 2.0 * u)
        val vel = delta * ((1.0 - blend) + blend * 6.0 * u * (1.0 - u)) / dur
        return (positions[lo] + delta * frac) to vel
    }
}

class FunscriptPlayer(
    val name: String,
    actionsMap: Map<String, List<Pair<Double, Double>>>,
    val mapping: ScriptMapping
) {
    private val axes: Map<String, MotionAxis> = actionsMap.mapValues { (k, v) ->
        MotionAxis(v, mapping.normalize, k == "L0")
    }
    private val primary: MotionAxis? = axes["L0"]
    val first: Double = axes.values.minOf { it.times.first() }
    val end: Double = axes.values.maxOf { it.times.last() }
    val duration: Double = ((end - mapping.offset - mapping.startAt) / mapping.speed.coerceAtLeast(0.25)).coerceAtLeast(0.0)
    private val weights: DoubleArray = DoubleArray(7) { idx ->
        val i = idx - 3
        exp(-0.5 * (i / 1.5) * (i / 1.5))
    }
    private val weightSum: Double = weights.sum()

    fun scriptPosition(elapsed: Double): Double =
        mapping.startAt + elapsed * mapping.speed + mapping.offset

    private fun samplePair(t: Double): Pair<Pair<Int, Int>, Pair<Int, Int>> {
        val at = scriptPosition(t)
        if (at < first || at >= end) return (10 to 0) to (10 to 0)
        val (pos, dir) = primary?.state(at, mapping.motion) ?: (0.5 to 0.0)
        var energySum = 0.0
        for (idx in 0 until 7) {
            val nearby = at + (idx - 3) * mapping.window / 6.0
            var axisSq = 0.0
            for (ax in axes.values) {
                val v = ax.state(nearby, mapping.motion).second
                axisSq += v * v
            }
            energySum += weights[idx] * (axisSq / axes.size.coerceAtLeast(1))
        }
        val activity = sqrt(energySum / weightSum) * mapping.scale
        val amp = activity / (1.0 + activity)
        val base = (1.0 - mapping.energy) * pos + mapping.energy * amp
        val dirSign = when {
            dir > 0.0 -> 1.0
            dir < 0.0 -> -1.0
            else -> 0.0
        }
        var shift = dirSign * mapping.direction * amp * 0.25
        if (mapping.flip) shift = -shift

        fun buildSide(side: Int): Pair<Int, Int> {
            val frac = (base + side * shift).coerceIn(0.0, 1.0)
            val hz = (mapping.lowHz + (mapping.highHz - mapping.lowHz) * frac).coerceIn(1.0, 100.0)
            val periodCode = CoreProtocol.frequencyCode((1000.0 / hz).roundToInt())
            val gain = (1.0 - mapping.pan) + mapping.pan * (0.5 + side * (pos - 0.5))
            val level = (100.0 * amp * gain).roundToInt().coerceIn(0, 100)
            return periodCode to level
        }
        return buildSide(-1) to buildSide(1)
    }

    fun frameAt(elapsed: Double): Pair<ByteArray, ByteArray> {
        val fA = ByteArray(8)
        val fB = ByteArray(8)
        for (j in 0 until 4) {
            val (sA, sB) = samplePair(elapsed + j * 0.025)
            fA[j] = sA.first.toByte()
            fA[4 + j] = sA.second.toByte()
            fB[j] = sB.first.toByte()
            fB[4 + j] = sB.second.toByte()
        }
        return fA to fB
    }

    companion object {
        private val SUPPORTED_AXES = setOf("L0", "L1", "L2", "R0", "R1", "R2")

        fun parseJson(jsonText: String): Map<String, List<Pair<Double, Double>>> {
            val root = JSONObject(jsonText.trim().removePrefix("\uFEFF"))
            val result = LinkedHashMap<String, List<Pair<Double, Double>>>()

            fun parseArray(arr: org.json.JSONArray): List<Pair<Double, Double>> {
                val map = sortedMapOf<Int, Double>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val at = obj.getInt("at").coerceIn(0, 21_600_000)
                    val pos = obj.getInt("pos").coerceIn(0, 100)
                    map[at] = pos / 100.0
                }
                require(map.size >= 2) { "Funscript ต้องมีจุดเวลาต่างกันอย่างน้อย 2 จุด" }
                return map.entries.map { (k, v) -> (k / 1000.0) to v }
            }

            if (root.has("actions")) {
                result["L0"] = parseArray(root.getJSONArray("actions"))
            }
            if (root.has("axes")) {
                val axesArr = root.getJSONArray("axes")
                for (i in 0 until axesArr.length()) {
                    val item = axesArr.getJSONObject(i)
                    val id = item.optString("id")
                    if (id in SUPPORTED_AXES && id !in result && item.has("actions")) {
                        result[id] = parseArray(item.getJSONArray("actions"))
                    }
                }
            }
            require(result.isNotEmpty()) { "ไม่พบแกนการเคลื่อนไหวที่รองรับในไฟล์ Funscript" }
            return result
        }
    }
}
