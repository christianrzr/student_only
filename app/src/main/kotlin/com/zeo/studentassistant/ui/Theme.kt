package com.zeo.studentassistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeo.studentassistant.R

val Allo = FontFamily(
    Font(R.font.allo_regular, FontWeight.Normal),
    Font(R.font.allo_medium, FontWeight.Medium),
    Font(R.font.allo_semibold, FontWeight.SemiBold),
    Font(R.font.allo_bold, FontWeight.Bold),
)

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) =
    TextStyle(fontFamily = Allo, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp)

private val MinawType = Typography(
    displayLarge = type(56, 64), displayMedium = type(44, 52), displaySmall = type(36, 44),
    headlineLarge = type(32, 40, FontWeight.SemiBold), headlineMedium = type(28, 36, FontWeight.SemiBold),
    headlineSmall = type(24, 32, FontWeight.SemiBold),
    titleLarge = type(22, 30, FontWeight.SemiBold), titleMedium = type(17, 24, FontWeight.SemiBold),
    titleSmall = type(15, 22, FontWeight.SemiBold),
    bodyLarge = type(16, 24), bodyMedium = type(14, 21), bodySmall = type(13, 19),
    labelLarge = type(14, 20, FontWeight.Medium), labelMedium = type(12, 18, FontWeight.Medium),
    labelSmall = type(11, 16, FontWeight.Medium, 0.1f),
)

val accentNames = listOf("Sage", "Slate Blue", "Warm Amber", "Soft Plum", "Monochrome")

private data class Accent(val light: Long, val lightContainer: Long, val lightInk: Long,
                          val dark: Long, val darkContainer: Long, val darkInk: Long)

private val accents = mapOf(
    "Sage" to Accent(0xFF356455, 0xFFD6E9DF, 0xFF17392D, 0xFF9ACDB6, 0xFF26483B, 0xFFD6E9DF),
    "Slate Blue" to Accent(0xFF415D89, 0xFFD9E5FF, 0xFF142D51, 0xFFAAC8FF, 0xFF2A4368, 0xFFD9E5FF),
    "Warm Amber" to Accent(0xFF805519, 0xFFFCE2B8, 0xFF422B08, 0xFFEEC180, 0xFF573C17, 0xFFFCE2B8),
    "Soft Plum" to Accent(0xFF755276, 0xFFF3DDF2, 0xFF3F2442, 0xFFE2B9E1, 0xFF503553, 0xFFF3DDF2),
    "Monochrome" to Accent(0xFF515B60, 0xFFE0E5E8, 0xFF252D31, 0xFFC3CDD2, 0xFF394247, 0xFFE0E5E8),
)

@Composable
fun AppTheme(mode: String = "System", palette: String = "Sage", content: @Composable () -> Unit) {
    val dark = when (mode) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    val a = accents[palette] ?: accents.getValue("Sage")
    val scheme = if (dark) darkColorScheme(
        primary = Color(a.dark), onPrimary = Color(0xFF18251F),
        primaryContainer = Color(a.darkContainer), onPrimaryContainer = Color(a.darkInk),
        background = Color(0xFF181A19), surface = Color(0xFF181A19),
        surfaceVariant = Color(0xFF303331), onSurface = Color(0xFFE5E7E3),
        onSurfaceVariant = Color(0xFFB8BDB7), surfaceContainer = Color(0xFF222523),
        surfaceContainerLow = Color(0xFF1E201F), surfaceContainerHigh = Color(0xFF292C2A),
        outline = Color(0xFF858B85), outlineVariant = Color(0xFF383D39),
    ) else lightColorScheme(
        primary = Color(a.light), onPrimary = Color(0xFFFAFFFB),
        primaryContainer = Color(a.lightContainer), onPrimaryContainer = Color(a.lightInk),
        background = Color(0xFFF8F7F3), surface = Color(0xFFF8F7F3),
        surfaceVariant = Color(0xFFE9E8E2), onSurface = Color(0xFF222621),
        onSurfaceVariant = Color(0xFF515850), surfaceContainer = Color(0xFFF0EFE9),
        surfaceContainerLow = Color(0xFFF4F3ED), surfaceContainerHigh = Color(0xFFEAE9E3),
        outline = Color(0xFF747B72), outlineVariant = Color(0xFFDADBD3),
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = MinawType,
        shapes = Shapes(extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)),
        content = content,
    )
}
