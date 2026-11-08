package com.omik.myapplication.data.metadata

import android.os.Build

/** Whether writing this MediaStore item must be gated by Android's user consent. */
object MediaStoreWritePermission {
    fun isRequired(apiLevel: Int, uriScheme: String?, uriAuthority: String?): Boolean =
        apiLevel >= Build.VERSION_CODES.R &&
            uriScheme.equals("content", ignoreCase = true) &&
            uriAuthority.equals("media", ignoreCase = true)

    fun canReplaceByPath(
        apiLevel: Int,
        uriScheme: String?,
        uriAuthority: String?,
        sourceAndParentAreWritable: Boolean
    ): Boolean = sourceAndParentAreWritable && !isRequired(apiLevel, uriScheme, uriAuthority)
}
