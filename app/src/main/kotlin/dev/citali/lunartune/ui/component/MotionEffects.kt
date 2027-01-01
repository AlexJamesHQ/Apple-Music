/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * The liquid ripple and directional motion-blur shaders in this file are adapted from
 * sameerasw/Island, Copyright (c) 2025 Sameera Sandakelum, released under the MIT License.
 * The MIT notice is kept in the app's open-source notices.
 */

package dev.citali.lunartune.ui.component

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.isActive
import kotlin.math.abs

private const val LIQUID_RIPPLE_AGSL = """
    uniform shader inputShader;
    uniform float2 uResolution;
    uniform float2 uOrigin;
    uniform float uTime;
    uniform float uAmplitude;
    uniform float uFrequency;
    uniform float uDecay;
    uniform float uSpeed;

    half4 main(float2 fragCoord) {
        float2 pos = fragCoord;
        float distance = length(pos - uOrigin);
        float delay = distance / uSpeed;
        float time = max(0.0, uTime - delay);

        float wave1 = uAmplitude * sin(uFrequency * time) * exp(-uDecay * time);

        float subTime = max(0.0, time - 0.22);
        float wave2 = (uAmplitude * 0.55) * sin(uFrequency * 1.15 * subTime) * exp(-(uDecay * 0.8) * subTime);

        float totalWave = wave1 + wave2;
        float2 n = normalize(pos - uOrigin);
        float2 newPos = pos + totalWave * n;

        float highlight = 0.16 * (totalWave / max(1.0, uAmplitude));

        return inputShader.eval(newPos) + half4(highlight, highlight, highlight, 0.0);
    }
"""

private const val DIRECTIONAL_BLUR_AGSL = """
    uniform shader composable;
    uniform float2 resolution;
    uniform float scrollVelocity;
    uniform float isHorizontal;

    half4 main(float2 fragCoord) {
        const int SAMPLES = 10;
        half4 color = half4(0.0);
        float totalWeight = 0.0;
        float blurMagnitude = clamp(scrollVelocity * 22.0, -60.0, 60.0);

        for (int i = 0; i < SAMPLES; i++) {
            float offset = (float(i) / float(SAMPLES - 1) - 0.5) * blurMagnitude;

            float2 sampleCoord;
            if (isHorizontal > 0.5) {
                float clampedX = clamp(fragCoord.x + offset, 0.0, resolution.x);
                sampleCoord = float2(clampedX, fragCoord.y);
            } else {
                float clampedY = clamp(fragCoord.y + offset, 0.0, resolution.y);
                sampleCoord = float2(fragCoord.x, clampedY);
            }
            float weight = 1.0 - abs(offset / (abs(blurMagnitude) + 0.001)) * 0.5;

            color += composable.eval(sampleCoord) * weight;
            totalWeight += weight;
        }

        return color / totalWeight;
    }
"""

/**
 * Fires the app-open ripple. [fireOnce] only fires the first time in this process, so the
 * ripple plays when the app opens and not again when screens change.
 */
object AppOpenRipple {
    var trigger by mutableIntStateOf(0)
        private set

    private var played = false

    fun fireOnce() {
        if (!played) {
            played = true
            trigger++
        }
    }
}

/**
 * Liquid ripple over the content. Each change of [trigger] (above 0) plays one wave that starts
 * at [origin]; [Offset.Zero] means the centre of the content. Android 13 (API 33) and newer only.
 */
