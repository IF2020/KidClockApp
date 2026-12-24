package com.kidclock.moonrise.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kidclock.moonrise.R
import com.kidclock.moonrise.core.MidiSynth
import com.kidclock.moonrise.core.NoiseSynth
import com.kidclock.moonrise.core.SleepTimer
import com.kidclock.moonrise.core.SoundCatalog
import com.kidclock.moonrise.core.SoundChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plays the sleep sounds: bundled lullabies (rendered from MIDI on the device), generated noise, or
 * audio files the parent imported. Loops until stopped or until the sleep timer runs out.
 * State is Compose state so the parent screen updates by itself.
 */
object SoundPlayer {
    var nowPlaying by mutableStateOf<SoundChoice?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var timer by mutableStateOf<SleepTimer?>(null)
        private set
    var remainingMs by mutableLongStateOf(0L)
        private set
    var importedFiles by mutableStateOf<List<String>>(emptyList())
        private set
    var errorMessage by mutableStateOf<String?>(null)

    val isPlaying: Boolean get() = nowPlaying != null

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var volume = 0.5f
    private var loadJob: Job? = null
    private var tickJob: Job? = null
    private var pcm: PcmLoop? = null
    private var media: MediaPlayer? = null
    private var cached: Pair<SoundChoice, FloatArray>? = null
    private var focusRequest: AudioFocusRequest? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun init(context: Context) {
        app = context.applicationContext
        refreshImported()
    }

    private val importFolder: File get() = File(app.filesDir, "sounds").apply { mkdirs() }

    // MARK: Playback

