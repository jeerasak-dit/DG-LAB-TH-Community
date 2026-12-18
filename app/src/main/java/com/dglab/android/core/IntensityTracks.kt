package com.dglab.android.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class RangeProfile(
    val enabled: Boolean = false,
    val low: Int = 10,
    val high: Int = 50,
    val stepMs: Int = 1000,
    val mode: String = "hold" // "hold", "triangle", "restart"
) {
    fun levelAt(elapsedSeconds: Double): Double {
        val lo = low.coerceIn(0, 200)
        val hi = high.coerceIn(lo, 200)
        val span = (hi - lo).toDouble()
        if (span <= 0.0) return lo.toDouble()
        val rate = 1000.0 / stepMs.coerceIn(1, 60000)
        var dist = elapsedSeconds.coerceAtLeast(0.0) * rate
        dist = when (mode) {
            "triangle" -> span - abs(span - (dist % (2.0 * span)))
            "restart" -> {
                val m = dist % span
                if (m == 0.0 && elapsedSeconds > 0.0) span else m
            }
            else -> min(span, dist)
        }
        return lo + dist
    }

    fun toPcJsonOrNull(): Any = if (!enabled) JSONObject.NULL else JSONObject().apply {
        put("low", low)
        put("high", high)
        put("step_ms", stepMs)
        put("mode", mode)
    }

    companion object {
        fun fromJson(obj: JSONObject?): RangeProfile {
            if (obj == null) return RangeProfile(enabled = false)
            val lo = obj.optInt("low", 10).coerceIn(0, 200)
            val hi = obj.optInt("high", 50).coerceIn(lo, 200)
            val step = when {
                obj.has("step_ms") -> obj.optInt("step_ms", 1000)
                obj.has("rate") -> (1000.0 / obj.optDouble("rate", 1.0).coerceAtLeast(0.1)).roundToInt()
                else -> 1000
            }.coerceIn(1, 60000)
            val m = obj.optString("mode", "hold").let { if (it in listOf("hold", "triangle", "restart")) it else "hold" }
            return RangeProfile(enabled = true, low = lo, high = hi, stepMs = step, mode = m)
        }
    }
}

data class SequenceSegment(
    val wave: Wave,
    val durationSeconds: Double,
    val range: RangeProfile = RangeProfile()
)

object IntensityTracks {
    fun sample(track: List<SequenceSegment>, elapsedSeconds: Double): Triple<Wave, Double, RangeProfile>? {
        if (track.isEmpty()) return null
        val total = track.sumOf { it.durationSeconds.coerceAtLeast(0.1) }
        var phase = elapsedSeconds % total
        for (seg in track) {
            val dur = seg.durationSeconds.coerceAtLeast(0.1)
            if (phase < dur) return Triple(seg.wave, phase, seg.range)
            phase -= dur
        }
        val last = track.last()
        return Triple(last.wave, 0.0, last.range)
    }

    fun readTracksJson(root: JSONObject, library: List<Wave>): Pair<List<SequenceSegment>, List<SequenceSegment>> {
        val format = root.optString("format", "")
        val version = root.optInt("version", 2)

        fun parseTrackArray(arr: JSONArray?): List<SequenceSegment> {
            if (arr == null) return emptyList()
            val out = ArrayList<SequenceSegment>(min(arr.length(), 100))
            for (i in 0 until min(arr.length(), 100)) {
                val row = arr.optJSONObject(i) ?: continue
                val waveRaw = if (row.has("wave") && !row.isNull("wave")) row.get("wave") else null
                val wave = Wave.fromJsonAny(waveRaw, library)
                val sec = row.optDouble("seconds", 10.0).coerceIn(0.001, 3600.0)
                val prof = if (row.has("profile") && !row.isNull("profile")) {
                    RangeProfile.fromJson(row.optJSONObject("profile"))
                } else RangeProfile(enabled = false)
                out.add(SequenceSegment(wave, sec, prof))
            }
            return out
        }

        if (format == "coyote-th-sequence" && version == 1 && root.has("segments")) {
            val segs = root.getJSONArray("segments")
            val listA = ArrayList<SequenceSegment>()
            val listB = ArrayList<SequenceSegment>()
            for (i in 0 until min(segs.length(), 100)) {
                val row = segs.getJSONObject(i)
                val sec = row.optDouble("seconds", 10.0).coerceIn(0.001, 3600.0)
                if (row.has("a") && !row.isNull("a")) listA.add(SequenceSegment(Wave.fromJsonAny(row.get("a"), library), sec))
                if (row.has("b") && !row.isNull("b")) listB.add(SequenceSegment(Wave.fromJsonAny(row.get("b"), library), sec))
            }
            return listA to listB
        }

        val tracksObj = root.optJSONObject("tracks")
        if (tracksObj != null) {
            return parseTrackArray(tracksObj.optJSONArray("a")) to parseTrackArray(tracksObj.optJSONArray("b"))
        }

        error("ไม่พบโครงสร้างลำดับ A/B ที่รองรับ (รองรับ coyote-th-sequence v1/v2 และ session.json)")
    }

    fun exportTracksJson(trackA: List<SequenceSegment>, trackB: List<SequenceSegment>): JSONObject {
        fun encode(list: List<SequenceSegment>): JSONArray = JSONArray().apply {
            for (seg in list) {
                put(JSONObject().apply {
                    put("wave", seg.wave.toJsonObject())
                    put("seconds", seg.durationSeconds)
                    put("profile", seg.range.toPcJsonOrNull())
                })
            }
        }
        return JSONObject().apply {
            put("format", "coyote-th-sequence")
            put("version", 2)
            put("tracks", JSONObject().apply {
                put("a", encode(trackA))
                put("b", encode(trackB))
            })
        }
    }
}
