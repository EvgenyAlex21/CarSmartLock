package com.carsmartlock.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TenetPhotoCatalogTest {
    @Test
    fun everyConfiguredModelColorHasHttpsPhoto() {
        TenetCatalog.models.forEach { model ->
            TenetCatalog.paintsFor(model).forEach { paint ->
                assertNotNull("Missing HTTPS photo for $model / ${paint.id}", TenetCatalog.photoUrl(model, paint.id))
            }
        }
    }

    @Test
    fun t9AndA8AreMirroredAndTheirAnimationAnchorsFollowTheNewDirection() {
        assertTrue(TenetCatalog.shouldMirrorPhoto("T9"))
        assertTrue(TenetCatalog.shouldMirrorPhoto("A8"))
        assertTrue(!TenetCatalog.shouldMirrorPhoto("T7"))

        val t9 = photoAnchorsFor("T9", VehicleBodyType.SUV)
        assertEquals(0.21f, t9.hoodX, 0.001f)
        assertEquals(0.87f, t9.trunkX, 0.001f)
        assertEquals(0.90f, t9.exhaustX, 0.001f)
        assertTrue(t9.smokeDx > 0f)

        val a8 = photoAnchorsFor("A8", VehicleBodyType.SEDAN)
        assertEquals(0.22f, a8.hoodX, 0.001f)
        assertEquals(0.86f, a8.trunkX, 0.001f)
        assertEquals(0.89f, a8.exhaustX, 0.001f)
        assertTrue(a8.smokeDx > 0f)
    }

    @Test
    fun embeddedFallbackDoesNotShowAnotherPaintWhenAColorWasSelected() {
        val blackT7 = TenetCatalog.photoResourceNames("T7", "black")
        assertTrue(blackT7.contains("tenet_t7_graphite"))

        val whiteT7 = TenetCatalog.photoResourceNames("T7", "white")
        assertTrue(whiteT7.contains("tenet_t7_white"))
        assertTrue(!whiteT7.contains("tenet_t7_graphite"))
        assertTrue(!whiteT7.contains("tenet_t7_user"))

        val blackT9 = TenetCatalog.photoResourceNames("T9", "black")
        assertEquals(listOf("tenet_t9_black"), blackT9)
    }

    @Test
    fun everyModelColorHasAConsistentModelSpecificAnimationGeometry() {
        TenetCatalog.models.forEach { model ->
            val body = TenetCatalog.bodyTypeFor(model)
            TenetCatalog.paintsFor(model).forEach { paint ->
                val anchors = photoAnchorsFor(model, body)
                assertTrue("dome left outside frame for $model/${paint.id}", anchors.domeLeft >= 0f)
                assertTrue("dome right outside frame for $model/${paint.id}", anchors.domeLeft + anchors.domeWidth <= 1f)
                assertTrue("dome top outside frame for $model/${paint.id}", anchors.domeTop >= 0f)
                assertTrue("dome bottom outside frame for $model/${paint.id}", anchors.domeTop + anchors.domeHeight <= 1f)
            }
        }
    }
}
