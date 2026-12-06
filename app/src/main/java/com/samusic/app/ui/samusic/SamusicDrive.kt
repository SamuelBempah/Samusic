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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.settings.AppSettings
import com.samusic.app.playback.MusicOnlyPlayback
import com.samusic.app.playback.toSong
import com.samusic.app.ui.player.AndroidMusicVideo
import com.samusic.app.ui.player.MusicVideoEngine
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
        "carplay", "android auto", "uconnect", "mbux", "bmw", "audi", "mercedes", "toyota", "honda", "mazda", "volvo",
        "tesla", "hyundai", "nissan", "lexus", "subaru", "volkswagen", "jeep", "chevrolet", "porsche", "renault",
        "peugeot", "skoda", "mitsubishi",
    )
    private val CAR_WORD = Regex("\\b(car|auto|vw|kia|ford|gmc|dodge|suzuki)\\b")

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
        return CAR_WORDS.any { n.contains(it) } || CAR_WORD.containsMatchIn(n)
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

    // Drive is a landscape screen: the phone sits in a mount, wide. It turns the
    // screen sideways while it is open (either way up, as the mount has it) and
    // hands the choice back to the phone when it closes.
    DisposableEffect(active) {
        // `active` is a state delegate: read inside onDispose it is the NEW
        // value (false), not the one this effect started with, so the old
        // check never ran and the app stayed sideways. Taken once, here.
        val wasActive = active
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        if (wasActive) activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (wasActive) activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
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
private val DriveKey = Color(0xFF1F1B18)

private fun mmss(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

/**
 * The driving screen. The song's video (or, until it lands, its cover) fills
 * the screen under a slow ambient glow; everything you need to touch sits in
 * one glass panel — at the bottom held upright, on the right held sideways.
 */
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
    val art = meta?.artworkUri

    // The song's video: its own when it is a music video, else the one YouTube pairs with it.
    val videoOn by AppSettings.videoBackdrop.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val cellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    var videoId by remember(item?.mediaId) { mutableStateOf<String?>(null) }
    var videoRendered by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(item?.mediaId, videoOn, metered, cellular) {
        videoId = null
        val song = item?.toSong() ?: return@LaunchedEffect
        if (!videoOn || (metered == true && !cellular)) return@LaunchedEffect
        videoId = if (song.isVideo) {
            song.videoId.takeIf { MusicOnlyPlayback.showsPicture(it) }
        } else {
            runCatching { MusicVideoEngine.videoFor(song) }.getOrNull()
        }
    }
    DisposableEffect(item?.mediaId, videoId) {
        val song = item?.toSong()
        if (song != null && !song.isVideo) MusicVideoEngine.setBackdrop(song.videoId, videoId)
        onDispose { MusicVideoEngine.setBackdrop(null, null) }
    }
    val videoAlpha by animateFloatAsState(
        targetValue = if (videoRendered && videoId != null) 1f else 0f,
        animationSpec = tween(900),
        label = "driveVideo",
    )

    // Ambient glow: two soft colours drifting slowly, still when animation is reduced.
    val still = AppSettings.reduceAnimation.value
    val drift = rememberInfiniteTransition(label = "driveDrift")
    val t by drift.animateFloat(
        initialValue = 0f,
        targetValue = if (still) 0f else 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driveDriftT",
    )
    val second = scheme.tertiary

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(DriveInk)
            // Swallows every touch so nothing reaches the app underneath.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        val landscape = maxWidth > maxHeight

        // 1. The cover, blurred, as the colour of the room.
        AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(56.dp).graphicsLayer { alpha = 0.55f },
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Color(0xCC080706))
                    drawRect(
                        Brush.radialGradient(
                            listOf(ember.copy(alpha = 0.26f), Color.Transparent),
                            center = Offset(size.width * (0.25f + 0.5f * t), size.height * (0.25f + 0.1f * t)),
                            radius = size.maxDimension * 0.75f,
                        ),
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(second.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * (0.8f - 0.5f * t), size.height * (0.75f - 0.1f * t)),
                            radius = size.maxDimension * 0.7f,
                        ),
                    )
                },
        )

        // 2. The picture: the video where there is one, fading in over the cover.
        val pictureModifier = if (landscape) {
            Modifier.fillMaxHeight().fillMaxWidth(0.64f)
        } else {
            Modifier.fillMaxWidth().fillMaxHeight(0.66f)
        }
        Box(
            pictureModifier
                .align(Alignment.TopStart)
                .graphicsLayer {
                    alpha = videoAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.2f to Color.Transparent))
                    drawRect(
                        if (landscape) {
                            Brush.horizontalGradient(0f to Color.Black, 0.6f to Color.Black, 1f to Color.Transparent)
                        } else {
                            Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent)
                        },
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            videoId?.let { id ->
                AndroidMusicVideo(
                    videoId = id,
                    fit = false,
                    onRenderedChanged = { videoRendered = it },
                    modifier = Modifier.fillMaxSize(),
                    priority = 3,
                )
            }
        }
        // The cover, big, until the video takes its place.
        Box(
            pictureModifier.align(Alignment.TopStart),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxHeight(if (landscape) 0.62f else 0.56f)
                    .aspectRatio(1f)
                    .graphicsLayer { alpha = 1f - videoAlpha }
                    .clip(RoundedCornerShape(32.dp))
                    .background(DriveKey),
            )
        }

        // 3. Swipe anywhere on the picture for the next or previous song; double-tap to play or pause.
        Box(
            pictureModifier
                .align(Alignment.TopStart)
                .pointerInput(player) {
                    detectTapGestures(onDoubleTap = { player?.let { if (it.isPlaying) it.pause() else it.play() } })
                }
                .pointerInput(player) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total < -140f) player?.seekToNextMediaItem()
                            if (total > 140f) player?.seekToPreviousMediaItem()
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            total += amount
                        },
                    )
                },
        )

        // 4. The controls.
        if (landscape) {
            Row(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp)) {
                Spacer(Modifier.weight(0.52f))
                Column(Modifier.weight(0.48f).fillMaxHeight()) {
                    DriveTopBar(clock, carName, playing, ember, onExit)
                    Spacer(Modifier.weight(1f))
                    DrivePanel(title, artist, position, duration, playing, ember, large = false, player = player)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp)) {
                DriveTopBar(clock, carName, playing, ember, onExit)
                Spacer(Modifier.weight(1f))
                DrivePanel(title, artist, position, duration, playing, ember, large = true, player = player)
            }
        }
    }
}

