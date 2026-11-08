package com.omik.myapplication.data.metadata

/** Exact, whitespace-trimmed comparison of the audio tags Kintana intends to write. */
object AudioTagVerification {
    fun matches(
        actualTitle: String?,
        actualArtist: String?,
        actualAlbum: String?,
        actualGenre: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String,
        expectedGenre: String
    ): Boolean =
        actualTitle.clean() == expectedTitle.clean() &&
            actualArtist.clean() == expectedArtist.clean() &&
            actualAlbum.clean() == expectedAlbum.clean() &&
            actualGenre.clean() == expectedGenre.clean()

    private fun String?.clean(): String = this?.trim().orEmpty()
}
