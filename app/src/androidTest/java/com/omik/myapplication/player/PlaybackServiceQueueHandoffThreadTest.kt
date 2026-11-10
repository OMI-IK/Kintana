package com.omik.myapplication.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaybackServiceQueueHandoffThreadTest {
    @Test
    fun returnQueueControlFromWorkerMarshalsPlayerCleanupToMainThread() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val connected = CountDownLatch(1)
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
                    connection,
                    Context.BIND_AUTO_CREATE
                )
            }
            assertTrue("Service binding failed", bound)
            assertTrue("Service connection timed out", connected.await(30, TimeUnit.SECONDS))

            val failure = AtomicReference<Throwable?>(null)
            val returned = CountDownLatch(1)
            Thread({
                try {
                    service.returnQueueControlToUi()
                } catch (error: Throwable) {
                    failure.set(error)
                } finally {
                    returned.countDown()
                }
            }, "queue-handoff-test-worker").start()

            assertTrue("Worker did not return from the handoff request", returned.await(10, TimeUnit.SECONDS))
            assertNull("Handoff touched an ExoPlayer from the wrong thread", failure.get())
            instrumentation.runOnMainSync { }
        } finally {
            if (bound) instrumentation.runOnMainSync { context.unbindService(connection) }
        }
    }
}
