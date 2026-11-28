package com.wordchunk.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 护眼浅豆绿：降低白底亮度与蓝光刺激，文字/卡片仍保持足够对比度
private val Ink = Color(0xFF1F2A22)
private val Paper = Color(0xFFEFF4E7)
private val CardSurface = Color(0xFFF7FAF3)
private val Primary = Color(0xFF3F6B52)
private val PrimaryContainer = Color(0xFFD8E8D2)
private val Secondary = Color(0xFF3D6B61)
private val SecondaryContainer = Color(0xFFD3EAE3)
private val Correct = Color(0xFF2F7A4D)
private val Wrong = Color(0xFFB23B3B)
private val Outline = Color(0xFF718273)

private val LightScheme = lightColorScheme(
    primary = Primary,
    onPrimary = Color.White,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = Color(0xFF00174B),
    secondary = Secondary,
    onSecondary = Color.White,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = Color(0xFF002020),
    background = Paper,
    onBackground = Ink,
    surface = CardSurface,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE2EAD9),
    onSurfaceVariant = Color(0xFF44564A),
    outline = Outline,
    error = Wrong,
    onError = Color.White
)

/** 语义色：答对/答错/难词，界面统一从这里取，避免各处写死颜色值。 */
object SemanticColors {
    val correct: Color = Correct
    val wrong: Color = Wrong
    val star: Color = Color(0xFFC98A00)
    val muted: Color = Color(0xFF5E705F)
}

private val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 46.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
)

@Composable
fun WordChunkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        typography = AppTypography,
        content = content
    )
}
