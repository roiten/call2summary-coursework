package app.gigastt.demo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Простой проигрыватель аудиозаписи по SAF-URI для нижней панели экрана записи.
 * Держит MediaPlayer, прогресс и состояние загрузки.
 */
class RecordingPlayer(context: Context, private val uri: Uri) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var prepared = false
    private var released = false
    private var pendingSeekMs: Int? = null
    private var focusRequest: AudioFocusRequest? = null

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

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseInternal()
        }
    }

    init {
        load()
    }

    private fun load() {
        if (released) return
        error = null
        isReady = false
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(appContext, uri)
            mp.setOnPreparedListener { media ->
                if (player !== media || released) return@setOnPreparedListener
                prepared = true
                isReady = true
                durationMs = media.duration.coerceAtLeast(0)
                pendingSeekMs?.let { seek ->
                    media.seekTo(seek)
                    positionMs = seek
                    pendingSeekMs = null
                }
            }
            mp.setOnCompletionListener { media ->
                if (player !== media) return@setOnCompletionListener
                isPlaying = false
                positionMs = durationMs
                stopProgressLoop()
                abandonAudioFocus()
            }
            mp.setOnErrorListener { media, what, extra ->
                if (player === media) {
                    fail("Не удалось воспроизвести аудиофайл ($what/$extra).")
                }
                true
            }
            mp.prepareAsync()
        } catch (error: Throwable) {
            fail("Не удалось открыть аудиофайл.")
        }
    }

    fun toggle() {
        if (released) return
        error = null
        if (!prepared) {
            if (error != null) retry() else if (player == null) load()
            return
        }
        val media = player ?: return
        if (media.isPlaying) {
            pauseInternal()
        } else {
            if (!requestAudioFocus()) return
            try {
                if (durationMs > 0 && positionMs >= durationMs) {
                    media.seekTo(0)
                    positionMs = 0
                }
                media.start()
                isPlaying = true
                startProgressLoop()
            } catch (error: Throwable) {
                fail("Не удалось начать воспроизведение.")
            }
        }
    }

    fun pause() {
        pauseInternal()
    }

    private fun pauseInternal() {
        val media = player
        if (media != null && prepared) {
            runCatching { if (media.isPlaying) media.pause() }
        }
        isPlaying = false
        stopProgressLoop()
        abandonAudioFocus()
    }

    fun seekTo(ms: Int) {
        val clamped = ms.coerceAtLeast(0)
        val media = player
        if (media == null || !prepared) {
            pendingSeekMs = clamped
            positionMs = clamped
            return
        }
        val target = if (durationMs > 0) clamped.coerceAtMost(durationMs) else clamped
        try {
            media.seekTo(target)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                positionMs = target
            } else {
                positionMs = target
            }
        } catch (_: Throwable) {
            // Игнорируем редкие ошибки seek на старых проигрывателях.
        }
    }

    fun skip(deltaMs: Long) {
        seekTo((positionMs + deltaMs).toInt())
    }

    fun retry() {
        if (released) return
        releasePlayer()
        load()
    }

    fun release() {
        released = true
        stopProgressLoop()
        abandonAudioFocus()
        releasePlayer()
    }

    private fun releasePlayer() {
        prepared = false
        isPlaying = false
        isReady = false
        durationMs = 0
        positionMs = 0
        val media = player
        player = null
        if (media != null) {
            runCatching { media.reset() }
            runCatching { media.release() }
        }
    }

    private fun startProgressLoop() {
        stopProgressLoop()
        progressJob = scope.launch {
            while (true) {
                val media = player
                if (media != null && prepared) {
                    val current = runCatching { media.currentPosition }.getOrDefault(positionMs)
                    positionMs = current.coerceAtLeast(0)
                }
                delay(250)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener, mainHandler)
                .build()
            focusRequest = request
            manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusListener)
        }
    }

    private fun fail(message: String) {
        error = message
        isPlaying = false
        isReady = false
        stopProgressLoop()
        abandonAudioFocus()
    }
}
