package travel.rhyme.app.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import travel.rhyme.app.R
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Serializable
enum class RelaxThemePreset(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
    val previewPrimaryHex: Long,
    val previewBgHex: Long,
    val previewCardHex: Long,
    @param:DrawableRes val appIconRes: Int,
    val launcherAliasClassName: String
) {
    RELAX_SKY(
        "Relax Sky",
        "Signature sky blue & warm cream",
        false,
        0xFF00A3FF,
        0xFFF7F8FA,
        0xFFFFFFFF,
        R.drawable.relax_icon,
        "travel.rhyme.app.LauncherSky"
    ),
    MIDNIGHT_OLED(
        "Midnight Dark",
        "Sleek obsidian & luminous cyan",
        true,
        0xFF38BDF8,
        0xFF0B0F17,
        0xFF151C28,
        R.drawable.relax_icon_midnight,
        "travel.rhyme.app.LauncherMidnight"
    ),
    AMALFI_SUN(
        "Amalfi Terracotta",
        "Warm Mediterranean linen & coral",
        false,
        0xFFE05A47,
        0xFFFCF7F2,
        0xFFFFFFFF,
        R.drawable.relax_icon_amalfi,
        "travel.rhyme.app.LauncherAmalfi"
    ),
    KYOTO_MATCHA(
        "Kyoto Matcha",
        "Calm botanical sage & mist paper",
        false,
        0xFF2A855E,
        0xFFF3F8F5,
        0xFFFFFFFF,
        R.drawable.relax_icon_matcha,
        "travel.rhyme.app.LauncherMatcha"
    ),
    SANTORINI_COBALT(
        "Santorini Cobalt",
        "Crisp Aegean white & royal blue",
        false,
        0xFF2563EB,
        0xFFF4F7FF,
        0xFFFFFFFF,
        R.drawable.relax_icon_cobalt,
        "travel.rhyme.app.LauncherCobalt"
    ),
    TOKYO_TWILIGHT(
        "Tokyo Sunset",
        "Deep plum dusk & neon rose",
        true,
        0xFFFB7185,
        0xFF13111C,
        0xFF1E1B2E,
        R.drawable.relax_icon_tokyo,
        "travel.rhyme.app.LauncherTokyo"
    ),
    NORDIC_SLATE(
        "Nordic Minimal",
        "Clean architectural snow & slate",
        false,
        0xFF334155,
        0xFFF8FAFC,
        0xFFFFFFFF,
        R.drawable.relax_icon_nordic,
        "travel.rhyme.app.LauncherNordic"
    )
}

@Serializable
enum class MapTileStyle(val label: String, val subtitle: String) {
    VOYAGER_HD("Liberty Vector HD", "Crisp Apple-Maps style pastel vector map & 3D buildings"),
    POSITRON_LIGHT("Minimal Light", "Clean architectural silver vector street map"),
    DARK_MATTER("Night Dark", "High-contrast dark mode vector world map"),
    TERRAIN_TOPO("Topographic HD", "Global shaded relief, elevation contours & peaks"),
    SATELLITE_HD("Satellite HD", "High-resolution global aerial & satellite imagery")
}

@Serializable
enum class CountdownWidgetStyle(val label: String) {
    DUAL_HORIZON("Dual Horizon"),
    BOARDING_PASS("Boarding Pass"),
    MINIMAL_DIAL("Ring Dial")
}

