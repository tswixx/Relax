package travel.rhyme.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import travel.rhyme.app.model.RelaxThemePreset

val RhymeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RhymeTheme(
    preset: RelaxThemePreset = RhymeColors.activePreset,
    content: @Composable () -> Unit
) {
    SideEffect {
        RhymeColors.applyPreset(preset)
    }
    RhymeColors.applyPreset(preset)

    val scheme = if (preset.isDark) {
        darkColorScheme(
            primary = RhymeColors.RhymeBlue,
            onPrimary = Color(0xFF081018),
            primaryContainer = RhymeColors.RhymeBlueSoft,
            onPrimaryContainer = RhymeColors.InkPrimary,
            secondary = RhymeColors.RhymeSky,
            onSecondary = Color(0xFF081018),
            secondaryContainer = RhymeColors.SurfaceMuted,
            onSecondaryContainer = RhymeColors.InkPrimary,
            tertiary = RhymeColors.CatAttractions,
            background = RhymeColors.BackgroundLight,
            onBackground = RhymeColors.InkPrimary,
            surface = RhymeColors.SurfaceWhite,
            onSurface = RhymeColors.InkPrimary,
            surfaceVariant = RhymeColors.SurfaceMuted,
            onSurfaceVariant = RhymeColors.InkSecondary,
            outline = RhymeColors.BorderSubtle,
            error = RhymeColors.DangerRed
        )
    } else {
        lightColorScheme(
            primary = RhymeColors.RhymeBlue,
            onPrimary = Color.White,
            primaryContainer = RhymeColors.RhymeBlueSoft,
            onPrimaryContainer = RhymeColors.InkPrimary,
            secondary = RhymeColors.InkPrimary,
            onSecondary = Color.White,
            secondaryContainer = RhymeColors.SurfaceMuted,
            onSecondaryContainer = RhymeColors.InkPrimary,
            tertiary = RhymeColors.CatAttractions,
            background = RhymeColors.BackgroundLight,
            onBackground = RhymeColors.InkPrimary,
            surface = RhymeColors.SurfaceWhite,
            onSurface = RhymeColors.InkPrimary,
            surfaceVariant = RhymeColors.SurfaceMuted,
            onSurfaceVariant = RhymeColors.InkSecondary,
            outline = RhymeColors.BorderSubtle,
            error = RhymeColors.DangerRed
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = RhymeTypography,
        shapes = RhymeShapes,
        content = content
    )
}
