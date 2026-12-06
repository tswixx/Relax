package travel.rhyme.app.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import travel.rhyme.app.R
import travel.rhyme.app.ui.theme.RhymeColors

@Serializable
enum class SpotCategory(
    val label: String,
    val pluralLabel: String,
    @DrawableRes val iconRes: Int
) {
    ATTRACTIONS("Attractions", "Attractions", R.drawable.ic_cat_attractions),
    CAFE("Cafe", "Cafes", R.drawable.ic_cat_cafe),
    RESTAURANT("Restaurant", "Restaurants", R.drawable.ic_cat_restaurant),
    HOTEL("Hotel", "Hotels", R.drawable.ic_cat_hotel),
    SHOPPING("Shopping", "Shopping", R.drawable.ic_cat_shopping),
    MUSEUM("Museum", "Museums", R.drawable.ic_cat_museum),
    PARKS("Park", "Parks", R.drawable.ic_cat_parks),
    BAR("Bar", "Bars", R.drawable.ic_cat_bar),
    ENTERTAINMENT("Entertainment", "Entertainment", R.drawable.ic_cat_entertainment),
    AIRPORT("Airport", "Airports", R.drawable.ic_cat_airport),
    OTHER("Other", "Other", R.drawable.ic_cat_other);

    fun accentColor(): Color = when (this) {
        ATTRACTIONS -> RhymeColors.CatAttractions
        CAFE -> RhymeColors.CatCafe
        RESTAURANT -> RhymeColors.CatRestaurant
        HOTEL -> RhymeColors.CatHotel
        SHOPPING -> RhymeColors.CatShopping
        MUSEUM -> RhymeColors.CatMuseum
        PARKS -> RhymeColors.CatParks
        BAR -> RhymeColors.CatBar
        ENTERTAINMENT -> RhymeColors.CatEntertainment
        AIRPORT -> RhymeColors.CatAirport
        OTHER -> RhymeColors.RhymeBlue
    }

    fun badgeBgColor(): Color = when (this) {
        ATTRACTIONS -> RhymeColors.CatAttractionsBg
        CAFE -> RhymeColors.CatCafeBg
        RESTAURANT -> RhymeColors.CatRestaurantBg
        HOTEL -> RhymeColors.CatHotelBg
        SHOPPING -> RhymeColors.CatShoppingBg
        MUSEUM -> RhymeColors.CatMuseumBg
        PARKS -> RhymeColors.CatParksBg
        BAR -> RhymeColors.CatBarBg
        ENTERTAINMENT -> RhymeColors.CatEntertainmentBg
        AIRPORT -> RhymeColors.CatAirportBg
        OTHER -> RhymeColors.RhymeBlueSoft
    }
}

@Serializable
enum class SourceType(val displayName: String) {
    TIKTOK("TikTok"),
    INSTAGRAM("Instagram"),
    GOOGLE_MAPS("Google Maps List"),
    NOTES("Notes"),
    SCREENSHOT("Screenshots"),
    EXPLORE("Explore"),
    WEB("Web Link"),
    MANUAL("Added by You")
}

@Serializable
data class Spot(
    val id: String,
    val name: String,
    val description: String,
    val address: String,
    val city: String,
    val country: String,
    val countryCode: String,
    val flag: String,
    val lat: Double,
    val lng: Double,
    val category: SpotCategory,
    val rating: Double = 4.7,
    val reviewCountText: String = "1.8k",
    val imageUrl: String = "",
    val sourceType: SourceType = SourceType.EXPLORE,
    val sourceTitle: String = "",
    val sourceUrl: String = "",
    val defaultDurationMinutes: Int = 90,
    val personalNote: String = "",
    val hoursText: String = "Open daily · 9:00 AM – 8:00 PM",
    val listIds: List<String> = emptyList(),
    val isUnsorted: Boolean = false,
    val createdAt: Long = 1733480000000L
)

@Serializable
data class Collaborator(
    val id: String,
    val name: String,
    val initials: String,
    val avatarColorHex: Long,
    val role: String = "Editor"
)

@Serializable
data class SpotList(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val coverUrl: String = "",
    val folderId: String? = null,
    val collaborators: List<Collaborator> = emptyList(),
    val shareCode: String = "",
    val createdAt: Long = 1733480000000L
)

@Serializable
data class SpotFolder(
    val id: String,
    val name: String,
    val isExpanded: Boolean = true
)

@Serializable
enum class TransportMode(val label: String) {
    WALKING("Walking"),
    TRANSIT("Transit"),
    DRIVING("Driving")
}

@Serializable
enum class LodgingType(val label: String) {
    HOTEL("Hotel"),
    AIRBNB("Airbnb / Rental"),
    FRIENDS("Staying with Friends"),
    NONE("Skip for now")
}

