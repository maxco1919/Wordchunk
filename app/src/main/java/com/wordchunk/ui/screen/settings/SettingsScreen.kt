package com.wordchunk.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.audio.TtsStatus
import com.wordchunk.core.audio.NeuralStatus
import com.wordchunk.core.settings.AppSettings
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val bookRepository: WordBookRepository,
    private val tts: TtsSpeaker
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val ttsStatus: StateFlow<TtsStatus> = tts.status
    val ttsEngineLabel: StateFlow<String?> = tts.engineLabel
    val neuralStatus: StateFlow<NeuralStatus> = tts.neuralStatus
    val neuralError: StateFlow<String?> = tts.neuralError

    fun refreshTts() {
        tts.refresh()
    }

    fun openTtsSettings() {
        tts.openTtsSettings()
    }

    fun installVoiceData() {
        tts.installVoiceData()
    }

    fun setAccent(tag: String) {
        tts.setAccent(tag)
        viewModelScope.launch { settingsRepository.setAccent(tag) }
    }

    fun setRate(rate: Float) {
        viewModelScope.launch { settingsRepository.setRate(rate) }
    }

    fun preview() {
        tts.speak("apple")
    }

    fun setDailyTarget(count: Int) {
        viewModelScope.launch { settingsRepository.setDailyNewTarget(count) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSpeak(enabled) }
    }

    fun resetProgress(bookId: Long) {
        viewModelScope.launch { bookRepository.resetProgress(bookId) }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val viewModel = rememberViewModel<SettingsViewModel> {
        SettingsViewModel(it.settingsRepository, it.bookRepository, it.ttsSpeaker)
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    val engineLabel by viewModel.ttsEngineLabel.collectAsStateWithLifecycle()
    val neuralStatus by viewModel.neuralStatus.collectAsStateWithLifecycle()
    val neuralError by viewModel.neuralError.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    val awaitingTtsSettings = remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // 从系统 TTS 设置返回后自动重新检测，不用手动杀进程重开。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingTtsSettings.value) {
                awaitingTtsSettings.value = false
                viewModel.refreshTts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(title = "设置", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard(title = "发音") {
                val neuralText = when (neuralStatus) {
                    NeuralStatus.READY -> "内置美声已就绪：英语单词与例句优先用它朗读，完全离线。"
                    NeuralStatus.INITIALIZING -> "正在加载内置美声模型…"
                    NeuralStatus.FAILED -> "内置美声加载失败（${neuralError ?: "未知原因"}），英语朗读已回退系统语音。"
                }
                Text(
                    text = neuralText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (neuralStatus == NeuralStatus.FAILED) {
                        SemanticColors.wrong
                    } else {
                        SemanticColors.muted
                    }
                )
                Spacer(Modifier.size(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentChip("美音", settings.ttsAccent == TtsSpeaker.TAG_US) {
                        viewModel.setAccent(TtsSpeaker.TAG_US)
                    }
                    AccentChip("英音", settings.ttsAccent == TtsSpeaker.TAG_UK) {
                        viewModel.setAccent(TtsSpeaker.TAG_UK)
                    }
                    TextButton(onClick = viewModel::preview) { Text("试听") }
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "语速 ${"%.1f".format(settings.ttsRate)}x",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Slider(
                    value = settings.ttsRate,
                    onValueChange = viewModel::setRate,
                    valueRange = 0.6f..1.4f,
                    steps = 7
                )
                Spacer(Modifier.size(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("切词自动发音", style = MaterialTheme.typography.bodyMedium)
                    AccentChip("开", settings.autoSpeak) { viewModel.setAutoSpeak(true) }
                    AccentChip("关", !settings.autoSpeak) { viewModel.setAutoSpeak(false) }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "开启后，背单词页换到新词会自动朗读整词；点击单词和音节块仍可随时发音。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Spacer(Modifier.size(6.dp))
                if (!engineLabel.isNullOrBlank() && ttsStatus != TtsStatus.INITIALIZING) {
                    Text(
                        text = "当前引擎：$engineLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticColors.muted
                    )
                }
                when (ttsStatus) {
                    TtsStatus.MISSING_VOICE -> {
                        Text(
                            text = "未找到支持英语的语音引擎。请先在系统「文字转语音」里启用自带英语的引擎" +
                                "（如 Google 语音服务 / Speech Recognition & Synthesis、讯飞语音等），" +
                                "或安装对应引擎的英语语音数据，再把英语设为首选语言。",
                            color = SemanticColors.wrong,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                awaitingTtsSettings.value = true
                                viewModel.openTtsSettings()
                            }) { Text("系统语音设置") }
                            TextButton(onClick = {
                                awaitingTtsSettings.value = true
                                viewModel.installVoiceData()
                            }) { Text("安装语音数据") }
                            TextButton(onClick = viewModel::refreshTts) { Text("重新检测") }
                        }
                    }
                    TtsStatus.FAILED -> {
                        Text(
                            text = "语音引擎初始化失败。请检查系统「文字转语音」里的首选引擎，或点下方按钮重新检测。",
                            color = SemanticColors.wrong,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                awaitingTtsSettings.value = true
                                viewModel.openTtsSettings()
                            }) { Text("系统语音设置") }
                            TextButton(onClick = viewModel::refreshTts) { Text("重新检测") }
                        }
                    }
                    TtsStatus.READY -> Text(
                        text = "使用系统 TTS，全程离线，不联网也不申请网络权限；已自动选择支持英语的引擎。",
                        color = SemanticColors.muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TtsStatus.INITIALIZING -> Text(
                        text = "正在检测可用的语音引擎…",
                        color = SemanticColors.muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "听写默认朗读中文释义，需要设备已安装中文语音包；缺失时题干文字仍会显示在屏幕上。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
            }

            SectionCard(title = "每日学习目标") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 40).forEach { value ->
                        AccentChip("$value 词", settings.dailyNewTarget == value) {
                            viewModel.setDailyTarget(value)
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "控制「只看待学」一次取多少词（到期复习优先，再补新词），同时作为首页今日任务的目标参考；不会删除已有进度。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
            }

            SectionCard(title = "数据") {
                Text(
                    text = "当前词书 ID：${settings.currentBookId ?: "未设置"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Spacer(Modifier.size(10.dp))
                TextButton(
                    onClick = { confirmReset = true },
                    enabled = settings.currentBookId != null
                ) {
                    Text("重置当前词书的学习进度", color = SemanticColors.wrong)
                }
            }

            SectionCard(title = "关于") {
                Text("词块 v0.8.2 · 纯离线 · 无账号 · 无网络权限")
                Text(
                    text = "拼读切分按「一元一辅切」规则实现，属于字母层面的辅助工具；" +
                        "多音节词的重音与弱读请以音标和整词发音为准。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "学习反馈参考主流背单词软件的三档回忆（认识 / 模糊 / 不认识）；" +
                        "连续 3 次点「认识」记为已掌握。学习统计只保存在本机。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "词表与例句整理自 english-starry-sky：自制例句与翻译 CC BY-NC 4.0；" +
                        "引用词光 Word Atlas 的例句 CC BY 4.0（Word Atlas contributors）。" +
                        "人教版教材内容版权归人民教育出版社，仅供非营利学习使用。",
                    style = MaterialTheme.typography.labelSmall,
                    color = SemanticColors.muted
                )
            }

            Spacer(Modifier.size(24.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("重置进度？") },
            text = { Text("会把当前词书的记忆状态、错词、难词标记全部清空，词条本身保留。") },
            confirmButton = {
                TextButton(onClick = {
                    settings.currentBookId?.let { viewModel.resetProgress(it) }
                    confirmReset = false
                }) { Text("重置", color = SemanticColors.wrong) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AccentChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
