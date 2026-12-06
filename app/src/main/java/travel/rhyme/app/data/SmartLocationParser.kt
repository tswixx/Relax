package travel.rhyme.app.data

import travel.rhyme.app.model.*
import java.util.Locale
import java.util.UUID
import kotlin.math.*

object SmartLocationParser {

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).roundToInt().coerceAtLeast(120)
    }

    fun formatMinutesFromMidnight(totalMinutes: Int): String {
        val normalized = ((totalMinutes % (24 * 60)) + 24 * 60) % (24 * 60)
        val h24 = normalized / 60
        val m = normalized % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun extractSpotsFromText(
        rawInput: String,
        sourceType: SourceType,
        existingCatalog: List<Spot>
    ): Pair<String, List<Spot>> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return "Imported Spots" to existingCatalog.take(4)
        }

        // Handle URLs cleanly (TikTok, Instagram, Google Maps, Web)
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") ||
            trimmed.contains("tiktok.com", true) ||
            trimmed.contains("instagram.com", true) ||
            trimmed.contains("maps.app.goo.gl", true) ||
            trimmed.contains("google.com/maps", true)
        ) {
            return extractSpotsFromUrl(trimmed, existingCatalog)
        }

        val lines = trimmed.lines()
            .map { line ->
                line.replace(Regex("^[•\\-*\\d.)+\\s]+"), "").trim()
            }
            .filter { it.length >= 3 }

        var contextDestination = detectDestination(trimmed)
        var title = "Imported from ${sourceType.displayName}"
        val extracted = mutableListOf<Spot>()

        for ((idx, line) in lines.withIndex()) {
            // Check if first line is a trip header like "Italy trip 2026"
            if (idx == 0 && (line.contains("trip", true) || line.contains("guide", true) || line.contains("list", true))) {
                title = line
                detectDestination(line)?.let { contextDestination = it }
                continue
            }
            detectDestination(line)?.let {
                if (contextDestination == null) contextDestination = it
            }

            val matched = fuzzyMatchSpot(line, existingCatalog)
            if (matched != null && extracted.none { it.id == matched.id }) {
                extracted.add(
                    matched.copy(
                        sourceType = sourceType,
                        sourceTitle = title
                    )
                )
            } else {
                val dest = detectDestination(line) ?: contextDestination ?: SeedCatalog.popularDestinations.first()
                val cleanName = line.substringBefore(",").trim()
                if (cleanName.isNotBlank() && extracted.none { it.name.equals(cleanName, true) }) {
                    val jitterLat = ((cleanName.hashCode() % 180) / 10000.0)
                    val jitterLng = (((cleanName.hashCode() / 7) % 180) / 10000.0)
                    val category = inferCategory(line)
                    extracted.add(
                        Spot(
                            id = "spot_${UUID.randomUUID().toString().take(8)}",
                            name = cleanName,
                            description = "Curated ${category.label.lowercase()} spot in ${dest.city}, ${dest.country}.",
                            address = "$cleanName, ${dest.city}, ${dest.country}",
                            city = dest.city,
                            country = dest.country,
                            countryCode = dest.countryCode,
                            flag = dest.flag,
                            lat = dest.lat + jitterLat,
                            lng = dest.lng + jitterLng,
                            category = category,
                            rating = 4.6 + ((cleanName.length % 4) * 0.1),
                            reviewCountText = "${1 + (cleanName.length % 9)}.${cleanName.length % 9}k",
                            imageUrl = dest.coverUrl,
                            sourceType = sourceType,
                            sourceTitle = title,
                            defaultDurationMinutes = if (category == SpotCategory.CAFE) 50 else 90,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        if (extracted.isEmpty()) {
            val fallbackDest = contextDestination ?: SeedCatalog.popularDestinations.first()
            val citySpots = existingCatalog.filter { it.city.equals(fallbackDest.city, true) }
            return title to citySpots.ifEmpty { existingCatalog.take(4) }
        }
        return title to extracted
    }

    private fun extractSpotsFromUrl(url: String, existingCatalog: List<Spot>): Pair<String, List<Spot>> {
        val detectedType = when {
            url.contains("tiktok", true) -> SourceType.TIKTOK
            url.contains("instagram", true) -> SourceType.INSTAGRAM
            url.contains("maps", true) || url.contains("goo.gl", true) -> SourceType.GOOGLE_MAPS
            else -> SourceType.WEB
        }
        val dest = detectDestination(url) ?: when (detectedType) {
            SourceType.GOOGLE_MAPS -> SeedCatalog.popularDestinations.first { it.city == "Tokyo" }
            SourceType.INSTAGRAM -> SeedCatalog.popularDestinations.first { it.city == "Paris" }
            else -> SeedCatalog.popularDestinations.first { it.city == "Rome" }
        }
        val matching = existingCatalog.filter {
            it.city.equals(dest.city, true) || it.country.equals(dest.country, true)
        }.ifEmpty { existingCatalog.take(5) }

        val title = when (detectedType) {
            SourceType.GOOGLE_MAPS -> "${dest.city} Eats & Sights · Maps List"
            SourceType.TIKTOK -> "Must-visit ${dest.city} spots · TikTok"
            SourceType.INSTAGRAM -> "Top ${dest.city} saves · Instagram"
            else -> "Best places in ${dest.city}"
        }
        return title to matching.map {
            it.copy(sourceType = detectedType, sourceTitle = title, sourceUrl = url)
        }
    }

    private fun detectDestination(text: String): DestinationOption? {
        val lower = text.lowercase(Locale.US)
        return SeedCatalog.popularDestinations.firstOrNull { dest ->
            lower.contains(dest.city.lowercase(Locale.US)) ||
                lower.contains(dest.country.lowercase(Locale.US))
        }
    }

    private fun fuzzyMatchSpot(query: String, catalog: List<Spot>): Spot? {
        val q = query.lowercase(Locale.US)
            .replace("colsseum", "colosseum")
            .replace("museeums", "museums")
            .replace("piaza", "piazza")
            .substringBefore(",")
            .trim()
        return catalog.firstOrNull { spot ->
            val sn = spot.name.lowercase(Locale.US)
            sn.contains(q) || q.contains(sn.removePrefix("the ").trim())
        }
    }

    fun inferCategory(text: String): SpotCategory {
        val l = text.lowercase(Locale.US)
        return when {
            listOf("cafe", "café", "coffee", "espresso", "bakery", "boulanger", "tea", "matcha", "berthillon").any { l.contains(it) } -> SpotCategory.CAFE
            listOf("sushi", "ramen", "pizza", "pasta", "bistro", "restaurant", "steak", "tapas", "trattoria", "eats", "food").any { l.contains(it) } -> SpotCategory.RESTAURANT
            listOf("hotel", "palace", "inn", "resort", "hostel", "airbnb", "stay").any { l.contains(it) } -> SpotCategory.HOTEL
            listOf("museum", "louvre", "gallery", "vatican", "forum").any { l.contains(it) } -> SpotCategory.MUSEUM
            listOf("park", "garden", "terrace", "beach", "forest", "nature").any { l.contains(it) } -> SpotCategory.PARKS
            listOf("market", "mercato", "shop", "boutique", "mall").any { l.contains(it) } -> SpotCategory.SHOPPING
            listOf("bar", "pub", "rooftop", "club", "wine", "cocktail").any { l.contains(it) } -> SpotCategory.BAR
            listOf("airport", "terminal").any { l.contains(it) } -> SpotCategory.AIRPORT
            else -> SpotCategory.ATTRACTIONS
        }
    }

    fun buildOptimizedDays(
        spots: List<Spot>,
        dayCount: Int,
        preferredTransport: TransportMode = TransportMode.WALKING,
        startHour: Int = 9
    ): List<TripDay> {
        val safeDays = dayCount.coerceIn(1, 14)
        if (spots.isEmpty()) {
            return (1..safeDays).map { d ->
                TripDay(dayNumber = d, areaTitle = "Day $d Exploration", startHour = startHour)
            }
        }

        // Sort spots along geographic sweep (lat + lng) then partition evenly across days
        val geoSorted = spots.sortedBy { it.lat + it.lng }
        val perDay = ceil(geoSorted.size.toDouble() / safeDays).toInt().coerceAtLeast(1)
        val chunks = geoSorted.chunked(perDay)

        return (1..safeDays).map { d ->
            val daySpots = chunks.getOrNull(d - 1).orEmpty()
            val ordered = nearestNeighborOrder(daySpots)
            val areaTitle = if (ordered.isNotEmpty()) {
                val city = ordered.first().city
                when (d) {
                    1 -> "$city Historic Core"
                    2 -> "$city City Center"
                    3 -> "$city Neighborhood Gems"
                    else -> "$city Highlights"
                }
            } else {
                "Free Exploration"
            }
            TripDay(
                dayNumber = d,
                areaTitle = areaTitle,
                startHour = startHour,
                startMinute = 0,
                stops = buildStopsTimeline(ordered, startHour, 0, preferredTransport)
            )
        }
    }

    fun optimizeSingleDay(
        day: TripDay,
        spotMap: Map<String, Spot>,
        preferredTransport: TransportMode
    ): TripDay {
        val spots = day.stops.mapNotNull { spotMap[it.spotId] }
        if (spots.size <= 1) return day
        val ordered = nearestNeighborOrder(spots)
        return day.copy(
            stops = buildStopsTimeline(ordered, day.startHour, day.startMinute, preferredTransport)
        )
    }

    fun recomputeDayTimeline(
        day: TripDay,
        spotMap: Map<String, Spot>,
        preferredTransport: TransportMode
    ): TripDay {
        val spots = day.stops.mapNotNull { spotMap[it.spotId] }
        return day.copy(
            stops = buildStopsTimeline(spots, day.startHour, day.startMinute, preferredTransport)
        )
    }

    private fun nearestNeighborOrder(spots: List<Spot>): List<Spot> {
        if (spots.size <= 2) return spots
        val remaining = spots.toMutableList()
        val result = mutableListOf(remaining.removeAt(0))
        while (remaining.isNotEmpty()) {
            val last = result.last()
            val nextIdx = remaining.indices.minBy { idx ->
                val cand = remaining[idx]
                haversineMeters(last.lat, last.lng, cand.lat, cand.lng)
            }
            result.add(remaining.removeAt(nextIdx))
        }
        return result
    }

    private fun buildStopsTimeline(
        orderedSpots: List<Spot>,
        startHour: Int,
        startMinute: Int,
        preferredTransport: TransportMode
    ): List<TripStop> {
        var cursorMinutes = startHour * 60 + startMinute
        return orderedSpots.mapIndexed { index, spot ->
            val nextSpot = orderedSpots.getOrNull(index + 1)
            val distMeters = if (nextSpot != null) {
                haversineMeters(spot.lat, spot.lng, nextSpot.lat, nextSpot.lng)
            } else 0

            val mode = when {
                nextSpot == null -> preferredTransport
                distMeters > 2600 && preferredTransport == TransportMode.WALKING -> TransportMode.TRANSIT
                else -> preferredTransport
            }
            val speedMetersPerMin = when (mode) {
                TransportMode.WALKING -> 78.0
                TransportMode.TRANSIT -> 320.0
                TransportMode.DRIVING -> 480.0
            }
            val travelMins = if (nextSpot != null) {
                (distMeters / speedMetersPerMin).roundToInt().coerceAtLeast(4)
            } else 0

            val stop = TripStop(
                spotId = spot.id,
                startTime = formatMinutesFromMidnight(cursorMinutes),
                durationMinutes = spot.defaultDurationMinutes,
                travelMinutesToNext = travelMins,
                travelMetersToNext = distMeters,
                transportToNext = mode
            )
            cursorMinutes += spot.defaultDurationMinutes + travelMins + 10
            // Snap to clean 15-min intervals
            cursorMinutes = ((cursorMinutes + 7) / 15) * 15
            stop
        }
    }

    fun proposeAutoSort(
        unsortedSpots: List<Spot>,
        existingLists: List<SpotList>,
        allSpots: List<Spot>
    ): List<AutoSortProposal> {
        return unsortedSpots.map { spot ->
            val matchingList = existingLists.firstOrNull { list ->
                list.name.contains(spot.city, ignoreCase = true) ||
                    list.name.contains(spot.country, ignoreCase = true) ||
                    allSpots.any { s -> spot.listIds != null && list.id in s.listIds && s.city.equals(spot.city, true) }
            }
            if (matchingList != null) {
                AutoSortProposal(
                    spotId = spot.id,
                    targetListId = matchingList.id,
                    targetListName = matchingList.name,
                    isNewList = false,
                    reason = "Matches ${spot.city} · ${spot.category.label}",
                    isAccepted = true
                )
            } else {
                AutoSortProposal(
                    spotId = spot.id,
                    targetListId = null,
                    targetListName = "${spot.city} Gems",
                    isNewList = true,
                    reason = "New list for ${spot.city}, ${spot.country}",
                    isAccepted = true
                )
            }
        }
    }
}
