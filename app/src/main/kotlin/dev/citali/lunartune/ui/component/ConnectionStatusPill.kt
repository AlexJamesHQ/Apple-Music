/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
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

/** Sound out of the phone's own speaker while a song plays: amber, so it is not read as the network. */
private val IosYellow = Color(0xFFFFD60A)

/** Music Together is joined: pink - a hue no other dot uses, so it reads at a glance. */
private val IosPink = Color(0xFFFF375F)

/** An AI Top Mixes run is in flight: indigo, apart from the sound violet and the update blue. */
private val IosIndigo = Color(0xFF5E5CE6)

/**
 * Reads the live connection state and keeps it live: the platform's network callback, the Wi-Fi
 * switch's own broadcast and the app coming back to the foreground all trigger a reading, and a
 * slow poll stays behind them as a safety net for a callback that never arrives.
 */
@Composable
internal fun rememberConnectionKind(): ConnectionKind {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    var kind by remember { mutableStateOf(readConnection(context).kind) }

    val watcher =
        remember(context) {
            ConnectionWatcher(context) { next -> handler.post { kind = next } }
        }

    DisposableEffect(context, watcher) {
        val manager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        // One trigger is not enough: right after a callback the platform may still hand back the
        // route that is being torn down, so each change is read again as the dust settles.
        val settleDelays = longArrayOf(0L, 250L, 700L, 1_500L, 3_400L)
        val scheduleChecks = { settleDelays.forEach { ms -> handler.postDelayed({ watcher.check() }, ms) } }

        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scheduleChecks()
                }

                override fun onLost(network: Network) {
                    scheduleChecks()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    scheduleChecks()
                }
            }
        val callbackRegistered =
            manager?.let { runCatching { it.registerDefaultNetworkCallback(callback) }.isSuccess } == true

        // Switching Wi-Fi off is broadcast before the default network has finished moving, and
        // that is the exact moment the stamp used to miss completely.
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    scheduleChecks()
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            }
        val receiverRegistered =
            runCatching {
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }.isSuccess

        scheduleChecks()

        onDispose {
            runCatching { handler.removeCallbacksAndMessages(null) }
            if (callbackRegistered) {
                runCatching { manager?.unregisterNetworkCallback(callback) }
            }
            if (receiverRegistered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    LaunchedEffect(watcher) {
        while (true) {
            watcher.check()
            delay(StatusPollIntervalMs)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, watcher) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    watcher.check()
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

/** What the platform says about the network the phone is actually using. */
private data class ConnectionReading(
    val kind: ConnectionKind,
    /** True only once the platform has confirmed the network really reaches the internet. */
    val hasInternet: Boolean,
)

private fun readConnection(context: Context): ConnectionReading {
    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ConnectionReading(ConnectionKind.OFFLINE, false)
    val active = manager.activeNetwork ?: return ConnectionReading(ConnectionKind.OFFLINE, false)
    val capabilities =
        manager.getNetworkCapabilities(active)
            ?: return ConnectionReading(ConnectionKind.OFFLINE, false)

    // No default network, or one that does not claim internet: nothing is carrying the app.
    if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return ConnectionReading(ConnectionKind.OFFLINE, false)
    }

    // Which radio is doing the work. Mobile data counts exactly as much as Wi-Fi here - a phone
    // with Wi-Fi off and data on is online, and a crossed icon would be a lie.
    val kind =
        when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionKind.WIFI

            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionKind.CELLULAR

            // A VPN hides the transport it runs over; ask what is underneath it.
            else -> underlyingTransport(manager) ?: ConnectionKind.WIFI
        }

    // `VALIDATED` is the platform saying "I reached the internet over this one". A Wi-Fi bar
    // with no route out - a dead router, a captive portal - is not online, which is why this is
    // asked for separately instead of being inferred from Wi-Fi being switched on.
    val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    return ConnectionReading(kind, hasInternet)
}

/** The transport under a VPN, or null when the platform will not say. */
private fun underlyingTransport(manager: ConnectivityManager): ConnectionKind? =
    runCatching {
        manager.allNetworks
            .asSequence()
            .mapNotNull { manager.getNetworkCapabilities(it) }
            .filter {
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }
            .mapNotNull { caps ->
                when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionKind.WIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionKind.CELLULAR
                    else -> null
                }
            }.firstOrNull()
    }.getOrNull()

/** How long a "nothing is carrying us" reading has to survive before the stamp believes it. */
private const val OfflineConfirmMs = 600L

