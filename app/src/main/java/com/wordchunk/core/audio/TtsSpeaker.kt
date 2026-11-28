package com.wordchunk.core.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
 * 代价是音质取决于设备语音包，所以必须处理"缺少英语语音包"这种真实情况——
 * 界面据此提示用户去系统设置里下载，而不是静默失败。
 */
@Suppress("OVERRIDE_DEPRECATION")
class TtsSpeaker(context: Context) {

    private val appContext = context.applicationContext

    private var engine: TextToSpeech? = null
    private var accent: Locale = Locale.US

    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status

    private var onDone: (() -> Unit)? = null

    init {
        val listener = TextToSpeech.OnInitListener { code ->
            if (code != TextToSpeech.SUCCESS) {
                _status.value = TtsStatus.FAILED
            } else {
                engine?.let { applyLanguage(it) }
            }
        }
        val created = TextToSpeech(appContext, listener)
        created.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            // 注意：这里的方法名与属性 onDone 同名，必须显式限定，否则解析到的是本方法自己
            override fun onDone(utteranceId: String?) {
                val callback = this@TtsSpeaker.onDone
                this@TtsSpeaker.onDone = null
                callback?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = Unit
        })
        engine = created
    }

    private fun applyLanguage(target: TextToSpeech) {
        val result = target.setLanguage(accent)
        _status.value = when (result) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> TtsStatus.MISSING_VOICE
            else -> TtsStatus.READY
        }
    }

    fun setAccent(tag: String) {
        accent = if (tag == TAG_UK) Locale.UK else Locale.US
        engine?.let { applyLanguage(it) }
    }

    fun speak(text: String, rate: Float = 1.0f, done: (() -> Unit)? = null) {
        if (_status.value != TtsStatus.READY) return
        val target = engine ?: return
        // 中文朗读可能临时切换过语言，每次英语朗读前显式切回所选口音。
        target.setLanguage(accent)
        onDone = done
        target.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        target.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    /** 设备是否具备中文语音包；缺失时听写题干仍会显示文字，只是不发声。 */
    fun isChineseAvailable(): Boolean {
        val target = engine ?: return false
        return target.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE) >= 0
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
        target.setLanguage(Locale.SIMPLIFIED_CHINESE)
        onDone = {
            target.setLanguage(accent)
            done?.invoke()
        }
        target.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        target.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    fun stop() {
        onDone = null
        engine?.stop()
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
    }

    companion object {
        const val TAG_US = "US"
        const val TAG_UK = "UK"
        private const val UTTERANCE_ID = "wordchunk-utterance"
    }
}
