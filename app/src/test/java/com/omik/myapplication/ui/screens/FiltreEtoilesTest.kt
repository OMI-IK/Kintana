package com.omik.myapplication.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class FiltreEtoilesTest {
    @Test
    fun singularBelowTwoStarsAndPluralFromTwoStars() {
        assertEquals("0,5 étoile", libelleFiltreEtoiles(0.5f))
        assertEquals("1 étoile", libelleFiltreEtoiles(1f))
        assertEquals("1,5 étoile", libelleFiltreEtoiles(1.5f))
        assertEquals("2 étoiles", libelleFiltreEtoiles(2f))
        assertEquals("3,5 étoiles", libelleFiltreEtoiles(3.5f))
        assertEquals("5 étoiles", libelleFiltreEtoiles(5f))
    }
}
