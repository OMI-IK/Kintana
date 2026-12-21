package com.omik.myapplication.data.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckerVersionTest {

    @Test
    fun encodesStableVersions() {
        assertEquals(10500, UpdateChecker.versionCodeOf("1.5.0"))
        assertEquals(10413, UpdateChecker.versionCodeOf("v1.4.13"))
        assertEquals(20000, UpdateChecker.versionCodeOf("2.0"))
    }

    @Test
    fun acceptsPreReleaseSuffixes() {
        assertEquals(10414, UpdateChecker.versionCodeOf("1.4.14-beta"))
        assertEquals(10414, UpdateChecker.versionCodeOf("v1.4.14+ci.42"))
    }

    @Test
    fun rejectsValuesThatDoNotFitTheSchema() {
        assertEquals(0, UpdateChecker.versionCodeOf("inconnue"))
        assertEquals(0, UpdateChecker.versionCodeOf("1.100.0"))
        assertEquals(0, UpdateChecker.versionCodeOf("1.4.100"))
        assertEquals(0, UpdateChecker.versionCodeOf("999999.0.0"))
    }
}
