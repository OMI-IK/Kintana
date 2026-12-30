package com.omik.myapplication.data.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Extrait et convertit la piste audio d'une vidéo vers Musique/KINTANA.
 *
 * - [extractToM4a] copie la piste AAC sans réencodage (rapide, sans perte) ;
 * - [extractToMp3] décode l'audio en PCM puis l'encode en vrai MP3 avec
 *   l'encodeur embarqué [Jump3rMp3Encoder] (portage Java de LAME, LGPL-2.1+).
 *
 * Android n'embarque pas d'encodeur MP3 : l'encodeur est fourni par
 * [mp3EncoderFactory]. Pour remplacer la bibliothèque LGPL par une autre
 * implémentation (par exemple un LAME natif), il suffit de fournir une autre
 * [Mp3EncoderFactory] ici ; voir aussi « À propos → Licences open source ».
 */
object AudioExtractor {

    fun interface Mp3EncoderFactory {
        fun create(
            sampleRate: Int,
            channels: Int,
            bitrateKbps: Int,
            title: String?,
            artist: String?
        ): Mp3Encoder
    }

    @Volatile
    var mp3EncoderFactory: Mp3EncoderFactory = Mp3EncoderFactory { sampleRate, channels, bitrateKbps, title, artist ->
        Jump3rMp3Encoder(
            sampleRate = sampleRate,
            channels = channels,
            bitrateKbps = bitrateKbps,
            title = title,
            artist = artist
        )
    }

    fun extractToM4a(context: Context, videoUri: Uri, destination: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, videoUri, null)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            extractor.selectTrack(trackIndex)
            muxer = MediaMuxer(destination.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outputTrack = muxer.addTrack(extractor.getTrackFormat(trackIndex))
            muxer.start()
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(outputTrack, buffer, info)
                extractor.advance()
            }
            destination.isFile && destination.length() > 0L
        } catch (_: Exception) {
            destination.delete()
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Décode la piste audio d'une vidéo puis l'encode en MP3 (192 kbit/s en
     * stéréo, 128 kbit/s en mono ou sur les fréquences basses) avec ID3v2/ID3v1.
     */
    fun extractToMp3(
        context: Context,
        videoUri: Uri,
        destination: File,
        title: String? = null,
        artist: String? = null
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var encoder: Mp3Encoder? = null
        return try {
            extractor.setDataSource(context, videoUri, null)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return false

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            var pcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var encodedAny = false

            FileOutputStream(destination).use { out ->
                while (!outputDone) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(10_000L)
                        if (inIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inIndex)
                            if (inputBuffer == null) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val sampleSize = extractor.readSampleData(inputBuffer, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIndex = codec.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outputFormat = codec.outputFormat
                            if (outputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                            if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }

                        outIndex >= 0 -> {
                            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            if (info.size > 0 && !codecConfig) {
                                val outputBuffer = codec.getOutputBuffer(outIndex)
                                if (outputBuffer != null) {
                                    val pcm = readPcm(outputBuffer, info, pcmEncoding)
                                    if (pcm.isNotEmpty()) {
                                        val activeEncoder = encoder ?: mp3EncoderFactory.create(
                                            sampleRate.coerceAtLeast(8000),
                                            channels,
                                            defaultMp3Bitrate(sampleRate, channels),
                                            title,
                                            artist
                                        ).also {
                                            encoder = it
                                            it.writeHeader(out)
                                        }
                                        activeEncoder.encodePcm16(pcm, 0, pcm.size, out)
                                        encodedAny = true
                                    }
                                }
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if (eos) outputDone = true
                        }
                    }
                }

                val activeEncoder = encoder
                if (activeEncoder != null && encodedAny) {
                    activeEncoder.finish(out)
                    out.flush()
                }
            }

            val ok = encodedAny && destination.isFile && destination.length() > 0L
            if (!ok) destination.delete()
            ok
        } catch (_: Exception) {
            destination.delete()
            false
        } finally {
            runCatching { encoder?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun defaultMp3Bitrate(sampleRate: Int, channels: Int): Int = when {
        sampleRate < 32000 -> 128
        channels == 1 -> 128
        else -> 192
    }

    private fun readPcm(buffer: ByteBuffer, info: MediaCodec.BufferInfo, pcmEncoding: Int): ByteArray {
        if (info.size <= 0) return ByteArray(0)
        val view = buffer.duplicate()
        view.position(info.offset)
        view.limit(info.offset + info.size)
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floatCount = info.size / 4
                if (floatCount <= 0) return ByteArray(0)
                view.order(ByteOrder.LITTLE_ENDIAN).limit(info.offset + floatCount * 4)
                val floats = FloatArray(floatCount)
                view.asFloatBuffer().get(floats)
                val pcm = ByteArray(floatCount * 2)
                for (i in floats.indices) {
                    val sample = (floats[i].coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767)
                    pcm[i * 2] = (sample and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                }
                pcm
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                val pcm = ByteArray(info.size * 2)
                for (i in 0 until info.size) {
                    val sample = ((view.get(i).toInt() and 0xFF) - 128) shl 8
                    pcm[i * 2] = (sample and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                }
                pcm
            }

            else -> {
                val pcm = ByteArray(info.size)
                view.get(pcm)
                pcm
            }
        }
    }
}
