package com.dglab.android.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

object CoreProtocol {
    val SILENT: ByteArray = byteArrayOf(10, 10, 10, 10, 0, 0, 0, 0)

    fun frequencyCode(periodMs: Int): Int {
        val p = periodMs.coerceIn(10, 1000)
        return when {
            p <= 100 -> p
            p <= 600 -> (p - 100) / 5 + 100
            else -> (p - 600) / 10 + 200
        }
    }

    fun periodMsFromCode(code: Int): Int {
        val c = code.coerceIn(10, 240)
        return when {
            c <= 100 -> c
            c <= 200 -> 100 + (c - 100) * 5
            else -> 600 + (c - 200) * 10
        }
    }

    fun validateFrame(frame: ByteArray): ByteArray {
        require(frame.size == 8) { "หนึ่งเฟรมต้องมี 8 ไบต์" }
        val out = ByteArray(8)
        for (i in 0 until 4) out[i] = (frame[i].toInt() and 0xFF).coerceIn(10, 240).toByte()
        for (i in 4 until 8) out[i] = (frame[i].toInt() and 0xFF).coerceIn(0, 100).toByte()
        return out
    }

    fun buildB0(
        a: Int,
        b: Int,
        frameA: ByteArray = SILENT,
        frameB: ByteArray = SILENT,
        seq: Int = 0,
        change: Boolean = false
    ): ByteArray {
        val ca = a.coerceIn(0, 200)
        val cb = b.coerceIn(0, 200)
        val s = seq.coerceIn(0, 15)
        val header = ((s shl 4) or if (change && s > 0) 15 else 0).toByte()
        val fa = validateFrame(frameA)
        val fb = validateFrame(frameB)
        return byteArrayOf(0xB0.toByte(), header, ca.toByte(), cb.toByte()) + fa + fb
    }

    fun buildBf(
        limitA: Int,
        limitB: Int,
        freqBalA: Int = 0,
        freqBalB: Int = 0,
        pwBalA: Int = 0,
        pwBalB: Int = 0
    ): ByteArray {
        return byteArrayOf(
            0xBF.toByte(),
            limitA.coerceIn(0, 200).toByte(),
            limitB.coerceIn(0, 200).toByte(),
            freqBalA.coerceIn(0, 255).toByte(),
            freqBalB.coerceIn(0, 255).toByte(),
            pwBalA.coerceIn(0, 255).toByte(),
            pwBalB.coerceIn(0, 255).toByte()
        )
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    fun toCompactHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun fromHex(hex: String): ByteArray {
        val clean = hex.replace(" ", "").trim()
        require(clean.length % 2 == 0) { "Hex length must be even" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}

data class Wave(
    val name: String,
    val frames: List<ByteArray>,
    val androidSource: String? = null,
    val tags: List<String> = emptyList()
) {
    fun sample(index: Int): ByteArray =
        if (frames.isEmpty()) CoreProtocol.SILENT else frames[Math.floorMod(index, frames.size)]

    val durationSeconds: Double get() = frames.size / 10.0

    fun displayName(isEnglish: Boolean): String =
        if (isEnglish) AndroidWave.englishNameOf(name) ?: name else name

    fun toJsonObject(): JSONObject {
        val obj = JSONObject()
        obj.put("format", "coyote-th-wave")
        obj.put("version", 1)
        obj.put("name", name)
        val arr = JSONArray()
        for (f in frames) arr.put(CoreProtocol.toCompactHex(f))
        obj.put("frames", arr)
        if (!androidSource.isNullOrBlank()) obj.put("android", androidSource)
        if (tags.isNotEmpty()) {
            val tArr = JSONArray()
            tags.forEach { tArr.put(it) }
            obj.put("tags", tArr)
        }
        return obj
    }

    companion object {
        fun generateBasic(
            name: String,
            shape: String,
            periodMs: Int,
            amplitude: Int,
            seconds: Int
        ): Wave {
            val freq = CoreProtocol.frequencyCode(periodMs).toByte()
            val amp = amplitude.coerceIn(0, 100)
            val secs = seconds.coerceIn(1, 60)
            val totalFrames = secs * 10
            val frames = ArrayList<ByteArray>(totalFrames)
            for (i in 0 until totalFrames) {
                val frame = ByteArray(8)
                for (j in 0 until 4) frame[j] = freq
                for (j in 0 until 4) {
                    val phase = (i * 4 + j).toDouble() / (secs * 40.0)
                    val gain = when (shape) {
                        "steady" -> 1.0
                        "sine" -> (1.0 - cos(2.0 * PI * phase)) / 2.0
                        "ramp" -> phase
                        "beat" -> if ((i * 4 + j) % 40 < 12) 1.0 else 0.0
                        else -> 1.0
                    }
                    frame[4 + j] = (amp * gain).roundToInt().coerceIn(0, 100).toByte()
                }
                frames.add(frame)
            }
            return Wave(name = name, frames = frames)
        }

        fun fromJsonAny(raw: Any?, library: List<Wave> = emptyList()): Wave {
            if (raw is String) {
                val trimmed = raw.trim()
                if (trimmed.startsWith(AndroidWave.HEADER)) {
                    return AndroidWave.parse(trimmed, "คลื่นนำเข้า").compile()
                }
                if (trimmed.startsWith("{")) {
                    return fromJsonObject(JSONObject(trimmed), library)
                }
                library.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
                return Wave(trimmed.ifBlank { "คลื่นเงียบ" }, listOf(CoreProtocol.SILENT))
            }
            if (raw is JSONObject) {
                return fromJsonObject(raw, library)
            }
            error("รูปแบบข้อมูลคลื่นไม่ถูกต้อง")
        }

        fun fromJsonObject(obj: JSONObject, library: List<Wave> = emptyList()): Wave {
            val name = obj.optString("name", "คลื่นนำเข้า").ifBlank { "คลื่นนำเข้า" }
            val tags = ArrayList<String>()
            obj.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optString(i).trim()
                    if (t.isNotEmpty()) tags.add(t)
                }
            }
            val androidSrc = obj.optString("android", "").ifBlank { obj.optString("pulse", "") }.ifBlank { null }
            val framesArr = obj.optJSONArray("frames")
            if (framesArr != null && framesArr.length() > 0) {
                val frames = ArrayList<ByteArray>(framesArr.length())
                for (i in 0 until framesArr.length()) {
                    val item = framesArr.get(i)
                    val rawBytes = when (item) {
                        is String -> CoreProtocol.fromHex(item)
                        is JSONArray -> ByteArray(8) { idx -> item.optInt(idx, 0).toByte() }
                        else -> CoreProtocol.SILENT
                    }
                    if (rawBytes.size == 8) frames.add(CoreProtocol.validateFrame(rawBytes))
                }
                if (frames.isNotEmpty()) {
                    return Wave(name = name, frames = frames, androidSource = androidSrc, tags = tags)
                }
            }
            if (androidSrc != null && androidSrc.startsWith(AndroidWave.HEADER)) {
                val compiled = AndroidWave.parse(androidSrc, name).compile()
                return compiled.copy(tags = tags)
            }
            library.firstOrNull { it.name == name }?.let { return it }
            error("ไม่พบข้อมูลเฟรมหรือ .pulse ในคลื่น: $name")
        }
    }
}
