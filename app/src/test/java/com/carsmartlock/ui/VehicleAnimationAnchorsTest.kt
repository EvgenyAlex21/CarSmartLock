package com.carsmartlock.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleAnimationAnchorsTest {
    private fun assertInFrame(name: String, value: Float, min: Float = 0f, max: Float = 1f) {
        assertTrue("$name=$value is outside [$min, $max]", value >= min && value <= max)
    }

    private fun assertGeometryInFrame(name: String, anchors: VehicleAnchors) {
        // Only the visible 200°..340° upper arc is painted. The source ellipse is
        // intentionally taller than the viewport, matching the original TENET dome.
        fun assertArcVisible(label: String, left: Float, top: Float, width: Float, height: Float, strokeDp: Float) {
            val strokeX = strokeDp / 2f / 176f
            val strokeY = strokeDp / 2f / 132f
            val visibleLeft = left + width * 0.03f - strokeX
            val visibleRight = left + width * 0.97f + strokeX
            val visibleTop = top - strokeY
            val visibleBottom = top + height * 0.329f + strokeY
            assertTrue("$name $label left=$visibleLeft", visibleLeft >= 0f)
            assertTrue("$name $label right=$visibleRight", visibleRight <= 1f)
            // The very top of the outer glow is slightly clipped by design, as in the repository.
            assertTrue("$name $label top=$visibleTop", visibleTop >= -0.07f)
            assertInFrame("$name $label bottom", visibleBottom)
        }
        assertArcVisible("inner dome", anchors.domeLeft, anchors.domeTop, anchors.domeWidth, anchors.domeHeight, 3f)
        assertArcVisible("outer glow", anchors.glowLeft, anchors.glowTop, anchors.glowWidth, anchors.glowHeight, 5f)
        assertTrue("$name outer arc extends left", anchors.glowLeft < anchors.domeLeft)
        assertTrue("$name outer arc extends right", anchors.glowLeft + anchors.glowWidth > anchors.domeLeft + anchors.domeWidth)
        assertTrue("$name outer arc sits above inner arc", anchors.glowTop < anchors.domeTop)
        // Their top strokes remain separate (3 dp inner + 5 dp outer, half widths sum to 4 dp).
        assertTrue("$name dome arcs overlap", (anchors.domeTop - anchors.glowTop) * 132f > 4f)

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

        // The smoke now starts by the rear bumper and rises above the rear wheel.
        val maxParticleRadius = 0.032f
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
    fun t7KeepsTheOriginalSeparateInnerAndOuterDomeArcs() {
        val anchors = PhotoVehicleAnchors
        assertEquals(0.08f, anchors.domeLeft, 0.0001f)
        assertEquals(0.02f, anchors.domeTop, 0.0001f)
        assertEquals(0.84f, anchors.domeWidth, 0.0001f)
        assertEquals(1.08f, anchors.domeHeight, 0.0001f)
        assertEquals(0.02f, anchors.glowLeft, 0.0001f)
        assertEquals(-0.04f, anchors.glowTop, 0.0001f)
        assertEquals(0.96f, anchors.glowWidth, 0.0001f)
        assertEquals(1.20f, anchors.glowHeight, 0.0001f)
        assertTrue("outer arc must remain visibly larger", anchors.glowWidth > anchors.domeWidth && anchors.glowHeight > anchors.domeHeight)
    }

    @Test
    fun smokeStartsAtRearBumperRatherThanRearWheelForTenetPhotos() {
        TenetCatalog.models.forEach { model ->
            val anchors = photoAnchorsFor(model, TenetCatalog.bodyTypeFor(model))
            assertTrue("$model exhaust starts behind the trunk anchor", anchors.exhaustX > anchors.trunkX)
            assertTrue("$model exhaust starts above wheel height", anchors.exhaustY < 0.66f)
            assertTrue("$model smoke rises", anchors.smokeDy < 0f)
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
