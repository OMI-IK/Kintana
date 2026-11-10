package com.omik.myapplication

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchSplashPolicyTest {
    @Test
    fun `normal fresh launch shows splash`() {
        assertTrue(shouldShowLaunchSplash(isFreshLaunch = true, isNotificationLaunch = false))
    }

    @Test
    fun `notification launch skips splash`() {
        assertFalse(shouldShowLaunchSplash(isFreshLaunch = true, isNotificationLaunch = true))
    }

    @Test
    fun `activity recreation does not show splash`() {
        assertFalse(shouldShowLaunchSplash(isFreshLaunch = false, isNotificationLaunch = false))
    }
}
