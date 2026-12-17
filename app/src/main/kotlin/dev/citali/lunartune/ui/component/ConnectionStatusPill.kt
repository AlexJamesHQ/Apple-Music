/*
 * LunarTune (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.component

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/** What kind of connection the device is currently using. */
enum class ConnectionKind {
    WIFI,
    CELLULAR,
    OFFLINE,
}

private const val StatusPollIntervalMs = 30_000L

/** iOS status-bar palette, so the dots read like the system ones. */
private val IosGreen = Color(0xFF34C759)
private val IosRed = Color(0xFFFF3B30)
private val IosBlue = Color(0xFF0A84FF)
private val IosAmber = Color(0xFFFF9F0A)

/**
 * Reads the live connection state straight from the platform: polled every 30 seconds,
 * plus once whenever the app comes back to the foreground.
 */
@Composable
internal fun rememberConnectionKind(): ConnectionKind {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(readConnectionKind(context)) }

    LaunchedEffect(context) {
        while (true) {
            kind = readConnectionKind(context)
            delay(StatusPollIntervalMs)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    kind = readConnectionKind(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return kind
}

private fun readConnectionKind(context: Context): ConnectionKind {
    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ConnectionKind.OFFLINE
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        ?: return ConnectionKind.OFFLINE
    if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return ConnectionKind.OFFLINE
    }
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionKind.WIFI

        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionKind.CELLULAR

        else -> ConnectionKind.WIFI
    }
}

/**
 * The header's connection stamp, drawn the way the iPhone Duo status indicator is: one open
 * ring, the live connection glyph sitting in the middle of it, and the state dots in a row
 * *under* the circle rather than inside it.
 *
 * The dots arrive the way that icon's do: they show up white, a band of light sweeps twice
 * around the ring, and only then do the dots that have something to say take their colour. A
 * dot with nothing to report simply stays white.
 *
 * Ring, glyph and dots are all drawn from one canvas at one scale, so growing `size` grows the
 * whole stamp - nothing shrinks into a corner the way a fixed-size icon does.
 */
@Composable
fun ConnectionStatusRing(
    kind: ConnectionKind,
    updateAvailable: Boolean,
    hasError: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    val dotPulse by
        rememberInfiniteTransition(label = "statusDot").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1300),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "statusDotAlpha",
        )

    // 0 = all dots white, 1 = everything that has something to say is coloured.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(kind, updateAvailable, hasError) {
        reveal.snapTo(0f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
        )
    }

    val online = kind != ConnectionKind.OFFLINE
    val ink =
        when {
            hasError -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }

    val dots =
        listOf(
            // connection
            Triple(if (online) IosGreen else IosRed, true, if (online) dotPulse else 1f),
            // update
            Triple(IosBlue, updateAvailable, dotPulse),
            // error
            Triple(if (hasError) IosRed else IosAmber, hasError, dotPulse),
        )

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension
        val stroke = unit * 0.062f
        // The ring is sized to sit in the avatar's own footprint: its outer edge is 0.81 of
        // the 42dp slot, the dots take the last tenth underneath, and the whole stamp is
        // centred so it reads as one object instead of a small circle up in a big one.
        val center = Offset(unit * 0.5f, unit * 0.425f)
        val radius = unit * 0.374f
        val ringBox = Offset(center.x - radius, center.y - radius)
        val ringSize = Size(radius * 2f, radius * 2f)

        // The circular pass: one band of light travels twice around the ring while the dots
        // are still white, then fades as the colours come in. The ring itself dips back while
        // the band is running, otherwise white on white would hide the whole thing.
        val sweep = (reveal.value / 0.55f).coerceIn(0f, 1f)

        // The ring, open at the bottom: 76 degrees of air where the dots live.
        drawArc(
            color = ink.copy(alpha = 0.40f + 0.60f * sweep),
            startAngle = 133f,
            sweepAngle = 274f,
            useCenter = false,
            topLeft = ringBox,
            size = ringSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        if (sweep < 1f) {
            rotate(degrees = 720f * sweep, pivot = center) {
                drawArc(
                    color = lerp(IosBlue, ink, sweep).copy(alpha = 1f - 0.85f * sweep),
                    startAngle = 133f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = ringBox,
                    size = ringSize,
                    style = Stroke(width = stroke * 1.5f, cap = StrokeCap.Round),
                )
            }
        }

        val glyphBase = center.y + unit * 0.10f
        val glyphStroke = unit * 0.066f
        when (kind) {
            ConnectionKind.WIFI -> drawWifi(ink, center.x, glyphBase, unit, glyphStroke)
            ConnectionKind.CELLULAR -> drawBars(ink, center.x, glyphBase, unit)
            ConnectionKind.OFFLINE -> {
                drawWifi(ink, center.x, glyphBase, unit, glyphStroke)
                drawLine(
                    color = ink,
                    start = Offset(center.x - unit * 0.20f, glyphBase - unit * 0.22f),
                    end = Offset(center.x + unit * 0.20f, glyphBase + unit * 0.02f),
                    strokeWidth = glyphStroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Three dots under the ring - the iPhone Duo stamp puts its signal dots below the
        // circle, not inside it. White first, then coloured one after another.
        // Tight trio, the way the Duo icon packs its signal dots: the gap between two dots
        // is about a seventh of their diameter, so they read as one cluster instead of a row.
        val dotRadius = unit * 0.058f
        val dotGap = unit * 0.132f
        val dotY = unit * 0.905f
        dots.forEachIndexed { index, (color, active, alpha) ->
            val step = ((reveal.value - (0.40f + index * 0.09f)) / 0.45f).coerceIn(0f, 1f)
            val paint = if (active) lerp(Color.White, color, step) else Color.White
            val opacity = if (active) lerpFloat(0.70f, alpha, step) else 0.62f
            drawCircle(
                color = paint,
                radius = dotRadius,
                center = Offset(center.x + (index - 1) * dotGap, dotY),
                alpha = opacity,
            )
        }
    }
}

/** Two arcs and a nub, sized from the canvas so it fills the ring. */
private fun DrawScope.drawWifi(
    color: Color,
    cx: Float,
    baseY: Float,
    unit: Float,
    stroke: Float,
) {
    val radii = floatArrayOf(unit * 0.215f, unit * 0.118f)
    radii.forEach { r ->
        drawArc(
            color = color,
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(cx - r, baseY - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
    drawCircle(color = color, radius = stroke * 0.62f, center = Offset(cx, baseY))
}

/** Signal bars for cellular: three rounded columns of rising height. */
private fun DrawScope.drawBars(
    color: Color,
    cx: Float,
    baseY: Float,
    unit: Float,
) {
    val barWidth = unit * 0.085f
    val heights = floatArrayOf(unit * 0.13f, unit * 0.20f, unit * 0.275f)
    val spacing = unit * 0.135f
    heights.forEachIndexed { index, h ->
        val left = cx - barWidth / 2f + (index - 1) * spacing
        drawRoundRect(
            color = color,
            topLeft = Offset(left, baseY - h),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
    }
}