    fun play(choice: SoundChoice, timerMinutes: Int, volume: Float) {
        stop()
        this.volume = volume
        nowPlaying = choice
        errorMessage = null
        timer = if (timerMinutes > 0) SleepTimer(System.currentTimeMillis(), timerMinutes) else null
        remainingMs = timer?.remainingMs(System.currentTimeMillis()) ?: 0L
        updateTicker()
        requestFocus()

        if (choice is SoundChoice.File && !SoundCatalog.isMidi(choice.name)) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(File(importFolder, choice.name).path)
                    isLooping = true
                    setVolume(currentVolume, currentVolume)
                    prepare()
                    start()
                }
            }.onSuccess { media = it }
                .onFailure { fail("This file can't be played. Try an MP3, M4A, WAV, OGG or MIDI file.") }
            return
        }

        cached?.let { (c, samples) ->
            if (c == choice) {
                startPcm(samples)
                return
            }
        }
        isLoading = true
        loadJob = scope.launch {
            val samples = withContext(Dispatchers.Default) { runCatching { samplesFor(choice) }.getOrNull() }
            if (nowPlaying != choice) return@launch
            isLoading = false
            if (samples == null || samples.isEmpty()) {
                fail("This sound couldn't be loaded.")
                return@launch
            }
            cached = choice to samples
            startPcm(samples)
        }
    }

    /** Changes sound while keeping the running timer. */
    fun switchTo(choice: SoundChoice) {
        if (!isPlaying || choice == nowPlaying) return
        val keep = timer
        play(choice, 0, volume)
        timer = keep
        keep?.let { remainingMs = it.remainingMs(System.currentTimeMillis()) }
        updateTicker()
    }

    /** Starts, changes or cancels the timer for what is playing now. */
    fun setTimer(minutes: Int) {
        if (!isPlaying) return
        timer = if (minutes > 0) SleepTimer(System.currentTimeMillis(), minutes) else null
        remainingMs = timer?.remainingMs(System.currentTimeMillis()) ?: 0L
        updateTicker()
        applyVolume()
    }

    fun setVolume(value: Float) {
        volume = value
        applyVolume()
    }

    fun stop() {
        loadJob?.cancel()
        loadJob = null
        tickJob?.cancel()
        tickJob = null
        pcm?.stop()
        pcm = null
        media?.let { runCatching { it.stop() }; it.release() }
        media = null
        nowPlaying = null
        timer = null
        isLoading = false
        remainingMs = 0L
        abandonFocus()
    }

    /** Called when Sleep Mode starts, if the parent asked for the sound to come on with it. */
    fun startForSleepMode(settings: AppSettings) {
        if (!settings.soundWithSleepMode || isPlaying) return
        play(
            SoundChoice.fromId(settings.sleepSoundId) ?: SoundCatalog.defaultChoice,
            settings.sleepTimerMinutes,
            settings.sleepVolume,
        )
    }

    private val currentVolume: Float
        get() = volume * (timer?.volumeFactor(System.currentTimeMillis()) ?: 1.0).toFloat()

    private fun applyVolume() {
        val v = currentVolume
        pcm?.setVolume(v)
        media?.setVolume(v, v)
    }

    /** Counts down only while a timer is set, so a sound left on all night has nothing ticking behind it. */
    private fun updateTicker() {
        tickJob?.cancel()
        tickJob = null
        if (timer == null) return
        tickJob = scope.launch {
            while (isActive) {
                delay(500)
                val t = timer ?: break
                val now = System.currentTimeMillis()
                remainingMs = t.remainingMs(now)
                if (t.isFinished(now)) {
                    stop()
                    cached = null // several MB that nobody needs for the rest of the night
                } else {
                    applyVolume()
                }
            }
        }
    }

    private fun startPcm(samples: FloatArray) {
        val loop = runCatching { PcmLoop(samples, attributes) }.getOrNull()
        if (loop == null) {
            fail("Audio couldn't start.")
            return
        }
        loop.setVolume(currentVolume)
        loop.start()
        pcm = loop
    }

    private fun fail(message: String) {
        stop()
        errorMessage = message
    }

    private fun samplesFor(choice: SoundChoice): FloatArray = when (choice) {
        is SoundChoice.Noise -> NoiseSynth.render(choice.kind)
        is SoundChoice.LullabyChoice -> {
            val res = when (choice.name) {
                "brahms_lullaby" -> R.raw.brahms_lullaby
                "mozart_twinkle" -> R.raw.mozart_twinkle
                "bach_prelude" -> R.raw.bach_prelude
                "pachelbel_canon" -> R.raw.pachelbel_canon
                else -> R.raw.greensleeves
            }
            MidiSynth.render(MidiSynth.parse(app.resources.openRawResource(res).use { it.readBytes() }))
        }
        is SoundChoice.File -> MidiSynth.render(MidiSynth.parse(File(importFolder, choice.name).readBytes()))
    }

    // Audio focus: other apps' sounds pause while the lullaby plays; a phone call stops it.
    private fun requestFocus() {
        val am = app.getSystemService(AudioManager::class.java) ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS) scope.launch { stop() }
            }
            .build()
        am.requestAudioFocus(req)
        focusRequest = req
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        app.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(req)
        focusRequest = null
    }

    // MARK: Imported files (copied into the app's private storage; never uploaded anywhere)

    fun refreshImported() {
        importedFiles = importFolder.list()?.filterNot { it.startsWith(".") }?.sortedBy { it.lowercase() } ?: emptyList()
    }

    /** Copies the files the parent picked into the app. Returns the last stored file name. */
    suspend fun importFiles(uris: List<Uri>): String? {
        var last: String? = null
        for (uri in uris) {
            val existing = importedFiles.toSet()
            val result = withContext(Dispatchers.IO) { copyIn(uri, existing) }
            result.onSuccess { last = it }.onFailure { errorMessage = it.message }
            refreshImported()
        }
        return last
    }

    private fun copyIn(uri: Uri, existing: Set<String>): Result<String> {
        val resolver = app.contentResolver
        val original = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Sound"
        val name = SoundCatalog.uniqueName(original, existing)
        val target = File(importFolder, name)
        return runCatching {
            resolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
            name
        }.recoverCatching {
            target.delete()
            throw Exception("Couldn't import $original.")
        }
    }

    fun deleteImported(name: String) {
        val choice = SoundChoice.File(name)
        if (nowPlaying == choice) stop()
        if (cached?.first == choice) cached = null
        File(importFolder, name).delete()
        refreshImported()
    }
}

/** Streams a mono float buffer round and round through an AudioTrack on its own thread. */
private class PcmLoop(private val samples: FloatArray, attributes: AudioAttributes) {
    private val rate = MidiSynth.SAMPLE_RATE // NoiseSynth uses the same rate
    private val minBuffer = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
    private val track = AudioTrack.Builder()
        .setAudioAttributes(attributes)
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(maxOf(minBuffer, rate * 4)) // about a second
        .build()

    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        running = true
        track.play()
        thread = Thread({
            val chunk = 2048
            var pos = 0
            while (running) {
                val n = minOf(chunk, samples.size - pos)
                // Non-blocking so stop() never waits on a full buffer.
                val written = track.write(samples, pos, n, AudioTrack.WRITE_NON_BLOCKING)
                if (written < 0) break
                if (written == 0) {
                    // The buffer holds about a second, so a few top-ups a second are plenty.
                    try {
                        Thread.sleep(200)
                    } catch (_: InterruptedException) {
                        break // stop() was called
                    }
                    continue
                }
                pos += written
                if (pos >= samples.size) pos = 0
            }
        }, "MoonRiseSound").apply { start() }
    }

    fun setVolume(v: Float) {
        runCatching { track.setVolume(v) }
    }

    fun stop() {
        runCatching { track.setVolume(0f) }
        running = false
        thread?.interrupt()
        thread?.join(1_000)
        runCatching {
            track.pause()
            track.flush()
            track.stop()
        }
        track.release()
    }
}
