package com.dglab.android.core

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioChannelConfig(
    val band: Int = 0, // 0=ทั้งหมด, 1=เบส (20-250Hz), 2=กลาง (250-2kHz), 3=แหลม (2k-8kHz)
    val mapMode: Int = 0, // 0=ความแรง+ความถี่, 1=ความแรงอย่างเดียว, 2=ความถี่อย่างเดียว
    val gain: Double = 1.5,
    val gatePercent: Int = 5,
    val releaseMs: Int = 250,
    val quietPeriodMs: Int = 100,
    val loudPeriodMs: Int = 10
)

class AudioEnvelopeTrack(
    val name: String,
    val uri: Uri,
    val sampleRate: Int,
    val durationSeconds: Double,
    val bandAll: FloatArray,
    val bandLow: FloatArray,
    val bandMid: FloatArray,
    val bandHigh: FloatArray
) {
    val frameCount: Int get() = bandAll.size // 40 frames per second (25 ms each)

    fun energyAt(stepIndex25ms: Int, band: Int): Double {
        if (frameCount == 0) return 0.0
        val idx = stepIndex25ms.coerceIn(0, frameCount - 1)
        val raw = when (band) {
            1 -> bandLow[idx]
            2 -> bandMid[idx]
            3 -> bandHigh[idx]
            else -> bandAll[idx]
        }
        return raw.toDouble()
    }
}

class AudioChannelRuntime(var config: AudioChannelConfig) {
    private var env: Double = 0.0

    fun reset() {
        env = 0.0
    }

    fun step(track: AudioEnvelopeTrack, elapsedSec: Double, baseFrame: ByteArray): Pair<Double, ByteArray> {
        val c = config
        val out = ByteArray(8)
        val gate = c.gatePercent / 100.0
        val decay = exp(-0.025 / (c.releaseMs.coerceAtLeast(25) / 1000.0))
        val startStep = (elapsedSec * 40.0).toInt()
        var avgLevelFactor = 0.0

        for (j in 0 until 4) {
            val raw = (track.energyAt(startStep + j, c.band) * c.gain).coerceIn(0.0, 1.0)
            // Hard Silence Gate when raw drops below gate
            env = if (raw < gate) {
                val decayed = env * decay
                if (decayed < gate * 0.5) 0.0 else decayed
            } else {
                val norm = ((raw - gate) / (1.0 - gate).coerceAtLeast(0.05)).coerceIn(0.0, 1.0)
                if (norm >= env) norm else max(norm, env * decay)
            }

            val baseFreqCode = baseFrame[j].toInt() and 0xFF
            val baseAmp = baseFrame[4 + j].toInt() and 0xFF

            val freqCode = if (c.mapMode == 1) {
                baseFreqCode
            } else {
                val period = c.quietPeriodMs + (c.loudPeriodMs - c.quietPeriodMs) * env
                CoreProtocol.frequencyCode(period.roundToInt())
            }

            val ampFactor = if (c.mapMode == 2) {
                if (env > 0.0) 1.0 else 0.0
            } else {
                env
            }

            val outAmp = if (env <= 0.0) 0 else (baseAmp * ampFactor).roundToInt().coerceIn(0, 100)
            out[j] = freqCode.toByte()
            out[4 + j] = outAmp.toByte()
            avgLevelFactor += if (env > 0.0) 1.0 else 0.0
        }

        val activeScale = if (avgLevelFactor > 0.0) 1.0 else 0.0
        return activeScale to out
    }

    fun stepLive(
        allEnergy: Double,
        lowEnergy: Double,
        midEnergy: Double,
        highEnergy: Double,
        baseFrame: ByteArray
    ): Pair<Double, ByteArray> {
        val c = config
        val out = ByteArray(8)
        val gate = c.gatePercent / 100.0
        val decay = exp(-0.025 / (c.releaseMs.coerceAtLeast(25) / 1000.0))
        val selectedEnergy = when (c.band) {
            1 -> lowEnergy
            2 -> midEnergy
            3 -> highEnergy
            else -> allEnergy
        }
        val raw = (selectedEnergy * c.gain).coerceIn(0.0, 1.0)
        var avgLevelFactor = 0.0

        for (j in 0 until 4) {
            env = if (raw < gate) {
                val decayed = env * decay
                if (decayed < gate * 0.5) 0.0 else decayed
            } else {
                val norm = ((raw - gate) / (1.0 - gate).coerceAtLeast(0.05)).coerceIn(0.0, 1.0)
                if (norm >= env) norm else max(norm, env * decay)
            }

            val baseFreqCode = baseFrame[j].toInt() and 0xFF
            val baseAmp = baseFrame[4 + j].toInt() and 0xFF

            val freqCode = if (c.mapMode == 1) {
                baseFreqCode
            } else {
                val period = c.quietPeriodMs + (c.loudPeriodMs - c.quietPeriodMs) * env
                CoreProtocol.frequencyCode(period.roundToInt())
            }

            val ampFactor = if (c.mapMode == 2) {
                if (env > 0.0) 1.0 else 0.0
            } else {
                env
            }

            val outAmp = if (env <= 0.0) 0 else (baseAmp * ampFactor).roundToInt().coerceIn(0, 100)
            out[j] = freqCode.toByte()
            out[4 + j] = outAmp.toByte()
            avgLevelFactor += if (env > 0.0) 1.0 else 0.0
        }

        val activeScale = if (avgLevelFactor > 0.0) 1.0 else 0.0
        return activeScale to out
    }
}

