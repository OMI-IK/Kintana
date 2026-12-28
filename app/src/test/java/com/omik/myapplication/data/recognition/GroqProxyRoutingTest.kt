package com.omik.myapplication.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqProxyRoutingTest {
    @Test
    fun prefersPersonalKeyOverProxy() {
        val route = GroqRouting.resolve(
            personalApiKey = "  gsk_personal_123  ",
            proxyUrl = "https://kintana-groq.example.workers.dev/",
            firebaseIdToken = "firebase-jwt-abc"
        )
        assertNotNull(route)
        assertEquals(GroqRouting.DIRECT_BASE_URL, route?.baseUrl)
        assertEquals("gsk_personal_123", route?.bearerToken)
        assertFalse(route!!.viaProxy)
    }

    @Test
    fun usesProxyWhenNoPersonalKeyAndFirebaseTokenPresent() {
        val route = GroqRouting.resolve(
            personalApiKey = "   ",
            proxyUrl = "https://kintana-groq.example.workers.dev/",
            firebaseIdToken = "firebase-jwt-abc"
        )
        assertNotNull(route)
        assertEquals("https://kintana-groq.example.workers.dev", route?.baseUrl)
        assertEquals("firebase-jwt-abc", route?.bearerToken)
        assertTrue(route!!.viaProxy)
    }

    @Test
    fun returnsNullWhenNeitherKeyNorProxyTokenAvailable() {
        assertNull(GroqRouting.resolve(null, "https://kintana-groq.example.workers.dev", null))
        assertNull(GroqRouting.resolve("", "", "firebase-jwt-abc"))
    }

    @Test
    fun validatesHttpsProxyUrl() {
        assertTrue(GroqRouting.isProxyConfigured("https://kintana-groq.example.workers.dev"))
        assertFalse(GroqRouting.isProxyConfigured(""))
        assertFalse(GroqRouting.isProxyConfigured("http://insecure.example.com"))
    }
}
