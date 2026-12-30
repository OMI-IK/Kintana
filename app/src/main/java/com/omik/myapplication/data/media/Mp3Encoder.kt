package com.omik.myapplication.data.media

import java.io.OutputStream

/**
 * Interface minimale d'un encodeur MP3 recevant du PCM signé 16 bits little-endian.
 *
 * L'implémentation par défaut est [Jump3rMp3Encoder], un portage Java de LAME
 * (jump3r 1.0.5, licence LGPL-2.1+). L'interface permet de remplacer
 * l'encodeur par une autre bibliothèque (par exemple un LAME natif) sans
 * modifier le reste de KINTANA : voir [AudioExtractor.mp3EncoderFactory].
 */
interface Mp3Encoder : AutoCloseable {
    /** Écrit l'en-tête ID3v2 (s'il y en a un) au début du flux MP3. */
    fun writeHeader(out: OutputStream)

    /** Encode [length] octets de PCM 16 bits little-endian entrelacé. */
    fun encodePcm16(pcm: ByteArray, offset: Int, length: Int, out: OutputStream)

    /** Vide les tampons internes et écrit l'ID3v1 final. */
    fun finish(out: OutputStream)

    override fun close()
}
