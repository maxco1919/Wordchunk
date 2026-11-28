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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.audio.TtsStatus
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
    var confirmReset by remember { mutableStateOf(false) }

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
                when (ttsStatus) {
                    TtsStatus.MISSING_VOICE -> Text(
                        text = "系统缺少英语语音包：请到「设置 → 无障碍 → 文字转语音」里安装英语数据。",
                        color = SemanticColors.wrong,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TtsStatus.FAILED -> Text(
                        text = "语音引擎初始化失败，朗读功能不可用。",
                        color = SemanticColors.wrong,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    else -> Text(
                        text = "使用系统 TTS，全程离线，不联网也不申请网络权限。",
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

            SectionCard(title = "每组新词上限") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 40).forEach { value ->
                        AccentChip("$value 词", settings.dailyNewTarget == value) {
                            viewModel.setDailyTarget(value)
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "只影响学习时一次取多少个新词，不会删除已有进度。",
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
                Text("词块 v0.6.0 · 纯离线 · 无账号 · 无网络权限")
                Text(
                    text = "拼读切分按「一元一辅切」规则实现，属于字母层面的辅助工具；" +
                        "多音节词的重音与弱读请以音标和整词发音为准。",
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
