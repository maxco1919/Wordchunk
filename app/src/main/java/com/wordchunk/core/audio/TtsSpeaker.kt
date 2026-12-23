package com.wordchunk.core.audio

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class TtsStatus {
    INITIALIZING,
    READY,
    MISSING_VOICE,
    FAILED
}

/**
 * 系统 TTS 封装。
 *
 * 选择系统 TTS 而不是在线发音的原因：全程离线、无需网络权限、无版权风险。
 * 代价是音质取决于设备语音包：很多国产手机自带的引擎只有中文，
 * 所以这里会依次尝试系统默认引擎和其它已安装引擎，自动选第一个支持当前口音的；
 * 都不可用时再回到界面提示用户去系统设置里安装/启用英语语音。
 */
@Suppress("OVERRIDE_DEPRECATION")
class TtsSpeaker(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var engine: TextToSpeech? = null
    private var accent: Locale = Locale.US

    /** 当前实际使用的引擎包名；null 表示系统默认引擎。 */
    private var enginePackage: String? = null

    // 候选引擎列表：第一项是系统默认引擎的占位符，其后是已安装的其它引擎包名。
    private var candidates: List<String> = emptyList()
    private var candidateIndex = 0
    private var generation = 0
    private var attempt = 0
    private var anyInitialized = false
    private var timeoutTask: Runnable? = null

    // 不支持英语但能初始化的引擎先留着，找完所有引擎都没有英语时用它兜底中文朗读。
    private var fallbackEngine: TextToSpeech? = null
    private var fallbackPackage: String? = null
    private var fallbackLabel: String? = null

    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status

    private val _engineLabel = MutableStateFlow<String?>(null)

    /** 当前选中的 TTS 引擎名称，设置页用于展示诊断信息。 */
    val engineLabel: StateFlow<String?> = _engineLabel

    /** 内置神经语音：美声，离线合成；英语朗读优先走它，失败才回退系统 TTS。 */
    private val neural = SherpaTts(appContext)
    private val neuralScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _neuralStatus = MutableStateFlow(NeuralStatus.INITIALIZING)
    val neuralStatus: StateFlow<NeuralStatus> = _neuralStatus

    /** 内置神经语音加载失败时的原因，设置页用于诊断。 */
    val neuralError: StateFlow<String?> = neural.error

    private var onDone: (() -> Unit)? = null

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        // 注意：这里的方法名与属性 onDone 同名，必须显式限定，否则解析到的是本方法自己
        override fun onDone(utteranceId: String?) {
            val callback = this@TtsSpeaker.onDone
            this@TtsSpeaker.onDone = null
            callback?.invoke()
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = Unit
    }

    init {
        startScan()
        neuralScope.launch {
            neural.initialize()
            _neuralStatus.value = neural.status.value
        }
    }

    /**
     * 依次尝试系统默认引擎与其它已安装引擎，选第一个支持当前口音的。
     * 每一步都有超时保护，避免某个引擎初始化不回调导致状态永远停在 INITIALIZING。
     */
    private fun startScan() {
        generation++
        releaseEngine()
        clearFallback()
        _status.value = TtsStatus.INITIALIZING
        anyInitialized = false
        candidateIndex = 0
        candidates = buildCandidates()
        tryCandidate(generation)
    }

    private fun buildCandidates(): List<String> {
        val result = ArrayList<String>()
        result += DEFAULT_ENGINE
        val services = try {
            @Suppress("DEPRECATION")
            appContext.packageManager.queryIntentServices(
                Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),
                0
            )
        } catch (t: Throwable) {
            emptyList()
        }
        val defaultPkg = try {
            Settings.Secure.getString(appContext.contentResolver, "tts_default_synth")
        } catch (t: Throwable) {
            null
        }
        val installed = services.mapNotNull { it.serviceInfo?.packageName }
            .distinct()
            .filter { it != appContext.packageName && it != defaultPkg }
        // 常见英语引擎优先尝试，其余按包名排序，保证结果稳定
        PREFERRED_ENGINES.forEach { pkg -> if (pkg in installed) result += pkg }
        installed.filter { it !in result }.sorted().forEach { result += it }
        return result
    }

    private fun tryCandidate(gen: Int) {
        if (gen != generation) return
        if (candidateIndex >= candidates.size) {
            finishScan()
            return
        }
        val attemptId = ++attempt
        val token = candidates[candidateIndex]
        val pkg = if (token == DEFAULT_ENGINE) null else token

        timeoutTask?.let { mainHandler.removeCallbacks(it) }

        val listener = TextToSpeech.OnInitListener { code ->
            if (gen != generation || attemptId != attempt) return@OnInitListener
            onEngineInit(code, pkg, gen)
        }
        val created = try {
            if (pkg == null) TextToSpeech(appContext, listener) else TextToSpeech(appContext, listener, pkg)
        } catch (t: Throwable) {
            candidateIndex++
            tryCandidate(gen)
            return
        }
        created.setOnUtteranceProgressListener(utteranceListener)
        engine = created

        val timeout = Runnable {
            if (gen != generation || attemptId != attempt) return@Runnable
            releaseEngine()
            candidateIndex++
            tryCandidate(gen)
        }
        timeoutTask = timeout
        mainHandler.postDelayed(timeout, INIT_TIMEOUT_MS)
    }

    private fun onEngineInit(code: Int, pkg: String?, gen: Int) {
        val target = engine
        if (code == TextToSpeech.SUCCESS && target != null) {
            anyInitialized = true
            val result = target.setLanguage(accent)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                timeoutTask?.let { mainHandler.removeCallbacks(it) }
                timeoutTask = null
                enginePackage = pkg
                _engineLabel.value = engineLabelFor(pkg)
                clearFallback()
                _status.value = TtsStatus.READY
                return
            }
            // 初始化成功但不支持当前口音：留作中文兜底，继续找支持英语的引擎
            if (fallbackEngine == null) {
                timeoutTask?.let { mainHandler.removeCallbacks(it) }
                timeoutTask = null
                fallbackEngine = target
                fallbackPackage = pkg
                fallbackLabel = engineLabelFor(pkg)
                engine = null
                attempt++
                candidateIndex++
                tryCandidate(gen)
                return
            }
        }
        releaseEngine()
        candidateIndex++
        tryCandidate(gen)
    }

    private fun finishScan() {
        timeoutTask?.let { mainHandler.removeCallbacks(it) }
        timeoutTask = null
        val fallback = fallbackEngine
        if (fallback != null) {
            engine = fallback
            enginePackage = fallbackPackage
            _engineLabel.value = fallbackLabel
            fallbackEngine = null
            fallbackPackage = null
            fallbackLabel = null
        }
        _status.value = if (anyInitialized) TtsStatus.MISSING_VOICE else TtsStatus.FAILED
        if (fallback == null) {
            enginePackage = null
            _engineLabel.value = null
        }
    }

    private fun engineLabelFor(pkg: String?): String? {
        val name = pkg ?: try {
            Settings.Secure.getString(appContext.contentResolver, "tts_default_synth")
        } catch (t: Throwable) {
            null
        } ?: return null
        return try {
            val info = appContext.packageManager.getApplicationInfo(name, 0)
            appContext.packageManager.getApplicationLabel(info).toString()
        } catch (t: Throwable) {
            name
        }
    }

    private fun releaseEngine() {
        timeoutTask?.let { mainHandler.removeCallbacks(it) }
        timeoutTask = null
        attempt++
        engine?.let { target ->
            try {
                target.stop()
            } catch (t: Throwable) {
                // 引擎已断开时忽略
            }
            try {
                target.shutdown()
            } catch (t: Throwable) {
                // 引擎已断开时忽略
            }
        }
        engine = null
    }

    private fun clearFallback() {
        fallbackEngine?.let { target ->
            try {
                target.stop()
            } catch (t: Throwable) {
                // 忽略
            }
            try {
                target.shutdown()
            } catch (t: Throwable) {
                // 忽略
            }
        }
        fallbackEngine = null
        fallbackPackage = null
        fallbackLabel = null
    }

    /** 重新检测系统 TTS（从系统设置里切换引擎或安装语音包回来后调用）。 */
    fun refresh() {
        if (_status.value == TtsStatus.INITIALIZING) return
        startScan()
    }

    fun setAccent(tag: String) {
        accent = if (tag == TAG_UK) Locale.UK else Locale.US
        val target = engine
        if (target != null && _status.value == TtsStatus.READY) {
            val result = target.setLanguage(accent)
            if (result >= TextToSpeech.LANG_AVAILABLE) return
        }
        // 当前引擎不支持新口音（或本来就没就绪）时，重新扫描其它引擎
        startScan()
    }

    /** 跳到系统「文字转语音」设置页；设备没有该入口时退回无障碍设置。 */
    fun openTtsSettings(): Boolean {
        val intents = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        )
        intents.forEach { intent ->
            try {
                appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (t: Throwable) {
                // 尝试下一个入口
            }
        }
        return false
    }

    /** 尝试唤起当前引擎的语音数据安装页；引擎不支持时退回系统 TTS 设置。 */
    fun installVoiceData(): Boolean {
        val pkg = enginePackage ?: try {
            Settings.Secure.getString(appContext.contentResolver, "tts_default_synth")
        } catch (t: Throwable) {
            null
        }
        return try {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pkg != null) intent.setPackage(pkg)
            appContext.startActivity(intent)
            true
        } catch (t: Throwable) {
            openTtsSettings()
        }
    }

    /**
     * 英语朗读：内置神经语音优先，成功时直接返回；引擎未就绪或失败时回退系统 TTS。
     * 这样设备没有英语语音包时也能正常发音。
     */
    fun speak(text: String, rate: Float = 1.0f, done: (() -> Unit)? = null) {
        val current = _neuralStatus.value
        if (current == NeuralStatus.READY) {
            neuralScope.launch {
                if (neural.speak(text, rate)) {
                    done?.invoke()
                } else {
                    speakWithSystem(text, rate, done)
                }
            }
            return
        }
        if (current == NeuralStatus.INITIALIZING) {
            // 首次启动可能还在复制/加载模型，等它就绪后再发音，避免第一下没声音。
            neuralScope.launch {
                val ready = withTimeoutOrNull(NEURAL_WAIT_MS) {
                    neural.status.first { it != NeuralStatus.INITIALIZING } == NeuralStatus.READY
                } ?: false
                if (ready && neural.speak(text, rate)) {
                    done?.invoke()
                } else {
                    speakWithSystem(text, rate, done)
                }
            }
            return
        }
        speakWithSystem(text, rate, done)
    }

    /**
     * 朗读并等待播放结束，供逐句连续播放使用。
     * 英语优先内置神经语音（按音频采样数等待真实时长）；回退系统 TTS 时按词数估算等待，避免下一句重叠。
     */
    suspend fun speakBlocking(text: String, rate: Float = 1.0f): Boolean {
        val current = _neuralStatus.value
        val ready = when (current) {
            NeuralStatus.READY -> true
            NeuralStatus.INITIALIZING -> withTimeoutOrNull(NEURAL_WAIT_MS) {
                neural.status.first { it != NeuralStatus.INITIALIZING } == NeuralStatus.READY
            } ?: false
            NeuralStatus.FAILED -> false
        }
        currentCoroutineContext().ensureActive()
        if (ready && neural.speakBlocking(text, rate)) return true
        currentCoroutineContext().ensureActive()
        if (_status.value == TtsStatus.READY) {
            onDone = null
            speakWithSystem(text, rate)
            delay(systemSpeechEstimateMs(text, rate))
            return true
        }
        return false
    }

    private fun systemSpeechEstimateMs(text: String, rate: Float): Long {
        val words = text.trim().split(WHITESPACE).count { it.isNotBlank() }
        val base = words * 330L + 480L
        return (base / rate.coerceIn(0.5f, 2.0f)).toLong().coerceIn(600L, 20000L)
    }

    private fun speakWithSystem(text: String, rate: Float, done: (() -> Unit)? = null) {
        if (_status.value != TtsStatus.READY) return
        val target = engine ?: return
        // 中文朗读可能临时切换过语言，每次英语朗读前显式切回所选口音。
        target.setLanguage(accent)
        onDone = done
        target.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        target.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    /** 设备当前引擎是否具备中文语音包；缺失时听写题干仍会显示文字，只是不发声。 */
    fun isChineseAvailable(): Boolean {
        if (_status.value != TtsStatus.READY && _status.value != TtsStatus.MISSING_VOICE) return false
        val target = engine ?: return false
        return try {
            target.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * 用系统中文语音朗读题干释义。
     *
     * 不改变 [_status]：那是英语语音的状态，设置页据此提示用户安装英语语音包。
     * 中文语音缺失时直接跳过，界面上仍有文字题干，不阻断听写。
     */
    fun speakChinese(text: String, rate: Float = 1.0f, done: (() -> Unit)? = null) {
        val target = engine ?: return
        if (!isChineseAvailable()) return
        try {
            target.setLanguage(Locale.SIMPLIFIED_CHINESE)
        } catch (t: Throwable) {
            return
        }
        onDone = {
            try {
                target.setLanguage(accent)
            } catch (t: Throwable) {
                // 切回英语失败时不影响下一次朗读前的显式 setLanguage
            }
            done?.invoke()
        }
        target.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        target.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    fun stop() {
        onDone = null
        neural.stop()
        engine?.stop()
    }

    fun shutdown() {
        generation++
        releaseEngine()
        clearFallback()
        engine = null
        neural.shutdown()
    }

    companion object {
        const val TAG_US = "US"
        const val TAG_UK = "UK"
        private const val UTTERANCE_ID = "wordchunk-utterance"
        private const val DEFAULT_ENGINE = "__default__"
        private const val INIT_TIMEOUT_MS = 5000L
        private const val NEURAL_WAIT_MS = 8000L
        private val WHITESPACE = Regex("\\s+")
        private val PREFERRED_ENGINES = listOf(
            "com.google.android.tts",
            "com.iflytek.speechcloud",
            "com.iflytek.xiri",
            "com.baidu.duersdk.opensdk"
        )
    }
}