fun Modifier.liquidRipple(
    trigger: Int,
    origin: Offset = Offset.Zero,
    enabled: Boolean = true,
    durationMillis: Int = 3000,
    amplitudeDp: Float = 32f,
    frequency: Float = 12f,
    decay: Float = 4.5f,
    speedDp: Float = 1400f,
): Modifier =
    composed {
        if (!enabled) return@composed this

        val density = LocalDensity.current
        val animTime = remember { Animatable(0f) }

        LaunchedEffect(trigger) {
            if (trigger > 0) {
                animTime.snapTo(0f)
                animTime.animateTo(
                    targetValue = durationMillis / 1000f,
                    animationSpec = tween(durationMillis = durationMillis, easing = LinearEasing),
                )
                animTime.snapTo(0f)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33LiquidRipple.applyLiquidRipple(
                modifier = this,
                animTime = animTime,
                density = density.density,
                durationMillis = durationMillis,
                amplitudeDp = amplitudeDp,
                frequency = frequency,
                decay = decay,
                speedDp = speedDp,
                origin = origin,
            )
        } else {
            this
        }
    }

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Api33LiquidRipple {
    @Composable
    fun applyLiquidRipple(
        modifier: Modifier,
        animTime: Animatable<Float, *>,
        density: Float,
        durationMillis: Int,
        amplitudeDp: Float,
        frequency: Float,
        decay: Float,
        speedDp: Float,
        origin: Offset,
    ): Modifier {
        val shader = remember { RuntimeShader(LIQUID_RIPPLE_AGSL) }

        return modifier.graphicsLayer {
            val currentTime = animTime.value
            val maxTime = durationMillis / 1000f
            if (currentTime > 0f && currentTime < maxTime) {
                val amplitude = amplitudeDp * density
                val speed = speedDp * density

                val useCentre = origin == Offset.Zero
                val ox = if (useCentre) size.width / 2f else origin.x
                val oy = if (useCentre) size.height / 2f else origin.y

                shader.setFloatUniform("uResolution", size.width, size.height)
                shader.setFloatUniform("uOrigin", ox, oy)
                shader.setFloatUniform("uTime", currentTime)
                shader.setFloatUniform("uAmplitude", amplitude)
                shader.setFloatUniform("uFrequency", frequency)
                shader.setFloatUniform("uDecay", decay)
                shader.setFloatUniform("uSpeed", speed)

                renderEffect =
                    RenderEffect
                        .createRuntimeShaderEffect(shader, "inputShader")
                        .asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        }
    }
}

/**
 * Blurs a scrolling list along its scroll direction in proportion to its speed, and fades the
 * blur out when the list stops. Android 13 (API 33) and newer only.
 */
fun Modifier.scrollMotionBlur(
    listState: LazyListState,
    enabled: Boolean = true,
): Modifier =
    composed {
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return@composed this
        }

        val animatedVelocity = remember { Animatable(0f) }

        LaunchedEffect(listState) {
            var prevPosition = listScrollPosition(listState)
            var prevTimeNanos = 0L

            while (isActive) {
                var newVelocityToSnap = 0f
                withFrameNanos { frameTimeNanos ->
                    val currentPosition = listScrollPosition(listState)
                    if (prevTimeNanos != 0L) {
                        val dtMs = (frameTimeNanos - prevTimeNanos) / 1_000_000.0f
                        if (dtMs in 1f..100f) {
                            val delta = currentPosition - prevPosition
                            val targetVelocity = (delta / dtMs).coerceIn(-3f, 3f)
                            if (abs(delta) > 0.1f && listState.isScrollInProgress) {
                                newVelocityToSnap = animatedVelocity.value * 0.35f + targetVelocity * 0.65f
                            } else {
                                val decayed = animatedVelocity.value * 0.45f
                                newVelocityToSnap = if (abs(decayed) < 0.01f) 0f else decayed
                            }
                        } else {
                            newVelocityToSnap = 0f
                        }
                    }
                    prevPosition = currentPosition
                    prevTimeNanos = frameTimeNanos
                }
                animatedVelocity.snapTo(newVelocityToSnap)
            }
        }

        LaunchedEffect(listState.isScrollInProgress) {
            if (!listState.isScrollInProgress) {
                animatedVelocity.animateTo(0f, animationSpec = tween(60))
            }
        }

        Api33ScrollBlur.applyScrollMotionBlur(
            modifier = Modifier,
            animatedVelocity = animatedVelocity,
            isHorizontal = false,
        )
    }

/** Approximate scroll offset in pixels for a lazy list, from its first visible item and offset. */
private fun listScrollPosition(state: LazyListState): Float {
    val visible = state.layoutInfo.visibleItemsInfo
    val averageItemSize =
        visible
            .takeIf { it.isNotEmpty() }
            ?.map { it.size.toFloat() }
            ?.average()
            ?.toFloat()
            ?.takeIf { it > 0f }
            ?: 100f
    return state.firstVisibleItemIndex * averageItemSize + state.firstVisibleItemScrollOffset
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Api33ScrollBlur {
    @Composable
    fun applyScrollMotionBlur(
        modifier: Modifier,
        animatedVelocity: Animatable<Float, *>,
        isHorizontal: Boolean,
    ): Modifier {
        val shader = remember { RuntimeShader(DIRECTIONAL_BLUR_AGSL) }

        return modifier.graphicsLayer {
            val vel = animatedVelocity.value
            if (abs(vel) > 0.05f) {
                shader.setFloatUniform("resolution", size.width, size.height)
                shader.setFloatUniform("scrollVelocity", vel)
                shader.setFloatUniform("isHorizontal", if (isHorizontal) 1.0f else 0.0f)

                renderEffect =
                    RenderEffect
                        .createRuntimeShaderEffect(shader, "composable")
                        .asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        }
    }
}
