package travel.rhyme.app.ui.theme

import androidx.compose.ui.graphics.Color

object RhymeColors {
    // Core Brand & Surfaces (extracted from Rhyme Assets.car & UI videos)
    val RhymeBlue = Color(0xFF00A3FF)
    val RhymeBlueDark = Color(0xFF0077CC)
    val RhymeBlueSoft = Color(0xFFE6F6FF)
    val RhymeSky = Color(0xFF64D0FF)
    val RhymeCyan = Color(0xFF37CAFF)

    val LaunchBackground = Color(0xFFFCF8F5)
    val BackgroundLight = Color(0xFFF7F8FA)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF2F4F7)
    val SurfaceElevated = Color(0xFFFAFAFC)
    val BorderSubtle = Color(0xFFE5E7EB)

    val InkPrimary = Color(0xFF1C1C1E)
    val InkSecondary = Color(0xFF6E6E73)
    val InkTertiary = Color(0xFF98989F)
    val DarkPill = Color(0xFF1C1C1E)

    // Category Colors (extracted directly from IconCategory*.svg)
    val CatAttractions = Color(0xFFFF4569)
    val CatAttractionsBg = Color(0xFFFFEBEF)

    val CatCafe = Color(0xFFD4A368)
    val CatCafeBg = Color(0xFFFDF5EB)

    val CatRestaurant = Color(0xFFFF9D00)
    val CatRestaurantBg = Color(0xFFFFF5E5)

    val CatHotel = Color(0xFF00BBA6)
    val CatHotelBg = Color(0xFFE6F9F7)
    val CatLodgingPurple = Color(0xFF7B61FF)
    val CatLodgingPurpleBg = Color(0xFFF2EEFF)

    val CatShopping = Color(0xFFF45DFF)
    val CatShoppingBg = Color(0xFFFEF0FF)

    val CatMuseum = Color(0xFF6E6E73)
    val CatMuseumBg = Color(0xFFF0F1F4)

    val CatParks = Color(0xFF34C759)
    val CatParksBg = Color(0xFFEAF9EE)

    val CatBar = Color(0xFFAF52DE)
    val CatBarBg = Color(0xFFF6ECFC)

    val CatEntertainment = Color(0xFF5856D6)
    val CatEntertainmentBg = Color(0xFFEEEEFD)

    val CatAirport = Color(0xFF007AFF)
    val CatAirportBg = Color(0xFFE8F2FF)

    // Day Route Colors (matching CreateTrip.mp4 & TripInvite.mp4 map pills)
    val DayColors = listOf(
        Color(0xFF0088FF), // Day 1 Blue
        Color(0xFFFF8A00), // Day 2 Orange
        Color(0xFFFF2D78), // Day 3 Pink/Magenta
        Color(0xFF00BBA6), // Day 4 Teal
        Color(0xFF8A5CF6), // Day 5 Violet
        Color(0xFF10B981), // Day 6 Emerald
        Color(0xFFF59E0B)  // Day 7 Amber
    )

    // Special UI Accents (Tips card, Warm Note card, Success/Danger)
    val TipsPinkBg = Color(0xFFFFEEF2)
    val TipsPinkAccent = Color(0xFFFF3B6B)
    val WarmNoteBg = Color(0xFFFFFBEB)
    val WarmNoteBorder = Color(0xFFFDE68A)
    val WarmNoteAccent = Color(0xFFD97706)

    val SuccessGreen = Color(0xFF30D158)
    val SuccessGreenBg = Color(0xFFEAFBF0)
    val DangerRed = Color(0xFFFF453A)
    val DangerRedBg = Color(0xFFFFECEB)

    // Travellers Summary Palette from Assets.car
    val SummaryIce = Color(0xFFD1EFFF)
    val SummaryLavender = Color(0xFFE9E0FF)
    val SummaryPeriwinkle = Color(0xFFBDDBFF)
}
