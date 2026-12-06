package travel.rhyme.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RhymeLightColorScheme = lightColorScheme(
    primary = RhymeColors.RhymeBlue,
    onPrimary = RhymeColors.SurfaceWhite,
    primaryContainer = RhymeColors.RhymeBlueSoft,
    onPrimaryContainer = RhymeColors.InkPrimary,
    secondary = RhymeColors.InkPrimary,
    onSecondary = RhymeColors.SurfaceWhite,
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

val RhymeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RhymeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RhymeLightColorScheme,
        typography = RhymeTypography,
        shapes = RhymeShapes,
        content = content
    )
}
