package com.omik.myapplication

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.omik.myapplication.player.PlaybackService
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class VideoPlayerServiceTest {
    @Test fun videoPlayerIsUniqueReleasedAndIndependentOfMusicDecks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val connected = CountDownLatch(1)
        val released = CountDownLatch(1)
        lateinit var service: PlaybackService
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                service = (binder as PlaybackService.LocalBinder).service
                connected.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        var bound = false
        try {
            instrumentation.runOnMainSync {
                bound = context.bindService(
                    Intent(context, PlaybackService::class.java).setAction(PlaybackService.LOCAL_BIND_ACTION),
                    connection, Context.BIND_AUTO_CREATE
                )
            }
            assertTrue("Service binding failed", bound)
            assertTrue("Service connection timed out", connected.await(30, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                val music = service.currentPlayer
                val spare = service.sparePlayer
                val first = service.acquireVideoPlayer()
                assertSame(first, service.acquireVideoPlayer())
                first.addAnalyticsListener(object : AnalyticsListener {
                    override fun onPlayerReleased(eventTime: AnalyticsListener.EventTime) { released.countDown() }
                })
                service.releaseVideoPlayer()
                val second = service.acquireVideoPlayer()
                assertNotSame(first, second)
                assertSame(music, service.currentPlayer)
                assertSame(spare, service.sparePlayer)
                service.releaseVideoPlayer()
            }
            assertTrue("Video release callback was not observed", released.await(10, TimeUnit.SECONDS))
        } finally {
            if (bound) instrumentation.runOnMainSync { context.unbindService(connection) }
        }
    }
}
