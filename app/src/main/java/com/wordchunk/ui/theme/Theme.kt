package com.wordchunk.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 护眼浅豆绿：降低白底亮度与蓝光刺激，卡片比背景更亮以保证层次。
private val Ink = Color(0xFF1D2A20)
private val Paper = Color(0xFFF0F5E8)
private val CardSurface = Color(0xFFFCFDF9)
private val Primary = Color(0xFF3A664E)
private val PrimaryContainer = Color(0xFFD9E9D3)
private val Secondary = Color(0xFF3B6D62)
private val SecondaryContainer = Color(0xFFD4EBE4)
private val Correct = Color(0xFF2F7A4D)
private val Wrong = Color(0xFFB23B3B)
private val Star = Color(0xFFC58A12)
private val Outline = Color(0xFF75857A)

private val LightScheme = lightColorScheme(
    primary = Primary,
    onPrimary = Color.White,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = Color(0xFF12261A),
    secondary = Secondary,
    onSecondary = Color.White,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = Color(0xFF0F2A25),
    background = Paper,
    onBackground = Ink,
    surface = CardSurface,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6EDDC),
    onSurfaceVariant = Color(0xFF44564A),
    outline = Outline,
    outlineVariant = Color(0xFFC6D3C1),
    error = Wrong,
    onError = Color.White
)

/** 语义色：答对/答错/难词，界面统一从这里取，避免各处写死颜色值。 */
object SemanticColors {
    val correct: Color = Correct
    val wrong: Color = Wrong
    val star: Color = Star
    val muted: Color = Color(0xFF5E705F)
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 46.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
)

@Composable
fun WordChunkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
