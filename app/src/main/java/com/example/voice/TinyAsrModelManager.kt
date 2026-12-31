package com.example.voice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

private const val TINYASR_MODEL_VERSION = "0.3.0"
private const val HF_MODELS_BASE_URL =
    "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/"
private const val VAD_FILE_NAME = "silero_vad.onnx"
private const val VAD_COMPRESSED_BYTES = 1_936_861L
private const val PARAGRAPH_FILE_NAME = "tinypar.tpar"
private const val PARAGRAPH_COMPRESSED_BYTES = 714_826L
private const val MAX_REDIRECTS = 6
private const val PREFS_NAME = "tinyasr_voice_prefs"
private const val KEY_SELECTED_LANG = "selected_language_pack"

/**
 * Official quantized INT4 language packs from TelegramMessenger/TinyASR (~30–34 MB each).
 * Downloaded once over HTTPS, decompressed locally, and cached offline inside filesDir.
 */
enum class TinyAsrLanguagePack(
    val languageCode: String,
    val displayName: String,
    val nativeLabel: String,
    val modelFileName: String,
    val compressedBytes: Long
) {
    ENGLISH(
        languageCode = "en",
        displayName = "English",
        nativeLabel = "EN",
        modelFileName = "en-ru-uk.tzf",
        compressedBytes = 33_400_935L
    ),
    BENGALI(
        languageCode = "bn",
        displayName = "Bengali",
        nativeLabel = "বাংলা",
        modelFileName = "bn.tzf",
        compressedBytes = 35_834_382L
    ),
    HINDI(
        languageCode = "hi",
        displayName = "Hindi",
        nativeLabel = "हिन्दी",
        modelFileName = "hi-mr-ur.tzf",
        compressedBytes = 31_845_582L
    );

    val approxDownloadMb: Int
        get() = ((compressedBytes + VAD_COMPRESSED_BYTES + 512_000L) / 1_048_576L).toInt().coerceAtLeast(1)

    companion object {
        fun fromCode(code: String?): TinyAsrLanguagePack =
            entries.firstOrNull { it.languageCode.equals(code?.trim(), ignoreCase = true) } ?: ENGLISH
    }
}

data class TinyAsrModelPaths(
    val asrFile: File,
    val vadFile: File,
    val paragraphFile: File?
)