/**
 * How long a brand new default network may take to prove it reaches the internet before the
 * stamp calls it offline. Without this every reconnect would flash a crossed icon.
 */
private const val ValidationGraceMs = 3_000L

/**
 * Decides when the stamp's network reading changes.
 *
 * Two things were wrong with reading the platform once per callback: the read can land while the
 * old route is still being torn down (Wi-Fi off, still reported as Wi-Fi, and no further callback
 * to correct it), and a handover between Wi-Fi and mobile data walks through an instant where no
 * default network exists at all. So an offline reading is held for [OfflineConfirmMs], a new
 * network gets [ValidationGraceMs] to prove itself, and every change is read again shortly after
 * it arrives.
 */
private class ConnectionWatcher(
    private val context: Context,
    private val publish: (ConnectionKind) -> Unit,
) {
    private var shown: ConnectionKind = readConnection(context).kind
    private var offlineConfirmedAtMs = 0L
    private var validationDeadlineMs = 0L

    fun check() {
        val now = SystemClock.elapsedRealtime()
        val reading = readConnection(context)

        // A network that is up but has not yet said it reaches the internet: keep showing the
        // radio it arrived on, and only give up on it when the grace runs out.
        if (reading.kind != ConnectionKind.OFFLINE && !reading.hasInternet) {
            if (validationDeadlineMs == 0L) validationDeadlineMs = now + ValidationGraceMs
            if (now < validationDeadlineMs) {
                publishKind(reading.kind)
            } else {
                publishKind(ConnectionKind.OFFLINE)
            }
            return
        }
        validationDeadlineMs = 0L

        if (reading.kind == ConnectionKind.OFFLINE && shown != ConnectionKind.OFFLINE) {
            if (offlineConfirmedAtMs == 0L) {
                offlineConfirmedAtMs = now + OfflineConfirmMs
                return
            }
            if (now < offlineConfirmedAtMs) return
        }
        offlineConfirmedAtMs = 0L
        publishKind(reading.kind)
    }

    private fun publishKind(next: ConnectionKind) {
        if (next == shown) return
        shown = next
        publish(next)
    }
}

/**
 * True while the phone is plugged in and taking charge.
 *
 * The stamp swaps its link glyph for an iPhone-style bolt while it charges, so this follows the
 * battery broadcast instead of polling: plugging the cable in shows at once.
 */
@Composable
internal fun rememberIsCharging(): Boolean {
    val context = LocalContext.current
    var charging by remember { mutableStateOf(readIsCharging(context)) }

    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                    charging =
                        status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                }
            }
        val registered =
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.isSuccess
        onDispose { if (registered) runCatching { context.unregisterReceiver(receiver) } }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    charging = readIsCharging(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return charging
}

private fun readIsCharging(context: Context): Boolean {
    val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return false
    return battery.isCharging
}

/** One dot on the stamp: its colour, whether it is carrying news, and how it is drawn. */
private data class StatusDot(
    val color: Color,
    /** True only for a dot with a fault, so a calm stamp costs no frames. */
    val breathing: Boolean = false,
    /** Below 1 for a dot that reports a state rather than news, so news still reads first. */
    val dim: Float = 1f,
)

/**
 * How the ring's gap, the dot size and the spacing change as dots are added.
 *
 * The gap has to open as the row grows and the dots have to shrink a little with it, otherwise
 * a full stamp would either crowd the ring or let two dots touch.
 */
private class StampPlan(
    val mouthDegrees: Float,
    val dotScale: Float,
    val pitchDegrees: Float,
)

private fun stampPlan(count: Int): StampPlan =
    when {
        count <= 3 -> StampPlan(mouthDegrees = 96f, dotScale = 0.050f, pitchDegrees = 22.5f)
        count == 4 -> StampPlan(mouthDegrees = 100f, dotScale = 0.047f, pitchDegrees = 20.5f)
        count == 5 -> StampPlan(mouthDegrees = 108f, dotScale = 0.043f, pitchDegrees = 18.5f)
        else -> StampPlan(mouthDegrees = 116f, dotScale = 0.0395f, pitchDegrees = 17.0f)
    }

