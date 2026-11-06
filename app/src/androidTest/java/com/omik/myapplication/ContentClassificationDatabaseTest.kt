package com.omik.myapplication

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContentClassificationDatabaseTest {
    @Test
    fun classificationIsPersistedInLocalDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = KintanaDb.getInstance(context)
        val songId = System.nanoTime().coerceAtLeast(1L)
        val category = requireNotNull(database.creerCategoriePersonnalisee("Test-${System.nanoTime()}"))
        val expected = ContentClassification(
            type = ContentType.MUSIC,
            isClassical = true,
            isInstrumental = true,
            customCategoryIds = setOf(category.id)
        )

        try {
            database.setContentClassification(songId, expected)
            assertEquals(expected, database.getContentClassification(songId))
            assertEquals(expected, database.getAllContentClassifications()[songId])
            assertEquals(category, database.getCustomCategories().single { it.id == category.id })
        } finally {
            database.writableDatabase.delete(
                "content_classifications",
                "song_id = ?",
                arrayOf(songId.toString())
            )
            database.writableDatabase.delete(
                "custom_category_tracks",
                "song_id = ?",
                arrayOf(songId.toString())
            )
            database.writableDatabase.delete(
                "custom_categories",
                "id = ?",
                arrayOf(category.id.toString())
            )
        }
    }
}
