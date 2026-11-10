package com.omik.myapplication

internal fun shouldShowLaunchSplash(
    isFreshLaunch: Boolean,
    isNotificationLaunch: Boolean
): Boolean = isFreshLaunch && !isNotificationLaunch
