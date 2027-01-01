/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.component

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.hypot

/** Process-wide flag so the app-open ripple plays once per app launch, not on every recomposition or screen. */
private object AppOpenRippleState {
    var played = false
}

/**
 * Draws one expanding ripple from the centre of the content the first time the app is shown
 * in this process. Does nothing when [enabled] is false or the ripple has already played.
 */
fun Modifier.appOpenRipple(enabled: Boolean): Modifier =
    composed {
        val progress = remember { Animatable(1f) }

        LaunchedEffect(enabled) {
            if (enabled && !AppOpenRippleState.played) {
                AppOpenRippleState.played = true
                progress.snapTo(0f)
                progress.animateTo(1f, tween(durationMillis = 900, easing = LinearOutSlowInEasing))
            }
        }

        this.drawWithContent {
            drawContent()
            val p = progress.value
            if (p < 1f) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = hypot(size.width, size.height) / 2f
                val radius = maxRadius * p
                drawCircle(
                    color = Color.White,
                    radius = radius,
                    center = center,
                    alpha = (1f - p) * 0.18f,
                )
                drawCircle(
                    color = Color.White,
                    radius = radius,
                    center = center,
                    alpha = (1f - p) * 0.45f,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }

/**
 * Blurs a scrolling list in proportion to how fast it moves. Android 12 (API 31) and newer only;
 * older devices get the unchanged modifier.
 */
fun Modifier.motionBlurOnScroll(
    listState: LazyListState,
    enabled: Boolean,
): Modifier =
    composed {
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return@composed this
        }

        var radius by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(listState) {
            var prevPosition = Float.NaN
            var prevNanos = 0L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    val visible = listState.layoutInfo.visibleItemsInfo
                    val avgItemSize =
                        visible.map { it.size.toFloat() }.average().toFloat().takeIf { it > 0f } ?: 100f
                    val position =
                        listState.firstVisibleItemIndex * avgItemSize + listState.firstVisibleItemScrollOffset
                    if (!prevPosition.isNaN() && prevNanos != 0L) {
                        val dtMs = (frameNanos - prevNanos) / 1_000_000f
                        if (dtMs in 1f..100f) {
                            val pxPerSecond = abs(position - prevPosition) / dtMs * 1000f
                            val target = (pxPerSecond / 400f).coerceIn(0f, 8f)
                            // Rise quickly with speed, fade back slowly when the list stops.
                            radius = maxOf(target, radius * 0.9f)
                        }
                    }
                    prevPosition = position
                    prevNanos = frameNanos
                }
            }
        }

        this.graphicsLayer {
            val r = radius
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && r >= 0.5f) {
                renderEffect =
                    RenderEffect
                        .createBlurEffect(r, r, Shader.TileMode.CLAMP)
                        .asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        }
    }