data class ModelDownloadProgress(
    val pack: TinyAsrLanguagePack,
    val statusLabel: String,
    val downloadedBytes: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Manages local offline storage, download, GZIP decompression, and deletion of
 * Telegram TinyASR model packs inside internal app storage (no storage permission needed).
 */
class TinyAsrModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val modelDir: File = File(appContext.filesDir, "tinyasr/$TINYASR_MODEL_VERSION")

    fun getSelectedPack(): TinyAsrLanguagePack =
        TinyAsrLanguagePack.fromCode(prefs.getString(KEY_SELECTED_LANG, TinyAsrLanguagePack.ENGLISH.languageCode))

    fun setSelectedPack(pack: TinyAsrLanguagePack) {
        prefs.edit().putString(KEY_SELECTED_LANG, pack.languageCode).apply()
    }

    fun isPackReady(pack: TinyAsrLanguagePack): Boolean {
        val asr = File(modelDir, pack.modelFileName)
        val vad = File(modelDir, VAD_FILE_NAME)
        return asr.isFile && asr.length() > 1_000_000L &&
            vad.isFile && vad.length() > 100_000L
    }

    fun readyPacks(): Set<TinyAsrLanguagePack> =
        TinyAsrLanguagePack.entries.filterTo(mutableSetOf()) { isPackReady(it) }

    fun getModelPaths(pack: TinyAsrLanguagePack): TinyAsrModelPaths? {
        if (!isPackReady(pack)) return null
        val parFile = File(modelDir, PARAGRAPH_FILE_NAME)
            .takeIf { it.isFile && it.length() > 50_000L }
        return TinyAsrModelPaths(
            asrFile = File(modelDir, pack.modelFileName),
            vadFile = File(modelDir, VAD_FILE_NAME),
            paragraphFile = parFile
        )
    }

    fun diskSizeMb(pack: TinyAsrLanguagePack): Int {
        val asr = File(modelDir, pack.modelFileName)
        if (!asr.isFile) return 0
        return ((asr.length() + 512_000L) / 1_048_576L).toInt().coerceAtLeast(1)
    }

    fun deletePack(pack: TinyAsrLanguagePack): Boolean {
        val asr = File(modelDir, pack.modelFileName)
        return !asr.exists() || asr.delete()
    }

    suspend fun downloadPack(
        pack: TinyAsrLanguagePack,
        onProgress: (ModelDownloadProgress) -> Unit
    ): Result<TinyAsrModelPaths> = withContext(Dispatchers.IO) {
        try {
            if (!modelDir.exists() && !modelDir.mkdirs()) {
                return@withContext Result.failure(IllegalStateException("Unable to create local model folder."))
            }

            val vadFile = File(modelDir, VAD_FILE_NAME)
            val parFile = File(modelDir, PARAGRAPH_FILE_NAME)
            val asrFile = File(modelDir, pack.modelFileName)

            val needVad = !(vadFile.isFile && vadFile.length() > 100_000L)
            val needPar = !(parFile.isFile && parFile.length() > 50_000L)
            val needAsr = !(asrFile.isFile && asrFile.length() > 1_000_000L)

            val totalBytes =
                (if (needVad) VAD_COMPRESSED_BYTES else 0L) +
                    (if (needPar) PARAGRAPH_COMPRESSED_BYTES else 0L) +
                    (if (needAsr) pack.compressedBytes else 0L)

            var completedBeforeFile = 0L

            if (needVad) {
                downloadAndGunzip(
                    remoteName = "$VAD_FILE_NAME.gz",
                    destination = vadFile,
                    expectedBytes = VAD_COMPRESSED_BYTES
                ) { current ->
                    onProgress(
                        ModelDownloadProgress(
                            pack = pack,
                            statusLabel = "Downloading voice detector (Silero VAD)…",
                            downloadedBytes = completedBeforeFile + current,
                            totalBytes = totalBytes
                        )
                    )
                }
                completedBeforeFile += VAD_COMPRESSED_BYTES
            }

            if (needPar) {
                // Optional punctuation/paragraph helper (~0.7 MB); skip gracefully if unreachable.
                runCatching {
                    downloadAndGunzip(
                        remoteName = "$PARAGRAPH_FILE_NAME.gz",
                        destination = parFile,
                        expectedBytes = PARAGRAPH_COMPRESSED_BYTES
                    ) { current ->
                        onProgress(
                            ModelDownloadProgress(
                                pack = pack,
                                statusLabel = "Downloading punctuation helper…",
                                downloadedBytes = completedBeforeFile + current,
                                totalBytes = totalBytes
                            )
                        )
                    }
                }
                completedBeforeFile += PARAGRAPH_COMPRESSED_BYTES
            }

            if (needAsr) {
                downloadAndGunzip(
                    remoteName = "${pack.modelFileName}.gz",
                    destination = asrFile,
                    expectedBytes = pack.compressedBytes
                ) { current ->
                    onProgress(
                        ModelDownloadProgress(
                            pack = pack,
                            statusLabel = "Downloading Telegram TinyASR (${pack.displayName})…",
                            downloadedBytes = completedBeforeFile + current,
                            totalBytes = totalBytes
                        )
                    )
                }
            }

            val paths = getModelPaths(pack)
                ?: return@withContext Result.failure(IllegalStateException("Downloaded model file appears incomplete."))
            Result.success(paths)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun downloadAndGunzip(
        remoteName: String,
        destination: File,
        expectedBytes: Long,
        onBytes: (Long) -> Unit
    ) {
        val tempFile = File(modelDir, ".${destination.name}.tmp")
        if (tempFile.exists()) tempFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects("$HF_MODELS_BASE_URL$remoteName")
            val contentLength = connection.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            var compressedRead = 0L
            val countingStream = object : BufferedInputStream(connection.inputStream, 32 * 1024) {
                private var lastEmitMs = 0L

                private fun report(delta: Long) {
                    if (delta <= 0L) return
                    compressedRead += delta
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L || compressedRead >= contentLength) {
                        lastEmitMs = now
                        onBytes(compressedRead.coerceAtMost(contentLength))
                    }
                }

                override fun read(): Int {
                    val b = super.read()
                    if (b >= 0) report(1L)
                    return b
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n > 0) report(n.toLong())
                    return n
                }
            }

            GZIPInputStream(countingStream, 32 * 1024).use { gzip ->
                BufferedOutputStream(FileOutputStream(tempFile), 32 * 1024).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = gzip.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            if (tempFile.length() < 50_000L) {
                throw IllegalStateException("Downloaded file ${destination.name} is unexpectedly small.")
            }
            if (destination.exists() && !destination.delete()) {
                throw IllegalStateException("Could not replace existing ${destination.name}.")
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
            onBytes(contentLength)
        } catch (e: Throwable) {
            tempFile.delete()
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 45_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "KiranaFlow-TinyASR/$TINYASR_MODEL_VERSION")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else if (code in 200..299) {
                return conn
            } else {
                conn.disconnect()
                throw IllegalStateException("Model server returned HTTP $code.")
            }
        }
        throw IllegalStateException("Too many redirects while downloading TinyASR model.")
    }
}
