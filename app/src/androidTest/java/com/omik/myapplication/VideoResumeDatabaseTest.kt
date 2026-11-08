package com.omik.myapplication

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.omik.myapplication.data.video.VideoResumeDatabase
import com.omik.myapplication.data.video.VideoResumeEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoResumeDatabaseTest {
    private lateinit var database: VideoResumeDatabase

    @Before fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), VideoResumeDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After fun tearDown() = database.close()

    @Test fun savesEachVideoSeparatelyAndOrdersMostRecentFirst() {
        val dao = database.videoResumeDao()
        dao.put(VideoResumeEntity(11L, 1_000L, 100L))
        dao.put(VideoResumeEntity(22L, 2_000L, 200L))
        assertEquals(listOf(22L, 11L), dao.getAll().map { it.videoId })
        dao.put(VideoResumeEntity(11L, 1_500L, 300L))
        assertEquals(listOf(11L, 22L), dao.getAll().map { it.videoId })
        assertEquals(1_500L, dao.find(11L)?.positionMs)
        assertEquals(2_000L, dao.find(22L)?.positionMs)
        dao.delete(11L)
        assertNull(dao.find(11L))
        assertEquals(listOf(22L), dao.getAll().map { it.videoId })
    }
}
