/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

import dev.citali.lunartune.constants.CrossfadeCurve
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Overlap loudness coupling constant (κ = 0.41) modeling perceptual loudness summation of two
 * simultaneous full-mix music tracks. At the midpoint of [CrossfadeCurve.EQUAL_POWER], this
 * yields the broadcast -4.5 dB constant-loudness crossfade law (`1 / sqrt(2 * 1.41) ≈ 0.5955`)
 * while preserving exact `(1.0, 0.0)` and `(0.0, 1.0)` unity endpoints.
 */
internal const val CROSSFADE_OVERLAP_COUPLING = 0.41f

/**
 * Ceiling for the sum of the two handoff gains. Both hands land on the same sink, so their sum is
 * the worst case a coincident transient can reach. Capping it at exactly full scale removes every
 * clipped sample, but it also drags the pair 3 dB below the loudness law in the middle of every
 * fade, and a fade that sags and then steps back up at the switch is heard as a bump rather than
 * a blend. A little headroom above full scale costs a hair of soft clipping on the very loudest
 * coincidences only and keeps the level steady.
 */
internal const val CROSSFADE_PEAK_SUM_CEILING = 1.10f

internal data class CrossfadeGainPair(
    val outgoingGain: Float,
    val incomingGain: Float,
)

internal data class PlayerGainSplit(
    val playerVolume: Float,
    val postVolumeGain: Float,
)

/**
 * Share of the crossfade window that belongs to the outgoing song.
 *
 * The window is split in two instead of being overlapped: the outgoing song fades to silence
 * over this share, and only then does the incoming song start and fade up over what is left. The
 * two songs are therefore never audible at the same time.
 *
 * An overlapping crossfade was tried first, and the capture that settled it showed the seam
 * repaired to "0ms apart" and the song still heard twice: two audio outputs do not have the same
 * latency, nothing readable from a player reports that difference, and any overlap therefore
 * doubles the material however well the positions agree. Sound played one at a time cannot double.
 */
internal const val CROSSFADE_OUT_SHARE = 0.70f

internal fun calculateCrossfadeMixGains(
    curve: CrossfadeCurve,
    progress: Float,
): CrossfadeGainPair {
    val clampedProgress = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val outShare = CROSSFADE_OUT_SHARE
    // Phase 1 is the outgoing song alone, phase 2 the incoming song alone. The hand-over point
    // is the one instant where both are silent, which is where the players are swapped.
    val rawOut =
        if (clampedProgress < outShare) {
            curve.fadeOut(clampedProgress / outShare)
        } else {
            0f
        }.coerceIn(0f, 1f)
    val rawIn =
        if (clampedProgress <= outShare) {
            0f
        } else {
            curve.fadeIn((clampedProgress - outShare) / (1f - outShare))
        }.coerceIn(0f, 1f)
    val combinedLoudnessPower =
        (rawOut * rawOut) +
            (rawIn * rawIn) +
            (2f * CROSSFADE_OVERLAP_COUPLING * rawOut * rawIn)
    val attenuation =
        if (combinedLoudnessPower > 1f) {
            (1.0 / sqrt(combinedLoudnessPower.toDouble())).toFloat()
        } else {
            1f
        }
    // Kept as a guard even though only one side is ever non-zero now: a curve that returned a
    // value above one at an endpoint would otherwise reach the sink unclipped.
    val peakSum = (rawOut * attenuation) + (rawIn * attenuation)
    val peakGuard = if (peakSum > CROSSFADE_PEAK_SUM_CEILING) CROSSFADE_PEAK_SUM_CEILING / peakSum else 1f
    return CrossfadeGainPair(
        outgoingGain = (rawOut * attenuation * peakGuard).coerceIn(0f, 1f),
        incomingGain = (rawIn * attenuation * peakGuard).coerceIn(0f, 1f),
    )
}

/**
 * Equal-amplitude linear fade (`outgoing + incoming == 1.0`) for handing off between two
 * phase-aligned players rendering the exact same incoming track, avoiding the +3 dB spike that
 * equal-power curves produce on correlated signals.
 */
internal fun calculateCorrelatedHandoffGains(progress: Float): CrossfadeGainPair {
    val raw = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    // Ease the ends of the seam. The two gains still add up to exactly one, so nothing drops out
    // or doubles up in level, but neither side jumps away from or into full volume in a straight
    // line, which is what made the change of player feel like a switch being flicked.
    val t = raw * raw * (3f - 2f * raw)
    return CrossfadeGainPair(
        outgoingGain = 1f - t,
        incomingGain = t,
    )
}

