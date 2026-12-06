package travel.rhyme.app.data

import travel.rhyme.app.model.*
import java.util.Locale
import java.util.UUID

data class AiTripMutationResult(
    val updatedTrip: Trip,
    val newlyDiscoveredSpots: List<Spot> = emptyList(),
    val replyMessage: AssistantMessage
)

object RelaxAiEngine {

    suspend fun processTripRequest(
        trip: Trip,
        allSpots: List<Spot>,
        userMemories: List<String>,
        prompt: String,
        useCelsius: Boolean = true
    ): AiTripMutationResult {
        val spotMap = allSpots.associateBy { it.id }.toMutableMap()
        val lower = prompt.trim().lowercase(Locale.US)

        // Compute trip center coordinates
        val existingTripSpots = (trip.days.flatMap { d -> d.stops.mapNotNull { spotMap[it.spotId] } } +
            trip.unplannedSpotIds.mapNotNull { spotMap[it] })
        val refLat = if (trip.centerLat != 0.0) trip.centerLat else existingTripSpots.firstOrNull()?.lat ?: 0.0
        val refLng = if (trip.centerLng != 0.0) trip.centerLng else existingTripSpots.firstOrNull()?.lng ?: 0.0

        // Parse explicit Day target if mentioned (e.g. "Day 2")
        val explicitDayMatch = Regex("\\bday\\s*(\\d+)\\b").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val targetDayNum = explicitDayMatch?.coerceIn(1, trip.days.size.coerceAtLeast(1)) ?: 1

        // 1. Weather, Packing, Currency, Plugs & Local Tips Intelligence
        val intelRegex = Regex("\\b(weather|forecast|rain|temperature|pack|packing|plug|plugs|voltage|currency|money|tip|tips|tipping)\\b")
        if (intelRegex.containsMatchIn(lower)) {
            val intel = WorldPlacesService.fetchWeatherAndLocalIntel(refLat, refLng, trip.countryCode)
            val formattedTemp = UnitFormatters.formatTemp(intel.temperatureC, useCelsius)
            val tempPart = formattedTemp?.let { "$it (${intel.weatherSummary})" }
                ?: intel.weatherSummary
            val smartChecklistAdditions = buildList {
                add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Adapter: ${intel.plugText}"))
                if (intel.rainChancePercent >= 35) {
                    add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Compact travel umbrella (${intel.rainChancePercent}% rain chance)"))
                }
                add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Payment prep: ${intel.currencyText}"))
            }.filter { cand -> trip.checklist.none { it.text.equals(cand.text, true) } }

            val updatedTrip = trip.copy(checklist = trip.checklist + smartChecklistAdditions)
            val text = buildString {
                append("Here is the live local briefing for ${trip.destination}, ${trip.country}:\n")
                append("• Weather: $tempPart · Rain probability ${intel.rainChancePercent}%\n")
                append("• Currency: ${intel.currencyText}\n")
                append("• Power & Plugs: ${intel.plugText}\n")
                append("• Tipping: ${intel.tippingText}")
                if (smartChecklistAdditions.isNotEmpty()) {
                    append("\n\nI also added ${smartChecklistAdditions.size} destination-specific items to your Trip Checklist.")
                }
            }
            return AiTripMutationResult(
                updatedTrip = updatedTrip,
                replyMessage = AssistantMessage(
                    id = "ai_${UUID.randomUUID().toString().take(6)}",
                    isUser = false,
                    text = text,
                    actionBadge = "Live Local Intel + Checklist"
                )
            )
        }

        // 2. Adjust Morning Start Time / Slow Mornings / Early Bird
        if (lower.contains("slow morning") || lower.contains("later") || lower.contains("start at") || Regex("\\bearly\\b").containsMatchIn(lower)) {
            val strippedDayRefs = lower.replace(Regex("\\bday\\s*\\d+\\b"), "")
            val explicitHour = Regex("(?:at\\s+)(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?|\\b(\\d{1,2}):(\\d{2})\\s*(am|pm)?|\\b(\\d{1,2})\\s*(am|pm)\\b")
                .find(strippedDayRefs)
            val (newHour, newMin) = if (explicitHour != null) {
                val hStr = explicitHour.groupValues[1].ifBlank { explicitHour.groupValues[4].ifBlank { explicitHour.groupValues[7] } }
                val mStr = explicitHour.groupValues[2].ifBlank { explicitHour.groupValues[5] }
                val ampm = explicitHour.groupValues[3].ifBlank { explicitHour.groupValues[6].ifBlank { explicitHour.groupValues[8] } }
                var h = hStr.toIntOrNull() ?: 10
                val m = mStr.toIntOrNull() ?: 0
                if (ampm == "pm" && h < 12) h += 12
                if (ampm == "am" && h == 12) h = 0
                h.coerceIn(6, 18) to m.coerceIn(0, 59)
            } else if (Regex("\\bearly\\b").containsMatchIn(lower)) {
                8 to 0
            } else {
                10 to 30
            }

            val updatedDays = trip.days.map { day ->
                if (explicitDayMatch == null || day.dayNumber == targetDayNum) {
                    val adjusted = day.copy(startHour = newHour, startMinute = newMin)
                    SmartLocationParser.recomputeDayTimeline(adjusted, spotMap, trip.preferredTransport)
                } else day
            }
            val formattedStart = SmartLocationParser.formatMinutesFromMidnight(newHour * 60 + newMin)
            val scopeText = if (explicitDayMatch != null) "Day $targetDayNum" else "every day"
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = updatedDays),
                replyMessage = AssistantMessage(
                    id = "ai_${UUID.randomUUID().toString().take(6)}",
                    isUser = false,
                    text = "Updated $scopeText in ${trip.destination} to begin at $formattedStart and recalculated stop arrival times.",
                    actionBadge = "Starts at $formattedStart"
                )
            )
        }

        // 3. Discover & Add Real Places (Coffee, Dinner/Restaurant, Museum, Park/Viewpoint, Hidden Gems, Fill Days)
        val discoveryKeyword = when {
            listOf("coffee", "cafe", "café", "espresso", "matcha", "bakery", "breakfast", "brunch").any { lower.contains(it) } -> "specialty cafe"
            listOf("dinner", "restaurant", "lunch", "food", "eat", "ramen", "pasta", "tapas", "bistro").any { lower.contains(it) } -> "local restaurant"
            listOf("museum", "art", "gallery", "history", "indoor").any { lower.contains(it) } -> "museum"
            listOf("view", "viewpoint", "sunset", "park", "garden", "nature", "outdoor", "walk").any { lower.contains(it) && (lower.contains("add") || lower.contains("find") || lower.contains("suggest")) } -> "scenic viewpoint park"
            listOf("bar", "rooftop", "cocktail", "nightlife", "drink").any { lower.contains(it) } -> "cocktail bar"
            listOf("shop", "market", "vintage", "boutique").any { lower.contains(it) } -> "local market"
            listOf("fill", "discover", "suggest", "hidden gem", "more spots", "recommend").any { lower.contains(it) } -> "landmark attraction"
            else -> null
        }

        if (discoveryKeyword != null) {
            val alreadyIds = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds).toSet()
            val alreadyNames = existingTripSpots.map { it.name.lowercase(Locale.US) }.toSet()

            val liveResults = if (discoveryKeyword == "landmark attraction") {
                WorldPlacesService.discoverRealSpotsForCity(
                    destination = DestinationOption(
                        city = trip.destination,
                        country = trip.country,
                        countryCode = trip.countryCode,
                        lat = refLat,
                        lng = refLng,
                        coverUrl = trip.coverUrl
                    ),
                    vibes = trip.interests.ifEmpty { userMemories },
                    desiredCount = 6
                )
            } else {
                WorldPlacesService.searchPlacesWorldwide(
                    query = "$discoveryKeyword ${trip.destination}",
                    biasLat = refLat.takeIf { it != 0.0 },
                    biasLng = refLng.takeIf { it != 0.0 },
                    sourceType = SourceType.EXPLORE,
                    sourceTitle = "Ask Relax · ${trip.destination}",
                    limit = 8
                )
            }

            val freshPicks = liveResults.filter {
                it.id !in alreadyIds && it.name.lowercase(Locale.US) !in alreadyNames
            }.take(if (lower.contains("fill") || lower.contains("more")) 3 else 2)

            if (freshPicks.isNotEmpty()) {
                freshPicks.forEach { spotMap[it.id] = it }
                val baseDays = trip.days.ifEmpty {
                    listOf(TripDay(dayNumber = 1, areaTitle = trip.destination, startHour = 9))
                }
                val updatedDays = baseDays.map { day ->
                    if (day.dayNumber == targetDayNum) {
                        val newStops = if (discoveryKeyword.contains("cafe")) {
                            freshPicks.take(1).map { TripStop(it.id, durationMinutes = it.defaultDurationMinutes) } + day.stops
                        } else {
                            day.stops + freshPicks.map { TripStop(it.id, durationMinutes = it.defaultDurationMinutes) }
                        }
                        SmartLocationParser.optimizeSingleDay(day.copy(stops = newStops), spotMap, trip.preferredTransport)
                    } else day
                }
                val names = freshPicks.joinToString(" & ") { it.name }
                return AiTripMutationResult(
                    updatedTrip = trip.copy(days = updatedDays),
                    newlyDiscoveredSpots = freshPicks,
                    replyMessage = AssistantMessage(
                        id = "ai_${UUID.randomUUID().toString().take(6)}",
                        isUser = false,
                        text = "Found and added $names in ${trip.destination} to Day $targetDayNum, then optimized your Day $targetDayNum walking order.",
                        actionBadge = "Added ${freshPicks.size} real spot(s) to Day $targetDayNum"
                    )
                )
            }
        }

        // 4. Add/Remove Days or Spread Out Pace
        if (lower.contains("more day") || lower.contains("add day") || lower.contains("spread") || lower.contains("fewer stops")) {
            val requestedDays = Regex("(\\d+)\\s*day").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val newCount = (requestedDays ?: (trip.days.size + 1)).coerceIn(1, 14)
            val allSpotsInTrip = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds)
                .distinct()
                .mapNotNull { spotMap[it] }
            val rebuiltDays = SmartLocationParser.buildOptimizedDays(
                spots = allSpotsInTrip,
                dayCount = newCount,
                preferredTransport = trip.preferredTransport,
                startHour = trip.days.firstOrNull()?.startHour ?: 9
            )
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = rebuiltDays, unplannedSpotIds = emptyList()),
                replyMessage = AssistantMessage(
                    id = "ai_${UUID.randomUUID().toString().take(6)}",
                    isUser = false,
                    text = "Spread ${allSpotsInTrip.size} places across $newCount balanced days with 2-opt route ordering for a more relaxed pace.",
                    actionBadge = "Re-paced across $newCount days"
                )
            )
        }

        // 5. Balance / Even Out Days & Fit Unplanned Spots
        if (lower.contains("even") || lower.contains("balance") || lower.contains("unplanned") || lower.contains("fit")) {
            val allSpotsInTrip = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds)
                .distinct()
                .mapNotNull { spotMap[it] }
            val count = trip.days.size.coerceAtLeast(2)
            val balanced = SmartLocationParser.buildOptimizedDays(
                spots = allSpotsInTrip,
                dayCount = count,
                preferredTransport = trip.preferredTransport,
                startHour = trip.days.firstOrNull()?.startHour ?: 9
            )
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = balanced, unplannedSpotIds = emptyList()),
                replyMessage = AssistantMessage(
                    id = "ai_${UUID.randomUUID().toString().take(6)}",
                    isUser = false,
                    text = "Clustered all ${allSpotsInTrip.size} places geographically across $count days and fitted every unplanned spot into its closest neighborhood.",
                    actionBadge = "Balanced $count days"
                )
            )
        }

        // 6. Switch Transport Mode (Walking / Transit / Driving)
        if (lower.contains("transit") || lower.contains("metro") || lower.contains("subway") || lower.contains("drive") || lower.contains("car") || lower.contains("walk")) {
            val newMode = when {
                lower.contains("transit") || lower.contains("metro") || lower.contains("subway") -> TransportMode.TRANSIT
                lower.contains("drive") || lower.contains("car") -> TransportMode.DRIVING
                else -> TransportMode.WALKING
            }
            val reTimed = trip.days.map {
                SmartLocationParser.optimizeSingleDay(it, spotMap, newMode)
            }
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = reTimed, preferredTransport = newMode),
                replyMessage = AssistantMessage(
                    id = "ai_${UUID.randomUUID().toString().take(6)}",
                    isUser = false,
                    text = "Switched travel mode to ${newMode.label} and recalculated leg durations and stop order across all ${reTimed.size} days.",
                    actionBadge = "Mode: ${newMode.label}"
                )
            )
        }

        // 7. Default: Full 2-Opt Travelling Salesman Route Optimization
        val optimizedDays = trip.days.map {
            SmartLocationParser.optimizeSingleDay(it, spotMap, trip.preferredTransport)
        }
        return AiTripMutationResult(
            updatedTrip = trip.copy(days = optimizedDays),
            replyMessage = AssistantMessage(
                id = "ai_${UUID.randomUUID().toString().take(6)}",
                isUser = false,
                text = "Ran 2-opt route optimization across ${optimizedDays.size} day(s) in ${trip.destination} to eliminate zig-zags and minimize travel time.",
                actionBadge = "Optimized routes"
            )
        )
    }
}