/**
 * The header's connection stamp, drawn the way the iPhone Duo status indicator is: a single
 * open circle with the live connection glyph in the middle and the state dots strung along the
 * bottom curve, inside the ring's gap - so the whole thing is one circle, the same one the
 * avatar occupies.
 *
 * Every dot has one job and one colour of its own, so a glance says which one is speaking:
 *
 *   1. the network - green online, red offline;
 *   2. the sound - violet while Bluetooth carries it, cyan while a cable does (jack or USB-C),
 *      amber while a song plays out of the phone's own speaker, red when nothing is playing;
 *   3. the app - red when plays are queued but cannot be sent, orange when anything else has
 *      broken, blue when an update is waiting, white when there is nothing to report;
 *   4. Music Together - pink while a session is joined;
 *   5. AI Top Mixes - indigo while a run is in flight, red when one failed.
 *
 * Every other note the app has - an update, a broken feature, a logged error - is said by the
 * third dot alone, so the log never gets a dot of its own and a fresh fault simply flashes it.
 *
 * Dots 4 and 5 only appear when they have something to say, and the ring opens its gap as they
 * arrive (96 to 116 degrees) while the dots shrink a little, so the two never touch.
 *
 * While the phone is charging an iPhone-style bolt stands in the middle instead of the link.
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
    charging: Boolean = false,
    togetherConnected: Boolean = false,
    aiMixWorking: Boolean = false,
    aiMixError: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    // 0 = all dots white, 1 = everything that has something to say is coloured.
    val reveal = remember { Animatable(0f) }
    // Slow enough to be watched: the band takes about a second and a half to make its two
    // passes, and the colours settle in the half-second after that.
    LaunchedEffect(
        kind,
        updateAvailable,
        hasError,
        bluetoothAudio,
        wiredAudio,
        isPlaying,
        scrobblesStuck,
        togetherConnected,
        aiMixWorking,
        aiMixError,
    ) {
        reveal.snapTo(0f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
        )
    }

    // One light, one colour per meaning: the third dot flashes when a fault lands, so the
    // flash - not a sixth dot - is what says "this is news".
    val flash = remember { Animatable(0f) }
    LaunchedEffect(hasError) {
        if (hasError) {
            flash.snapTo(1f)
            flash.animateTo(targetValue = 0f, animationSpec = tween(durationMillis = 900))
        } else {
            flash.snapTo(0f)
        }
    }

    // The bolt comes in the way iOS brings a charging glyph in: a short overshoot-scaled pop,
    // then it holds still. Nothing loops.
    val bolt by
        animateFloatAsState(
            targetValue = if (charging) 1f else 0f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "chargeBolt",
        )

    val online = kind != ConnectionKind.OFFLINE
    val ink =
        when {
            hasError -> MaterialTheme.colorScheme.error
            !online -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }

    val connectionDot = if (online) IosGreen else IosRed
    val audioDot =
        when {
            bluetoothAudio -> IosViolet
            wiredAudio -> IosCyan
            isPlaying -> IosYellow
            else -> IosRed
        }
    val healthDot =
        when {
            scrobblesStuck -> IosRed
            hasError -> IosOrange
            updateAvailable -> IosBlue
            else -> null
        }

    val dots =
        buildList<StatusDot> {
                add(StatusDot(color = connectionDot, breathing = !online))
                add(StatusDot(color = audioDot))
                add(StatusDot(color = healthDot ?: Color.White, breathing = healthDot != null))
                if (togetherConnected) add(StatusDot(color = IosPink, dim = 0.86f))
                if (aiMixWorking) add(StatusDot(color = IosIndigo, breathing = true))
                if (aiMixError) add(StatusDot(color = IosRed, breathing = true))
            }
            .take(6)

    // Motion is for news, not for decoration: the stamp breathes only while one of its dots has
    // something to report. When everything is fine nothing animates at all - and because the
    // transition is only created inside this branch, a calm stamp costs no frames to keep alive.
    val attentionPulse =
        if (dots.any { it.breathing }) {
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

    val plan = stampPlan(dots.size)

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

        // The gap at the bottom: 96 degrees for the three everyday dots, and it opens further
        // as the other dots arrive so the row never crowds the ring.
        val mouth = plan.mouthDegrees
        val arcStart = 90f + mouth / 2f
        val arcSweep = 360f - mouth

        drawArc(
            color = ink.copy(alpha = 0.40f + 0.60f * sweep),
            startAngle = arcStart,
            sweepAngle = arcSweep,
            useCenter = false,
            topLeft = ringBox,
            size = ringSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        if (sweep < 1f) {
            rotate(degrees = 720f * sweep, pivot = center) {
                drawArc(
                    color = lerp(IosBlue, ink, sweep).copy(alpha = 1f - 0.85f * sweep),
                    startAngle = arcStart,
                    sweepAngle = mouth,
                    useCenter = false,
                    topLeft = ringBox,
                    size = ringSize,
                    style = Stroke(width = stroke * 1.5f, cap = StrokeCap.Round),
                )
            }
        }

        val glyphBase = center.y + unit * 0.095f
        val glyphStroke = unit * 0.066f
        // The link glyph stays put and fades out under the bolt, so charging reads as one
        // change of the middle rather than two icons fighting for the same spot.
        if (bolt < 1f) {
            val linkInk = ink.copy(alpha = 1f - bolt)
            when (kind) {
                ConnectionKind.WIFI -> drawWifi(linkInk, center.x, glyphBase, unit, glyphStroke)
                ConnectionKind.CELLULAR -> drawBars(linkInk, center.x, glyphBase, unit)
                ConnectionKind.OFFLINE -> {
                    drawWifi(linkInk, center.x, glyphBase, unit, glyphStroke)
                    drawLine(
                        color = linkInk,
                        start = Offset(center.x - unit * 0.20f, glyphBase - unit * 0.22f),
                        end = Offset(center.x + unit * 0.20f, glyphBase + unit * 0.02f),
                        strokeWidth = glyphStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        if (bolt > 0f) {
            drawBolt(
                color = ink.copy(alpha = bolt),
                center = center,
                unit = unit,
                // 0.80 to 1.12: the pop that tells the eye something just changed.
                scale = 0.80f + 0.32f * bolt,
            )
        }

        // Three dots under the ring - the iPhone Duo stamp puts its signal dots below the
        // circle, not inside it. White first, then coloured one after another.
        // Three dots along the bottom curve, sitting on the ring's own radius inside its gap,
        // so they read as the arc continuing as dots - the iPhone Duo arrangement.
        val dotRadius = unit * plan.dotScale
        val dotCount = dots.size
        // Screen y grows downwards, so the leftmost dot is the larger angle.
        val middle = (dotCount - 1) / 2f
        val staggerGap = (dotCount - 1).coerceAtLeast(1)
        val flashValue = flash.value
        dots.forEachIndexed { index, dot ->
            val appearAt = 0.55f + 0.35f * index / staggerGap
            val step = ((reveal.value - appearAt) / 0.10f).coerceIn(0f, 1f)
            val paint = lerp(Color.White, dot.color, step)
            // Each dot fades in with the band, then keeps whatever brightness it is meant to hold:
            // full for a quiet dot, the pulse for one with news.
            val goal = if (dot.breathing) attentionPulse else 1f
            val opacity = lerpFloat(0.70f, goal * dot.dim, step)
            // 0 at both ends, full in the middle: the dot swells once and settles back.
            val swell = if (index == 2) 1f + 0.34f * sin(Math.PI * flashValue).toFloat() else 1f
            val radians = Math.toRadians((90f + (middle - index) * plan.pitchDegrees).toDouble())
            val dotCenter =
                Offset(
                    center.x + (radius * cos(radians)).toFloat(),
                    center.y + (radius * sin(radians)).toFloat(),
                )
            drawCircle(
                color = paint,
                radius = dotRadius * swell,
                center = dotCenter,
                alpha = opacity,
            )
            // The flare: a ring that grows out of the dot as the flash fades.
            if (index == 2 && flashValue > 0.01f) {
                drawCircle(
                    color = paint,
                    radius = dotRadius * (1f + 2.3f * (1f - flashValue)) * swell,
                    center = dotCenter,
                    alpha = 0.55f * flashValue,
                    style = Stroke(width = dotRadius * 0.30f),
                )
            }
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

/**
 * An iPhone-style charging bolt, sized from the canvas like the other glyphs so it fills the
 * ring the same way. Six points, drawn as one filled shape.
 */
private fun DrawScope.drawBolt(
    color: Color,
    center: Offset,
    unit: Float,
    scale: Float,
) {
    val s = unit / 260f * scale
    val points = floatArrayOf(7f, -46f, -26f, 4f, -3f, 4f, -9f, 46f, 25f, -7f, 3f, -7f)
    val path = Path()
    path.moveTo(center.x + points[0] * s, center.y + points[1] * s)
    var index = 2
    while (index < points.size) {
        path.lineTo(center.x + points[index] * s, center.y + points[index + 1] * s)
        index += 2
    }
    path.close()
    drawPath(path = path, color = color)
}