@Composable
private fun DriveTopBar(clock: LocalTime, carName: String?, playing: Boolean, ember: Color, onExit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                clock.format(DateTimeFormatter.ofPattern("h:mm")),
                style = TextStyle(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, fontSize = 40.sp, color = DriveCream),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveEqualizer(playing = playing, color = ember, size = 16.dp)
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
                .size(60.dp)
                .clip(CircleShape)
                .background(Color(0x99121010))
                .border(1.dp, Color(0x33FFFFFF), CircleShape)
                .clickable(onClick = onExit),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp)) {
                val w = size.width
                val stroke = 3.dp.toPx()
                drawLine(DriveCream, Offset(0f, 0f), Offset(w, w), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(DriveCream, Offset(w, 0f), Offset(0f, w), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

/** The glass panel: the song, how far along it is, and the three big buttons. */
@Composable
private fun DrivePanel(
    title: String,
    artist: String,
    position: Long,
    duration: Long,
    playing: Boolean,
    ember: Color,
    large: Boolean,
    player: Player?,
) {
    val shape = RoundedCornerShape(36.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xCC17130F), Color(0xEE0D0B09))))
            .border(1.dp, Color(0x26FFFFFF), shape)
            .padding(horizontal = 24.dp, vertical = if (large) 24.dp else 18.dp),
    ) {
        Text(
            title,
            style = TextStyle(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, fontSize = if (large) 34.sp else 28.sp, color = DriveCream),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (artist.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                artist,
                style = TextStyle(fontSize = if (large) 21.sp else 18.sp, color = DriveMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(if (large) 20.dp else 14.dp))
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color(0xFF2A2621))) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(ember.copy(alpha = 0.7f), ember))),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(mmss(position), style = TextStyle(fontSize = 14.sp, color = DriveMuted))
            Text(if (duration > 0) "-" + mmss(duration - position) else "", style = TextStyle(fontSize = 14.sp, color = DriveMuted))
        }
        Spacer(Modifier.height(if (large) 14.dp else 8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val side = if (large) 88.dp else 76.dp
            val mid = if (large) 128.dp else 104.dp
            DriveTransport(side, TransportKind.Previous, DriveKey, DriveCream, glow = null) { player?.seekToPreviousMediaItem() }
            DriveTransport(
                mid,
                if (playing) TransportKind.Pause else TransportKind.Play,
                ember,
                DriveInk,
                glow = ember,
            ) { player?.let { if (it.isPlaying) it.pause() else it.play() } }
            DriveTransport(side, TransportKind.Next, DriveKey, DriveCream, glow = null) { player?.seekToNextMediaItem() }
        }
    }
}

private enum class TransportKind { Play, Pause, Next, Previous }

/** A round, drawn button: big enough to hit without looking, and it gives under the thumb. */
@Composable
private fun DriveTransport(
    size: androidx.compose.ui.unit.Dp,
    kind: TransportKind,
    fill: Color,
    tint: Color,
    glow: Color?,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, tween(110), label = "driveKey")
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (glow != null) {
                    drawCircle(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.45f), Color.Transparent), radius = this.size.minDimension * 0.95f),
                        radius = this.size.minDimension * 0.95f,
                    )
                }
            }
            .clip(CircleShape)
            .background(fill)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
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
