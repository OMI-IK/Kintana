package com.omik.myapplication.data.metadata

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreWritePermissionTest {
    @Test
    fun mediaStoreWritesRequireConsentOnAndroidRAndLater() {
        assertTrue(MediaStoreWritePermission.isRequired(30, "content", "media"))
        assertTrue(MediaStoreWritePermission.isRequired(37, "content", "media"))
        assertFalse(MediaStoreWritePermission.isRequired(29, "content", "media"))
        assertFalse(MediaStoreWritePermission.isRequired(37, "file", "media"))
        assertFalse(MediaStoreWritePermission.isRequired(37, "content", "other"))
    }

    @Test
    fun pathReplacementCannotBypassMediaStoreConsent() {
        assertFalse(MediaStoreWritePermission.canReplaceByPath(30, "content", "media", true))
        assertTrue(MediaStoreWritePermission.canReplaceByPath(29, "content", "media", true))
        assertFalse(MediaStoreWritePermission.canReplaceByPath(29, "content", "media", false))
    }
}
