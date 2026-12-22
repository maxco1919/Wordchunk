package com.wordchunk.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordchunk.core.phonics.SyllableChunk
import com.wordchunk.core.review.DictationJudge
import com.wordchunk.ui.theme.SemanticColors

/** 单词主展示区：单词 + 音标 + 发音 + 难词星标。 */
@Composable
fun WordHeadline(
    term: String,
    phonetic: String?,
    isStarred: Boolean,
    onSpeak: () -> Unit,
    onToggleStar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = term,
            style = MaterialTheme.typography.displayLarge,
            fontFamily = FontFamily.Serif,
            textAlign = TextAlign.Center
        )
        if (!phonetic.isNullOrBlank()) {
            Spacer(Modifier.size(6.dp))
            Text(
                text = phonetic,
                style = MaterialTheme.typography.bodyLarge,
                color = SemanticColors.muted
            )
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onSpeak) { Text("朗读") }
            TextButton(onClick = onToggleStar) {
                Text(
                    text = if (isStarred) "★ 已标为难词" else "☆ 标为难词",
                    color = if (isStarred) SemanticColors.star else SemanticColors.muted
                )
            }
        }
    }
}

/**
 * 学习卡片的单词主区：出现时直接按音节展示（re·mem·ber）。
 * 点音节会放慢朗读整词并高亮该音节（系统 TTS 对非单词音节会读成字母拼读，故不读音节本身）；
 * fallback 时退回整词，不宣称切分可靠。
 */
@Composable
fun SyllableHeadline(
    word: String,
    chunks: List<SyllableChunk>,
    fallback: Boolean,
    phonetic: String?,
    isStarred: Boolean,
    onSpeak: () -> Unit,
    onSpeakSlow: () -> Unit,
    onChunkSpeak: (SyllableChunk) -> Unit,
    onToggleStar: () -> Unit,
    compact: Boolean = false,
    highlightedChunkIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    // 按词长自适应字号：短词放大填满卡片，长词自动收一点避免音节块横向溢出。
    val wordSize = when {
        !compact -> 46.sp
        fallback -> when {
            word.length > 20 -> 26.sp
            word.length > 12 -> 30.sp
            else -> 36.sp
        }
        word.length >= 13 -> 28.sp
        word.length >= 11 -> 32.sp
        else -> 38.sp
    }
    val wordStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = wordSize,
        lineHeight = (wordSize.value * 1.2f).sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp
    )
    val separatorStyle = wordStyle.copy(
        fontSize = (wordSize.value * 0.62f).sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
    val actionStyle = if (compact) {
        MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp)
    } else {
        MaterialTheme.typography.labelLarge
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (fallback || chunks.isEmpty()) {
            Text(
                text = word,
                style = wordStyle,
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                chunks.forEachIndexed { index, chunk ->
                    if (index > 0) {
                        Text(
                            text = "·",
                            style = separatorStyle,
                            color = SemanticColors.muted,
                            modifier = Modifier.padding(horizontal = 1.dp)
                        )
                    }
                    val highlighted = highlightedChunkIndex == index
                    Text(
                        text = chunk.text,
                        style = wordStyle,
                        fontFamily = FontFamily.Serif,
                        color = if (highlighted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .background(
                                if (highlighted) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onChunkSpeak(chunk) }
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (!phonetic.isNullOrBlank()) {
            Spacer(Modifier.size(if (compact) 4.dp else 6.dp))
            Text(
                text = phonetic,
                style = if (compact) {
                    MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = SemanticColors.muted
            )
        }
        Spacer(Modifier.size(if (compact) 2.dp else 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(
                onClick = onSpeak,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) { Text("朗读", style = actionStyle) }
            TextButton(
                onClick = onSpeakSlow,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) { Text("慢速", style = actionStyle) }
            TextButton(
                onClick = onToggleStar,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (isStarred) "★ 难词" else "☆ 难词",
                    style = actionStyle,
                    color = if (isStarred) SemanticColors.star else SemanticColors.muted
                )
            }
        }
        if (fallback) {
            Spacer(Modifier.size(2.dp))
            Text(
                text = "含特殊拼读，先按整词记",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = SemanticColors.muted
            )
        }
    }
}

/** 教学态：把切好的音节块横向铺开，点哪块读哪块。 */
@Composable
fun SyllableChipRow(
    chunks: List<SyllableChunk>,
    onChunkClick: (SyllableChunk) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        chunks.forEachIndexed { index, chunk ->
            if (index > 0) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.titleLarge,
                    color = SemanticColors.muted,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp))
                    .clickable { onChunkClick(chunk) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = chunk.text,
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Serif,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/**
 * 练习态：字母之间可点击的切口。
 *
 * [found] 是已点对的切点，[wrongGap] 是刚点错的位置（用于闪红）。
 * 用横向滚动兜住长单词，避免换行后切口与字母错位。
 */
@Composable
fun CutGapWord(
    word: String,
    found: Set<Int>,
    wrongGap: Int?,
    onGapClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.width(12.dp))
        for (i in word.indices) {
            Text(
                text = word[i].toString(),
                fontSize = 34.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (i < word.lastIndex) {
                val gapIndex = i + 1
                val isFound = gapIndex in found
                val isWrong = wrongGap == gapIndex
                val barColor by animateColorAsState(
                    targetValue = when {
                        isFound -> SemanticColors.correct
                        isWrong -> SemanticColors.wrong
                        else -> Color.Transparent
                    },
                    label = "cut-bar"
                )
                Box(
                    modifier = Modifier
                        .size(width = 18.dp, height = 44.dp)
                        .clickable { onGapClick(gapIndex) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 3.dp, height = if (isFound || isWrong) 34.dp else 0.dp)
                            .background(barColor, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
    }
}

/** 听写错词反馈：正确拼写逐位染色，标出与用户输入不一致的位置。 */
@Composable
fun DiffText(input: String, answer: String, modifier: Modifier = Modifier) {
    val flags = DictationJudge.charFlags(input, answer)
    val text = buildAnnotatedString {
        answer.forEachIndexed { index, c ->
            val ok = index < flags.size && flags[index]
            withStyle(
                SpanStyle(
                    color = if (ok) SemanticColors.correct else SemanticColors.wrong,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append(c)
            }
        }
    }
    Text(
        text = text,
        modifier = modifier,
        fontSize = 26.sp,
        fontFamily = FontFamily.Serif
    )
}
