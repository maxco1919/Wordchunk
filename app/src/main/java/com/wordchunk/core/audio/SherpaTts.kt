package com.wordchunk.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * 内置神经语音引擎：Piper lessac-low（美声）经 sherpa-onnx 在设备本地合成，
 * 不联网、不依赖系统语音包。模型与音素数据随 APK 打包在 assets/tts/。
 *
 * 初始化前先把 assets 完整复制到应用私有目录，再用绝对路径加载：
 * espeak-ng 的音素数据需要真实文件路径，直接传 assets 路径会让原生层失败甚至 abort。
 */
class SherpaTts(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val appContext = context.applicationContext

    private val modelDir: File
        get() = File(appContext.noBackupFilesDir, MODEL_DIR_NAME)

    private var tts: OfflineTts? = null

    private val _status = MutableStateFlow(NeuralStatus.INITIALIZING)
    val status: StateFlow<NeuralStatus> = _status

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private var track: AudioTrack? = null

    /** 在后台准备并初始化模型。首次启动会复制约 19MB 资产，需要一点时间。 */
    suspend fun initialize() = withContext(dispatcher) {
        if (tts != null) return@withContext
        try {
            if (!isModelReady()) {
                prepareModel()
            }
            val dir = modelDir
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = File(dir, MODEL_FILE).absolutePath,
                        tokens = File(dir, TOKENS_FILE).absolutePath,
                        dataDir = File(dir, ESPEAK_DIR).absolutePath
                    ),
                    numThreads = 2
                )
            )
            // assetManager 传 null：所有路径都是私有目录下的绝对路径。
            tts = OfflineTts(assetManager = null, config = config)
            _error.value = null
            _status.value = NeuralStatus.READY
        } catch (t: Throwable) {
            Log.e(TAG, "neural tts initialize failed", t)
            _error.value = t.message ?: t.javaClass.simpleName
            _status.value = NeuralStatus.FAILED
        }
    }

    private fun isModelReady(): Boolean {
        if (!versionMarker.isFile) return false
        if (versionMarker.readText().trim() != MODEL_VERSION) return false
        return File(modelDir, MODEL_FILE).isFile &&
            File(modelDir, TOKENS_FILE).isFile &&
            File(modelDir, "$ESPEAK_DIR/en_dict").isFile
    }

    private val versionMarker: File
        get() = File(modelDir, ".model_version")

    /** 复制 assets/tts 到私有目录：先写临时目录校验，再整体替换，避免半截模型。 */
    private fun prepareModel() {
        val tempDir = File(appContext.noBackupFilesDir, "${MODEL_DIR_NAME}_tmp")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()
        copyAssetDir(ASSET_ROOT, tempDir)

        val onnx = File(tempDir, MODEL_FILE)
        val tokens = File(tempDir, TOKENS_FILE)
        val enDict = File(tempDir, "$ESPEAK_DIR/en_dict")
        if (!onnx.isFile || onnx.length() < MIN_MODEL_BYTES) {
            throw IllegalStateException("模型文件不完整")
        }
        if (!tokens.isFile || !enDict.isFile) {
            throw IllegalStateException("音素数据缺失")
        }

        if (modelDir.exists()) modelDir.deleteRecursively()
        if (!tempDir.renameTo(modelDir)) {
            throw IllegalStateException("模型目录替换失败")
        }
        versionMarker.writeText(MODEL_VERSION)
    }

    private fun copyAssetDir(assetPath: String, dest: File) {
        val children = appContext.assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            appContext.assets.open(assetPath).use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output, COPY_BUFFER_BYTES)
                }
            }
            return
        }
        dest.mkdirs()
        for (child in children) {
            copyAssetDir("$assetPath/$child", File(dest, child))
        }
    }

    /** 合成语音。返回 false 表示引擎不可用或合成失败，调用方应回退系统 TTS。 */
    suspend fun speak(text: String, rate: Float): Boolean = withContext(dispatcher) {
        val engine = tts ?: return@withContext false
        stop()
        try {
            val speed = rate.coerceIn(0.5f, 2.0f)
            val audio = engine.generateWithConfig(
                text,
                GenerationConfig(speed = speed, silenceScale = 0.2f)
            )
            val samples = audio.samples
            if (samples.isEmpty()) return@withContext false
            play(samples, audio.sampleRate)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "neural tts speak failed", t)
            false
        }
    }

    /**
     * 合成语音并等待播放结束（按音频采样数换算时长），用于逐句连续播放。
     * 取消协程时只结束等待，由调用方决定是否调用 [stop] 停掉音频，避免旧任务取消时误停新音频。
     */
    suspend fun speakBlocking(text: String, rate: Float): Boolean = withContext(dispatcher) {
        val engine = tts ?: return@withContext false
        stop()
        try {
            val speed = rate.coerceIn(0.5f, 2.0f)
            val audio = engine.generateWithConfig(
                text,
                GenerationConfig(speed = speed, silenceScale = 0.2f)
            )
            val samples = audio.samples
            if (samples.isEmpty()) return@withContext false
            // 合成期间任务可能已被取消（暂停/切回单句），此时不再播放，避免旧音频盖住新语音。
            ensureActive()
            play(samples, audio.sampleRate)
            val durationMs = samples.size * 1000L / audio.sampleRate
            delay(durationMs + 90L)
            true
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.e(TAG, "neural tts speakBlocking failed", t)
            false
        }
    }

    private fun play(samples: FloatArray, sampleRate: Int) {
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val size = max(bufferSize, samples.size * 2)
        val player = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        val pcm = ShortArray(samples.size)
        for (i in samples.indices) {
            val value = (samples[i] * Short.MAX_VALUE).toInt()
            pcm[i] = value.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        player.write(pcm, 0, pcm.size)
        player.play()
        track = player
    }

    fun stop() {
        track?.let { player ->
            try {
                if (player.state == AudioTrack.STATE_INITIALIZED) player.stop()
                player.release()
            } catch (t: Throwable) {
                // 播放器已释放时忽略
            }
        }
        track = null
    }

    fun shutdown() {
        stop()
        tts?.release()
        tts = null
    }

    private companion object {
        const val TAG = "WordChunkTts"
        const val ASSET_ROOT = "tts"
        const val MODEL_DIR_NAME = "tts"
        const val MODEL_FILE = "en_US-lessac-low.onnx"
        const val TOKENS_FILE = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
        const val MODEL_VERSION = "lessac-low-int8-1"
        const val MIN_MODEL_BYTES = 1024 * 1024L
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}

enum class NeuralStatus {
    INITIALIZING,
    READY,
    FAILED
}
