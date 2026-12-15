package com.carsmartlock.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleAnimationAnchorsTest {
    private fun assertInFrame(name: String, value: Float, min: Float = 0f, max: Float = 1f) {
        assertTrue("$name=$value is outside [$min, $max]", value >= min && value <= max)
    }

    private fun assertGeometryInFrame(name: String, anchors: VehicleAnchors) {
        assertInFrame("$name domeLeft", anchors.domeLeft)
        assertInFrame("$name domeRight", anchors.domeLeft + anchors.domeWidth)
        assertInFrame("$name domeTop", anchors.domeTop)
        assertInFrame("$name domeBottom", anchors.domeTop + anchors.domeHeight)
        assertInFrame("$name glowLeft", anchors.glowLeft)
        assertInFrame("$name glowRight", anchors.glowLeft + anchors.glowWidth)
        assertInFrame("$name glowTop", anchors.glowTop)
        assertInFrame("$name glowBottom", anchors.glowTop + anchors.glowHeight)
        // Include the half-width of the 5 dp outer halo stroke at the fixed 176x132 dp canvas.
        val halfHaloStrokeX = 2.5f / 176f
        val halfHaloStrokeY = 2.5f / 132f
        assertTrue("$name halo stroke clips left", anchors.glowLeft >= halfHaloStrokeX)
        assertTrue("$name halo stroke clips right", anchors.glowLeft + anchors.glowWidth <= 1f - halfHaloStrokeX)
        assertTrue("$name halo stroke clips top", anchors.glowTop >= halfHaloStrokeY)
        assertTrue("$name halo stroke clips bottom", anchors.glowTop + anchors.glowHeight <= 1f - halfHaloStrokeY)

        // The doors are drawn with either source direction: normal silhouette/T7 or mirrored T9/A8.
        for (direction in listOf(-1f, 1f)) {
            listOf(
                anchors.frontDoorX,
                anchors.frontDoorX + 0.08f * direction,
                anchors.frontDoorX - 0.02f * direction,
                anchors.frontDoorX + 0.06f * direction,
                anchors.frontDoorX + 0.10f * direction,
                anchors.rearDoorX,
                anchors.rearDoorX + 0.08f * direction,
                anchors.rearDoorX - 0.02f * direction,
                anchors.rearDoorX + 0.06f * direction,
                anchors.hoodX,
                anchors.hoodX - 0.10f * direction,
                anchors.hoodX - 0.12f * direction,
                anchors.trunkX,
                anchors.trunkX + 0.09f * direction,
                anchors.trunkX + 0.04f * direction
            ).forEachIndexed { index, x -> assertInFrame("$name panel[$direction,$index]", x) }
        }

        assertInFrame("$name frontDoorY", anchors.beltY + 0.16f)
        assertInFrame("$name rearDoorY", anchors.beltY + 0.16f)
        assertInFrame("$name hoodY", anchors.hoodY)
        assertInFrame("$name hoodOpenY", anchors.hoodY - 0.16f)
        assertInFrame("$name trunkY", anchors.trunkY)
        assertInFrame("$name trunkOpenY", anchors.trunkY - 0.14f)

        // Exhaust particles grow to ~4.3% of the canvas; keep their entire flight visible.
        val maxParticleRadius = 0.043f
        // The small secondary smoke orb is shifted by 0.55r and has radius 0.72r.
        val maxHorizontalSmokeExtent = maxParticleRadius * 1.27f
        assertInFrame("$name smokeLeft", anchors.exhaustX + minOf(0f, anchors.smokeDx) - maxHorizontalSmokeExtent)
        assertInFrame("$name smokeRight", anchors.exhaustX + maxOf(0f, anchors.smokeDx) + maxHorizontalSmokeExtent)
        assertInFrame("$name smokeTop", anchors.exhaustY + minOf(0f, anchors.smokeDy) - maxParticleRadius)
        assertInFrame("$name smokeBottom", anchors.exhaustY + maxOf(0f, anchors.smokeDy) + maxParticleRadius)
    }

    @Test
    fun allGenericBodyTypesKeepEveryOverlayInsideTheCanvas() {
        VehicleBodyType.entries.forEach { bodyType ->
            assertGeometryInFrame("silhouette/${bodyType.key}", anchorsFor(bodyType))
        }
    }

    @Test
    fun everyTenetModelAndPaintKeepsEveryOverlayInsideItsPhotoCanvas() {
        TenetCatalog.models.forEach { model ->
            val bodyType = TenetCatalog.bodyTypeFor(model)
            TenetCatalog.paintsFor(model).forEach { paint ->
                assertGeometryInFrame("TENET/$model/${paint.id}", photoAnchorsFor(model, bodyType))
            }
        }
    }

    @Test
    fun truckDoorAnchorsStayOnTheCabRatherThanTheCargoBody() {
        val anchors = anchorsFor(VehicleBodyType.TRUCK)
        // The generic truck's cab occupies x=0.08..0.37; doors must not be drawn on the trailer.
        assertTrue("truck front door should be on cab", anchors.frontDoorX in 0.08f..0.37f)
        assertTrue("truck rear door should be on cab", anchors.rearDoorX in 0.08f..0.37f)
        assertTrue("truck rear door should remain behind the front door", anchors.rearDoorX > anchors.frontDoorX)
    }

    @Test
    fun t9AndA8MirroredSmokeDoesNotLeaveThePhotoCanvas() {
        listOf("T9", "A8").forEach { model ->
            assertTrue("$model must be mirrored", TenetCatalog.shouldMirrorPhoto(model))
            val anchors = photoAnchorsFor(model, TenetCatalog.bodyTypeFor(model))
            assertTrue("$model smoke must drift rearward after mirroring", anchors.smokeDx > 0f)
            assertGeometryInFrame("TENET/$model", anchors)
        }
    }
}
