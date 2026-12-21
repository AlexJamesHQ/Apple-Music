/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

import dev.citali.lunartune.constants.CrossfadeCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeHandoffPolicyTest {
    @Test
    fun gains_startOnTheOutgoingSongAlone_andEndOnTheIncomingSongAlone() {
        val atStart = calculateCrossfadeGains(CrossfadeCurve.EQUAL_POWER, 0f)
        assertEquals(1f, atStart.outgoingGain, 0.0001f)
        assertEquals(0f, atStart.incomingGain, 0.0001f)

        val atEnd = calculateCrossfadeGains(CrossfadeCurve.EQUAL_POWER, 1f)
        assertEquals(0f, atEnd.outgoingGain, 0.0001f)
        assertEquals(1f, atEnd.incomingGain, 0.0001f)
    }

    @Test
    fun gains_followTheCurveTheUserPicked() {
        val progress = 0.35f
        CrossfadeCurve.values().forEach { curve ->
            val gains = calculateCrossfadeGains(curve, progress)
            assertEquals(curve.fadeOut(progress), gains.outgoingGain, 0.0001f)
            assertEquals(curve.fadeIn(progress), gains.incomingGain, 0.0001f)
        }
    }

    @Test
    fun equalPower_midpointCrossesAtSeventyPercentOnBothSides() {
        val midpoint = calculateCrossfadeGains(CrossfadeCurve.EQUAL_POWER, 0.5f)
        assertEquals(0.7071f, midpoint.outgoingGain, 0.001f)
        assertEquals(0.7071f, midpoint.incomingGain, 0.001f)
    }

    @Test
    fun bothSongs_areAudibleThroughTheWindow_theWayViviFades() {
        val quarter = calculateCrossfadeGains(CrossfadeCurve.EASE_OUT_QUAD, 0.25f)
        assertTrue(quarter.outgoingGain > 0f)
        assertTrue(quarter.incomingGain > 0f)
    }

    @Test
    fun gains_stayInsideUnityForAnyProgress() {
        listOf(-0.5f, 0f, 0.2f, 0.5f, 0.9f, 1f, 1.5f, Float.NaN).forEach { progress ->
            val gains = calculateCrossfadeGains(CrossfadeCurve.EASE_OUT_CUBIC, progress)
            assertTrue(gains.outgoingGain in 0f..1f)
            assertTrue(gains.incomingGain in 0f..1f)
        }
    }

    @Test
    fun outgoingNeverGrows_whileIncomingNeverShrinks() {
        var previous = calculateCrossfadeGains(CrossfadeCurve.EQUAL_POWER, 0f)
        generateSequence(1) { it + 1 }.take(20).forEach { step ->
            val gains = calculateCrossfadeGains(CrossfadeCurve.EQUAL_POWER, step / 20f)
            assertTrue(gains.outgoingGain <= previous.outgoingGain + 0.0001f)
            assertTrue(gains.incomingGain >= previous.incomingGain - 0.0001f)
            previous = gains
        }
    }

    @Test
    fun playbackPositionMustMoveForward_afterSeek() {
        assertFalse(hasPlaybackPositionAdvanced(10_000L, 10_000L))
        assertTrue(hasPlaybackPositionAdvanced(10_000L, 10_260L))
    }
}
