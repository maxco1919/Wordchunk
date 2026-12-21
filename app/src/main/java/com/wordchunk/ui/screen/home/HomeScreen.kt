package com.wordchunk.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.review.StatsCalculator
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.repo.BuiltInLibrarySeeder
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.StatPill
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HomeState(
    val loading: Boolean = true,
    val hasBooks: Boolean = false,
    val bookId: Long = 0L,
    val bookName: String = "",
    val total: Int = 0,
    val studied: Int = 0,
    val mastered: Int = 0,
    val due: Int = 0,
    val wrong: Int = 0,
    val starred: Int = 0,
    val dailyTarget: Int = 20,
    val todayNew: Int = 0,
    val todayReviewed: Int = 0,
    val streak: Int = 0
) {
    val progressRatio: Float
        get() = if (total <= 0) 0f else studied.toFloat() / total.toFloat()

    val todayRatio: Float
        get() = if (dailyTarget <= 0) 0f else todayNew.toFloat() / dailyTarget.toFloat()
}

class HomeViewModel(
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository,
    private val seeder: BuiltInLibrarySeeder,
    private val studyRepository: StudyRepository
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            seeder.seedIfEmpty()
            seeder.upgradeExamplesIfNeeded()
        }

        viewModelScope.launch {
            combine(
                bookRepository.observeBooks(),
                bookRepository.observeProgress(),
                settingsRepository.settings,
                studyRepository.observeDaily()
            ) { books, progress, settings, daily ->
                val current = books.firstOrNull { it.id == settings.currentBookId } ?: books.firstOrNull()
                val bookProgress = current?.let { progress[it.id] }
                val today = LocalDate.now()
                val todayStat = daily.firstOrNull { it.dayKey == today.toString() }
                val activeDays = daily.mapNotNull { StatsCalculator.parseDayKey(it.dayKey) }.toSet()
                HomeState(
                    loading = false,
                    hasBooks = books.isNotEmpty(),
                    bookId = current?.id ?: 0L,
                    bookName = current?.name.orEmpty(),
                    total = bookProgress?.total ?: 0,
                    studied = bookProgress?.studied ?: 0,
                    mastered = bookProgress?.mastered ?: 0,
                    due = bookProgress?.due ?: 0,
                    wrong = bookProgress?.wrong ?: 0,
                    starred = bookProgress?.starred ?: 0,
                    dailyTarget = settings.dailyNewTarget,
                    todayNew = todayStat?.newCount ?: 0,
                    todayReviewed = todayStat?.reviewedCount ?: 0,
                    streak = StatsCalculator.currentStreak(today, activeDays)
                )
            }.collect { _state.value = it }
        }
    }
}

@Composable
fun HomeScreen(
    onOpenLibrary: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudy: (Long) -> Unit,
    onOpenDictation: (Long) -> Unit,
    onOpenReview: (Long) -> Unit,
    onOpenStats: () -> Unit
) {
    val viewModel = rememberViewModel<HomeViewModel> {
        HomeViewModel(it.bookRepository, it.settingsRepository, it.builtInSeeder, it.studyRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dateLabel = remember {
        val today = LocalDate.now()
        val week = when (today.dayOfWeek.value) {
            1 -> "星期一"
            2 -> "星期二"
            3 -> "星期三"
            4 -> "星期四"
            5 -> "星期五"
            6 -> "星期六"
            else -> "星期日"
        }
        "${today.monthValue}月${today.dayOfMonth}日 · $week"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "词块",
            subtitle = dateLabel,
            trailing = { SettingsPill(onClick = onOpenSettings) }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when {
                state.loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }

                !state.hasBooks -> EmptyState(
                    title = "还没有词库",
                    message = "导入一个 CSV 或 TXT 词表就能开始。文件里只要包含「单词」和「释义」两列即可。",
                    actionLabel = "导入词库",
                    onAction = onOpenImport
                )

                else -> {
                    TodayHeroCard(state = state)

                    CurrentBookCard(state = state, onOpenLibrary = onOpenLibrary)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatPill("待复习", state.due.toString(), Modifier.weight(1f))
                        StatPill("错词", state.wrong.toString(), Modifier.weight(1f), SemanticColors.wrong)
                        StatPill("难词", state.starred.toString(), Modifier.weight(1f), SemanticColors.star)
                    }

                    StudyActionCard(onClick = { onOpenStudy(state.bookId) })

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryActionCard(
                            title = "听写测试",
                            subtitle = "听中文写英文",
                            icon = Icons.Filled.Edit,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenDictation(state.bookId) }
                        )
                        SecondaryActionCard(
                            title = "复习",
                            subtitle = "待复习 · 错词 · 难词",
                            icon = Icons.Filled.Refresh,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenReview(state.bookId) }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToolTile(Icons.AutoMirrored.Filled.List, "词库管理", onOpenLibrary, Modifier.weight(1f))
                        ToolTile(Icons.Filled.DateRange, "学习统计", onOpenStats, Modifier.weight(1f))
                        ToolTile(Icons.Filled.Add, "导入词库", onOpenImport, Modifier.weight(1f))
                    }

                    Text(
                        text = "纯离线运行 · 学习数据只保存在本机",
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticColors.muted.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    )
                }
            }

            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun SettingsPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = null,
            tint = SemanticColors.muted,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "设置",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TodayHeroCard(state: HomeState) {
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "今日任务",
                    style = MaterialTheme.typography.labelMedium,
                    color = onPrimary.copy(alpha = 0.78f)
                )
                Text(
                    text = "今日已学 ${state.todayReviewed} 次",
                    style = MaterialTheme.typography.labelSmall,
                    color = onPrimary.copy(alpha = 0.82f)
                )
            }
            Spacer(Modifier.size(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "新学 ${state.todayNew} / ${state.dailyTarget} 词",
                        style = MaterialTheme.typography.titleLarge,
                        color = onPrimary
                    )
                    Spacer(Modifier.size(8.dp))
                    Box(
                        modifier = Modifier
                            .background(onPrimary.copy(alpha = 0.16f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "连续打卡 ${state.streak} 天",
                            style = MaterialTheme.typography.labelSmall,
                            color = onPrimary
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                ProgressRing(
                    progress = state.todayRatio,
                    trackColor = onPrimary.copy(alpha = 0.22f),
                    progressColor = onPrimary
                ) {
                    Text(
                        text = "${(state.todayRatio.coerceIn(0f, 1f) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressRing(
    progress: Float,
    trackColor: Color,
    progressColor: Color,
    diameter: Dp = 68.dp,
    strokeWidth: Dp = 7.dp,
    content: @Composable () -> Unit
) {
    val fraction = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    Box(modifier = Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (fraction > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
private fun CurrentBookCard(state: HomeState, onOpenLibrary: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "当前词书",
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticColors.muted
                    )
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = state.bookName.ifBlank { "未选择词书" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onOpenLibrary,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("换一本", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.size(6.dp))
            ThinProgressBar(ratio = state.progressRatio)
            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "已学 ${state.studied} / ${state.total} 词",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.muted
                )
                Text(
                    text = "已掌握 ${state.mastered} 词",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.muted
                )
            }
        }
    }
}

@Composable
private fun StudyActionCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "背单词",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    text = "音节切分 · 例句 · 三档回忆",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun SecondaryActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(tint.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.size(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SemanticColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
