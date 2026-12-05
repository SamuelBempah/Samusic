package com.samusic.app.ui.samusic

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.samusic.app.ui.theme.HideSystemBars
import com.samusic.app.ui.theme.SamusicSerif
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Samusic Drive: a driving mode for the phone. Huge targets, one song on
 * screen, nothing to read twice. It opens by itself when the phone finds
 * itself in a car (a Bluetooth device that says it is car audio, one the
 * person has marked as theirs, or the system's own car mode) and closes again
 * when the car goes — and can always be opened by hand from Home or Settings.
 */
object DriveMode {
    private var prefs: android.content.SharedPreferences? = null

    /** Whether the Drive screen is up. */
    val active = MutableStateFlow(false)

    /** The car the phone found, by name, while it is connected. */
    val carName = MutableStateFlow<String?>(null)

    /** The app's one player, handed over by the main screen. */
    val player = MutableStateFlow<Player?>(null)

    val autoSwitch = MutableStateFlow(true)
    val autoPlay = MutableStateFlow(false)
    val myCars = MutableStateFlow<Set<String>>(emptySet())

    /** Opened by the detector rather than by hand: the only kind it closes again. */
    internal var openedByCar = false

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("samusic_drive", Context.MODE_PRIVATE)
        prefs = p
        autoSwitch.value = p.getBoolean("auto_switch", true)
        autoPlay.value = p.getBoolean("auto_play", false)
        myCars.value = p.getStringSet("cars", emptySet()).orEmpty().toSet()
    }

    fun open() {
        openedByCar = false
        active.value = true
    }

    fun close() {
        openedByCar = false
        active.value = false
    }

    fun setAutoSwitch(v: Boolean) { autoSwitch.value = v; prefs?.edit()?.putBoolean("auto_switch", v)?.apply() }
    fun setAutoPlay(v: Boolean) { autoPlay.value = v; prefs?.edit()?.putBoolean("auto_play", v)?.apply() }

    /** Marks whatever Bluetooth audio device is connected now as the person's car. */
    fun rememberCurrentAsCar(context: Context): String? {
        val name = connectedBluetooth(context).firstOrNull()?.first ?: return null
        val next = myCars.value + name
        myCars.value = next
        prefs?.edit()?.putStringSet("cars", next)?.apply()
        carName.value = name
        return name
    }

    fun forgetCars() {
        myCars.value = emptySet()
        prefs?.edit()?.remove("cars")?.apply()
    }

    /** Connected Bluetooth audio outputs as (name, address). */
    internal fun connectedBluetooth(context: Context): List<Pair<String, String?>> {
        val audio = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            .map { (it.productName?.toString().orEmpty().ifBlank { "Car" }) to (if (Build.VERSION.SDK_INT >= 28) it.address else null) }
    }

    private val CAR_WORDS = listOf(
        "car", "auto", "uconnect", "carplay", "sync", "mbux", "bmw", "audi", "mercedes", "toyota", "honda", "ford",
        "mazda", "volvo", "tesla", "hyundai", "kia", "nissan", "lexus", "subaru", "vw ", "volkswagen", "jeep",
        "chevrolet", "gmc", "dodge", "porsche", "renault", "peugeot", "skoda", "suzuki", "mitsubishi",
    )

    internal fun looksLikeCar(context: Context, name: String, address: String?): Boolean {
        if (name in myCars.value) return true
        if (address != null && Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        ) {
            val cls = runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices
                    ?.firstOrNull { it.address == address }?.bluetoothClass?.deviceClass
            }.getOrNull()
            if (cls == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO) return true
        }
        val n = name.lowercase()
        return CAR_WORDS.any { n.contains(it) }
    }
}

/** Asks for the Bluetooth permission the detector needs to read a device's class, once. */
@Composable
fun rememberDrivePermissionRequester(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}