@Serializable
data class TripLodging(
    val id: String,
    val name: String,
    val type: LodgingType,
    val city: String,
    val rating: Double = 4.8,
    val reviewCount: Int = 812,
    val imageUrl: String = "",
    val lat: Double = 41.9009,
    val lng: Double = 12.4942,
    val checkInDay: Int = 1,
    val checkOutDay: Int = 3,
    val checkInTime: String = "3:00 PM"
)

@Serializable
data class TripStop(
    val spotId: String,
    val startTime: String = "9:00 AM",
    val durationMinutes: Int = 90,
    val travelMinutesToNext: Int = 12,
    val travelMetersToNext: Int = 850,
    val transportToNext: TransportMode = TransportMode.WALKING,
    val note: String = ""
)

@Serializable
data class TripDay(
    val dayNumber: Int,
    val areaTitle: String,
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val stops: List<TripStop> = emptyList()
)

@Serializable
data class Trip(
    val id: String,
    val title: String,
    val destination: String,
    val country: String,
    val countryCode: String,
    val flag: String,
    val coverUrl: String = "",
    val dateRangeText: String = "Jun 1 - Jun 3",
    val isFlexibleDates: Boolean = false,
    val days: List<TripDay> = emptyList(),
    val unplannedSpotIds: List<String> = emptyList(),
    val lodgings: List<TripLodging> = emptyList(),
    val collaborators: List<Collaborator> = emptyList(),
    val inviteCode: String = "23fs45",
    val interests: List<String> = emptyList(),
    val tripNotes: String = "",
    val preferredTransport: TransportMode = TransportMode.WALKING,
    val createdAt: Long = 1733480000000L
) {
    val totalSpotCount: Int
        get() = days.sumOf { it.stops.size } + unplannedSpotIds.size
}

@Serializable
data class ExploreReel(
    val id: String,
    val creatorHandle: String,
    val creatorRole: String = "Travel creator",
    val caption: String,
    val country: String,
    val city: String,
    val flag: String,
    val filterCategory: String,
    val coverUrl: String,
    val accentHex: Long = 0xFF00A3FF,
    val viewsText: String,
    val likesCount: Int,
    val isLiked: Boolean = false,
    val isBookmarked: Boolean = false,
    val spotIds: List<String>
)

@Serializable
enum class FlightStatus(val label: String) {
    ON_TIME("Departs On Time"),
    IN_AIR("In the air"),
    LANDED("Landed"),
    DELAYED("Delayed")
}

@Serializable
data class TrackedFlight(
    val id: String,
    val airlineCode: String,
    val airlineName: String,
    val flightNumber: String,
    val fromIata: String,
    val fromCity: String,
    val fromCountryCode: String,
    val fromLat: Double,
    val fromLng: Double,
    val toIata: String,
    val toCity: String,
    val toCountryCode: String,
    val toLat: Double,
    val toLng: Double,
    val departureDate: String,
    val departureTime: String,
    val arrivalTime: String,
    val durationText: String,
    val distanceKm: Int,
    val status: FlightStatus = FlightStatus.ON_TIME,
    val progressFraction: Float = 0.0f
)

@Serializable
data class ImportHistoryEntry(
    val id: String,
    val title: String,
    val sourceType: SourceType,
    val sourceUrlOrSummary: String,
    val spotIds: List<String>,
    val timestampText: String = "Today"
)

@Serializable
data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val actionBadge: String? = null
)

@Serializable
data class AutoSortProposal(
    val spotId: String,
    val targetListId: String?,
    val targetListName: String,
    val isNewList: Boolean,
    val reason: String,
    val isAccepted: Boolean = true
)

@Serializable
data class UserProfile(
    val displayName: String = "Alex Rivera",
    val handle: String = "@alexroams",
    val bio: String = "Collecting espresso bars, scenic viewpoints & hidden ramen alleys.",
    val memberSince: String = "2025",
    val visitedCountryCodes: List<String> = listOf("IT", "JP", "FR", "ES", "ID", "US", "GB", "NL", "TH", "PT"),
    val aiMemories: List<String> = listOf(
        "Gluten-free friendly dinner options",
        "Slow mornings · start around 9:00 AM",
        "Walkable neighborhoods over long transit",
        "Specialty coffee stop every morning"
    ),
    val saveStraightToUnsorted: Boolean = false,
    val useMetricUnits: Boolean = true,
    val useCelsius: Boolean = true,
    val isProMember: Boolean = true,
    val selectedIconVariant: String = "Default White",
    val isLoggedIn: Boolean = false,
    val hasCompletedOnboarding: Boolean = false
)

@Serializable
data class PersistedAppState(
    val spots: List<Spot>,
    val lists: List<SpotList>,
    val folders: List<SpotFolder>,
    val trips: List<Trip>,
    val reels: List<ExploreReel>,
    val flights: List<TrackedFlight>,
    val importHistory: List<ImportHistoryEntry>,
    val profile: UserProfile
)

enum class AppMainTab {
    TRIPS,
    SPOTS,
    EXPLORE,
    PASSPORT
}
