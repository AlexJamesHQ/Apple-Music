/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.component

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import kotlin.math.cos
import kotlin.math.sin

/** What kind of connection the device is currently using. */
enum class ConnectionKind {
    WIFI,
    CELLULAR,
    OFFLINE,
}

/**
 * The platform calls back the moment the network or the audio outputs change, so this is only
 * a safety net for a callback that never arrives - it no longer sets how fast the stamp reacts.
 */
private const val StatusPollIntervalMs = 60_000L

/** iOS status-bar palette, so the dots read like the system ones. */
private val IosGreen = Color(0xFF34C759)
private val IosRed = Color(0xFFFF3B30)
private val IosOrange = Color(0xFFFF9F0A)
private val IosBlue = Color(0xFF0A84FF)
private val IosAmber = Color(0xFFFF9F0A)

/** Bluetooth audio is leaving the phone: a colour of its own, so it is not read as Wi-Fi. */
private val IosViolet = Color(0xFFBF5AF2)

/** Wired audio - the headphone jack or a USB-C headset. Kept apart from both green and violet. */
private val IosCyan = Color(0xFF32ADE6)

/**
 * Reads the live connection state straight from the platform: polled every 30 seconds,
 * plus once whenever the app comes back to the foreground.
 */
@Composable
internal fun rememberConnectionKind(): ConnectionKind {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(readConnectionKind(context)) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val refresh = remember(context) { { handler.post { kind = readConnectionKind(context) } } }

    // Turning Wi-Fi or mobile data off was taking up to half a minute to show, because the
    // only thing watching was the poll below. The platform's own network callback fires the
    // instant the default network changes, so the stamp follows the switch immediately.
    DisposableEffect(context) {
        val manager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refresh()
                }

                override fun onLost(network: Network) {
                    refresh()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    refresh()
                }
            }
        val registered = manager?.let { runCatching { it.registerDefaultNetworkCallback(callback) }.isSuccess } == true
        onDispose {
            if (registered) {
                runCatching { manager?.unregisterNetworkCallback(callback) }
            }
        }
    }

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

/**
 * True while the sound is going out over a Bluetooth device - headphones, a speaker, a car.
 *
 * Read from the audio output list rather than a scan: no permission, no adapter query, and it
 * costs the same one call on the same 30 second tick as the connection state.
 */
@Composable
internal fun rememberBluetoothAudioConnected(): Boolean {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(readBluetoothAudioConnected(context)) }
    val handler = remember { Handler(Looper.getMainLooper()) }

    // Same story as the network: connecting or dropping a Bluetooth device calls back at once,
    // so the dot changes with the earphones rather than on the next tick.
    DisposableEffect(context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    connected = readBluetoothAudioConnected(context)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    connected = readBluetoothAudioConnected(context)
                }
            }
        audio?.registerAudioDeviceCallback(callback, handler)
        onDispose { runCatching { audio?.unregisterAudioDeviceCallback(callback) } }
    }

    LaunchedEffect(context) {
        while (true) {
            connected = readBluetoothAudioConnected(context)
            delay(StatusPollIntervalMs)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    connected = readBluetoothAudioConnected(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return connected
}

private fun readBluetoothAudioConnected(context: Context): Boolean {
    val audio =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
        when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            -> true
            else ->
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (
                        device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                    )
        }
    }
}

/** The device types that mean "a cable is in the socket", not a radio link. */
private fun isWiredOutput(type: Int): Boolean =
    type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
        type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
        type == AudioDeviceInfo.TYPE_USB_HEADSET ||
        type == AudioDeviceInfo.TYPE_USB_DEVICE

private fun readWiredAudioConnected(context: Context): Boolean {
    val audio =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
        isWiredOutput(device.type)
    }
}

/**
 * True while the sound is going out over a cable - the headphone jack, or a USB-C headset.
 *
 * Same sources as [rememberBluetoothAudioConnected] and the same device callback, so plugging
 * the earphones in shows on the sound dot at once instead of waiting for the next tick.
 */
@Composable
internal fun rememberWiredAudioConnected(): Boolean {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(readWiredAudioConnected(context)) }
    val handler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    connected = readWiredAudioConnected(context)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    connected = readWiredAudioConnected(context)
                }
            }
        audio?.registerAudioDeviceCallback(callback, handler)
        onDispose { runCatching { audio?.unregisterAudioDeviceCallback(callback) } }
    }

    LaunchedEffect(context) {
        while (true) {
            connected = readWiredAudioConnected(context)
            delay(StatusPollIntervalMs)
        }
    }

    return connected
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
 * The header's connection stamp, drawn the way the iPhone Duo status indicator is: a single
 * open circle with the live connection glyph in the middle and the state dots strung along the
 * bottom curve, inside the ring's gap - so the whole thing is one circle, the same one the
 * avatar occupies.
 *
 * The dots arrive the way that icon's do: they show up white, a band of light sweeps twice
 * around the ring, and then they take their colours - network, sound, app, left to right. Each
 * one is live: the network dot follows the Wi-Fi switch at once, the sound dot says whether
 * Bluetooth or the phone speaker is carrying playback, and the last dot only colours when an
 * update is waiting or something has broken.
 *
 * Ring, glyph and dots are all drawn from one canvas at one scale, so growing `size` grows the
 * whole stamp - nothing shrinks into a corner the way a fixed-size icon does.
 */