@Serializable
enum class SpotCategory(
    val label: String,
    val pluralLabel: String,
    @param:DrawableRes val iconRes: Int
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
    YOUTUBE("YouTube"),
    MASTODON("Social Feed"),
    GOOGLE_MAPS("Google Maps"),
    NOTES("Notes"),
    SCREENSHOT("Screenshot OCR"),
    EXPLORE("Videos"),
    WEB("Web Link"),
    SHARE_CODE("Shared Code"),
    MANUAL("Added by You");

    @DrawableRes
    fun brandLogoRes(): Int? = when (this) {
        TIKTOK -> R.drawable.ic_logo_tiktok
        INSTAGRAM -> R.drawable.ic_logo_instagram
        YOUTUBE -> R.drawable.ic_logo_youtube
        GOOGLE_MAPS -> R.drawable.ic_logo_google_maps
        else -> null
    }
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
    val flag: String = "",
    val lat: Double,
    val lng: Double,
    val category: SpotCategory,
    val rating: Double = 4.7,
    val reviewCountText: String = "Verified",
    val imageUrl: String = "",
    val sourceType: SourceType = SourceType.MANUAL,
    val sourceTitle: String = "",
    val sourceUrl: String = "",
    val defaultDurationMinutes: Int = 90,
    val personalNote: String = "",
    val hoursText: String = "Open daily · 9:00 AM – 8:00 PM",
    val listIds: List<String> = emptyList(),
    val isUnsorted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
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
    val createdAt: Long = System.currentTimeMillis()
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
    AIRBNB("Rental / Stay"),
    FRIENDS("Staying with Friends"),
    NONE("Decide Later")
}

