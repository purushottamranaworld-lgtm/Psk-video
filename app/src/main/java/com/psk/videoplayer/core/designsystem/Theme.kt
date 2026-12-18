package com.psk.videoplayer.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.psk.videoplayer.core.datastore.ThemeMode

private val PskTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun PskTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED,
    dynamicColor: Boolean = false,
    accentColorHex: Long = 0xFF00E5FF,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val accent = Color(accentColorHex)

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themeMode == ThemeMode.AMOLED -> darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF00141A),
            secondary = Color(0xFF64B5F6),
            background = Color(0xFF000000),
            surface = Color(0xFF07090D),
            surfaceVariant = Color(0xFF131722),
            onBackground = Color(0xFFF3F6FA),
            onSurface = Color(0xFFF3F6FA),
            onSurfaceVariant = Color(0xFF9AA4B2),
            outline = Color(0xFF232A38)
        )
        useDark -> darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF00141A),
            secondary = Color(0xFF64B5F6),
            background = Color(0xFF0B0D12),
            surface = Color(0xFF12161F),
            surfaceVariant = Color(0xFF1C2230),
            onBackground = Color(0xFFF3F6FA),
            onSurface = Color(0xFFF3F6FA),
            onSurfaceVariant = Color(0xFF9AA4B2),
            outline = Color(0xFF2A3244)
        )
        else -> lightColorScheme(
            primary = accent.copy(alpha = 1f),
            onPrimary = Color.White,
            secondary = Color(0xFF0077B6),
            background = Color(0xFFF6F8FB),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE9EEF5),
            onBackground = Color(0xFF10151F),
            onSurface = Color(0xFF10151F),
            onSurfaceVariant = Color(0xFF526071),
            outline = Color(0xFFD2DAE6)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PskTypography,
        content = content
    )
}
