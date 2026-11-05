package com.omik.myapplication.data.recognition

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.audio.ChromaprintNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

/** A local-only fingerprint. No audio samples or fingerprint are sent by this class. */
data class ChromaprintResult(
    val encodedFingerprint: String,
    val durationSeconds: Int
)

class FingerprintGenerationException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Decodes at most the first two minutes of the local media file using Android's platform
 * decoder, feeds PCM chunks to Chromaprint, and returns its compressed fingerprint together
 * with the full track duration. The file itself never leaves the device; remote lookup is a
 * separate, explicitly consented operation.
 */
class LocalChromaprintFingerprinter(context: Context) {
    private val appContext = context.applicationContext

    suspend fun fingerprint(song: Song): ChromaprintResult = withContext(Dispatchers.IO) {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var nativeContext = 0L
        var nativeSampleRate = 0
        var nativeChannels = 0
        var codecStarted = false
        try {
            coroutineContext.ensureActive()
            extractor = MediaExtractor()
            val contentUri = song.contentUri
                ?: throw FingerprintGenerationException("L’URI locale de ce morceau est indisponible.")
            extractor.setDataSource(appContext, contentUri, null)

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = index
                    inputFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                throw FingerprintGenerationException("Aucune piste audio décodable n’a été trouvée.")
            }

            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw FingerprintGenerationException("Le format audio du morceau est inconnu.")
            var durationUs = inputFormat.longOrNull(MediaFormat.KEY_DURATION) ?: 0L
            if (durationUs <= 0L && song.durationMs > 0L) durationUs = song.durationMs * 1_000L
            if (durationUs <= 0L) {
                throw FingerprintGenerationException("La durée complète du morceau est indisponible.")
            }
            val decodeDurationUs = minOf(durationUs, MAX_DECODE_DURATION_US)
            extractor.selectTrack(audioTrackIndex)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()
            codecStarted = true

            val bufferInfo = MediaCodec.BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var trackStartUs: Long? = null
            var sampleRate = inputFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            var channelCount = inputFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 0
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var hasAudioSamples = false

            while (!outputEnded) {
                coroutineContext.ensureActive()

                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: throw FingerprintGenerationException("Le décodeur audio n’a pas fourni son tampon d’entrée.")
                        inputBuffer.clear()
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleSize < 0 || sampleTimeUs < 0L) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                        } else if (trackStartUs == null && decodeDurationUs > 0L) {
                            trackStartUs = sampleTimeUs
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                sampleTimeUs,
                                0
                            )
                            extractor.advance()
                        } else if (sampleTimeUs - trackStartUs!! >= decodeDurationUs) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                sampleTimeUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                sampleTimeUs,
                                0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        sampleRate = outputFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: sampleRate
                        channelCount = outputFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: channelCount
                        pcmEncoding = outputFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)
                            ?: AudioFormat.ENCODING_PCM_16BIT
                        if (sampleRate <= 0 || channelCount <= 0) {
                            throw FingerprintGenerationException("Le décodeur a renvoyé un format PCM invalide.")
                        }
                        val fingerprintChannels = channelCount.coerceAtMost(2)
                        if (nativeContext == 0L) {
                            nativeContext = ChromaprintNative.nativeCreate(sampleRate, fingerprintChannels)
                            if (nativeContext == 0L) {
                                throw FingerprintGenerationException("L’initialisation de Chromaprint a échoué.")
                            }
                            nativeSampleRate = sampleRate
                            nativeChannels = fingerprintChannels
                        } else if (nativeSampleRate != sampleRate || nativeChannels != fingerprintChannels) {
                            throw FingerprintGenerationException("Le format PCM a changé pendant le décodage du morceau.")
                        }
                    }

                    outputIndex >= 0 -> {
                        try {
                            if (bufferInfo.size > 0) {
                                if (nativeContext == 0L) {
                                    if (sampleRate <= 0 || channelCount <= 0) {
                                        throw FingerprintGenerationException("Le décodeur n’a pas communiqué le format audio.")
                                    }
                                    nativeContext = ChromaprintNative.nativeCreate(
                                        sampleRate,
                                        channelCount.coerceAtMost(2)
                                    )
                                    if (nativeContext == 0L) {
                                        throw FingerprintGenerationException("L’initialisation de Chromaprint a échoué.")
                                    }
                                    nativeSampleRate = sampleRate
                                    nativeChannels = channelCount.coerceAtMost(2)
                                }
                                val output = codec.getOutputBuffer(outputIndex)
                                    ?: throw FingerprintGenerationException("Le décodeur audio n’a pas fourni son tampon de sortie.")
                                output.position(bufferInfo.offset)
                                output.limit(bufferInfo.offset + bufferInfo.size)
                                val pcm = decodePcm16(
                                    output.slice().order(ByteOrder.LITTLE_ENDIAN),
                                    pcmEncoding,
                                    channelCount
                                )
                                val channelAdjusted = downmixToMonoOrStereo(pcm, channelCount)
                                val startUs = trackStartUs
                                    ?: throw FingerprintGenerationException("La piste audio ne contient aucun échantillon décodable.")
                                val relativePtsUs = bufferInfo.presentationTimeUs - startUs
                                val firstFrame = if (relativePtsUs < 0L) {
                                    ceil(-relativePtsUs.toDouble() * sampleRate / 1_000_000.0).toInt()
                                } else {
                                    0
                                }.coerceIn(0, channelAdjusted.size / nativeChannels)
                                val framesAvailable = channelAdjusted.size / nativeChannels - firstFrame
                                val framesBeforeLimit = ceil(
                                    (decodeDurationUs - relativePtsUs).toDouble() * sampleRate / 1_000_000.0
                                ).toInt().coerceIn(0, framesAvailable)
                                val sampleOffset = firstFrame * nativeChannels
                                val sampleCount = framesBeforeLimit * nativeChannels
                                if (sampleCount > 0) {
                                    val feedSamples = if (sampleOffset == 0 && sampleCount == channelAdjusted.size) {
                                        channelAdjusted
                                    } else {
                                        channelAdjusted.copyOfRange(sampleOffset, sampleOffset + sampleCount)
                                    }
                                    if (!ChromaprintNative.nativeFeed(nativeContext, feedSamples, feedSamples.size)) {
                                        throw FingerprintGenerationException("Chromaprint n’a pas pu analyser les échantillons audio.")
                                    }
                                    hasAudioSamples = true
                                }
                            }
                            outputEnded = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        } finally {
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }
            }

            if (!hasAudioSamples || nativeContext == 0L) {
                throw FingerprintGenerationException("Le morceau ne contient pas suffisamment d’audio décodable.")
            }
            if (!ChromaprintNative.nativeFinish(nativeContext)) {
                throw FingerprintGenerationException("La finalisation de l’empreinte audio a échoué.")
            }
            val fingerprint = ChromaprintNative.nativeGetFingerprint(nativeContext)
                ?.takeIf { it.isNotBlank() }
                ?: throw FingerprintGenerationException("Chromaprint n’a pas produit d’empreinte exploitable.")

            val seconds = ceil(durationUs / 1_000_000.0).toInt().coerceAtLeast(1)
            ChromaprintResult(fingerprint, seconds)
        } catch (error: FingerprintGenerationException) {
            throw error
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            throw FingerprintGenerationException(
                error.message?.takeIf { it.isNotBlank() }
                    ?: "KINTANA n’a pas pu décoder ce morceau pour calculer son empreinte.",
                error
            )
        } finally {
            if (nativeContext != 0L) runCatching { ChromaprintNative.nativeFree(nativeContext) }
            if (codecStarted) runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
        }
    }

    private fun decodePcm16(input: ByteBuffer, encoding: Int, channels: Int): ShortArray {
        if (channels <= 0) throw FingerprintGenerationException("Nombre de canaux audio invalide.")
        val sampleCount = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> input.remaining() / 2
            AudioFormat.ENCODING_PCM_8BIT -> input.remaining()
            AudioFormat.ENCODING_PCM_FLOAT -> input.remaining() / 4
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> input.remaining() / 3
            AudioFormat.ENCODING_PCM_32BIT -> input.remaining() / 4
            else -> throw FingerprintGenerationException("L’encodage PCM $encoding n’est pas pris en charge.")
        }
        val completeSampleCount = sampleCount - sampleCount % channels
        if (completeSampleCount <= 0) return ShortArray(0)
        val samples = ShortArray(completeSampleCount)
        when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> {
                val shorts = input.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                shorts.get(samples)
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                for (index in samples.indices) {
                    samples[index] = (((input.get().toInt() and 0xFF) - 128) shl 8).toShort()
                }
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floats = input.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                for (index in samples.indices) {
                    val value = floats.get().coerceIn(-1f, 1f)
                    samples[index] = (value * if (value < 0f) 32768f else 32767f).toInt().toShort()
                }
            }
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                for (index in samples.indices) {
                    val b0 = input.get().toInt() and 0xFF
                    val b1 = input.get().toInt() and 0xFF
                    val b2 = input.get().toInt()
                    val sample24 = (b2 shl 16) or (b1 shl 8) or b0
                    samples[index] = (sample24 shr 8).toShort()
                }
            }
            AudioFormat.ENCODING_PCM_32BIT -> {
                val ints = input.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
                for (index in samples.indices) samples[index] = (ints.get() shr 16).toShort()
            }
        }
        return samples
    }

    private fun downmixToMonoOrStereo(input: ShortArray, channels: Int): ShortArray {
        if (channels <= 0) throw FingerprintGenerationException("Nombre de canaux audio invalide.")
        if (channels <= 2) return input
        val frames = input.size / channels
        if (frames == 0) return ShortArray(0)
        val output = ShortArray(frames * 2)
        for (frame in 0 until frames) {
            var left = 0L
            var right = 0L
            var leftCount = 0
            var rightCount = 0
            for (channel in 0 until channels) {
                val sample = input[frame * channels + channel].toLong()
                if (channel % 2 == 0) {
                    left += sample
                    leftCount++
                } else {
                    right += sample
                    rightCount++
                }
            }
            output[frame * 2] = (left / leftCount.coerceAtLeast(1)).toShort()
            output[frame * 2 + 1] = (right / rightCount.coerceAtLeast(1)).toShort()
        }
        return output
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

    private companion object {
        const val CODEC_TIMEOUT_US = 10_000L
        const val MAX_DECODE_DURATION_US = 120_000_000L
    }
}
