package com.omik.myapplication

internal const val SPLASH_MIN_DISPLAY_MS = 1_500L
internal const val SPLASH_MAX_DISPLAY_MS = 2_650L

internal fun shouldShowLaunchSplash(
    isFreshLaunch: Boolean,
    isNotificationLaunch: Boolean
): Boolean = isFreshLaunch && !isNotificationLaunch
