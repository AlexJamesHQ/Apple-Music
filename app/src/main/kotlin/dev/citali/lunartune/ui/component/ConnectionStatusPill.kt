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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.citali.lunartune.R
import dev.citali.lunartune.utils.HeaderStatus
import kotlinx.coroutines.delay

/** What kind of connection the device is currently using. */
enum class ConnectionKind {
    WIFI,
    CELLULAR,
    OFFLINE,
}

private const val StatusPollIntervalMs = 30_000L
private const val ExpandedLifetimeMs = 4_500L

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
private fun rememberConnectionKind(): ConnectionKind {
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
 * The Dynamic-Island style status capsule in the home header.
 *
 * Collapsed it is just the ring glyph with three state dots in its gap. Whenever
 * something happens - an update, a failure, losing the network - it springs open,
 * shows a line of text for a few seconds and closes itself again. Tapping it still
 * opens the account menu.
 */
@Composable
fun ConnectionStatusPill(
    updateAvailable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = rememberConnectionKind()
    val error by HeaderStatus.error.collectAsStateWithLifecycle()
    val online = kind != ConnectionKind.OFFLINE

    val headline =
        when {
            error != null -> error
            !online -> stringResource(R.string.connection_status_offline)
            updateAvailable -> stringResource(R.string.connection_status_update_available)
            else -> null
        }

    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(headline) {
        if (headline == null) {
            expanded = false
            return@LaunchedEffect
        }
        expanded = true
        delay(ExpandedLifetimeMs)
        expanded = false
    }

    val islandScale by
        animateFloatAsState(
            targetValue = if (headline != null) 1.05f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "islandScale",
        )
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

    val ring =
        when (kind) {
            ConnectionKind.WIFI -> R.drawable.connection_ring_wifi
            ConnectionKind.CELLULAR -> R.drawable.connection_ring_cellular
            ConnectionKind.OFFLINE -> R.drawable.connection_ring_offline
        }
    val ringTint =
        when {
            error != null -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }
    val dimDot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    Surface(
        modifier =
            modifier
                .scale(islandScale)
                .animateContentSize(
                    animationSpec =
                        spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                ).clickable(
                    onClickLabel = stringResource(R.string.open_account),
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Ring glyph with the three state dots sitting in its bottom gap.
            Box(
                modifier = Modifier.size(21.dp),
                contentAlignment = Alignment.Center,
            ) {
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
                        color = if (error != null) IosRed else IosAmber,
                        active = error != null,
                        alpha = if (error != null) dotPulse else 1f,
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded && headline != null,
                enter = fadeIn(animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(160)),
            ) {
                Text(
                    text = headline.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        if (error != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
