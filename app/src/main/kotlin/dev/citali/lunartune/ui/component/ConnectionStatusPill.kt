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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.citali.lunartune.R
import kotlinx.coroutines.delay

/** What kind of connection the device is currently using. */
enum class ConnectionKind {
    WIFI,
    CELLULAR,
    OFFLINE,
}

private const val StatusPollIntervalMs = 30_000L

/** iOS green / red, so the dots read the same as the system status bar. */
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
 * Just the glyph: the open ring with the connection icon inside and the three state
 * dots sitting in its gap. Used by the header trigger, which swaps the account avatar
 * for this every so often.
 */
@Composable
fun ConnectionStatusRing(
    kind: ConnectionKind,
    updateAvailable: Boolean,
    hasError: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val dotPulse by
        rememberInfiniteTransition(label = "statusDot").animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1300),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "statusDotAlpha",
        )

    val online = kind != ConnectionKind.OFFLINE
    val ring =
        when (kind) {
            ConnectionKind.WIFI -> R.drawable.connection_ring_wifi
            ConnectionKind.CELLULAR -> R.drawable.connection_ring_cellular
            ConnectionKind.OFFLINE -> R.drawable.connection_ring_offline
        }
    val ringTint =
        when {
            hasError -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(ring),
            contentDescription = null,
            tint = ringTint,
            modifier = Modifier.fillMaxSize(),
        )
        Row(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StateDot(
                color = if (online) IosGreen else IosRed,
                active = true,
                alpha = if (online) dotPulse else 1f,
            )
            StateDot(
                color = IosBlue,
                active = updateAvailable,
                alpha = dotPulse,
            )
            StateDot(
                color = if (hasError) IosRed else IosAmber,
                active = hasError,
                alpha = if (hasError) dotPulse else 1f,
            )
        }
    }
}

@Composable
private fun StateDot(
    color: Color,
    active: Boolean,
    alpha: Float,
) {
    Box(
        modifier =
            Modifier
                .size(3.dp)
                .alpha(if (active) alpha.coerceIn(0.35f, 1f) else 0.28f)
                .background(if (active) color else color.copy(alpha = 0.5f), CircleShape),
    )
}
