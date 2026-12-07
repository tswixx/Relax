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
        val rawTrimmed = prompt.trim()
        val lower = rawTrimmed.lowercase(Locale.US)

        val existingTripSpots = (trip.days.flatMap { d -> d.stops.mapNotNull { spotMap[it.spotId] } } +
            trip.unplannedSpotIds.mapNotNull { spotMap[it] }).distinctBy { it.id }
        val refLat = if (trip.centerLat != 0.0) trip.centerLat else existingTripSpots.firstOrNull()?.lat ?: 0.0
        val refLng = if (trip.centerLng != 0.0) trip.centerLng else existingTripSpots.firstOrNull()?.lng ?: 0.0

        // Parse explicit Day target ("Day 2", "second day", "last day", "tomorrow", etc.)
        val explicitDayMatch = Regex("\\bday\\s*(\\d+)\\b").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: when {
                lower.contains("first day") -> 1
                lower.contains("second day") -> 2
                lower.contains("third day") -> 3
                lower.contains("fourth day") -> 4
                lower.contains("last day") || lower.contains("final day") -> trip.days.size.coerceAtLeast(1)
                else -> null
            }
        val targetDayNum = explicitDayMatch?.coerceIn(1, trip.days.size.coerceAtLeast(1)) ?: 1

        // 1. Conversational Greetings / Help / Capabilities
        if (lower in setOf("hi", "hello", "hey", "yo", "help", "what can you do", "what can you do?", "how does this work", "commands")) {
            val memNote = if (userMemories.isNotEmpty()) {
                "\n\nActive AI Memories I'm respecting: ${userMemories.joinToString(" · ")}"
            } else ""
            return replyOnly(
                trip = trip,
                badge = "Ask Relax Guide",
                text = "Hi! I'm your Relax Trip Assistant for ${trip.destination}. Tell me naturally what you want to do, for example:\n" +
                    "• \"Add Café de Flore to Day 1\" or \"Find cozy ramen spots on Day 2\"\n" +
                    "• \"Remove the museum from Day 1\" or \"Swap Day 1 and Day 2\"\n" +
                    "• \"Set budget to $1500\" or \"Log $42 for lunch\"\n" +
                    "• \"Add portable charger to checklist\"\n" +
                    "• \"Start Day 2 at 10:30 AM\" or \"Optimize walking routes\"\n" +
                    "• \"What's my Day 1 schedule?\" or \"Weather, currency & plugs\"$memNote"
            )
        }

        // 2. Summarize / Answer Questions About the Current Itinerary ("what's on day 2", "summarize my trip", "how many spots")
        val isSummaryQuestion = (Regex("^(what|whats|what's|show|list|summarize|summary|review|tell me)\\b").containsMatchIn(lower) &&
            (lower.contains("schedule") || lower.contains("itinerary") || lower.contains("plan") || lower.contains("day") || lower.contains("trip") || lower.contains("stops"))) ||
            lower == "itinerary" || lower == "summary"
        if (isSummaryQuestion && !lower.contains("weather") && !lower.contains("add ") && !lower.contains("find ")) {
            val daysToDescribe = if (explicitDayMatch != null) {
                trip.days.filter { it.dayNumber == targetDayNum }
            } else {
                trip.days
            }
            if (daysToDescribe.isEmpty() || daysToDescribe.all { it.stops.isEmpty() }) {
                return replyOnly(
                    trip = trip,
                    badge = "Itinerary Overview",
                    text = "Your ${trip.destination} itinerary doesn't have scheduled stops${if (explicitDayMatch != null) " on Day $targetDayNum" else ""} yet. Ask me to \"fill my days with highlights\" or \"add a specialty coffee shop to Day 1\"!"
                )
            }
            val summary = buildString {
                val cd = trip.computeCountdown()
                append("${trip.title} (${trip.destination}, ${trip.country}) · ${cd.startFormatted} – ${cd.endFormatted}:\n")
                for (d in daysToDescribe) {
                    val names = d.stops.mapNotNull { st ->
                        spotMap[st.spotId]?.let { "${st.startTime}: ${it.name}" }
                    }
                    if (names.isEmpty()) {
                        append("• Day ${d.dayNumber}: Open for exploration\n")
                    } else {
                        append("• Day ${d.dayNumber}: ${names.joinToString(" → ")}\n")
                    }
                }
                if (trip.unplannedSpotIds.isNotEmpty()) {
                    append("\nPlus ${trip.unplannedSpotIds.size} unplanned saved spot(s)—say \"fit unplanned spots\" to place them automatically.")
                }
            }.trim()
            return replyOnly(trip, "Trip Summary", summary)
        }

        // 3. Remove / Delete a Specific Stop or Category from the Trip ("remove Louvre", "delete coffee from day 1", "clear day 2")
        if (Regex("^\\b(remove|delete|drop|skip|cancel|clear)\\b").containsMatchIn(lower)) {
            if (lower.contains("clear day") && explicitDayMatch != null) {
                val clearedDays = trip.days.map { d ->
                    if (d.dayNumber == targetDayNum) d.copy(stops = emptyList()) else d
                }
                return AiTripMutationResult(
                    updatedTrip = trip.copy(days = clearedDays),
                    replyMessage = makeMsg("Cleared all stops on Day $targetDayNum so you have a free day in ${trip.destination}.", "Cleared Day $targetDayNum")
                )
            }

            val targetPhrase = lower
                .replace(Regex("^(remove|delete|drop|skip|cancel)\\s+(the\\s+)?"), "")
                .replace(Regex("\\b(from|on|in)\\s+day\\s*\\d+\\b"), "")
                .trim()

            if (targetPhrase.length >= 2) {
                val matchedSpot = existingTripSpots.firstOrNull { sp ->
                    sp.name.lowercase(Locale.US).contains(targetPhrase) ||
                        targetPhrase.contains(sp.name.lowercase(Locale.US)) ||
                        sp.category.label.lowercase(Locale.US) == targetPhrase
                }
                if (matchedSpot != null) {
                    val updatedDays = trip.days.map { day ->
                        if ((explicitDayMatch == null || day.dayNumber == targetDayNum) && day.stops.any { it.spotId == matchedSpot.id }) {
                            SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = day.stops.filterNot { it.spotId == matchedSpot.id }),
                                spotMap,
                                trip.preferredTransport
                            )
                        } else day
                    }
                    return AiTripMutationResult(
                        updatedTrip = trip.copy(
                            days = updatedDays,
                            unplannedSpotIds = trip.unplannedSpotIds - matchedSpot.id
                        ),
                        replyMessage = makeMsg(
                            "Removed ${matchedSpot.name} from your ${trip.destination} itinerary and recalculated stop times.",
                            "Removed ${matchedSpot.name}"
                        )
                    )
                }
            }
        }

        // 4. Swap / Move Days or Rename Trip ("swap day 1 and day 2", "move Louvre to day 2", "rename trip to ...")
        val swapMatch = Regex("\\b(?:swap|switch)\\s+day\\s*(\\d+)\\s+(?:and|with|&)\\s+day\\s*(\\d+)\\b").find(lower)
        if (swapMatch != null) {
            val dA = swapMatch.groupValues[1].toIntOrNull()
            val dB = swapMatch.groupValues[2].toIntOrNull()
            val dayObjA = trip.days.find { it.dayNumber == dA }
            val dayObjB = trip.days.find { it.dayNumber == dB }
            if (dayObjA != null && dayObjB != null && dA != dB) {
                val swapped = trip.days.map { d ->
                    when (d.dayNumber) {
                        dA -> dayObjB.copy(dayNumber = dA)
                        dB -> dayObjA.copy(dayNumber = dB)
                        else -> d
                    }
                }
                return AiTripMutationResult(
                    updatedTrip = trip.copy(days = swapped),
                    replyMessage = makeMsg("Swapped Day $dA and Day $dB schedules in ${trip.destination}.", "Swapped Day $dA ↔ Day $dB")
                )
            }
        }

        val moveMatch = Regex("\\bmove\\s+(.+?)\\s+to\\s+day\\s*(\\d+)\\b").find(lower)
        if (moveMatch != null) {
            val queryName = moveMatch.groupValues[1].replace(Regex("^the\\s+"), "").trim()
            val destDay = moveMatch.groupValues[2].toIntOrNull()?.coerceIn(1, trip.days.size.coerceAtLeast(1)) ?: 1
            val foundSpot = existingTripSpots.firstOrNull {
                it.name.lowercase(Locale.US).contains(queryName) || queryName.contains(it.name.lowercase(Locale.US))
            }
            if (foundSpot != null) {
                val updatedDays = trip.days.map { day ->
                    when {
                        day.dayNumber == destDay -> {
                            val nextStops = if (day.stops.any { it.spotId == foundSpot.id }) day.stops
                            else day.stops + TripStop(foundSpot.id, durationMinutes = foundSpot.defaultDurationMinutes)
                            SmartLocationParser.recomputeDayTimeline(day.copy(stops = nextStops), spotMap, trip.preferredTransport)
                        }
                        day.stops.any { it.spotId == foundSpot.id } -> SmartLocationParser.recomputeDayTimeline(
                            day.copy(stops = day.stops.filterNot { it.spotId == foundSpot.id }),
                            spotMap,
                            trip.preferredTransport
                        )
                        else -> day
                    }
                }
                return AiTripMutationResult(
                    updatedTrip = trip.copy(days = updatedDays, unplannedSpotIds = trip.unplannedSpotIds - foundSpot.id),
                    replyMessage = makeMsg("Moved ${foundSpot.name} to Day $destDay and updated arrival times.", "Moved to Day $destDay")
                )
            }
        }

        val renameMatch = Regex("\\b(?:rename\\s+trip\\s+to|call\\s+this\\s+trip|title\\s+to)\\s+[\"']?(.+?)[\"']?$").find(rawTrimmed)
        if (renameMatch != null) {
            val newTitle = renameMatch.groupValues[1].trim()
            if (newTitle.isNotBlank()) {
                return AiTripMutationResult(
                    updatedTrip = trip.copy(title = newTitle),
                    replyMessage = makeMsg("Renamed your trip to \"$newTitle\".", "Renamed Trip")
                )
            }
        }

        // 5. Budget & Expense Natural Language Commands ("set budget to 2000", "spent $45 on ramen", "how much did I spend")
        if (lower.contains("budget") || lower.contains("expense") || Regex("\\b(spent|spend|cost|costs)\\b").containsMatchIn(lower)) {
            val amountMatch = Regex("([$€£¥])?\\s*(\\d+(?:\\.\\d{1,2})?)").find(rawTrimmed)
            val currencySym = amountMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: trip.budgetCurrency
            val numVal = amountMatch?.groupValues?.getOrNull(2)?.toDoubleOrNull()

            if (numVal != null && (lower.contains("set budget") || lower.contains("budget to") || lower.contains("budget of") || lower.startsWith("budget "))) {
                val updated = trip.copy(budgetLimit = numVal, budgetCurrency = currencySym)
                val spent = updated.expenses.sumOf { it.amount }
                return AiTripMutationResult(
                    updatedTrip = updated,
                    replyMessage = makeMsg(
                        "Set your ${trip.destination} trip budget to $currencySym${String.format(Locale.US, "%.0f", numVal)}. Current logged spend: $currencySym${String.format(Locale.US, "%.2f", spent)}.",
                        "Budget: $currencySym${String.format(Locale.US, "%.0f", numVal)}"
                    )
                )
            }

            if (numVal != null && (lower.contains("spent") || lower.contains("log ") || lower.contains("add expense") || lower.contains("paid"))) {
                val itemLabel = rawTrimmed
                    .replace(Regex("(?i)^(i\\s+)?(spent|paid|log|add\\s+expense)\\s*"), "")
                    .replace(Regex("([$€£¥])?\\s*\\d+(?:\\.\\d{1,2})?\\s*(on|for)?\\s*", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .replaceFirstChar { it.uppercase() }
                    .ifBlank { "Trip Expense" }
                val expCat = when {
                    lower.contains("flight") || lower.contains("air") -> ExpenseCategory.FLIGHTS
                    lower.contains("hotel") || lower.contains("stay") || lower.contains("airbnb") -> ExpenseCategory.LODGING
                    lower.contains("train") || lower.contains("metro") || lower.contains("uber") || lower.contains("taxi") -> ExpenseCategory.TRANSPORT
                    lower.contains("ticket") || lower.contains("museum") -> ExpenseCategory.ACTIVITIES
                    lower.contains("shop") || lower.contains("souvenir") -> ExpenseCategory.SHOPPING
                    else -> ExpenseCategory.FOOD
                }
                val newExp = TripExpense(
                    id = "exp_${UUID.randomUUID().toString().take(6)}",
                    title = itemLabel,
                    amount = numVal,
                    category = expCat
                )
                val updated = trip.copy(
                    budgetCurrency = currencySym,
                    expenses = listOf(newExp) + trip.expenses
                )
                val totalSpent = updated.expenses.sumOf { it.amount }
                return AiTripMutationResult(
                    updatedTrip = updated,
                    replyMessage = makeMsg(
                        "Logged $currencySym${String.format(Locale.US, "%.2f", numVal)} for \"$itemLabel\" (${expCat.label}). Total spent: $currencySym${String.format(Locale.US, "%.2f", totalSpent)}${if (updated.budgetLimit > 0) " of $currencySym${String.format(Locale.US, "%.0f", updated.budgetLimit)}" else ""}.",
                        "Logged Expense"
                    )
                )
            }

            val totalSpent = trip.expenses.sumOf { it.amount }
            val rem = if (trip.budgetLimit > 0) " (${trip.budgetCurrency}${String.format(Locale.US, "%.2f", trip.budgetLimit - totalSpent)} remaining of ${trip.budgetCurrency}${String.format(Locale.US, "%.0f", trip.budgetLimit)})" else ""
            return replyOnly(
                trip = trip,
                badge = "Budget Summary",
                text = "You've logged ${trip.expenses.size} expense(s) totaling ${trip.budgetCurrency}${String.format(Locale.US, "%.2f", totalSpent)}$rem. Say \"Set budget to $1500\" or \"Spent $28 on lunch\" anytime."
            )
        }

        // 6. Checklist / Packing Item Additions ("remind me to pack ...", "add passport to checklist")
        val checklistMatch = Regex("(?i)^(?:remind me to|add\\s+to\\s+checklist:?|pack)\\s+(.+)$").find(rawTrimmed)
            ?: Regex("(?i)^add\\s+(.+?)\\s+to\\s+(?:my\\s+)?(?:checklist|packing\\s+list)$").find(rawTrimmed)
        if (checklistMatch != null) {
            val itemText = checklistMatch.groupValues[1].trim().replaceFirstChar { it.uppercase() }
            if (itemText.isNotBlank()) {
                val added = TripChecklistItem("chk_${UUID.randomUUID().toString().take(6)}", itemText)
                return AiTripMutationResult(
                    updatedTrip = trip.copy(checklist = trip.checklist + added),
                    replyMessage = makeMsg("Added \"$itemText\" to your ${trip.destination} Trip Checklist.", "Checklist +1")
                )
            }
        }

        // 7. Weather, Packing, Currency, Plugs, Visa/Safety & Local Tips Intelligence
        val intelRegex = Regex("\\b(weather|forecast|rain|cold|warm|hot|temperature|pack|packing|plug|plugs|adapter|voltage|currency|money|cash|atm|tip|tips|tipping|local|etiquette|phrases|language)\\b")
        if (intelRegex.containsMatchIn(lower) && !lower.startsWith("add ")) {
            val intel = WorldPlacesService.fetchWeatherAndLocalIntel(refLat, refLng, trip.countryCode)
            val formattedTemp = UnitFormatters.formatTemp(intel.temperatureC, useCelsius)
            val tempPart = formattedTemp?.let { "$it (${intel.weatherSummary})" } ?: intel.weatherSummary
            val smartChecklistAdditions = buildList {
                add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Adapter: ${intel.plugText}"))
                if (intel.rainChancePercent >= 35) {
                    add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Compact travel umbrella (${intel.rainChancePercent}% rain chance)"))
                }
                add(TripChecklistItem("chk_${UUID.randomUUID().toString().take(5)}", "Payment prep: ${intel.currencyText}"))
            }.filter { cand -> trip.checklist.none { it.text.equals(cand.text, true) } }

            val updatedTrip = trip.copy(checklist = trip.checklist + smartChecklistAdditions)
            val text = buildString {
                append("Live local briefing for ${trip.destination}${if (trip.country.isNotBlank()) ", ${trip.country}" else ""}:\n")
                append("• Weather: $tempPart${if (intel.highLowText.isNotBlank()) " · ${intel.highLowText}" else ""} · Rain ${intel.rainChancePercent}%\n")
                append("• Currency & Cards: ${intel.currencyText}\n")
                append("• Power & Plugs: ${intel.plugText}\n")
                append("• Tipping Etiquette: ${intel.tippingText}")
                if (smartChecklistAdditions.isNotEmpty()) {
                    append("\n\nAdded ${smartChecklistAdditions.size} essentials to your Trip Checklist.")
                }
            }
            return AiTripMutationResult(
                updatedTrip = updatedTrip,
                replyMessage = makeMsg(text, "Live Local Intel + Checklist")
            )
        }

        // 8. Adjust Morning Start Time / Slow Mornings / Early Bird
        if (lower.contains("slow morning") || lower.contains("sleep in") || lower.contains("start later") ||
            lower.contains("start at") || lower.contains("begin at") || Regex("\\bearly\\s*(morning|start|bird)?\\b").containsMatchIn(lower)
        ) {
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
                h.coerceIn(6, 20) to m.coerceIn(0, 59)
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
                replyMessage = makeMsg(
                    "Updated $scopeText in ${trip.destination} to start at $formattedStart and recalculated all stop arrival times.",
                    "Starts at $formattedStart"
                )
            )
        }

        // 9. Add/Remove Days or Spread Out Pace
        if (lower.contains("more day") || lower.contains("add day") || lower.contains("add a day") ||
            lower.contains("extra day") || lower.contains("spread") || lower.contains("fewer stops") ||
            lower.contains("relax pace") || lower.contains("slower pace")
        ) {
            val requestedDays = Regex("(\\d+)\\s*day").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val newCount = (requestedDays ?: (trip.days.size + 1)).coerceIn(1, 21)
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
                replyMessage = makeMsg(
                    "Spread ${allSpotsInTrip.size} places across $newCount balanced days with 2-opt route ordering.",
                    "Re-paced across $newCount days"
                )
            )
        }

        // 10. Balance / Even Out Days & Fit Unplanned Spots
        if (lower.contains("even") || lower.contains("balance") || lower.contains("unplanned") || lower.contains("fit ")) {
            val allSpotsInTrip = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds)
                .distinct()
                .mapNotNull { spotMap[it] }
            val count = trip.days.size.coerceAtLeast(1)
            val balanced = SmartLocationParser.buildOptimizedDays(
                spots = allSpotsInTrip,
                dayCount = count,
                preferredTransport = trip.preferredTransport,
                startHour = trip.days.firstOrNull()?.startHour ?: 9
            )
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = balanced, unplannedSpotIds = emptyList()),
                replyMessage = makeMsg(
                    "Clustered all ${allSpotsInTrip.size} places geographically across $count day(s) and fitted unplanned spots into their closest neighborhood.",
                    "Balanced $count days"
                )
            )
        }

        // 11. Explicit Route Optimization Intent (ONLY when user actually asks to optimize/reorder/sort!)
        if (Regex("\\b(optimize|optimise|reorder|sort|shortest|uncross|zig-?zag|route|routes)\\b").containsMatchIn(lower) &&
            !lower.startsWith("add ") && !lower.startsWith("find ")
        ) {
            val optimizedDays = trip.days.map {
                SmartLocationParser.optimizeSingleDay(it, spotMap, trip.preferredTransport)
            }
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = optimizedDays),
                replyMessage = makeMsg(
                    "Ran 2-opt route optimization across ${optimizedDays.size} day(s) in ${trip.destination} to eliminate zig-zags and minimize travel time.",
                    "Optimized routes"
                )
            )
        }

        // 12. Switch Transport Mode (Walking / Transit / Driving) when user talks about getting around
        if ((lower.contains("switch to") || lower.contains("use ") || lower.contains("prefer ") || lower.contains("travel by") || lower.contains("mode")) &&
            (lower.contains("transit") || lower.contains("metro") || lower.contains("subway") || lower.contains("train") || lower.contains("drive") || lower.contains("car") || lower.contains("walk"))
        ) {
            val newMode = when {
                lower.contains("transit") || lower.contains("metro") || lower.contains("subway") || lower.contains("train") -> TransportMode.TRANSIT
                lower.contains("drive") || lower.contains("car") -> TransportMode.DRIVING
                else -> TransportMode.WALKING
            }
            val reTimed = trip.days.map {
                SmartLocationParser.optimizeSingleDay(it, spotMap, newMode)
            }
            return AiTripMutationResult(
                updatedTrip = trip.copy(days = reTimed, preferredTransport = newMode),
                replyMessage = makeMsg(
                    "Switched travel mode to ${newMode.label} and recalculated leg durations across all ${reTimed.size} day(s).",
                    "Mode: ${newMode.label}"
                )
            )
        }

        // 13. Specific Named Place OR Category Discovery ("Add Senso-ji to Day 1", "Find vegan ramen", "Where should I watch sunset?", "kid friendly activities", etc.)
        val memoryHint = when {
            userMemories.any { it.contains("vegan", true) } -> "vegan "
            userMemories.any { it.contains("vegetarian", true) } -> "vegetarian "
            userMemories.any { it.contains("halal", true) } -> "halal "
            userMemories.any { it.contains("gluten", true) } -> "gluten free "
            else -> ""
        }

        val categoryKeyword: String? = when {
            listOf("coffee", "cafe", "café", "espresso", "matcha", "latte", "roaster", "bakery", "pastry", "breakfast", "brunch").any { lower.contains(it) } -> "${memoryHint}specialty cafe"
            listOf("ramen", "sushi", "pizza", "pasta", "tapas", "tacos", "burger", "steak", "seafood", "gelato", "dessert", "dim sum", "curry", "bbq", "vegan", "vegetarian", "halal").any { lower.contains(it) } -> {
                val foodTerm = listOf("ramen", "sushi", "pizza", "pasta", "tapas", "tacos", "burger", "steak", "seafood", "gelato", "dessert", "dim sum", "curry", "bbq", "vegan", "vegetarian", "halal")
                    .first { lower.contains(it) }
                "$foodTerm restaurant"
            }
            listOf("dinner", "restaurant", "lunch", "food", "eat", "bistro", "dining", "foodie").any { lower.contains(it) } -> "${memoryHint}restaurant"
            listOf("museum", "art", "gallery", "exhibition", "history", "historical", "rainy", "indoor").any { lower.contains(it) } -> "museum"
            listOf("temple", "shrine", "cathedral", "church", "mosque", "palace", "castle").any { lower.contains(it) } -> {
                listOf("temple", "shrine", "cathedral", "church", "mosque", "palace", "castle").first { lower.contains(it) }
            }
            listOf("view", "viewpoint", "sunset", "sunrise", "skyline", "lookout", "observatory").any { lower.contains(it) } -> "viewpoint"
            listOf("park", "garden", "nature", "hike", "outdoor", "stroll", "beach", "lake").any { lower.contains(it) } -> "park garden"
            listOf("bar", "rooftop", "cocktail", "speakeasy", "nightlife", "drinks", "pub", "wine").any { lower.contains(it) } -> "cocktail bar"
            listOf("shop", "shopping", "market", "vintage", "thrift", "bookstore", "boutique", "mall", "souvenir").any { lower.contains(it) } -> "market shopping"
            listOf("hotel", "stay", "hostel", "ryokan", "resort").any { lower.contains(it) } -> "boutique hotel"
            listOf("kid", "family", "aquarium", "zoo", "theme park", "amusement").any { lower.contains(it) } -> "attraction"
            listOf("fill", "discover", "suggest", "hidden gem", "more spots", "recommend", "highlights", "must see", "things to do", "what to do", "where should").any { lower.contains(it) } -> "landmark attraction"
            else -> null
        }

        // Extract specific named venue if the user wrote e.g. "Add Eiffel Tower to Day 2" or "Include Shibuya Sky"
        val extractedCustomPlaceQuery = rawTrimmed
            .replace(Regex("(?i)^(?:please\\s+)?(?:can\\s+you\\s+)?(?:add|include|put|find|search\\s+for|look\\s+up|visit|go\\s+to|schedule)\\s+"), "")
            .replace(Regex("(?i)\\s+(?:to|on|for|in)\\s+day\\s*\\d+.*$"), "")
            .replace(Regex("(?i)\\s+in\\s+${Regex.escape(trip.destination)}$"), "")
            .trim()
            .takeIf { it.length in 3..55 && categoryKeyword == null }

        val effectiveSearchQuery = categoryKeyword ?: extractedCustomPlaceQuery
        if (effectiveSearchQuery != null) {
            val alreadyIds = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds).toSet()
            val alreadyNames = existingTripSpots.map { it.name.lowercase(Locale.US) }.toSet()

            val liveResults = if (effectiveSearchQuery == "landmark attraction") {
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
                    desiredCount = 8
                )
            } else {
                val queryWithCity = if (effectiveSearchQuery.contains(trip.destination, true)) {
                    effectiveSearchQuery
                } else {
                    "$effectiveSearchQuery ${trip.destination}"
                }
                val direct = WorldPlacesService.searchPlacesWorldwide(
                    query = queryWithCity,
                    biasLat = refLat.takeIf { it != 0.0 },
                    biasLng = refLng.takeIf { it != 0.0 },
                    sourceType = SourceType.EXPLORE,
                    sourceTitle = "Ask Relax · ${trip.destination}",
                    limit = 10
                )
                if (direct.isNotEmpty()) direct else WorldPlacesService.discoverRealSpotsForCity(
                    destination = DestinationOption(
                        city = trip.destination,
                        country = trip.country,
                        countryCode = trip.countryCode,
                        lat = refLat,
                        lng = refLng,
                        coverUrl = trip.coverUrl
                    ),
                    vibes = listOf(effectiveSearchQuery),
                    desiredCount = 6
                )
            }

            val desiredTake = when {
                extractedCustomPlaceQuery != null -> 1
                lower.contains("fill") || lower.contains("more") || lower.contains("highlights") -> 3
                else -> 2
            }

            val freshPicks = liveResults
                .filter { sp ->
                    sp.id !in alreadyIds &&
                        sp.name.lowercase(Locale.US) !in alreadyNames &&
                        (trip.countryCode.isBlank() || sp.countryCode.isBlank() || sp.countryCode.equals(trip.countryCode, true) ||
                            (refLat != 0.0 && SmartLocationParser.haversineMeters(refLat, refLng, sp.lat, sp.lng) < 150_000))
                }
                .take(desiredTake)

            if (freshPicks.isNotEmpty()) {
                freshPicks.forEach { spotMap[it.id] = it }
                val baseDays = trip.days.ifEmpty {
                    listOf(TripDay(dayNumber = 1, areaTitle = trip.destination, startHour = 9))
                }
                val isMorningItem = effectiveSearchQuery.contains("cafe") || lower.contains("breakfast") || lower.contains("morning")
                val updatedDays = baseDays.map { day ->
                    if (day.dayNumber == targetDayNum) {
                        val newStops = if (isMorningItem) {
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
                    replyMessage = makeMsg(
                        "Found and added $names in ${trip.destination} to Day $targetDayNum, then updated your Day $targetDayNum route order.",
                        "Added ${freshPicks.size} spot(s) to Day $targetDayNum"
                    )
                )
            } else {
                return replyOnly(
                    trip = trip,
                    badge = "No Match Found",
                    text = "I couldn't find a new verified match for \"$effectiveSearchQuery\" near ${trip.destination} that isn't already in your trip. Try naming a specific venue, neighborhood, or cuisine (e.g. \"Add a bakery to Day 1\")."
                )
            }
        }

        // 14. Helpful Conversational Fallback (NEVER blindly run 2-opt when the user asked something unrelated!)
        return replyOnly(
            trip = trip,
            badge = "Ask Relax",
            text = "I want to make sure I get that right for your ${trip.destination} trip! You can ask me to:\n" +
                "• Find or add any place: \"Add <Place Name> to Day 1\" or \"Suggest rooftop bars\"\n" +
                "• Edit your schedule: \"Start Day 1 at 10 AM\", \"Move <Spot> to Day 2\", \"Remove <Spot>\", or \"Optimize routes\"\n" +
                "• Manage trip details: \"Set budget to $1200\", \"Spent $35 on dinner\", \"Add umbrella to checklist\", or \"Weather & local tips\""
        )
    }

    private fun makeMsg(text: String, badge: String?): AssistantMessage = AssistantMessage(
        id = "ai_${UUID.randomUUID().toString().take(6)}",
        isUser = false,
        text = text,
        actionBadge = badge
    )

    private fun replyOnly(trip: Trip, badge: String?, text: String): AiTripMutationResult = AiTripMutationResult(
        updatedTrip = trip,
        newlyDiscoveredSpots = emptyList(),
        replyMessage = makeMsg(text, badge)
    )
}