@Serializable
data class TripLodging(
    val id: String,
    val name: String,
    val type: LodgingType,
    val city: String,
    val rating: Double = 4.8,
    val reviewCount: Int = 240,
    val imageUrl: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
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
data class TripChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

@Serializable
enum class ExpenseCategory(val label: String) {
    FLIGHTS("Flights"),
    LODGING("Stay"),
    FOOD("Food & Cafés"),
    TRANSPORT("Transit"),
    ACTIVITIES("Tickets & Sights"),
    SHOPPING("Shopping"),
    OTHER("Other")
}

@Serializable
data class TripExpense(
    val id: String,
    val title: String,
    val amount: Double,
    val category: ExpenseCategory = ExpenseCategory.FOOD,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
enum class TripAttachmentKind(val label: String) {
    BOARDING_PASS("Boarding Pass"),
    HOTEL_VOUCHER("Hotel Confirmation"),
    TICKET_PDF("Ticket / PDF"),
    IMAGE("Photo / QR")
}

@Serializable
data class TripAttachment(
    val id: String,
    val title: String,
    val kind: TripAttachmentKind = TripAttachmentKind.TICKET_PDF,
    val localUriString: String,
    val mimeType: String = "application/pdf",
    val addedAt: Long = System.currentTimeMillis()
)

enum class TripPhase {
    UPCOMING,
    ON_TRIP,
    COMPLETED,
    FLEXIBLE
}

data class TripCountdownStatus(
    val phase: TripPhase,
    val daysUntilDeparture: Long,
    val daysUntilGoingHome: Long,
    val currentTripDay: Int,
    val totalTripDays: Int,
    val progressFraction: Float,
    val startFormatted: String,
    val endFormatted: String
)

@Serializable
data class Trip(
    val id: String,
    val title: String,
    val destination: String,
    val country: String,
    val countryCode: String,
    val flag: String = "",
    val centerLat: Double = 0.0,
    val centerLng: Double = 0.0,
    val coverUrl: String = "",
    val dateRangeText: String = "",
    val startDateIso: String = "",
    val endDateIso: String = "",
    val isFlexibleDates: Boolean = false,
    val days: List<TripDay> = emptyList(),
    val unplannedSpotIds: List<String> = emptyList(),
    val lodgings: List<TripLodging> = emptyList(),
    val checklist: List<TripChecklistItem> = emptyList(),
    val budgetLimit: Double = 0.0,
    val budgetCurrency: String = "$",
    val expenses: List<TripExpense> = emptyList(),
    val attachments: List<TripAttachment> = emptyList(),
    val collaborators: List<Collaborator> = emptyList(),
    val inviteCode: String = "",
    val interests: List<String> = emptyList(),
    val tripNotes: String = "",
    val preferredTransport: TransportMode = TransportMode.WALKING,
    val createdAt: Long = System.currentTimeMillis()
) {
    val totalSpotCount: Int
        get() = days.sumOf { it.stops.size } + unplannedSpotIds.size

    fun computeCountdown(today: LocalDate = LocalDate.now()): TripCountdownStatus {
        val start = runCatching { if (startDateIso.isNotBlank()) LocalDate.parse(startDateIso) else null }.getOrNull()
        val end = runCatching { if (endDateIso.isNotBlank()) LocalDate.parse(endDateIso) else null }.getOrNull()
        val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

        if (start == null || end == null || isFlexibleDates) {
            val total = days.size.coerceAtLeast(1)
            return TripCountdownStatus(
                phase = TripPhase.FLEXIBLE,
                daysUntilDeparture = 0L,
                daysUntilGoingHome = total.toLong(),
                currentTripDay = 1,
                totalTripDays = total,
                progressFraction = 0f,
                startFormatted = dateRangeText.ifBlank { "$total Days" },
                endFormatted = "Flexible"
            )
        }

        val effectiveEnd = if (end.isBefore(start)) start else end
        val totalDays = (ChronoUnit.DAYS.between(start, effectiveEnd).toInt() + 1).coerceAtLeast(1)
        return when {
            today.isBefore(start) -> {
                val untilStart = ChronoUnit.DAYS.between(today, start)
                val untilHome = ChronoUnit.DAYS.between(today, effectiveEnd)
                TripCountdownStatus(
                    phase = TripPhase.UPCOMING,
                    daysUntilDeparture = untilStart,
                    daysUntilGoingHome = untilHome,
                    currentTripDay = 0,
                    totalTripDays = totalDays,
                    progressFraction = (1f - (untilStart.toFloat() / 30f).coerceIn(0f, 1f)).coerceIn(0.06f, 0.95f),
                    startFormatted = start.format(fmt),
                    endFormatted = effectiveEnd.format(fmt)
                )
            }
            !today.isAfter(effectiveEnd) -> {
                val dayIndex = ChronoUnit.DAYS.between(start, today).toInt() + 1
                val untilHome = ChronoUnit.DAYS.between(today, effectiveEnd)
                TripCountdownStatus(
                    phase = TripPhase.ON_TRIP,
                    daysUntilDeparture = 0L,
                    daysUntilGoingHome = untilHome,
                    currentTripDay = dayIndex,
                    totalTripDays = totalDays,
                    progressFraction = (dayIndex.toFloat() / totalTripDaysOrOne(totalDays)).coerceIn(0.05f, 1f),
                    startFormatted = start.format(fmt),
                    endFormatted = effectiveEnd.format(fmt)
                )
            }
            else -> {
                TripCountdownStatus(
                    phase = TripPhase.COMPLETED,
                    daysUntilDeparture = 0L,
                    daysUntilGoingHome = 0L,
                    currentTripDay = totalDays,
                    totalTripDays = totalDays,
                    progressFraction = 1f,
                    startFormatted = start.format(fmt),
                    endFormatted = effectiveEnd.format(fmt)
                )
            }
        }
    }

    private fun totalTripDaysOrOne(totalDays: Int): Float = totalDays.coerceAtLeast(1).toFloat()
}

@Serializable
data class ExploreReel(
    val id: String,
    val creatorHandle: String,
    val creatorRole: String = "Creator",
    val caption: String,
    val country: String,
    val countryCode: String = "",
    val city: String,
    val filterCategory: String = "Travel",
    val coverUrl: String,
    val videoStreamUrl: String = "",
    val originalPostUrl: String = "",
    val sourcePlatform: String = "Social",
    val accentHex: Long = 0xFF00A3FF,
    val viewsText: String = "Live",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val isBookmarked: Boolean = false,
    val spotIds: List<String> = emptyList()
)

@Serializable
enum class FlightStatus(val label: String) {
    ON_TIME("Departs On Time"),
    IN_AIR("In the Air"),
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
data class ShareableTripBundle(
    val version: Int = 1,
    val sharedBy: String,
    val trip: Trip,
    val spots: List<Spot>
)

@Serializable
data class ShareableListBundle(
    val version: Int = 1,
    val sharedBy: String,
    val list: SpotList,
    val spots: List<Spot>
)

@Serializable
data class UserProfile(
    val displayName: String = "",
    val handle: String = "",
    val email: String = "",
    val authProvider: String = "LOCAL",
    val bio: String = "",
    val homeCity: String = "",
    val joinedAtEpochMillis: Long = 0L,
    val visitedCountryCodes: List<String> = emptyList(),
    val aiMemories: List<String> = emptyList(),
    val themePreset: RelaxThemePreset = RelaxThemePreset.RELAX_SKY,
    val mapStyle: MapTileStyle = MapTileStyle.VOYAGER_HD,
    val countdownWidgetStyle: CountdownWidgetStyle = CountdownWidgetStyle.DUAL_HORIZON,
    val saveStraightToUnsorted: Boolean = false,
    val useMetricUnits: Boolean = true,
    val useCelsius: Boolean = true,
    val isProMember: Boolean = true,
    val isLoggedIn: Boolean = false,
    val hasCompletedOnboarding: Boolean = false
) {
    fun formattedJoinDate(): String {
        val millis = if (joinedAtEpochMillis > 0L) joinedAtEpochMillis else System.currentTimeMillis()
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
    }
}

@Serializable
enum class SavedInputKind(val label: String) {
    VIDEO("Video"),
    SOCIAL_POST("Post"),
    WEB_LINK("Link"),
    SCREENSHOT("Screenshot"),
    NOTE("Note")
}

@Serializable
data class SavedInputItem(
    val id: String,
    val kind: SavedInputKind,
    val sourceType: SourceType,
    val title: String,
    val captionOrBody: String = "",
    val originalUrl: String = "",
    val videoStreamUrl: String = "",
    val thumbnailOrImageUri: String = "",
    val extraImageUris: List<String> = emptyList(),
    val authorOrDomain: String = "",
    val city: String = "",
    val country: String = "",
    val countryCode: String = "",
    val tripId: String? = null,
    val spotIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

object UnitFormatters {
    fun formatMeters(meters: Int, useMetric: Boolean): String {
        if (useMetric) {
            return if (meters >= 1000) String.format(Locale.US, "%.1f km", meters / 1000.0) else "$meters m"
        }
        val miles = meters / 1609.344
        return if (miles >= 0.2) {
            String.format(Locale.US, "%.1f mi", miles)
        } else {
            val feet = (meters * 3.28084).toInt().coerceAtLeast(0)
            "$feet ft"
        }
    }

    fun formatDistanceKm(km: Double, useMetric: Boolean): String {
        return if (useMetric) {
            String.format(Locale.US, "%.1f km", km)
        } else {
            String.format(Locale.US, "%.1f mi", km * 0.621371)
        }
    }

    fun formatTotalDistanceCompact(totalKm: Int, useMetric: Boolean): String {
        return if (useMetric) {
            if (totalKm >= 1000) String.format(Locale.US, "%.1fk km", totalKm / 1000.0).replace(".0k", "k")
            else "$totalKm km"
        } else {
            val miles = (totalKm * 0.621371).toInt()
            if (miles >= 1000) String.format(Locale.US, "%.1fk mi", miles / 1000.0).replace(".0k", "k")
            else "$miles mi"
        }
    }

    fun formatTemp(tempC: Double?, useCelsius: Boolean): String? {
        if (tempC == null) return null
        return if (useCelsius) {
            "${Math.round(tempC)}°C"
        } else {
            val f = tempC * 9.0 / 5.0 + 32.0
            "${Math.round(f)}°F"
        }
    }
}

@Serializable
data class PersistedAppState(
    val spots: List<Spot> = emptyList(),
    val lists: List<SpotList> = emptyList(),
    val folders: List<SpotFolder> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val reels: List<ExploreReel> = emptyList(),
    val savedInputs: List<SavedInputItem> = emptyList(),
    val flights: List<TrackedFlight> = emptyList(),
    val importHistory: List<ImportHistoryEntry> = emptyList(),
    val profile: UserProfile = UserProfile()
)

enum class AppMainTab {
    TRIPS,
    SPOTS,
    EXPLORE,
    PASSPORT
}