/** Mounted once over the app: watches for a car, and shows the Drive screen. */
@Composable
fun DriveHost() {
    val context = LocalContext.current
    val active by DriveMode.active.collectAsStateWithLifecycle()
    val player by DriveMode.player.collectAsStateWithLifecycle()
    val car by DriveMode.carName.collectAsStateWithLifecycle()
    val autoSwitch by DriveMode.autoSwitch.collectAsStateWithLifecycle()
    val autoPlay by DriveMode.autoPlay.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { DriveMode.init(context) }

    // What the phone can tell about where it is: a car's Bluetooth, or the system's car mode.
    var detected by remember { mutableStateOf<String?>(null) }
    DisposableEffect(autoSwitch) {
        if (!autoSwitch) {
            detected = null
            return@DisposableEffect onDispose {}
        }
        val audio = context.getSystemService(AudioManager::class.java)
        var bluetoothCar: String? = null
        var carMode = (context.getSystemService(UiModeManager::class.java)?.currentModeType
            ?: 0) == android.content.res.Configuration.UI_MODE_TYPE_CAR
        fun update() {
            detected = bluetoothCar ?: if (carMode) "Car mode" else null
        }
        fun scan() {
            bluetoothCar = DriveMode.connectedBluetooth(context)
                .firstOrNull { (name, address) -> DriveMode.looksLikeCar(context, name, address) }?.first
            update()
        }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = scan()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = scan()
        }
        audio?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                carMode = intent?.action == UiModeManager.ACTION_ENTER_CAR_MODE
                update()
            }
        }
        val filter = IntentFilter().apply {
            addAction(UiModeManager.ACTION_ENTER_CAR_MODE)
            addAction(UiModeManager.ACTION_EXIT_CAR_MODE)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        scan()
        onDispose {
            audio?.unregisterAudioDeviceCallback(callback)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Into the car: Drive comes up (and the music, if asked). Out of it: it goes again.
    LaunchedEffect(detected, player) {
        val found = detected
        DriveMode.carName.value = found
        if (found != null) {
            if (!DriveMode.active.value) {
                DriveMode.openedByCar = true
                DriveMode.active.value = true
                val p = player
                if (autoPlay && p != null && !p.isPlaying && p.mediaItemCount > 0) p.play()
            }
        } else if (DriveMode.openedByCar) {
            DriveMode.close()
        }
    }

    AnimatedVisibility(
        visible = active,
        enter = fadeIn(spring(stiffness = 300f)) + scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = 300f)),
        exit = fadeOut() + scaleOut(targetScale = 0.98f),
    ) {
        DriveScreen(player = player, carName = car, onExit = { DriveMode.close() })
    }
}

private val DriveInk = Color(0xFF080706)
private val DriveCream = Color(0xFFF3EDE2)
private val DriveMuted = Color(0xFFA39A8B)

