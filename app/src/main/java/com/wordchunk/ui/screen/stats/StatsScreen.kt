package com.wordchunk.ui.screen.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.review.DayBar
import com.wordchunk.core.review.StatsCalculator
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.StatPill
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class StatsState(
    val loading: Boolean = true,
    val bookName: String = "",
    val total: Int = 0,
    val studied: Int = 0,
    val mastered: Int = 0,
    val streak: Int = 0,
    val totalSessions: Int = 0,
    val todayCount: Int = 0,
    val accuracy: Float? = null,
    val correctTotal: Int = 0,
    val wrongTotal: Int = 0,
    val fuzzyTotal: Int = 0,
    val bars: List<DayBar> = emptyList()
)

class StatsViewModel(
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository,
    private val studyRepository: StudyRepository
) : ViewModel() {

    private val _state = MutableStateFlow(StatsState())
    val state: StateFlow<StatsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                bookRepository.observeBooks(),
                bookRepository.observeProgress(),
                settingsRepository.settings,
                studyRepository.observeDaily()
            ) { books, progress, settings, daily ->
                val book = books.firstOrNull { it.id == settings.currentBookId } ?: books.firstOrNull()
                val p = book?.let { progress[it.id] }
                val today = LocalDate.now()
                val counts = daily.mapNotNull { row ->
                    StatsCalculator.parseDayKey(row.dayKey)?.let { it to row.reviewedCount }
                }.toMap()
                val correct = daily.sumOf { it.correctCount }
                val wrong = daily.sumOf { it.wrongCount }
                StatsState(
                    loading = false,
                    bookName = book?.name.orEmpty(),
                    total = p?.total ?: 0,
                    studied = p?.studied ?: 0,
                    mastered = p?.mastered ?: 0,
                    streak = StatsCalculator.currentStreak(today, counts.keys),
                    totalSessions = daily.sumOf { it.reviewedCount },
                    todayCount = daily.firstOrNull { it.dayKey == today.toString() }?.reviewedCount ?: 0,
                    accuracy = StatsCalculator.accuracy(correct, wrong),
                    correctTotal = correct,
                    wrongTotal = wrong,
                    fuzzyTotal = daily.sumOf { it.fuzzyCount },
                    bars = StatsCalculator.dayBars(today, counts)
                )
            }.collect { _state.value = it }
        }
    }
}

@Composable
fun StatsScreen(onBack: () -> Unit) {
    val viewModel = rememberViewModel<StatsViewModel> {
        StatsViewModel(it.bookRepository, it.settingsRepository, it.studyRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(title = "学习统计", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.loading) {
                Text("加载中…", color = SemanticColors.muted)
            } else {
                SectionCard(title = "学习概览") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatPill("连续打卡", "${state.streak} 天", Modifier.weight(1f))
                        StatPill("累计学习", "${state.totalSessions} 次", Modifier.weight(1f))
                        StatPill(
                            label = "正确率",
                            value = state.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = "今天已学 ${state.todayCount} 次 · 认识 ${state.correctTotal} · " +
                            "模糊 ${state.fuzzyTotal} · 不认识 ${state.wrongTotal}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted
                    )
                }

                SectionCard(title = "近 7 天学习") {
                    WeekBarChart(bars = state.bars)
                }

                SectionCard(title = "当前词书掌握度") {
                    Text(
                        text = state.bookName.ifEmpty { "未选择词书" },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.size(8.dp))
                    ThinProgressBar(
                        ratio = if (state.total <= 0) 0f else state.mastered.toFloat() / state.total
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = "已掌握 ${state.mastered} / ${state.total} 词",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted
                    )
                    Spacer(Modifier.size(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatPill(
                            label = "未学",
                            value = (state.total - state.studied).coerceAtLeast(0).toString(),
                            modifier = Modifier.weight(1f),
                            tint = SemanticColors.muted
                        )
                        StatPill(
                            label = "学习中",
                            value = (state.studied - state.mastered).coerceAtLeast(0).toString(),
                            modifier = Modifier.weight(1f),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        StatPill(
                            label = "已掌握",
                            value = state.mastered.toString(),
                            modifier = Modifier.weight(1f),
                            tint = SemanticColors.correct
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = "连续 3 次点「认识」记为已掌握；点「模糊」或「不认识」会缩短间隔，重新安排复习。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted
                    )
                }

                Text(
                    text = "统计按本机日期累计，数据只保存在这台设备上；今天还没开始学习不会中断连续打卡。",
                    style = MaterialTheme.typography.labelSmall,
                    color = SemanticColors.muted
                )
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun WeekBarChart(bars: List<DayBar>) {
    val maxCount = (bars.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        bars.forEach { bar ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = bar.count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bar.isToday) MaterialTheme.colorScheme.primary else SemanticColors.muted
                )
                Spacer(Modifier.size(4.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val fraction = if (bar.count <= 0) {
                        0.03f
                    } else {
                        (bar.count.toFloat() / maxCount).coerceIn(0.08f, 1f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .fillMaxHeight(fraction)
                            .background(
                                color = if (bar.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(6.dp)
                            )
                    )
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = bar.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bar.isToday) MaterialTheme.colorScheme.primary else SemanticColors.muted
                )
            }
        }
    }
}
