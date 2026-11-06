package com.omik.myapplication

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.omik.myapplication.data.db.KintanaDb
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RatingPersistenceDatabaseTest {
    @Test
    fun savedRatingCanBeReadBackAfterTheWriterCompletes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = KintanaDb.getInstance(context)
        val songId = System.nanoTime().coerceAtLeast(1L)
        val expectedRating = 2.5f

        try {
            database.setRating(songId, expectedRating)

            assertEquals(expectedRating, database.getRating(songId), 0f)
            assertEquals(expectedRating, database.getAllRatings()[songId] ?: 0f, 0f)
        } finally {
            database.setRating(songId, 0f)
        }
    }
}
