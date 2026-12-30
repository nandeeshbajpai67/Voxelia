package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural sound engine synthesizing crunchy block breaks,
 * woody placement thuds, gentle footsteps, jump whooshes, checkpoint chimes,
 * and subtle looping ambient rain hiss.
 */
class ProceduralAudio {
    private val sampleRate = 22050
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    @Volatile var isMuted: Boolean = false
        set(value) {
            field = value
            if (value) stopRainLoop() else if (wantsRain) startRainLoop()
        }

    @Volatile private var wantsRain = false
    private var rainThread: Thread? = null
    @Volatile private var rainRunning = false

    private val breakPcm = synthBreak()
    private val placePcm = synthPlace()
    private val stepPcm = synthStep()
    private val jumpPcm = synthJump()
    private val chimePcm = synthChime()

    private val sfxLock = Any()

    fun playBreak() { if (!isMuted) playOneShot(breakPcm, 0.55f) }
    fun playPlace() { if (!isMuted) playOneShot(placePcm, 0.50f) }
    fun playStep() { if (!isMuted) playOneShot(stepPcm, 0.16f) }
    fun playJump() { if (!isMuted) playOneShot(jumpPcm, 0.28f) }
    fun playChime() { if (!isMuted) playOneShot(chimePcm, 0.42f) }

    fun setRainActive(active: Boolean) {
        wantsRain = active
        if (active && !isMuted) {
            startRainLoop()
        } else {
            stopRainLoop()
        }
    }

    fun release() {
        stopRainLoop()
    }

    private fun playOneShot(pcm: ShortArray, volume: Float) {
        Thread {
            try {
                synchronized(sfxLock) {
                    val bytes = pcm.size * 2
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(bytes)
                        .build()
                    track.setVolume(volume)
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep((pcm.size * 1000L / sampleRate) + 40L)
                    track.release()
                }
            } catch (_: Throwable) {
                // Ignore transient audio device errors in headless/emulator sessions
            }
        }.start()
    }

    private fun startRainLoop() {
        if (rainRunning) return
        rainRunning = true
        rainThread = Thread {
            var track: AudioTrack? = null
            try {
                val bufSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)
                track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(bufSize)
                    .build()
                track.setVolume(0.11f)
                track.play()

                val chunk = ShortArray(1024)
                val rng = Random(91)
                var lp = 0f
                var lp2 = 0f
                while (rainRunning && !isMuted && wantsRain) {
                    for (i in chunk.indices) {
                        val white = rng.nextFloat() * 2f - 1f
                        lp += 0.16f * (white - lp)
                        lp2 += 0.04f * (lp - lp2)
                        val drop = if (rng.nextFloat() > 0.996f) (rng.nextFloat() - 0.5f) * 0.45f else 0f
                        val sample = ((lp - lp2) * 1.4f + drop).coerceIn(-1f, 1f)
                        chunk[i] = (sample * 14000f).toInt().toShort()
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Throwable) {
                // Gracefully skip if audio output unavailable
            } finally {
                rainRunning = false
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }.apply { isDaemon = true; start() }
    }

    private fun stopRainLoop() {
        rainRunning = false
        rainThread = null
    }

    private fun synthBreak(): ShortArray {
        val len = (sampleRate * 0.11f).toInt()
        val out = ShortArray(len)
        val rng = Random(11)
        var last = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 28f)
            val noise = rng.nextFloat() * 2f - 1f
            last = last * 0.35f + noise * 0.65f
            val pop = sin(2.0 * PI * (240.0 - t * 900.0) * t).toFloat() * 0.55f
            out[i] = ((last * 0.72f + pop) * env * 22000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthPlace(): ShortArray {
        val len = (sampleRate * 0.085f).toInt()
        val out = ShortArray(len)
        val rng = Random(23)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 36f)
            val thud = sin(2.0 * PI * (155.0 - t * 480.0) * t).toFloat()
            val click = (rng.nextFloat() * 2f - 1f) * 0.18f * exp(-t * 95f)
            out[i] = ((thud * 0.82f + click) * env * 24000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthStep(): ShortArray {
        val len = (sampleRate * 0.045f).toInt()
        val out = ShortArray(len)
        val rng = Random(37)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 58f)
            lp = lp * 0.6f + (rng.nextFloat() * 2f - 1f) * 0.4f
            out[i] = (lp * env * 16000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthJump(): ShortArray {
        val len = (sampleRate * 0.14f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = sin(PI * (i.toFloat() / len)).toFloat() * exp(-t * 8f)
            val tone = sin(2.0 * PI * (180.0 + t * 520.0) * t).toFloat()
            out[i] = (tone * env * 16000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthChime(): ShortArray {
        val len = (sampleRate * 0.36f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 6.5f)
            val c1 = sin(2.0 * PI * 523.25 * t).toFloat()
            val c2 = sin(2.0 * PI * 783.99 * t).toFloat() * (if (t > 0.07f) 1f else 0f)
            out[i] = ((c1 * 0.55f + c2 * 0.45f) * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
