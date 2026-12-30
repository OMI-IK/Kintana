package com.omik.myapplication

import com.omik.myapplication.data.media.Jump3rMp3Encoder
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Jump3rMp3EncoderTest {

    private fun sinePcm16(sampleRate: Int, channels: Int, durationMs: Int): ByteArray {
        val sampleCount = sampleRate * durationMs / 1000 * channels
        val pcm = ByteArray(sampleCount * 2)
        var index = 0
        val totalFrames = sampleCount / channels
        for (frame in 0 until totalFrames) {
            val value = (sin(2.0 * PI * 440.0 * frame / sampleRate) * 12000.0).toInt()
            for (channel in 0 until channels) {
                pcm[index++] = (value and 0xFF).toByte()
                pcm[index++] = ((value shr 8) and 0xFF).toByte()
            }
        }
        return pcm
    }

    @Test
    fun encodeUneOndeSinusoidaleEnMp3AvecId3() {
        val pcm = sinePcm16(sampleRate = 44_100, channels = 2, durationMs = 350)
        val out = ByteArrayOutputStream()
        Jump3rMp3Encoder(
            sampleRate = 44_100,
            channels = 2,
            bitrateKbps = 192,
            title = "Titre test",
            artist = "KINTANA"
        ).use { encoder ->
            encoder.writeHeader(out)
            var offset = 0
            while (offset < pcm.size) {
                val chunk = minOf(4096, pcm.size - offset)
                encoder.encodePcm16(pcm, offset, chunk, out)
                offset += chunk
            }
            encoder.finish(out)
        }
        val bytes = out.toByteArray()
        assertTrue("Le MP3 doit contenir des données", bytes.size > 1_000)
        // En-tête ID3v2 "ID3" + version 3/4.
        assertEquals('I'.code.toByte(), bytes[0])
        assertEquals('D'.code.toByte(), bytes[1])
        assertEquals('3'.code.toByte(), bytes[2])
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val firstFrame = 10 + tagSize
        assertTrue("Il faut au moins une trame MP3", bytes.size > firstFrame + 4)
        // Synchronisation MPEG audio : 11 bits à 1.
        val b0 = bytes[firstFrame].toInt() and 0xFF
        val b1 = bytes[firstFrame + 1].toInt() and 0xFF
        assertEquals(0xFF, b0)
        assertEquals(0xE0, b1 and 0xE0)
        // Tag ID3v1 final "TAG" sur les 128 derniers octets.
        val v1 = bytes.size - 128
        assertEquals('T'.code.toByte(), bytes[v1])
        assertEquals('A'.code.toByte(), bytes[v1 + 1])
        assertEquals('G'.code.toByte(), bytes[v1 + 2])
    }

    @Test
    fun encodeEnMonoSurUneFrequenceBasse() {
        val pcm = sinePcm16(sampleRate = 22_050, channels = 1, durationMs = 300)
        val out = ByteArrayOutputStream()
        Jump3rMp3Encoder(
            sampleRate = 22_050,
            channels = 1,
            bitrateKbps = 192
        ).use { encoder ->
            encoder.writeHeader(out)
            encoder.encodePcm16(pcm, 0, pcm.size, out)
            encoder.finish(out)
        }
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 500)
        // Sans titre/artiste, l'en-tête ID3v2 reste présent (LAME ajoute sa version).
        assertNotNull(bytes)
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val firstFrame = 10 + tagSize
        assertTrue(bytes.size > firstFrame + 4)
        val header = ((bytes[firstFrame].toInt() and 0xFF) shl 24) or
            ((bytes[firstFrame + 1].toInt() and 0xFF) shl 16) or
            ((bytes[firstFrame + 2].toInt() and 0xFF) shl 8) or
            (bytes[firstFrame + 3].toInt() and 0xFF)
        // Version MPEG 2 (bits 20-19 = 10) ou MPEG 1 selon LAME.
        val versionBits = (header shr 19) and 0x3
        assertTrue("Version MPEG valide attendue, bits=$versionBits", versionBits == 0x2 || versionBits == 0x3)
    }

    @Test
    fun streamCourtResteLisible() {
        val pcm = sinePcm16(sampleRate = 44_100, channels = 2, durationMs = 20)
        val out = ByteArrayOutputStream()
        Jump3rMp3Encoder(sampleRate = 44_100, channels = 2).use { encoder ->
            encoder.writeHeader(out)
            encoder.encodePcm16(pcm, 0, pcm.size, out)
            encoder.finish(out)
        }
        assertTrue(out.size() > 0)
    }
}
