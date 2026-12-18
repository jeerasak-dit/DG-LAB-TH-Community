package com.dglab.android.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

data class LiveAudioMeters(
    val overall: Float = 0f,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f
)

class PhoneAudioSyncManager(
    private val context: Context,
    private val onLog: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var projection: MediaProjection? = null
    private var recorder: AudioRecord? = null

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _meters = MutableStateFlow(LiveAudioMeters())
    val meters: StateFlow<LiveAudioMeters> = _meters.asStateFlow()

    private val _statusText = MutableStateFlow("พร้อมจับเสียงระบบมือถือ")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private class OnePoleFilter(cutoffHz: Double, sampleRate: Int) {
        private val a = exp(-2.0 * PI * cutoffHz / sampleRate.coerceAtLeast(8000))
        private var z = 0.0
        fun lowpass(x: Double): Double {
            z = (1.0 - a) * x + a * z
            return z
        }
    }

    @SuppressLint("MissingPermission")
    fun startWithProjection(resultCode: Int, data: Intent): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val msg = "ซิงก์เสียงจากมือถือรองรับ Android 10 ขึ้นไป"
            _statusText.value = msg
            onLog(msg)
            return false
        }
        stop()

        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        val mp = runCatching { mgr?.getMediaProjection(resultCode, data) }.getOrNull()
        if (mp == null) {
            val msg = "ไม่ได้รับสิทธิ์จับเสียงระบบ (MediaProjection)"
            _statusText.value = msg
            onLog(msg)
            return false
        }

        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mp)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val rec = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        }.getOrElse { err ->
            runCatching { mp.stop() }
            val msg = "เริ่มจับเสียงระบบไม่สำเร็จ: ${err.message}"
            _statusText.value = msg
            onLog(msg)
            return false
        }

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { rec.release() }
            runCatching { mp.stop() }
            val msg = "AudioRecord ยังไม่พร้อม (ตรวจสอบสิทธิ์ RECORD_AUDIO)"
            _statusText.value = msg
            onLog(msg)
            return false
        }

        projection = mp
        recorder = rec
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
            }
        }, null)

        runCatching { rec.startRecording() }.onFailure { err ->
            stop()
            val msg = "เริ่มบันทึกเสียงระบบไม่ได้: ${err.message}"
            _statusText.value = msg
            onLog(msg)
            return false
        }

        _isCapturing.value = true
        _statusText.value = "กำลังดักจับเสียงจากระบบมือถือ"
        onLog("ซิงก์เสียงจากมือถือ: เริ่มดักจับเสียงระบบ (Internal Audio)")

        captureJob = scope.launch {
            val buf = ShortArray(1024)
            val lpLow = OnePoleFilter(250.0, sampleRate)
            val lpMid = OnePoleFilter(2000.0, sampleRate)
            var smoothAll = 0.0
            var smoothLow = 0.0
            var smoothMid = 0.0
            var smoothHigh = 0.0

            while (isActive && _isCapturing.value) {
                val read = runCatching { rec.read(buf, 0, buf.size) }.getOrDefault(-1)
                if (read <= 0) {
                    delay(15)
                    continue
                }
                var sumAll = 0.0
                var sumLow = 0.0
                var sumMid = 0.0
                var sumHigh = 0.0
                for (i in 0 until read) {
                    val s = buf[i] / 32768.0
                    val low = lpLow.lowpass(s)
                    val lowMid = lpMid.lowpass(s)
                    val mid = lowMid - low
                    val high = s - lowMid
                    sumAll += s * s
                    sumLow += low * low
                    sumMid += mid * mid
                    sumHigh += high * high
                }
                val n = read.toDouble()
                val rmsAll = (sqrt(sumAll / n) * 2.8).coerceIn(0.0, 1.0)
                val rmsLow = (sqrt(sumLow / n) * 3.4).coerceIn(0.0, 1.0)
                val rmsMid = (sqrt(sumMid / n) * 3.4).coerceIn(0.0, 1.0)
                val rmsHigh = (sqrt(sumHigh / n) * 4.2).coerceIn(0.0, 1.0)

                smoothAll = smoothAll * 0.35 + rmsAll * 0.65
                smoothLow = smoothLow * 0.35 + rmsLow * 0.65
                smoothMid = smoothMid * 0.35 + rmsMid * 0.65
                smoothHigh = smoothHigh * 0.35 + rmsHigh * 0.65

                _meters.value = LiveAudioMeters(
                    overall = smoothAll.toFloat(),
                    bass = smoothLow.toFloat(),
                    mid = smoothMid.toFloat(),
                    high = smoothHigh.toFloat()
                )
            }
        }
        return true
    }

    fun stop() {
        val wasRunning = _isCapturing.value
        _isCapturing.value = false
        captureJob?.cancel()
        captureJob = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { projection?.stop() }
        projection = null
        _meters.value = LiveAudioMeters()
        _statusText.value = "พร้อมจับเสียงระบบมือถือ"
        if (wasRunning) {
            onLog("ซิงก์เสียงจากมือถือ: หยุดจับเสียงระบบแล้ว")
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }
}
