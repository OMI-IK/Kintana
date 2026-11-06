package com.omik.myapplication.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerColorTest {
    @Test
    fun couleurPochetteResteVisibleSurFondSombre() {
        val (fond, contour) = couleursMiniLecteur(Color(0xFF007F9E), themeSombre = true)

        assertTrue(maxOf(fond.red, fond.green, fond.blue) in 0.38f..0.46f)
        assertTrue(fond.green > fond.red)
        assertTrue(contour.green > fond.green)
    }

    @Test
    fun fondClairResteLisibleAvecTexteSombre() {
        val (fond, contour) = couleursMiniLecteur(Color(0xFF007F9E), themeSombre = false)

        assertTrue(maxOf(fond.red, fond.green, fond.blue) >= 0.90f)
        assertTrue(maxOf(contour.red, contour.green, contour.blue) < maxOf(fond.red, fond.green, fond.blue))
        assertTrue(fond.green > fond.red)
    }

    @Test
    fun fondNoirDePochetteNeMasquePasLaCouleurDesAccents() {
        val pixels = IntArray(1_000) { 0xFF050505.toInt() }
        repeat(40) { pixels[it] = 0xFF00A0C0.toInt() }

        val dominante = couleurDominanteDepuisPixels(pixels)
            ?: throw AssertionError("La couleur visible de la pochette doit être extraite")

        assertTrue(dominante.green > dominante.red)
        assertTrue(dominante.blue > dominante.red)
    }
}
