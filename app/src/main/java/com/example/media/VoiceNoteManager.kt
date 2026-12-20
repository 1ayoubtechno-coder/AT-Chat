package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class VoiceRecorderState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Float> = emptyList()
)

data class VoicePlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

data class RecordedVoiceNote(
    val bytes: ByteArray,
    val durationMs: Long,
    val waveformCsv: String
)

class VoiceNoteManager(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recorderJob: Job? = null
    private var startTimeMs: Long = 0L

    private var player: MediaPlayer? = null
    private var playbackJob: Job? = null

    private val _recorderState = MutableStateFlow(VoiceRecorderState())
    val recorderState: StateFlow<VoiceRecorderState> = _recorderState.asStateFlow()

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    fun startRecording(scope: CoroutineScope): Boolean {
        stopPlayback()
        cancelRecording()
        return try {
            val outFile = File(appContext.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(24_000)
            r.setAudioSamplingRate(16_000)
            r.setAudioChannels(1)
            r.setOutputFile(outFile.absolutePath)
            r.setMaxDuration(90_000)
            r.prepare()
            r.start()

            recorder = r
            recordingFile = outFile
            startTimeMs = System.currentTimeMillis()
            _recorderState.value = VoiceRecorderState(isRecording = true, elapsedMs = 0L, amplitudes = emptyList())

            recorderJob = scope.launch(Dispatchers.Main) {
                while (isActive && recorder != null) {
                    val amp = try {
                        (recorder?.maxAmplitude ?: 0) / 14000f
                    } catch (_: Exception) {
                        0.15f
                    }.coerceIn(0.08f, 1f)
                    val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
                    _recorderState.update { state ->
                        val nextAmps = (state.amplitudes + amp).takeLast(48)
                        state.copy(elapsedMs = elapsed, amplitudes = nextAmps)
                    }
                    delay(70L)
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start voice recording", e)
            cancelRecording()
            false
        }
    }

    fun stopAndBuildNote(): RecordedVoiceNote? {
        recorderJob?.cancel()
        recorderJob = null
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
        val rawAmps = _recorderState.value.amplitudes
        val file = recordingFile
        val activeRecorder = recorder
        recorder = null
        recordingFile = null
        _recorderState.value = VoiceRecorderState()

        try {
            activeRecorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Recorder stop error (likely too short): ${e.message}")
            activeRecorder?.release()
            file?.delete()
            return null
        } finally {
            try { activeRecorder?.release() } catch (_: Exception) {}
        }

        if (file == null || !file.exists() || file.length() < 512L || elapsed < 400L) {
            file?.delete()
            return null
        }

        val bytes = try { file.readBytes() } catch (_: Exception) { null }
        file.delete()
        if (bytes == null || bytes.isEmpty()) return null

        val compressedWaveform = downsampleWaveform(rawAmps, targetBars = 28)
            .joinToString(",") { ((it * 100).toInt().coerceIn(8, 100)).toString() }

        return RecordedVoiceNote(
            bytes = bytes,
            durationMs = elapsed,
            waveformCsv = compressedWaveform
        )
    }

    fun cancelRecording() {
        recorderJob?.cancel()
        recorderJob = null
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        recordingFile?.delete()
        recordingFile = null
        _recorderState.value = VoiceRecorderState()
    }

    fun togglePlayback(
        scope: CoroutineScope,
        messageId: String,
        decryptedAudioBytes: ByteArray
    ) {
        val current = _playbackState.value
        if (current.activeMessageId == messageId && player != null) {
            try {
                if (current.isPlaying) {
                    player?.pause()
                    _playbackState.update { it.copy(isPlaying = false) }
                } else {
                    player?.start()
                    _playbackState.update { it.copy(isPlaying = true) }
                    startProgressLoop(scope, messageId)
                }
                return
            } catch (e: Exception) {
                Log.w(TAG, "Toggle playback failed", e)
            }
        }

        stopPlayback()
        try {
            val playFile = File(appContext.cacheDir, "voice_play_${messageId.hashCode()}.m4a")
            playFile.writeBytes(decryptedAudioBytes)
            val mp = MediaPlayer().apply {
                setDataSource(playFile.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                    playFile.delete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    playFile.delete()
                    true
                }
                start()
            }
            player = mp
            _playbackState.value = VoicePlaybackState(
                activeMessageId = messageId,
                isPlaying = true,
                progress = 0f,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1L)
            )
            startProgressLoop(scope, messageId)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play voice note", e)
            stopPlayback()
        }
    }

    private fun startProgressLoop(scope: CoroutineScope, messageId: String) {
        playbackJob?.cancel()
        playbackJob = scope.launch(Dispatchers.Main) {
            while (isActive && player != null && _playbackState.value.activeMessageId == messageId) {
                val mp = player ?: break
                try {
                    if (!mp.isPlaying) break
                    val pos = mp.currentPosition.toLong()
                    val dur = mp.duration.toLong().coerceAtLeast(1L)
                    _playbackState.update {
                        it.copy(
                            isPlaying = true,
                            positionMs = pos,
                            durationMs = dur,
                            progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        )
                    }
                } catch (_: Exception) {
                    break
                }
                delay(50L)
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        _playbackState.value = VoicePlaybackState()
    }

    fun release() {
        cancelRecording()
        stopPlayback()
        appContext.cacheDir.listFiles { _, name ->
            name.startsWith("voice_rec_") || name.startsWith("voice_play_")
        }?.forEach { it.delete() }
    }

    private fun downsampleWaveform(samples: List<Float>, targetBars: Int): List<Float> {
        if (samples.isEmpty()) return List(targetBars) { 0.3f }
        if (samples.size <= targetBars) {
            val out = samples.toMutableList()
            while (out.size < targetBars) {
                out.add(samples[out.size % samples.size])
            }
            return out
        }
        return List(targetBars) { idx ->
            val start = (idx * samples.size) / targetBars
            val end = (((idx + 1) * samples.size) / targetBars).coerceAtLeast(start + 1).coerceAtMost(samples.size)
            samples.subList(start, end).average().toFloat().coerceIn(0.08f, 1f)
        }
    }

    companion object {
        private const val TAG = "VoiceNoteManager"

        fun parseWaveformCsv(csv: String): List<Float> {
            if (csv.isBlank()) return defaultWaveform()
            val parsed = csv.split(",").mapNotNull { it.trim().toIntOrNull()?.div(100f)?.coerceIn(0.1f, 1f) }
            return if (parsed.isEmpty()) defaultWaveform() else parsed
        }

        private fun defaultWaveform(): List<Float> = listOf(
            0.25f, 0.48f, 0.72f, 0.40f, 0.85f, 0.62f, 0.35f, 0.54f,
            0.90f, 0.68f, 0.42f, 0.76f, 0.50f, 0.30f, 0.64f, 0.88f,
            0.55f, 0.38f, 0.70f, 0.46f, 0.28f, 0.58f, 0.34f, 0.22f
        )
    }
}
