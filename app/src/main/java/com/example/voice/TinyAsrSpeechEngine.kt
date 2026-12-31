package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.cayde6.tinyasr.Model
import io.github.cayde6.tinyasr.StreamingRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

private const val TAG = "TinyAsrSpeechEngine"
private const val SAMPLE_RATE_HZ = 16_000
private const val CHUNK_SAMPLES = 3_200 // 200 ms at 16 kHz mono

sealed interface TinyAsrStatus {
    data object Idle : TinyAsrStatus
    data class LoadingModel(val pack: TinyAsrLanguagePack) : TinyAsrStatus
    data class Listening(val pack: TinyAsrLanguagePack, val sawPause: Boolean = false) : TinyAsrStatus
    data class Finalizing(val pack: TinyAsrLanguagePack) : TinyAsrStatus
    data class Error(val message: String) : TinyAsrStatus
}

/**
 * Fully on-device live streaming speech recognizer powered by Telegram's TinyASR engine
 * (`io.github.cayde-6:tinyasr:0.3.0`) with Silero VAD and shopkeeper hotword biasing.
 */
class TinyAsrSpeechEngine(
    context: Context,
    private val modelManager: TinyAsrModelManager
) : Closeable {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelMutex = Mutex()
    private val recordingActive = AtomicBoolean(false)

    private var cachedPack: TinyAsrLanguagePack? = null
    private var cachedModel: Model? = null
    private var activeJob: Job? = null

    private val _status = MutableStateFlow<TinyAsrStatus>(TinyAsrStatus.Idle)
    val status: StateFlow<TinyAsrStatus> = _status.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    fun isListening(): Boolean = recordingActive.get()

    @SuppressLint("MissingPermission")
    fun startListening(
        pack: TinyAsrLanguagePack,
        existingTranscriptPrefix: String,
        customerNames: List<String>,
        onTranscriptUpdate: (String) -> Unit
    ) {
        if (recordingActive.get()) return
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            _status.value = TinyAsrStatus.Error("Microphone permission is needed to listen.")
            return
        }

        val paths = modelManager.getModelPaths(pack)
        if (paths == null) {
            _status.value = TinyAsrStatus.Error("Download the ${pack.displayName} offline pack first.")
            return
        }

        val previousJob = activeJob
        recordingActive.set(true)
        _audioLevel.value = 0f

        activeJob = scope.launch {
            previousJob?.join()
            var audioRecord: AudioRecord? = null
            var recognizer: StreamingRecognizer? = null
            val accumulator = TinyAsrTranscriptAccumulator()
            val prefix = existingTranscriptPrefix.trim()

            try {
                _status.value = TinyAsrStatus.LoadingModel(pack)
                val model = ensureModelLoaded(pack, paths)

                val hotwords = TranscriptNormalizer.buildHotwords(
                    languageCode = pack.languageCode,
                    customerNames = customerNames
                )
                recognizer = model.makeStreamingRecognizer(
                    language = pack.languageCode,
                    beamWidth = 4,
                    lowCpu = false
                ).also { stream ->
                    if (hotwords.isNotEmpty()) {
                        runCatching { stream.setContextPhrases(hotwords, score = 1.3f) }
                            .onFailure { Log.w(TAG, "Context biasing skipped: ${it.message}") }
                    }
                }

                val minBufferBytes = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBufferBytes <= 0) {
                    throw IllegalStateException("Microphone does not support 16 kHz PCM capture on this device.")
                }

                val bufferSizeBytes = max(minBufferBytes * 2, CHUNK_SAMPLES * 2 * 2)
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes
                )
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    audioRecord.release()
                    audioRecord = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE_HZ,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSizeBytes
                    )
                }
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("Could not initialize the microphone recorder.")
                }

                audioRecord.startRecording()
                _status.value = TinyAsrStatus.Listening(pack, sawPause = false)

                val shortBuffer = ShortArray(CHUNK_SAMPLES)
                val floatChunk = FloatArray(CHUNK_SAMPLES)
                var filled = 0

                while (recordingActive.get()) {
                    val read = audioRecord.read(shortBuffer, filled, CHUNK_SAMPLES - filled)
                    if (read > 0) {
                        filled += read
                        if (filled >= CHUNK_SAMPLES) {
                            val rms = convertPcm16ToNormalizedFloat(shortBuffer, filled, floatChunk)
                            _audioLevel.value = rms
                            val events = recognizer.push(floatChunk)
                            if (events.isNotEmpty()) {
                                val snap = accumulator.applyEvents(events)
                                if (snap.hasPause) {
                                    _status.value = TinyAsrStatus.Listening(pack, sawPause = true)
                                }
                                if (snap.liveText.isNotBlank()) {
                                    onTranscriptUpdate(TranscriptNormalizer.joinUtterance(prefix, snap.liveText))
                                }
                            }
                            filled = 0
                        }
                    } else if (read < 0) {
                        Log.w(TAG, "AudioRecord.read returned error code $read")
                        break
                    }
                }

                _status.value = TinyAsrStatus.Finalizing(pack)
                _audioLevel.value = 0f

                if (filled > 0) {
                    val tailChunk = FloatArray(filled)
                    convertPcm16ToNormalizedFloat(shortBuffer, filled, tailChunk)
                    val events = recognizer.push(tailChunk)
                    if (events.isNotEmpty()) {
                        accumulator.applyEvents(events)
                    }
                }

                val finalEvents = recognizer.finish()
                val finalSnap = accumulator.applyEvents(finalEvents)
                val finalUtterance = finalSnap.committedText.ifBlank { accumulator.finalText() }
                if (finalUtterance.isNotBlank()) {
                    onTranscriptUpdate(TranscriptNormalizer.joinUtterance(prefix, finalUtterance))
                }
                _status.value = TinyAsrStatus.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "TinyASR native library unavailable on this CPU architecture", e)
                _status.value = TinyAsrStatus.Error(
                    "TinyASR requires a 64-bit ARM or x86_64 device. Please type your entry below."
                )
            } catch (e: Exception) {
                Log.e(TAG, "TinyASR recognition error", e)
                _status.value = TinyAsrStatus.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Could not listen right now. Please try again."
                )
            } finally {
                recordingActive.set(false)
                _audioLevel.value = 0f
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
                runCatching { recognizer?.close() }
            }
        }
    }

    fun stopListening() {
        recordingActive.set(false)
    }

    fun clearError() {
        if (_status.value is TinyAsrStatus.Error) {
            _status.value = TinyAsrStatus.Idle
        }
    }

    private suspend fun ensureModelLoaded(
        pack: TinyAsrLanguagePack,
        paths: TinyAsrModelPaths
    ): Model = modelMutex.withLock {
        val current = cachedModel
        if (current != null && cachedPack == pack) return@withLock current

        runCatching { current?.close() }
        cachedModel = null
        cachedPack = null

        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        val loaded = Model(
            asrFile = paths.asrFile,
            vadFile = paths.vadFile,
            paragraphFile = paths.paragraphFile,
            threads = threads
        )
        cachedModel = loaded
        cachedPack = pack
        loaded
    }

    fun unloadCachedModel() {
        recordingActive.set(false)
        scope.launch {
            activeJob?.join()
            modelMutex.withLock {
                runCatching { cachedModel?.close() }
                cachedModel = null
                cachedPack = null
            }
        }
    }

    private fun convertPcm16ToNormalizedFloat(
        src: ShortArray,
        count: Int,
        dst: FloatArray
    ): Float {
        var sumSq = 0.0
        for (i in 0 until count) {
            val normalized = (src[i].toFloat() / 32768f).coerceIn(-1f, 1f)
            dst[i] = normalized
            sumSq += (normalized * normalized).toDouble()
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1)).toFloat()
        return (rms * 4.5f).coerceIn(0f, 1f)
    }

    override fun close() {
        recordingActive.set(false)
        activeJob?.cancel()
        runCatching { cachedModel?.close() }
        cachedModel = null
        cachedPack = null
        scope.cancel()
    }
}