/**
 * Splits a target linear gain (`0f..maxSafeGainFactor`) across `ExoPlayer.setVolume` (`0f..1f`)
 * and [PlaybackGainAndSyncAudioProcessor.postVolumeGain] (`1f..maxSafeGainFactor`) so positive
 * loudness normalization boosts above `1.0f` are preserved instead of clamped by ExoPlayer.
 */
internal fun splitPlayerAndPostGain(
    effectiveLinearGain: Float,
    maxSafeGainFactor: Float,
): PlayerGainSplit {
    val safeMax = maxSafeGainFactor.takeIf { it.isFinite() && it >= 1f } ?: 1f
    val clampedGain = effectiveLinearGain.takeIf { it.isFinite() }?.coerceIn(0f, safeMax) ?: 0f
    return if (clampedGain <= 1f) {
        PlayerGainSplit(playerVolume = clampedGain, postVolumeGain = 1f)
    } else {
        PlayerGainSplit(playerVolume = 1f, postVolumeGain = clampedGain)
    }
}

internal fun needsCorrectiveCrossfadeSeek(
    primaryPositionMs: Long,
    secondaryPositionMs: Long,
    maximumDriftMs: Long,
): Boolean {
    require(maximumDriftMs >= 0L)
    return abs(primaryPositionMs - secondaryPositionMs) > maximumDriftMs
}

internal fun hasPlaybackPositionAdvanced(
    positionAfterSeekMs: Long,
    currentPositionMs: Long,
): Boolean = currentPositionMs > positionAfterSeekMs

/**
 * Minimum buffered duration ahead of `localPlayer.currentPosition` required before scheduling
 * a muted PCM skip of [lagMs] milliseconds so dropping [lagMs] of frames cannot drain the
 * primary sample queue into a post-handoff rebuffer pause.
 */
internal fun requiredBufferBeforeCrossfadeSkipMs(
    lagMs: Long,
    postSkipCushionMs: Long,
    remainingTrackDurationMs: Long?,
    endGuardMs: Long,
): Long {
    val safeLag = lagMs.coerceAtLeast(0L)
    val safeCushion = postSkipCushionMs.coerceAtLeast(0L)
    val desired = safeLag + safeCushion
    if (remainingTrackDurationMs == null) return desired
    val availableBeforeEnd = (remainingTrackDurationMs - endGuardMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return desired.coerceAtMost(availableBeforeEnd)
}

/**
 * What to do about the distance between the two players at the seam.
 *
 * [driftMs] is `secondary - primary`: positive means the pipeline that is about to become
 * audible is ahead. Dropping that many decoded frames from a silent primary is the quiet repair;
 * a primary that has *overshot* cannot be pulled backwards without a seek, so the two sides are
 * re-seeked instead. Both are bounded by the caller's attempt budget.
 */
internal enum class CrossfadeHandoffAlignment {
    ALIGNED,

    /**
     * Off by a few tens of milliseconds. Repairing that costs a frame skip, which starves the
     * silent player's queue and can make it stall right where it is about to be heard; the seam
     * is short enough that leaving it alone is the better deal.
     */
    SMALL_DRIFT,
    DROP_FRAMES,
    RESEEK,
}

internal fun crossfadeHandoffAlignment(
    driftMs: Long,
    seamToleranceMs: Long,
    maximumSkipMs: Long,
    smallDriftMs: Long = seamToleranceMs,
): CrossfadeHandoffAlignment {
    require(seamToleranceMs >= 0L) { "seamToleranceMs must not be negative" }
    require(smallDriftMs >= seamToleranceMs) { "smallDriftMs must cover seamToleranceMs" }
    require(maximumSkipMs >= smallDriftMs) { "maximumSkipMs must cover smallDriftMs" }
    return when {
        abs(driftMs) <= seamToleranceMs -> CrossfadeHandoffAlignment.ALIGNED
        abs(driftMs) <= smallDriftMs -> CrossfadeHandoffAlignment.SMALL_DRIFT
        driftMs > 0L && driftMs <= maximumSkipMs -> CrossfadeHandoffAlignment.DROP_FRAMES
        else -> CrossfadeHandoffAlignment.RESEEK
    }
}
