package com.omik.myapplication.data.media

import de.sciss.jump3r.mp3.BRHist
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.GetAudio
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Parse
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.Util
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import java.io.OutputStream

/**
 * Encodeur MP3 basé sur jump3r (portage Java de LAME, LGPL-2.1+).
 *
 * Le code amont est conservé dans `app/src/main/java/de/sciss/jump3r/`.
 * Cette classe remplace uniquement le wrapper `LameEncoder` de jump3r, qui
 * dépend de `javax.sound.sampled` absent d'Android : elle alimente directement
 * LAME en PCM 16 bits entrelacé et écrit l'en-tête ID3v2 et le tag ID3v1.
 */
class Jump3rMp3Encoder(
    sampleRate: Int,
    channels: Int,
    bitrateKbps: Int = 192,
    quality: Int = 3,
    private val title: String? = null,
    private val artist: String? = null,
    private val album: String? = null
) : Mp3Encoder {

    private val channelCount = channels.coerceIn(1, 2)
    private val sourceSampleRate = sampleRate.coerceAtLeast(8000)
    private val targetBitrate = when {
        sourceSampleRate < 32000 -> bitrateKbps.coerceAtMost(128)
        channelCount == 1 -> bitrateKbps.coerceAtMost(128)
        else -> bitrateKbps.coerceIn(32, 320)
    }

    private val lame = Lame()
    private val gainAnalysis = GainAnalysis()
    private val bitStream = BitStream()
    private val presets = Presets()
    private val quantizePvt = QuantizePVT()
    private val quantize = Quantize()
    private val vbrTag = VBRTag()
    private val version = Version()
    private val id3Tag = ID3Tag()
    private val reservoir = Reservoir()
    private val takehiro = Takehiro()
    private val parse = Parse()
    private val brHist = BRHist()
    private val mpg = MPGLib()
    private val mpgInterface = Interface()
    private val common = Common()
    private val getAudio = GetAudio()

    private val gfp: LameGlobalFlags
    private val frameSamples = 1152
    private val frameBytes = frameSamples * channelCount * 2
    private val pending = ByteArray(frameBytes * 2)
    private var pendingSize = 0
    private val left = IntArray(frameSamples)
    private val right = IntArray(frameSamples)
    private val mp3Buffer = ByteArray(Lame.LAME_MAXMP3BUFFER)
    private var headerWritten = false
    private var finished = false
    private var closed = false

    init {
        lame.setModules(gainAnalysis, bitStream, presets, quantizePvt, quantize, vbrTag, version, id3Tag, mpg)
        bitStream.setModules(gainAnalysis, mpg, version, vbrTag)
        id3Tag.setModules(bitStream, version)
        presets.setModules(lame)
        quantize.setModules(bitStream, reservoir, quantizePvt, takehiro)
        quantizePvt.setModules(takehiro, reservoir, lame.enc.psy)
        reservoir.setModules(bitStream)
        takehiro.setModules(quantizePvt)
        vbrTag.setModules(lame, bitStream, version)
        getAudio.setModules(parse, mpg)
        parse.setModules(version, id3Tag, presets)
        mpg.setModules(mpgInterface, common)
        mpgInterface.setModules(vbrTag, common)

        gfp = lame.lame_init()
            ?: throw IllegalStateException("Initialisation LAME impossible")
        gfp.num_channels = channelCount
        gfp.in_samplerate = sourceSampleRate
        gfp.brate = targetBitrate
        gfp.quality = quality.coerceIn(0, 9)
        gfp.mode = if (channelCount == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        id3Tag.id3tag_init(gfp)
        // Écrit toujours un ID3v2 en tête (lecteurs Android/Musixmatch), en plus de l'ID3v1 final.
        id3Tag.id3tag_add_v2(gfp)
        if (!title.isNullOrBlank()) id3Tag.id3tag_set_title(gfp, title)
        if (!artist.isNullOrBlank()) id3Tag.id3tag_set_artist(gfp, artist)
        if (!album.isNullOrBlank()) id3Tag.id3tag_set_album(gfp, album)
        // Écriture manuelle de l'ID3v2, comme la ligne de commande LAME.
        gfp.write_id3tag_automatic = false

        val result = lame.lame_init_params(gfp)
        if (result < 0) {
            lame.lame_close(gfp)
            throw IllegalArgumentException("Paramètres MP3 non supportés par LAME ($result)")
        }
    }

    override fun writeHeader(out: OutputStream) {
        if (headerWritten) return
        headerWritten = true
        val size = id3Tag.lame_get_id3v2_tag(gfp, mp3Buffer, mp3Buffer.size)
        if (size > mp3Buffer.size) throw IllegalStateException("Tampon ID3v2 trop petit")
        if (size > 0) out.write(mp3Buffer, 0, size)
    }

    override fun encodePcm16(pcm: ByteArray, offset: Int, length: Int, out: OutputStream) {
        check(!closed) { "Encodeur MP3 fermé" }
        if (length <= 0) return
        if (!headerWritten) writeHeader(out)
        var position = offset
        var remaining = length
        while (remaining > 0) {
            val space = pending.size - pendingSize
            val copy = minOf(space, remaining)
            System.arraycopy(pcm, position, pending, pendingSize, copy)
            pendingSize += copy
            position += copy
            remaining -= copy
            if (pendingSize >= frameBytes) encodePendingFrame(frameSamples, out)
        }
    }

    override fun finish(out: OutputStream) {
        check(!closed) { "Encodeur MP3 fermé" }
        if (finished) return
        finished = true
        if (!headerWritten) writeHeader(out)
        val bytesPerFrame = channelCount * 2
        val remainingSamples = pendingSize / bytesPerFrame
        if (remainingSamples > 0) {
            encodePendingFrame(remainingSamples, out)
        }
        pendingSize = 0
        val flushed = lame.lame_encode_flush(gfp, mp3Buffer, 0, mp3Buffer.size)
        if (flushed < 0) throw IllegalStateException("Échec de la finalisation MP3 ($flushed)")
        if (flushed > 0) out.write(mp3Buffer, 0, flushed)
        val v1Size = id3Tag.lame_get_id3v1_tag(gfp, mp3Buffer, mp3Buffer.size)
        if (v1Size > 0 && v1Size <= mp3Buffer.size) out.write(mp3Buffer, 0, v1Size)
    }

    private fun encodePendingFrame(sampleCount: Int, out: OutputStream) {
        var position = 0
        if (channelCount == 1) {
            for (i in 0 until sampleCount) {
                val sample = readSample(position)
                left[i] = sample
                right[i] = sample
                position += 2
            }
        } else {
            for (i in 0 until sampleCount) {
                left[i] = readSample(position)
                right[i] = readSample(position + 2)
                position += 4
            }
        }
        val writable = lame.lame_encode_buffer_int(
            gfp, left, right, sampleCount, mp3Buffer, 0, mp3Buffer.size
        )
        if (writable < 0) {
            throw IllegalStateException(
                if (writable == -1) "Tampon MP3 trop petit" else "Erreur interne LAME ($writable)"
            )
        }
        if (writable > 0) out.write(mp3Buffer, 0, writable)
        val consumed = sampleCount * channelCount * 2
        val leftover = pendingSize - consumed
        if (leftover > 0) System.arraycopy(pending, consumed, pending, 0, leftover)
        pendingSize = leftover.coerceAtLeast(0)
    }

    private fun readSample(position: Int): Int {
        val low = pending[position].toInt() and 0xFF
        val high = pending[position + 1].toInt() shl 8
        val shortSample = (low or high).toShort().toInt()
        // LAME attend le PCM normalisé sur 32 bits (16 bits décalés de 16).
        return shortSample shl 16
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { lame.lame_close(gfp) }
    }
}