object AudioFileDecoder {
    private class OnePole(cutoffHz: Double, sampleRate: Int) {
        private val a = exp(-2.0 * PI * cutoffHz / sampleRate.coerceAtLeast(8000))
        private var z = 0.0
        fun lowpass(x: Double): Double {
            z = (1.0 - a) * x + a * z
            return z
        }
    }

    fun decodeFile(context: Context, uri: Uri, displayName: String): AudioEnvelopeTrack {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = fmt
                    break
                }
            }
            require(audioTrack >= 0 && format != null) { "ไม่พบแทร็กเสียงในไฟล์นี้" }
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("ไม่ทราบชนิดไฟล์เสียง")
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val allList = ArrayList<Float>(4096)
            val lowList = ArrayList<Float>(4096)
            val midList = ArrayList<Float>(4096)
            val highList = ArrayList<Float>(4096)

            var lpLow = OnePole(250.0, sampleRate)
            var lpMid = OnePole(2000.0, sampleRate)
            var samplesPerChunk = (sampleRate / 40).coerceAtLeast(1) // 25 ms
            var countInChunk = 0
            var sqAll = 0.0
            var sqLow = 0.0
            var sqMid = 0.0
            var sqHigh = 0.0

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxFrames25ms = 40 * 3600 // cap at 60 min

            try {
                while (!outputDone && allList.size < maxFrames25ms) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)
                            if (buf != null) {
                                val read = extractor.readSampleData(buf, 0)
                                if (read < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                lpLow = OnePole(250.0, sampleRate)
                                lpMid = OnePole(2000.0, sampleRate)
                                samplesPerChunk = (sampleRate / 40).coerceAtLeast(1)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortBuf = outBuf.asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                var i = 0
                                while (i + channels <= totalShorts) {
                                    var mono = 0.0
                                    for (ch in 0 until channels) {
                                        mono += shortBuf.get(i + ch).toDouble() / 32768.0
                                    }
                                    mono /= channels.toDouble()
                                    val low = lpLow.lowpass(mono)
                                    val lowMid = lpMid.lowpass(mono)
                                    val mid = lowMid - low
                                    val high = mono - lowMid

                                    sqAll += mono * mono
                                    sqLow += low * low
                                    sqMid += mid * mid
                                    sqHigh += high * high
                                    countInChunk++

                                    if (countInChunk >= samplesPerChunk) {
                                        val n = countInChunk.toDouble()
                                        allList.add(min(1.0, sqrt(sqAll / n) * 2.4).toFloat())
                                        lowList.add(min(1.0, sqrt(sqLow / n) * 3.0).toFloat())
                                        midList.add(min(1.0, sqrt(sqMid / n) * 3.2).toFloat())
                                        highList.add(min(1.0, sqrt(sqHigh / n) * 4.0).toFloat())
                                        sqAll = 0.0; sqLow = 0.0; sqMid = 0.0; sqHigh = 0.0
                                        countInChunk = 0
                                    }
                                    i += channels
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            require(allList.isNotEmpty()) { "ไม่สามารถถอดรหัสข้อมูลเสียงจากไฟล์นี้ได้" }
            val durationSec = allList.size / 40.0
            return AudioEnvelopeTrack(
                name = displayName,
                uri = uri,
                sampleRate = sampleRate,
                durationSeconds = durationSec,
                bandAll = allList.toFloatArray(),
                bandLow = lowList.toFloatArray(),
                bandMid = midList.toFloatArray(),
                bandHigh = highList.toFloatArray()
            )
        } finally {
            runCatching { extractor.release() }
        }
    }
}
