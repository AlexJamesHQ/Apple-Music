/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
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
    fun correctiveSeek_isSkipped_whenDriftIsWithinTolerance() {
        assertFalse(
            needsCorrectiveCrossfadeSeek(
                primaryPositionMs = 10_040L,
                secondaryPositionMs = 10_000L,
                maximumDriftMs = 75L,
            ),
        )
        assertFalse(needsCorrectiveCrossfadeSeek(10_075L, 10_000L, maximumDriftMs = 75L))
    }

    @Test
    fun correctiveSeek_isRequired_whenDriftExceedsTolerance_inEitherDirection() {
        assertTrue(needsCorrectiveCrossfadeSeek(9_900L, 10_000L, maximumDriftMs = 75L))
        assertTrue(needsCorrectiveCrossfadeSeek(10_100L, 10_000L, maximumDriftMs = 75L))
    }

    @Test
    fun playbackPositionMustMoveForward_afterSeek() {
        assertFalse(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 10_000L),
        )
        assertFalse(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 9_999L),
        )
        assertTrue(
            hasPlaybackPositionAdvanced(positionAfterSeekMs = 10_000L, currentPositionMs = 10_001L),
        )
    }

    @Test
    fun crossfadeMixGains_followTheCurveTheUserPicked_withNothingAppliedOnTop() {
        CrossfadeCurve.values().forEach { curve ->
            val start = calculateCrossfadeMixGains(curve, 0f)
            assertEquals("fadeOut(0) for $curve", 1f, start.outgoingGain, 1e-5f)
            assertEquals("fadeIn(0) for $curve", 0f, start.incomingGain, 1e-5f)

            val end = calculateCrossfadeMixGains(curve, 1f)
            assertEquals("fadeOut(1) for $curve", 0f, end.outgoingGain, 1e-5f)
            assertEquals("fadeIn(1) for $curve", 1f, end.incomingGain, 1e-5f)

            for (step in 0..20) {
                val progress = step / 20f
                val gains = calculateCrossfadeMixGains(curve, progress)
                assertEquals(
                    "outgoing at t=$progress for $curve",
                    curve.fadeOut(progress),
                    gains.outgoingGain,
                    1e-5f,
                )
                assertEquals(
                    "incoming at t=$progress for $curve",
                    curve.fadeIn(progress),
                    gains.incomingGain,
                    1e-5f,
                )
            }
        }
    }

    @Test
    fun equalPowerMixGains_crossAtSeventyPercentOnBothSides() {
        val mid = calculateCrossfadeMixGains(CrossfadeCurve.EQUAL_POWER, 0.5f)
        assertEquals(0.7071f, mid.outgoingGain, 0.002f)
        assertEquals(0.7071f, mid.incomingGain, 0.002f)
    }

    @Test
    fun bothSongs_areAudibleThroughTheWholeWindow() {
        val quarter = calculateCrossfadeMixGains(CrossfadeCurve.EASE_OUT_QUAD, 0.25f)
        assertTrue(quarter.outgoingGain > 0f)
        assertTrue(quarter.incomingGain > 0f)
    }

    @Test
    fun correlatedHandoffGains_maintainConstantAmplitudeAcrossSameTrackSplice() {
        for (step in 0..10) {
            val progress = step / 10f
            val handoff = calculateCorrelatedHandoffGains(progress)
            assertEquals(1f, handoff.outgoingGain + handoff.incomingGain, 1e-5f)
        }
    }

    @Test
    fun splitPlayerAndPostGain_routesPositiveNormalizationBoostToProcessor() {
        val attenuated = splitPlayerAndPostGain(effectiveLinearGain = 0.48f, maxSafeGainFactor = 1.414f)
        assertEquals(0.48f, attenuated.playerVolume, 1e-5f)
        assertEquals(1f, attenuated.postVolumeGain, 1e-5f)

        val boosted = splitPlayerAndPostGain(effectiveLinearGain = 1.32f, maxSafeGainFactor = 1.414f)
        assertEquals(1f, boosted.playerVolume, 1e-5f)
        assertEquals(1.32f, boosted.postVolumeGain, 1e-5f)

        val clamped = splitPlayerAndPostGain(effectiveLinearGain = 2.0f, maxSafeGainFactor = 1.414f)
        assertEquals(1f, clamped.playerVolume, 1e-5f)
        assertEquals(1.414f, clamped.postVolumeGain, 1e-5f)
    }

    @Test
    fun requiredBufferBeforeCrossfadeSkip_includesPostSkipCushion_andClampsNearTrackEnd() {
        assertEquals(
            2_300L,
            requiredBufferBeforeCrossfadeSkipMs(
                lagMs = 800L,
                postSkipCushionMs = 1_500L,
                remainingTrackDurationMs = 30_000L,
                endGuardMs = 150L,
            ),
        )
        assertEquals(
            2_300L,
            requiredBufferBeforeCrossfadeSkipMs(
                lagMs = 800L,
                postSkipCushionMs = 1_500L,
                remainingTrackDurationMs = null,
                endGuardMs = 150L,
            ),
        )
        assertEquals(
            850L,
            requiredBufferBeforeCrossfadeSkipMs(
                lagMs = 800L,
                postSkipCushionMs = 1_500L,
                remainingTrackDurationMs = 1_000L,
                endGuardMs = 150L,
            ),
        )
    }
}
