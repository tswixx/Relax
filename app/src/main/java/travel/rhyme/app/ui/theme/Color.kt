package travel.rhyme.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import travel.rhyme.app.model.RelaxThemePreset

object RhymeColors {
    var activePreset by mutableStateOf(RelaxThemePreset.RELAX_SKY)
        private set

    fun applyPreset(preset: RelaxThemePreset) {
        if (activePreset != preset) {
            activePreset = preset
        }
    }

    val isDark: Boolean
        get() = activePreset.isDark

    val RhymeBlue: Color
        get() = when (activePreset) {
            RelaxThemePreset.RELAX_SKY -> Color(0xFF00A3FF)
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF38BDF8)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFE05A47)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFF2A855E)
            RelaxThemePreset.SANTORINI_COBALT -> Color(0xFF2563EB)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFFFB7185)
            RelaxThemePreset.NORDIC_SLATE -> Color(0xFF334155)
        }

    val RhymeBlueDark: Color
        get() = when (activePreset) {
            RelaxThemePreset.RELAX_SKY -> Color(0xFF0077CC)
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF7DD3FC)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFB83D2B)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFF1E6345)
            RelaxThemePreset.SANTORINI_COBALT -> Color(0xFF1D4ED8)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFFFDA4AF)
            RelaxThemePreset.NORDIC_SLATE -> Color(0xFF1E293B)
        }

    val RhymeBlueSoft: Color
        get() = when (activePreset) {
            RelaxThemePreset.RELAX_SKY -> Color(0xFFE6F6FF)
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF162C42)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFFFEDE8)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFFE3F3EC)
            RelaxThemePreset.SANTORINI_COBALT -> Color(0xFFE8EFFF)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF331D2C)
            RelaxThemePreset.NORDIC_SLATE -> Color(0xFFE2E8F0)
        }

    val RhymeSky: Color
        get() = when (activePreset) {
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFFF8B73)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFF52B788)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFFFDA4AF)
            else -> Color(0xFF64D0FF)
        }

    val RhymeCyan = Color(0xFF37CAFF)

    val LaunchBackground: Color
        get() = when (activePreset) {
            RelaxThemePreset.RELAX_SKY -> Color(0xFFFCF8F5)
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF0B0F17)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFFCF6F0)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFFF3F8F5)
            RelaxThemePreset.SANTORINI_COBALT -> Color(0xFFF5F8FF)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF13111C)
            RelaxThemePreset.NORDIC_SLATE -> Color(0xFFF8FAFC)
        }

    val BackgroundLight: Color
        get() = when (activePreset) {
            RelaxThemePreset.RELAX_SKY -> Color(0xFFF7F8FA)
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF0B0F17)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFFCF7F2)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFFF3F8F5)
            RelaxThemePreset.SANTORINI_COBALT -> Color(0xFFF4F7FF)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF13111C)
            RelaxThemePreset.NORDIC_SLATE -> Color(0xFFF8FAFC)
        }

    val SurfaceWhite: Color
        get() = when (activePreset) {
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF151C28)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF1E1B2E)
            else -> Color(0xFFFFFFFF)
        }

    val SurfaceMuted: Color
        get() = when (activePreset) {
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF1E293B)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF2A2540)
            RelaxThemePreset.AMALFI_SUN -> Color(0xFFF5ECE4)
            RelaxThemePreset.KYOTO_MATCHA -> Color(0xFFE8F0EB)
            else -> Color(0xFFF2F4F7)
        }

    val SurfaceElevated: Color
        get() = when (activePreset) {
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF1A2332)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF242038)
            else -> Color(0xFFFAFAFC)
        }

    val BorderSubtle: Color
        get() = when (activePreset) {
            RelaxThemePreset.MIDNIGHT_OLED -> Color(0xFF283548)
            RelaxThemePreset.TOKYO_TWILIGHT -> Color(0xFF352F4F)
            else -> Color(0xFFE5E7EB)
        }

    val InkPrimary: Color
        get() = if (isDark) Color(0xFFF8FAFC) else Color(0xFF1C1C1E)

    val InkSecondary: Color
        get() = if (isDark) Color(0xFF94A3B8) else Color(0xFF6E6E73)

    val InkTertiary: Color
        get() = if (isDark) Color(0xFF64748B) else Color(0xFF98989F)

    val DarkPill: Color
        get() = if (isDark) RhymeBlue else Color(0xFF1C1C1E)

    val DarkPillContent: Color
        get() = if (activePreset == RelaxThemePreset.MIDNIGHT_OLED) Color(0xFF081018) else Color.White

    // Category Colors
    val CatAttractions = Color(0xFFFF4569)
    val CatAttractionsBg: Color get() = if (isDark) Color(0xFF3B1824) else Color(0xFFFFEBEF)

    val CatCafe = Color(0xFFD4A368)
    val CatCafeBg: Color get() = if (isDark) Color(0xFF33281B) else Color(0xFFFDF5EB)

    val CatRestaurant = Color(0xFFFF9D00)
    val CatRestaurantBg: Color get() = if (isDark) Color(0xFF38270D) else Color(0xFFFFF5E5)

    val CatHotel = Color(0xFF00BBA6)
    val CatHotelBg: Color get() = if (isDark) Color(0xFF0F332F) else Color(0xFFE6F9F7)
    val CatLodgingPurple = Color(0xFF7B61FF)
    val CatLodgingPurpleBg: Color get() = if (isDark) Color(0xFF261E47) else Color(0xFFF2EEFF)

    val CatShopping = Color(0xFFF45DFF)
    val CatShoppingBg: Color get() = if (isDark) Color(0xFF38193D) else Color(0xFFFEF0FF)

    val CatMuseum: Color get() = if (isDark) Color(0xFFCBD5E1) else Color(0xFF6E6E73)
    val CatMuseumBg: Color get() = if (isDark) Color(0xFF262E3D) else Color(0xFFF0F1F4)

    val CatParks = Color(0xFF34C759)
    val CatParksBg: Color get() = if (isDark) Color(0xFF14331D) else Color(0xFFEAF9EE)

    val CatBar = Color(0xFFAF52DE)
    val CatBarBg: Color get() = if (isDark) Color(0xFF311B3D) else Color(0xFFF6ECFC)

    val CatEntertainment = Color(0xFF5856D6)
    val CatEntertainmentBg: Color get() = if (isDark) Color(0xFF1E1E45) else Color(0xFFEEEEFD)

    val CatAirport = Color(0xFF007AFF)
    val CatAirportBg: Color get() = if (isDark) Color(0xFF122847) else Color(0xFFE8F2FF)

    val DayColors = listOf(
        Color(0xFF0088FF),
        Color(0xFFFF8A00),
        Color(0xFFFF2D78),
        Color(0xFF00BBA6),
        Color(0xFF8A5CF6),
        Color(0xFF10B981),
        Color(0xFFF59E0B)
    )

    val TipsPinkBg: Color get() = if (isDark) Color(0xFF381826) else Color(0xFFFFEEF2)
    val TipsPinkAccent: Color get() = if (isDark) Color(0xFFFF7A9A) else Color(0xFFFF3B6B)
    val WarmNoteBg: Color get() = if (isDark) Color(0xFF2E2614) else Color(0xFFFFFBEB)
    val WarmNoteBorder: Color get() = if (isDark) Color(0xFF57441A) else Color(0xFFFDE68A)
    val WarmNoteAccent: Color get() = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    val SuccessGreen = Color(0xFF30D158)
    val SuccessGreenBg: Color get() = if (isDark) Color(0xFF13361F) else Color(0xFFEAFBF0)
    val DangerRed = Color(0xFFFF453A)
    val DangerRedBg: Color get() = if (isDark) Color(0xFF3B1717) else Color(0xFFFFECEB)
}
