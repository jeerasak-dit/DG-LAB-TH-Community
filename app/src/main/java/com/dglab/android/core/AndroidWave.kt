package com.dglab.android.core

import kotlin.math.ceil
import kotlin.math.floor

data class WavePoint(val level: Double = 100.0, val anchor: Int = 1)

data class WaveSection(
    val start: Int = 0,
    val end: Int = 20,
    val duration: Int = 9,
    val mode: Int = 1,
    val enabled: Int = 1,
    val points: List<WavePoint> = listOf(WavePoint(0.0, 1), WavePoint(100.0, 1))
)

data class PresetWaveSpec(
    val nameTh: String,
    val nameEn: String,
    val pulse: String
)

data class AndroidWave(
    val name: String = "คลื่นของฉัน",
    val rest: Int = 0,
    val speed: Int = 1,
    val balance: Int = 8,
    val sections: List<WaveSection> = listOf(WaveSection())
) {
    fun serialize(): String {
        val parts = sections.map { s ->
            val head = listOf(s.start, s.end, s.duration, s.mode, s.enabled).joinToString(",")
            val pts = s.points.joinToString(",") { p ->
                val lv = if (p.level == p.level.toInt().toDouble()) p.level.toInt().toString() else p.level.toString()
                "$lv-${p.anchor}"
            }
            "$head/$pts"
        }
        return "$HEADER$rest,$speed,$balance=${parts.joinToString("+section+")}"
    }

    fun compile(): Wave {
        val samples = ArrayList<Pair<Int, Int>>()
        for (s in sections) {
            if (s.enabled == 0) continue
            val count = s.points.size.coerceAtLeast(2)
            val durUnits = DURATIONS[s.duration.coerceIn(0, DURATIONS.lastIndex)]
            val repeats = ceil(durUnits.toDouble() / count.toDouble()).toInt().coerceAtLeast(1)
            val startP = PERIODS[s.start.coerceIn(0, PERIODS.lastIndex)].toDouble()
            val endP = PERIODS[s.end.coerceIn(0, PERIODS.lastIndex)].toDouble()
            for (rep in 0 until repeats) {
                for (idx in 0 until count) {
                    val frac = idx.toDouble() / (count - 1).toDouble()
                    val period = when (s.mode) {
                        1 -> startP
                        2 -> startP + (endP - startP) * (rep + frac) / repeats
                        3 -> startP + (endP - startP) * frac
                        else -> if (repeats == 1) startP else startP + (endP - startP) * rep / (repeats - 1)
                    }
                    samples.add(
                        CoreProtocol.frequencyCode(floor(period).toInt()) to
                            floor(s.points[idx].level).toInt().coerceIn(0, 100)
                    )
                }
            }
        }
        repeat(rest.coerceIn(0, 100)) { samples.add(10 to 0) }
        val spd = if (speed in listOf(1, 2, 4)) speed else 1
        while (samples.size % spd != 0) samples.add(10 to 0)
        val frames = ArrayList<ByteArray>()
        val mult = 4 / spd
        var offset = 0
        while (offset < samples.size) {
            val frame = ByteArray(8)
            var slot = 0
            for (k in 0 until spd) {
                val (fc, lv) = samples[offset + k]
                repeat(mult) {
                    frame[slot] = fc.toByte()
                    frame[4 + slot] = lv.toByte()
                    slot++
                }
            }
            frames.add(frame)
            offset += spd
        }
        if (frames.isEmpty()) frames.add(CoreProtocol.SILENT)
        return Wave(name = name, frames = frames, androidSource = serialize())
    }

    companion object {
        const val HEADER = "Dungeonlab+pulse:"

        val PERIODS: IntArray = (
            (10..50).toList() +
                (52..80 step 2).toList() +
                listOf(85, 90, 95, 100) +
                (110..200 step 10).toList() +
                listOf(233, 266, 300, 333, 366, 400, 450, 500, 550, 600, 700, 800, 900, 1000)
            ).toIntArray()

        val DURATIONS: IntArray = (
            (1..50).toList() +
                (52..80 step 2).toList() +
                listOf(85, 90, 95, 100) +
                (110..200 step 10).toList() +
                listOf(233, 266, 300, 333, 366, 400, 450, 500, 550, 600, 700, 800, 900, 1000, 1200, 1400, 1600, 1800, 2000, 2500, 3000)
            ).toIntArray()

        fun parse(rawText: String, name: String = "คลื่นนำเข้า"): AndroidWave {
            val text = rawText.trim().removePrefix("\uFEFF")
            require(text.startsWith(HEADER)) { "ไม่พบหัวไฟล์ Dungeonlab+pulse:" }
            var body = text.removePrefix(HEADER)
            var rest = 0
            var speed = 1
            var balance = 8
            if ("=" in body) {
                val (head, restBody) = body.split("=", limit = 2)
                val vals = head.split(",")
                require(vals.size == 3) { "ข้อมูลหัวคลื่นไม่ครบ" }
                rest = vals[0].toInt()
                speed = vals[1].toInt()
                balance = vals[2].toInt()
                body = restBody
            }
            val sections = body.split("+section+").map { secStr ->
                val parts = secStr.split("/")
                require(parts.size == 2) { "รูปแบบช่วงคลื่นไม่ถูกต้อง" }
                val vals = parts[0].split(",").map { it.toInt() }
                require(vals.size == 5) { "รองรับช่วง COYOTE 5 ค่าเท่านั้น" }
                val pts = parts[1].split(",").map { rawPt ->
                    val kv = rawPt.split("-")
                    require(kv.size == 2) { "รูปแบบจุดคลื่นไม่ถูกต้อง" }
                    WavePoint(kv[0].toDouble(), kv[1].toInt())
                }
                WaveSection(vals[0], vals[1], vals[2], vals[3], vals[4], pts)
            }
            return AndroidWave(name = name, rest = rest, speed = speed, balance = balance, sections = sections)
        }

        // 24 original community-designed waveforms (clean-room patterns & unique English names)
        val ORIGINAL_PRESETS: List<PresetWaveSpec> = listOf(
            PresetWaveSpec("บีบเป็นจังหวะ", "Clench Cadence", "Dungeonlab+pulse:1,1,8=4,18,4,1,1/10-1,65-0,100-1,40-0"),
            PresetWaveSpec("ฟองอากาศ", "Sparkle Fizz", "Dungeonlab+pulse:0,2,8=32,42,6,3,1/0-1,55-1,100-1,25-1"),
            PresetWaveSpec("จังหวะ", "Tempo Sway", "Dungeonlab+pulse:1,1,8=3,16,6,1,1/0-1,45-0,95-1+section+18,38,4,2,1/95-1,85-0,95-1,70-0"),
            PresetWaveSpec("คลื่นอากาศ", "Breeze Drift", "Dungeonlab+pulse:2,1,8=2,44,5,2,1/80-1,95-0,100-1,80-0+section+6,24,8,1,1/15-1,60-0,100-1"),
            PresetWaveSpec("ก้าวเต้น", "Stair Tap", "Dungeonlab+pulse:0,1,8=2,18,6,1,1/0-1,15-1,95-1,0-1+section+4,22,10,1,1/0-1,30-1,100-1,100-0,80-1"),
            PresetWaveSpec("ไต่ระดับ", "Ascent Surge", "Dungeonlab+pulse:1,1,8=42,4,8,2,1/35-1,50-0,65-0,80-0,95-0,100-1"),
            PresetWaveSpec("ร่มเงา", "Velvet Hum", "Dungeonlab+pulse:0,1,8=56,24,4,1,1/92-1,100-0,96-1,100-1"),
            PresetWaveSpec("พัลส์", "Throb Cascade", "Dungeonlab+pulse:0,1,8=2,16,4,2,1/90-1,100-0,100-1,90-0+section+22,48,5,2,1/95-1,100-0,100-1,95-0+section+52,70,5,2,1/100-1,90-0,100-1,90-0"),
            PresetWaveSpec("ลมหายใจ", "Inhale Flow", "Dungeonlab+pulse:5,1,8=4,24,10,2,1/0-1,18-0,38-0,62-0,85-0,100-1,95-0,60-0,20-1"),
            PresetWaveSpec("น้ำขึ้นลง", "Ebb & Swell", "Dungeonlab+pulse:2,1,8=4,36,18,2,1/5-1,22-0,42-0,64-0,84-0,100-1,86-0,72-0,58-1"),
            PresetWaveSpec("สั่นเป็นจังหวะ", "Flutter Thrum", "Dungeonlab+pulse:1,2,8=3,30,16,1,1/95-1,10-1,100-1,70-0,35-0,0-1,0-1"),
            PresetWaveSpec("เสียดสีเร็ว", "Brisk Glide", "Dungeonlab+pulse:1,2,8=3,26,38,1,1/15-1,80-0,100-1"),
            PresetWaveSpec("เสียดสีไล่ระดับ", "Silk Escalation", "Dungeonlab+pulse:1,1,8=2,22,20,1,1/0-1,25-1,0-1,48-1,0-1,70-1,0-1,88-1,0-1,100-1,0-1"),
            PresetWaveSpec("หัวใจเต้น", "Cardio Thump", "Dungeonlab+pulse:2,1,16=62,22,4,1,1/90-1,100-1,0-1+section+4,24,16,1,1/0-1,0-0,0-1,70-1,95-0,100-1,0-1,0-0,0-1"),
            PresetWaveSpec("บีบอัด", "Tight Grip", "Dungeonlab+pulse:0,1,16=48,14,10,2,1/85-1,92-0,96-0,100-1,100-0,100-1+section+4,22,8,1,1/100-1,96-0,100-1,96-0,100-1"),
            PresetWaveSpec("จังหวะต่อเนื่อง", "Steady March", "Dungeonlab+pulse:1,1,8=4,22,18,1,1/0-1,25-0,50-0,75-0,100-1,0-1,40-0,80-0,100-1,0-1,60-0,100-1,0-1,100-1,0-1,100-1"),
            PresetWaveSpec("เม็ดละเอียด", "Micro Pebble", "Dungeonlab+pulse:0,2,8=4,40,22,2,1/95-1,100-0,85-1,10-1"),
            PresetWaveSpec("กระเด้ง", "Spring Hop", "Dungeonlab+pulse:2,1,16=3,34,40,2,1/0-1,35-0,75-0,100-1,40-1"),
            PresetWaveSpec("ระลอกน้ำ", "Pond Rings", "Dungeonlab+pulse:1,1,16=4,56,46,4,1/10-1,55-0,100-1,70-0,35-1"),
            PresetWaveSpec("ฝนตก", "Monsoon Drops", "Dungeonlab+pulse:2,1,8=6,2,34,1,1/30-1,65-0,100-1,20-1+section+40,52,30,2,1/85-1,100-0,85-1"),
            PresetWaveSpec("เคาะจังหวะ", "Woodblock Knock", "Dungeonlab+pulse:1,1,8=16,24,36,1,1/100-1,95-0,0-1,0-0,0-1+section+60,24,34,1,1/90-1,100-0,90-1,0-1"),
            PresetWaveSpec("สัญญาณ", "Beacon Ping", "Dungeonlab+pulse:1,1,8=74,60,16,1,1/95-1,100-0,95-1,0-1+section+4,24,18,3,1/10-1,45-0,80-0,100-1"),
            PresetWaveSpec("คลื่นสลับ 1", "Dual Shift I", "Dungeonlab+pulse:1,1,8=3,24,32,3,1/0-1,30-0,65-0,100-1,100-0,85-1,0-1,0-1+section+5,22,18,1,1/10-1,65-0,100-1"),
            PresetWaveSpec("คลื่นสลับ 2", "Dual Shift II", "Dungeonlab+pulse:2,1,8=30,8,30,3,1/0-1,20-0,40-0,60-0,80-0,100-1,100-0+section+4,24,34,2,1/10-1,55-0,100-1")
        )

        private val PRESET_EN_MAP: Map<String, String> = ORIGINAL_PRESETS.associate { it.nameTh to it.nameEn }

        fun englishNameOf(thaiName: String): String? = PRESET_EN_MAP[thaiName]

        fun defaultPresets(): List<Wave> = ORIGINAL_PRESETS.map { spec ->
            parse(spec.pulse, spec.nameTh).compile()
        }
    }
}
