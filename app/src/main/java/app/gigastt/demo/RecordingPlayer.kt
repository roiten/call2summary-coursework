package app.gigastt.demo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.FileNotFoundException
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class RecordingPlayer internal constructor(context: Context, private val uri: Uri) {
    var isPlaying by mutableStateOf(false)
        private set
    var isReady by mutableStateOf(false)
        private set
    var durationMs by mutableIntStateOf(0)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val context = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = this.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private var mediaPlayer: MediaPlayer? = null
    private var loadJob: Job? = null
    private var released = false
    private var foreground = false
    private var completed = false
    private var seekingTo: Int? = null
    private var queuedSeek: Int? = null
    private var focusToken: Any? = null
    private var focusRequest: AudioFocusRequest? = null
    private var focusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var noisyReceiverRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    private val progressTick = object : Runnable {
        override fun run() {
            val current = mediaPlayer ?: return
            if (!isPlaying || !isCurrent(current)) return
            try {
                if (seekingTo == null) {
                    positionMs = current.currentPosition.coerceIn(0, durationMs)
                }
                handler.postDelayed(this, 200L)
            } catch (_: Exception) {
                fail("Не удалось прочитать позицию записи. Повторите попытку.")
            }
        }
    }

    @MainThread
    fun toggle() {
        val current = mediaPlayer ?: return
        if (!isReady || released || !foreground) return
        if (isPlaying) {
            pause()
            return
        }
        try {
            if (!requestAudioFocus()) {
                fail("Аудиовыход занят другим приложением. Повторите попытку.")
                return
            }
            registerNoisyReceiver()
            isPlaying = true
            if (completed || (durationMs > 0 && positionMs >= durationMs)) seekTo(0)
            if (!isCurrent(current) || !isPlaying) return
            if (seekingTo == null) current.start()
            handler.removeCallbacks(progressTick)
            handler.post(progressTick)
        } catch (_: Exception) {
            fail("Не удалось начать воспроизведение. Повторите попытку.")
        }
    }

    @MainThread
    fun seekTo(positionMs: Int) {
        val current = mediaPlayer ?: return
        if (!isReady || released) return
        val target = positionMs.coerceIn(0, durationMs)
        this.positionMs = target
        completed = false
        try {
            // Serialize native seeks so an older completion cannot overwrite a newer target.
            if (seekingTo != null) queuedSeek = target else beginSeek(current, target)
        } catch (_: Exception) {
            fail("Не удалось перемотать запись. Повторите попытку.")
        }
    }

    @MainThread
    fun retry() {
        if (released) return
        clearPlayer()
        error = null
        durationMs = 0
        positionMs = 0
        try {
            val current = MediaPlayer()
            mediaPlayer = current
            current.setAudioAttributes(audioAttributes)
            current.setOnPreparedListener { prepared ->
                if (isCurrent(prepared)) {
                    try {
                        durationMs = prepared.duration.coerceAtLeast(0)
                        isReady = true
                    } catch (_: Exception) {
                        fail("Не удалось прочитать длительность записи. Повторите попытку.")
                    }
                }
            }
            current.setOnErrorListener { failed, _, _ ->
                if (isCurrent(failed)) {
                    fail("Не удалось воспроизвести запись. Проверьте доступ к файлу и формат аудио.")
                }
                true
            }
            current.setOnCompletionListener { finished ->
                if (isCurrent(finished) && seekingTo == null) {
                    completed = true
                    isPlaying = false
                    positionMs = durationMs
                    handler.removeCallbacks(progressTick)
                    abandonAudioFocus()
                    unregisterNoisyReceiver()
                }
            }
            current.setOnSeekCompleteListener { sought ->
                if (isCurrent(sought)) {
                    try {
                        val next = queuedSeek
                        queuedSeek = null
                        seekingTo = null
                        if (next != null) {
                            beginSeek(sought, next)
                        } else {
                            positionMs = sought.currentPosition.coerceIn(0, durationMs)
                            if (isPlaying && foreground) sought.start()
                        }
                    } catch (_: Exception) {
                        fail("Не удалось перемотать запись. Повторите попытку.")
                    }
                }
            }
            loadJob = scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
                            ?: throw FileNotFoundException()
                        // IO owns the descriptor even on cancellation; MediaPlayer stays on main.
                        descriptor.use {
                            withContext(Dispatchers.Main.immediate) {
                                if (isCurrent(current)) {
                                    current.setDataSource(it)
                                    current.prepareAsync()
                                }
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (isCurrent(current)) {
                        fail(
                            when (failure) {
                                is SecurityException -> "Нет доступа к записи. Выберите файл повторно."
                                is FileNotFoundException -> "Запись не найдена. Возможно, файл перемещён или удалён."
                                else -> "Не удалось открыть запись. Проверьте файл и повторите попытку."
                            }
                        )
                    }
                }
            }
        } catch (_: Exception) {
            fail("Не удалось подготовить проигрыватель. Повторите попытку.")
        }
    }

    @MainThread
    fun release() {
        if (released) return
        released = true
        foreground = false
        clearPlayer()
        scope.cancel()
    }

    @MainThread
    internal fun setForeground(value: Boolean) {
        if (released) return
        foreground = value
        if (!value) pause()
    }

    private fun isCurrent(player: MediaPlayer): Boolean = !released && mediaPlayer === player

    @Suppress("DEPRECATION")
    private fun beginSeek(player: MediaPlayer, target: Int) {
        seekingTo = target
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            player.seekTo(target.toLong(), MediaPlayer.SEEK_CLOSEST)
        } else {
            player.seekTo(target)
        }
    }

    private fun pause() {
        if (released) return
        val current = mediaPlayer
        isPlaying = false
        handler.removeCallbacks(progressTick)
        try {
            if (current != null && isReady) {
                if (current.isPlaying) current.pause()
                if (seekingTo == null && !completed) {
                    positionMs = current.currentPosition.coerceIn(0, durationMs)
                }
            }
        } catch (_: Exception) {
            fail("Не удалось приостановить запись. Повторите попытку.")
        } finally {
            abandonAudioFocus()
            unregisterNoisyReceiver()
        }
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus(): Boolean {
        val token = Any()
        focusToken = token
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            handler.post {
                if (!released && focusToken === token && (
                        change == AudioManager.AUDIOFOCUS_LOSS ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                        )
                ) {
                    pause()
                }
            }
        }
        focusListener = listener
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(audioAttributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(listener, handler)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            audioManager.requestAudioFocus(
                listener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        focusToken = null
        val request = focusRequest
        val listener = focusListener
        focusRequest = null
        focusListener = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && request != null) {
                audioManager.abandonAudioFocusRequest(request)
            } else if (listener != null) {
                audioManager.abandonAudioFocus(listener)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        noisyReceiverRegistered = false
        runCatching { context.unregisterReceiver(noisyReceiver) }
    }

    private fun fail(message: String) {
        error = message
        clearPlayer()
    }

    private fun clearPlayer() {
        val previous = mediaPlayer
        mediaPlayer = null
        isPlaying = false
        isReady = false
        completed = false
        seekingTo = null
        queuedSeek = null
        loadJob?.cancel()
        loadJob = null
        handler.removeCallbacks(progressTick)
        abandonAudioFocus()
        unregisterNoisyReceiver()
        runCatching { previous?.release() }
    }
}

@Composable
fun rememberRecordingPlayer(uri: Uri): RecordingPlayer {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(context, uri) { RecordingPlayer(context, uri) }

    DisposableEffect(player) {
        player.retry()
        onDispose { player.release() }
    }
    DisposableEffect(player, lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        player.setForeground(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.setForeground(true)
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> player.setForeground(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.setForeground(false)
        }
    }
    return player
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingPlayerBar(player: RecordingPlayer) {
    var draggedPosition by remember(player) { mutableStateOf<Float?>(null) }
    val interactionSource = remember(player) { MutableInteractionSource() }
    val error = player.error
    val ready = player.isReady && error == null
    val displayedPosition = draggedPosition?.roundToInt()?.coerceIn(0, player.durationMs)
        ?: player.positionMs

    LaunchedEffect(ready) {
        if (!ready) draggedPosition = null
    }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Cancel) draggedPosition = null
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = formatPlaybackTime(displayedPosition),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = (draggedPosition ?: player.positionMs.toFloat())
                            .coerceIn(0f, player.durationMs.coerceAtLeast(1).toFloat()),
                        onValueChange = { draggedPosition = it },
                        onValueChangeFinished = {
                            draggedPosition?.let { if (ready) player.seekTo(it.roundToInt()) }
                            draggedPosition = null
                        },
                        valueRange = 0f..player.durationMs.coerceAtLeast(1).toFloat(),
                        enabled = ready && player.durationMs > 0,
                        interactionSource = interactionSource,
                        thumb = {
                            SliderDefaults.Thumb(
                                interactionSource = interactionSource,
                                enabled = ready && player.durationMs > 0,
                                thumbSize = DpSize(4.dp, 16.dp)
                            )
                        },
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                enabled = ready && player.durationMs > 0,
                                modifier = Modifier.height(4.dp),
                                drawStopIndicator = null
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                contentDescription = "Позиция воспроизведения"
                                stateDescription = "${formatPlaybackTime(displayedPosition)} из ${formatPlaybackTime(player.durationMs)}"
                            }
                    )
                    Text(
                        text = formatPlaybackTime(player.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    IconButton(
                        onClick = { player.seekTo(player.positionMs - 10_000) },
                        enabled = ready && player.durationMs > 0,
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Назад на 10 секунд")
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(enabled = ready, onClick = player::toggle),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!ready && error == null) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(22.dp)
                                    .semantics { contentDescription = "Загрузка записи" },
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (player.isPlaying) {
                                    "Приостановить воспроизведение"
                                } else {
                                    "Воспроизвести запись"
                                },
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            player.seekTo(
                                (player.positionMs.toLong() + 10_000L)
                                    .coerceAtMost(player.durationMs.toLong()).toInt()
                            )
                        },
                        enabled = ready && player.durationMs > 0,
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Вперёд на 10 секунд")
                    }
                }
                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    TextButton(onClick = player::retry) {
                        Text("Повторить попытку")
                    }
                }
            }
        }
    }
}

internal fun formatPlaybackTime(ms: Int): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = totalSeconds / 60 % 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