/** The driving screen: the song, three huge buttons, the time, and nothing else. */
@Composable
fun DriveScreen(player: Player?, carName: String?, onExit: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ember = scheme.primary
    HideSystemBars(true)
    BackHandler(onBack = onExit)
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var item by remember { mutableStateOf<MediaItem?>(player?.currentMediaItem) }
    var playing by remember { mutableStateOf(player?.isPlaying == true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose {}
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { item = mediaItem }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        item = player.currentMediaItem
        playing = player.isPlaying
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player?.currentPosition ?: 0L
            duration = (player?.duration ?: 0L).coerceAtLeast(0L)
            delay(500)
        }
    }
    var clock by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { clock = LocalTime.now(); delay(10_000) } }

    val meta = item?.mediaMetadata
    val title = meta?.title?.toString().orEmpty().ifBlank { "Nothing playing" }
    val artist = (meta?.artist ?: meta?.albumArtist)?.toString().orEmpty()

    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .background(DriveInk)
            // Swallows every touch so nothing reaches the app underneath.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        // A low ember glow behind the art, the only decoration there is.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            listOf(ember.copy(alpha = 0.20f), Color.Transparent),
                            center = Offset(size.width / 2f, size.height * 0.34f),
                            radius = size.width * 0.9f,
                        ),
                    )
                },
        )
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        clock.format(DateTimeFormatter.ofPattern("h:mm")),
                        style = TextStyle(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, fontSize = 44.sp, color = DriveCream),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(ember))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            carName?.let { "Connected to $it" } ?: "Drive mode",
                            style = TextStyle(fontSize = 15.sp, color = DriveMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    Modifier
                        .height(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF1C1916))
                        .clickable(onClick = onExit)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Exit", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.W600, color = DriveCream)) }
            }

            Spacer(Modifier.weight(0.5f))
            // Swipe the art for the next or previous song; double-tap it to play or pause.
            Box(
                Modifier
                    .fillMaxWidth(0.66f)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        translationX = drag.value
                        alpha = 1f - (abs(drag.value) / 900f).coerceIn(0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF1C1916))
                    .pointerInput(player) {
                        detectTapGestures(onDoubleTap = { player?.let { if (it.isPlaying) it.pause() else it.play() } })
                    }
                    .pointerInput(player) {
                        var total = 0f
                        detectDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                val go = total
                                scope.launch {
                                    if (go < -160f) player?.seekToNextMediaItem()
                                    if (go > 160f) player?.seekToPreviousMediaItem()
                                    drag.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 400f))
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                total += amount.x
                                scope.launch { drag.snapTo(total * 0.5f) }
                            },
                        )
                    },
            ) {
                AsyncImage(
                    model = meta?.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                title,
                style = TextStyle(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, fontSize = 30.sp, color = DriveCream, textAlign = TextAlign.Center),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    artist,
                    style = TextStyle(fontSize = 20.sp, color = DriveMuted, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(18.dp))
            val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2A2621)),
            ) {
                Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(CircleShape).background(ember))
            }
            Spacer(Modifier.weight(0.6f))
            Row(
                Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DriveTransport(size = 92.dp, kind = TransportKind.Previous, fill = Color(0xFF1C1916), tint = DriveCream) {
                    player?.seekToPreviousMediaItem()
                }
                DriveTransport(
                    size = 132.dp,
                    kind = if (playing) TransportKind.Pause else TransportKind.Play,
                    fill = ember,
                    tint = DriveInk,
                ) { player?.let { if (it.isPlaying) it.pause() else it.play() } }
                DriveTransport(size = 92.dp, kind = TransportKind.Next, fill = Color(0xFF1C1916), tint = DriveCream) {
                    player?.seekToNextMediaItem()
                }
            }
        }
    }
}

private enum class TransportKind { Play, Pause, Next, Previous }

/** A round, drawn button: big enough to hit without looking. */
@Composable
private fun DriveTransport(
    size: androidx.compose.ui.unit.Dp,
    kind: TransportKind,
    fill: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.38f)) {
            val w = this.size.width
            val h = this.size.height
            fun triangle(left: Float, right: Float, forward: Boolean) = Path().apply {
                if (forward) {
                    moveTo(left, 0f); lineTo(right, h / 2f); lineTo(left, h)
                } else {
                    moveTo(right, 0f); lineTo(left, h / 2f); lineTo(right, h)
                }
                close()
            }
            when (kind) {
                TransportKind.Play -> drawPath(triangle(w * 0.12f, w, true), tint)
                TransportKind.Pause -> {
                    val bar = w * 0.30f
                    drawRoundRect(tint, Offset(w * 0.06f, 0f), Size(bar, h), CornerRadius(bar * 0.3f))
                    drawRoundRect(tint, Offset(w - bar - w * 0.06f, 0f), Size(bar, h), CornerRadius(bar * 0.3f))
                }
                TransportKind.Next -> {
                    drawPath(triangle(0f, w * 0.78f, true), tint)
                    drawRoundRect(tint, Offset(w * 0.80f, 0f), Size(w * 0.18f, h), CornerRadius(w * 0.05f))
                }
                TransportKind.Previous -> {
                    drawPath(triangle(w * 0.22f, w, false), tint)
                    drawRoundRect(tint, Offset(0f, 0f), Size(w * 0.18f, h), CornerRadius(w * 0.05f))
                }
            }
        }
    }
}
