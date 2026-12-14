package com.caprun.app.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Scales 16-bit PCM samples per clip so muted clips emit clean silence
 * without breaking multi-clip audio track alignment in Media3 sequences.
 */
@UnstableApi
class VolumeGainAudioProcessor(
    private val gain: Float,
) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        if (gain <= 0.001f) {
            // Emit zeroed PCM bytes for muted clips.
            var count = remaining
            while (count > 0) {
                outputBuffer.put(0)
                count--
            }
            inputBuffer.position(inputBuffer.limit())
        } else if (kotlin.math.abs(gain - 1.0f) < 0.01f) {
            outputBuffer.put(inputBuffer)
        } else {
            while (inputBuffer.remaining() >= 2) {
                val low = inputBuffer.get().toInt() and 0xFF
                val high = inputBuffer.get().toInt()
                val raw = ((high shl 8) or low).toShort().toInt()
                val scaled = (raw * gain).toInt().coerceIn(-32768, 32767)
                outputBuffer.put((scaled and 0xFF).toByte())
                outputBuffer.put(((scaled shr 8) and 0xFF).toByte())
            }
            if (inputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }
        }
        outputBuffer.flip()
    }
}
