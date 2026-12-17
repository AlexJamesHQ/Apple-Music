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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.citali.lunartune.R
import kotlinx.coroutines.delay

/** What kind of connection the device is currently using. */
enum class ConnectionKind {
    WIFI,
    CELLULAR,
    OFFLINE,
}

private const val StatusPollIntervalMs = 30_000L

/** iOS green / red, so the dot reads the same as the system status bar. */
private val IosGreen = Color(0xFF34C759)
private val IosRed = Color(0xFFFF3B30)

/**
 * Reads the live connection state straight from the platform.
 *
 * No callback plumbing: the value is polled every [StatusPollIntervalMs] (plus once
 * immediately), which is what the header asked for and keeps the pill correct after
 * the device moves between Wi-Fi and mobile data.
 */
@Composable
private fun rememberConnectionKind(): ConnectionKind {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(readConnectionKind(context)) }

    LaunchedEffect(context) {
        while (true) {
            kind = readConnectionKind(context)
            delay(StatusPollIntervalMs)
        }
    }

    // Coming back from the background should not show a stale glyph for up to half a
    // minute; the 30s cadence still governs everything while the screen is live.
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
 * The iOS-style status pill that sits beside the account avatar in the home header:
 * Wi-Fi or mobile-data glyph, a green/red dot for connectivity, and a second,
 * softly pulsing dot when a build update is waiting. Tapping it opens the account
 * menu, exactly like before.
 */
@Composable
fun ConnectionStatusPill(
    updateAvailable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = rememberConnectionKind()
    val online = kind != ConnectionKind.OFFLINE

    val glyph =
        when (kind) {
            ConnectionKind.WIFI -> R.drawable.wifi_status
            ConnectionKind.CELLULAR -> R.drawable.cellular_status
            ConnectionKind.OFFLINE -> R.drawable.wifi_off_status
        }

    val label =
        stringResource(
            when (kind) {
                ConnectionKind.WIFI -> R.string.connection_status_wifi
                ConnectionKind.CELLULAR -> R.string.connection_status_cellular
                ConnectionKind.OFFLINE -> R.string.connection_status_offline
            },
        )
    val dotColor = if (online) IosGreen else IosRed
    val pulse by
        rememberInfiniteTransition(label = "connectionDot").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1400),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "connectionDotAlpha",
        )

    Surface(
        modifier =
            modifier.clickable(
                onClickLabel = label,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(glyph),
                contentDescription = label,
                modifier = Modifier.size(15.dp),
            )
            StatusDot(
                color = dotColor,
                modifier = Modifier.alpha(if (online) pulse else 1f),
            )
            if (updateAvailable) {
                StatusDot(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.alpha(pulse),
                )
            }
        }
    }
}

@Composable
private fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Box(
        modifier =
            modifier
                .size(7.dp)
                .background(color, CircleShape),
    )
}

/** Compact textual form, handy for content descriptions elsewhere. */
@Composable
fun ConnectionKind.label(): String =
    stringResource(
        when (this) {
            ConnectionKind.WIFI -> R.string.connection_status_wifi
            ConnectionKind.CELLULAR -> R.string.connection_status_cellular
            ConnectionKind.OFFLINE -> R.string.connection_status_offline
        },
    )

/** Kept for callers that want the weight of the glyph label in the pill. */
internal val StatusLabelWeight = FontWeight.SemiBold

/** Accessibility text that also mentions whether an update is waiting. */
@Composable
fun connectionStatusDescription(
    kind: ConnectionKind,
    updateAvailable: Boolean,
): String {
    val base = kind.label()
    return if (updateAvailable) {
        "$base, ${stringResource(R.string.connection_status_update_available)}"
    } else {
        base
    }
}

/** Unused helper retained so the empty-state text stays translated in one place. */
@Composable
internal fun ConnectionStatusText(
    kind: ConnectionKind,
    modifier: Modifier = Modifier,
) {
    Text(
        text = kind.label(),
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier,
    )
}
