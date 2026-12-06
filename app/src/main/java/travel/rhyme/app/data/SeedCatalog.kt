package travel.rhyme.app.data

import travel.rhyme.app.model.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object SeedCatalog {

    /**
     * Clean, empty, user-owned state by default — NO forced fake profile, fake trips, or template clutter!
     */
    fun buildInitialState(): PersistedAppState {
        return PersistedAppState(
            spots = emptyList(),
            lists = emptyList(),
            folders = emptyList(),
            trips = emptyList(),
            reels = emptyList(),
            flights = emptyList(),
            importHistory = emptyList(),
            profile = UserProfile()
        )
    }

    /**
     * Optional starter inspiration ONLY loaded if the user explicitly taps "Add starter examples"
     * so new users who want a quick sandbox can explore immediately, while everyone else builds their own.
     */
    fun buildOptionalStarterPack(ownerName: String): Triple<List<Spot>, List<SpotList>, List<Trip>> {
        val initials = ownerName.trim().split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar() }.take(2).joinToString("").ifBlank { "ME" }
        val me = Collaborator("c_owner", ownerName.ifBlank { "You" }, initials, 0xFF00A3FF, "Creator")

        val listKyoto = SpotList(
            id = "list_kyoto_picks",
            name = "Kyoto Cafes & Temples",
            subtitle = "Morning matcha & lantern alleys",
            coverUrl = "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?w=700&q=80",
            collaborators = listOf(me)
        )

        val spots = listOf(
            Spot(
                id = "kyoto_fushimi",
                name = "Fushimi Inari Taisha",
                description = "Mountain shrine famed for thousands of vermilion torii gates winding through forested trails.",
                address = "68 Fukakusa Yabunouchicho, Fushimi Ward, Kyoto, Japan",
                city = "Kyoto",
                country = "Japan",
                countryCode = "JP",
                lat = 34.9671,
                lng = 135.7727,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.9,
                reviewCountText = "Verified",
                imageUrl = "https://images.unsplash.com/photo-1478436127897-769e1b3f0f36?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "Kyoto Morning Guide",
                defaultDurationMinutes = 120,
                listIds = listOf(listKyoto.id)
            ),
            Spot(
                id = "kyoto_weekenders",
                name = "Weekenders Coffee Tominokoji",
                description = "Tucked-away courtyard specialty roaster pouring crisp light-roast filter & espresso.",
                address = "560-8 Nakanocho, Nakagyo Ward, Kyoto, Japan",
                city = "Kyoto",
                country = "Japan",
                countryCode = "JP",
                lat = 35.0061,
                lng = 135.7647,
                category = SpotCategory.CAFE,
                rating = 4.8,
                reviewCountText = "Verified",
                imageUrl = "https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@kyotocoffee · Hidden Roasters",
                defaultDurationMinutes = 45,
                listIds = listOf(listKyoto.id)
            ),
            Spot(
                id = "kyoto_kiyomizu",
                name = "Kiyomizu-dera",
                description = "UNESCO wooden stage temple perched above Higashiyama with sweeping sunset views over Kyoto.",
                address = "1-294 Kiyomizu, Higashiyama Ward, Kyoto, Japan",
                city = "Kyoto",
                country = "Japan",
                countryCode = "JP",
                lat = 34.9949,
                lng = 135.7850,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.9,
                reviewCountText = "Verified",
                imageUrl = "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?w=700&q=80",
                sourceType = SourceType.INSTAGRAM,
                sourceTitle = "Higashiyama Walk",
                defaultDurationMinutes = 90,
                listIds = listOf(listKyoto.id)
            )
        )

        val start = LocalDate.now().plusDays(12)
        val end = start.plusDays(2)
        val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

        val sampleTrip = Trip(
            id = "trip_kyoto_starter",
            title = "Kyoto Escape",
            destination = "Kyoto",
            country = "Japan",
            countryCode = "JP",
            centerLat = 35.0116,
            centerLng = 135.7681,
            coverUrl = "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?w=800&q=80",
            dateRangeText = "${start.format(fmt)} - ${end.format(fmt)}",
            startDateIso = start.toString(),
            endDateIso = end.toString(),
            days = SmartLocationParser.buildOptimizedDays(spots, 2),
            checklist = listOf(
                TripChecklistItem("c1", "Suica / ICOCA transit card"),
                TripChecklistItem("c2", "Comfortable walking shoes for shrine steps")
            ),
            collaborators = listOf(me)
        )

        return Triple(spots, listOf(listKyoto), listOf(sampleTrip))
    }
}
