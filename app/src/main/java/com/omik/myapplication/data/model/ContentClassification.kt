package com.omik.myapplication.data.model

/** Classification persistée sur l'appareil; les étiquettes peuvent se chevaucher. */
data class ContentClassification(
    val type: ContentType,
    val isClassical: Boolean = false,
    val isInstrumental: Boolean = false,
    val customCategoryIds: Set<Long> = emptySet()
)

data class CustomCategory(
    val id: Long,
    val name: String
)

enum class ContentType {
    MUSIC,
    PODCAST,
    AUDIOBOOK,
    OTHER;

    companion object {
        fun fromStorage(value: String?): ContentType =
            entries.firstOrNull { it.name == value } ?: OTHER
    }
}
