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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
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
 * The header's connection stamp: an open ring with the live connection glyph inside it and
 * the three state dots sitting between them (connection, update, error).
 *
 * Everything is drawn from one canvas at one scale, so the glyph and the dots grow with the
 * `size` instead of shrinking into a corner of the box like a fixed-size icon would.
 */
@Composable
fun ConnectionStatusRing(
    kind: ConnectionKind,
    updateAvailable: Boolean,
    hasError: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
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

    val online = kind != ConnectionKind.OFFLINE
    val ink =
        when {
            hasError -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension
        val stroke = unit * 0.048f
        val center = Offset(unit * 0.5f, unit * 0.46f)
        val radius = unit * 0.40f

        // The ring, open at the bottom: 76 degrees of air where the dots live.
        drawArc(
            color = ink,
            startAngle = 128f,
            sweepAngle = 284f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        val glyphBase = center.y + unit * 0.05f
        val glyphStroke = unit * 0.072f
        when (kind) {
            ConnectionKind.WIFI -> drawWifi(ink, center.x, glyphBase, unit, glyphStroke)
            ConnectionKind.CELLULAR -> drawBars(ink, center.x, glyphBase, unit)
            ConnectionKind.OFFLINE -> {
                drawWifi(ink, center.x, glyphBase, unit, glyphStroke)
                drawLine(
                    color = ink,
                    start = Offset(center.x - unit * 0.20f, glyphBase - unit * 0.24f),
                    end = Offset(center.x + unit * 0.20f, glyphBase + unit * 0.02f),
                    strokeWidth = glyphStroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Three dots, inside the ring, under the glyph.
        val dotRadius = unit * 0.052f
        val dotGap = unit * 0.115f
        val dotY = center.y + unit * 0.245f
        val dotAlpha = if (online) dotPulse else 1f
        drawCircle(
            color = if (online) IosGreen else IosRed,
            radius = dotRadius,
            center = Offset(center.x - dotGap, dotY),
            alpha = dotAlpha,
        )
        drawCircle(
            color = IosBlue,
            radius = dotRadius,
            center = Offset(center.x, dotY),
            alpha = if (updateAvailable) dotPulse else 0.30f,
        )
        drawCircle(
            color = if (hasError) IosRed else IosAmber,
            radius = dotRadius,
            center = Offset(center.x + dotGap, dotY),
            alpha = if (hasError) dotPulse else 0.30f,
        )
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
    val radii = floatArrayOf(unit * 0.245f, unit * 0.135f)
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
    val heights = floatArrayOf(unit * 0.14f, unit * 0.21f, unit * 0.28f)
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