@Composable
fun ConnectionStatusRing(
    kind: ConnectionKind,
    updateAvailable: Boolean,
    hasError: Boolean,
    bluetoothAudio: Boolean = false,
    wiredAudio: Boolean = false,
    isPlaying: Boolean = false,
    scrobblesStuck: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    // 0 = all dots white, 1 = everything that has something to say is coloured.
    val reveal = remember { Animatable(0f) }
    // Slow enough to be watched: the band takes about a second and a half to make its two
    // passes, and the colours settle in the half-second after that.
    LaunchedEffect(kind, updateAvailable, hasError, bluetoothAudio, wiredAudio, isPlaying, scrobblesStuck) {
        reveal.snapTo(0f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
        )
    }

    val online = kind != ConnectionKind.OFFLINE
    val ink =
        when {
            hasError -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }

    // Three dots, three jobs, left to right:
    //   1. the network - green online, red offline;
    //   2. the sound - violet while Bluetooth carries it, cyan while a cable does (jack or
    //      USB-C), green while a song plays out of the phone's own speaker, red when nothing is
    //      playing any more;
    //   3. the app - red when plays are queued but cannot be sent, orange when anything else
    //      has broken, blue when an update is waiting, and white when there is nothing to report.
    val connectionDot = if (online) IosGreen else IosRed
    val audioDot =
        when {
            bluetoothAudio -> IosViolet
            wiredAudio -> IosCyan
            isPlaying -> IosGreen
            else -> IosRed
        }
    // One colour per kind of trouble, so the third dot alone says what is wrong:
    //   red    - plays are queued but cannot be sent (scrobbling, credentials, session)
    //   orange - something else broke (update check, service, storage)
    //   blue   - an update is waiting, which is news rather than a fault
    //   white  - nothing to report
    val healthDot =
        when {
            scrobblesStuck -> IosRed
            hasError -> IosOrange
            updateAvailable -> IosBlue
            else -> null
        }

    // Motion is for news, not for decoration: the stamp breathes only while one of its dots has
    // something to report (the network is down, or the health dot is coloured). When everything
    // is fine nothing animates at all - and because the transition is only created inside this
    // branch, a calm stamp also costs no frames to keep alive.
    val attentionPulse =
        if (!online || healthDot != null) {
            rememberInfiniteTransition(label = "statusDot")
                .animateFloat(
                    initialValue = 0.55f,
                    targetValue = 1f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "statusDotAlpha",
                ).value
        } else {
            1f
        }
    // (colour, goal brightness). A dot that has nothing to say sits at full strength, so a
    // healthy green/white/green row reads at full colour instead of a faded wash.
    val dots =
        listOf(
            // connection - steady green while online, breathing red while the network is down
            Triple(connectionDot, !online, if (online) 1f else attentionPulse),
            // sound - always steady: violet Bluetooth, cyan wired, green speaker, red idle
            Triple(audioDot, false, 1f),
            // app health - white and still when there is nothing to report, breathing otherwise
            Triple(healthDot ?: Color.White, healthDot != null, if (healthDot == null) 1f else attentionPulse),
        )

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension
        val stroke = unit * 0.062f
        // One circle, exactly the avatar's size: outer edge at 0.81 of the 42dp slot, the
        // state dots riding the ring's own path across its bottom gap, the way the iPhone Duo
        // status glyph does it. Nothing hangs outside the circle any more.
        val center = Offset(unit * 0.5f, unit * 0.5f)
        val radius = unit * 0.374f
        val ringBox = Offset(center.x - radius, center.y - radius)
        val ringSize = Size(radius * 2f, radius * 2f)

        // The circular pass: one band of light travels twice around the ring while the dots
        // are still white, then fades as the colours come in. The ring itself dips back while
        // the band is running, otherwise white on white would hide the whole thing.
        val sweep = (reveal.value / 0.62f).coerceIn(0f, 1f)

        // The ring, open at the bottom: 76 degrees of air where the dots live.
        drawArc(
            color = ink.copy(alpha = 0.40f + 0.60f * sweep),
            startAngle = 128f,
            sweepAngle = 284f,
            useCenter = false,
            topLeft = ringBox,
            size = ringSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        if (sweep < 1f) {
            rotate(degrees = 720f * sweep, pivot = center) {
                drawArc(
                    color = lerp(IosBlue, ink, sweep).copy(alpha = 1f - 0.85f * sweep),
                    startAngle = 128f,
                    sweepAngle = 76f,
                    useCenter = false,
                    topLeft = ringBox,
                    size = ringSize,
                    style = Stroke(width = stroke * 1.5f, cap = StrokeCap.Round),
                )
            }
        }

        val glyphBase = center.y + unit * 0.095f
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
        // Three dots along the bottom curve, sitting on the ring's own radius inside its gap,
        // so they read as the arc continuing as dots - the iPhone Duo arrangement.
        val dotRadius = unit * 0.052f
        // Left to right on screen: connection, update, error. Screen y grows downwards,
        // so the leftmost dot is the larger angle.
        val dotAngles = floatArrayOf(112f, 90f, 68f)
        dots.forEachIndexed { index, dot ->
            val (color, _, goalBrightness) = dot
            val step = ((reveal.value - (0.55f + index * 0.08f)) / 0.29f).coerceIn(0f, 1f)
            val paint = lerp(Color.White, color, step)
            // Each dot fades in with the band, then keeps whatever brightness it is meant to hold:
            // full for a quiet dot, the pulse for one with news.
            val opacity = lerpFloat(0.70f, goalBrightness, step)
            val radians = Math.toRadians(dotAngles[index].toDouble())
            drawCircle(
                color = paint,
                radius = dotRadius,
                center =
                    Offset(
                        center.x + (radius * cos(radians)).toFloat(),
                        center.y + (radius * sin(radians)).toFloat(),
                    ),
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
