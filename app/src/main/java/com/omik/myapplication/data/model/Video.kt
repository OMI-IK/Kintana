package com.omik.myapplication.data.model

import android.net.Uri

data class Video(
    val id: Long,
    val title: String,
    val durationMs: Long,
    val contentUri: Uri,
    val path: String,
    val mimeType: String? = null,
    val dateAddedMs: Long = 0L,
    val resolution: String? = null
)
