package travel.rhyme.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import travel.rhyme.app.model.*
import java.util.Locale
import kotlin.math.*

object SmartLocationParser {

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        if (abs(lat1 - lat2) < 1e-6 && abs(lon1 - lon2) < 1e-6) return 0
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2))
            .coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return (r * c).roundToInt().coerceAtLeast(0)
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

    /**
     * Real, non-template place & location extractor:
     * Reads the actual URL metadata (oEmbed/OpenGraph/Maps URL), video caption, OCR text, or notes,
     * identifies the exact geographic context & venue candidates, and geocodes every real place onto the map.
     */
    suspend fun extractSpotsFromAnyInput(
        rawInput: String,
        sourceType: SourceType,
        geoData: BundledGeoData,
        existingCatalog: List<Spot> = emptyList()
    ): Pair<String, List<Spot>> = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return@withContext "Imported Places" to emptyList()

        val isUrl = trimmed.contains("http://", true) ||
            trimmed.contains("https://", true) ||
            trimmed.contains("tiktok.com", true) ||
            trimmed.contains("instagram.com", true) ||
            trimmed.contains("maps.app.goo.gl", true) ||
            trimmed.contains("google.com/maps", true) ||
            trimmed.contains("youtube.com", true) ||
            trimmed.contains("youtu.be", true)

        var effectiveTitle = "Imported from ${sourceType.displayName}"
        var effectiveSourceType = sourceType
        var sourceUrl = ""
        var analysisText = trimmed
        var explicitLat: Double? = null
        var explicitLng: Double? = null
        var postThumbUrl = ""
        var taggedPoiName = ""
        var taggedPoiCity = ""

        if (isUrl) {
            val normalizedUrl = if (trimmed.startsWith("http", true)) trimmed else "https://$trimmed"
            val post = SocialMediaService.fetchPostMetadataFromUrl(normalizedUrl)
            effectiveSourceType = post.sourceType
            effectiveTitle = post.title.ifBlank { "Saved from ${post.sourceType.displayName}" }
            sourceUrl = post.resolvedUrl
            analysisText = listOf(post.title, post.description).filter { it.isNotBlank() }.distinct().joinToString("\n")
            explicitLat = post.explicitLat
            explicitLng = post.explicitLng
            postThumbUrl = post.thumbnailUrl
            taggedPoiName = post.taggedPoiName
            taggedPoiCity = post.taggedPoiCity
        }

        val extracted = LinkedHashMap<String, Spot>()

        // 1. If a Google Maps link contained exact @lat,lng coordinates, geocode that exact pin first!
        if (explicitLat != null && explicitLng != null) {
            val directSpot = if (effectiveTitle.isNotBlank() && !effectiveTitle.contains("Google Maps", true)) {
                WorldPlacesService.searchPlacesWorldwide(
                    query = effectiveTitle,
                    biasLat = explicitLat,
                    biasLng = explicitLng,
                    sourceType = effectiveSourceType,
                    sourceTitle = effectiveTitle,
                    limit = 3
                ).firstOrNull() ?: WorldPlacesService.reverseGeocodeSpot(explicitLat, explicitLng)
            } else {
                WorldPlacesService.reverseGeocodeSpot(explicitLat, explicitLng)
            }
            extracted[directSpot.name.lowercase(Locale.US)] = directSpot.copy(
                imageUrl = directSpot.imageUrl.ifBlank { postThumbUrl },
                sourceType = effectiveSourceType,
                sourceTitle = effectiveTitle,
                sourceUrl = sourceUrl
            )
        }

        // 2. Detect geographic city/country anchor from the actual text, POI city, or hashtags
        val contextDestination = detectRealGeographicContext(
            text = if (taggedPoiCity.isNotBlank()) "$taggedPoiCity\n$analysisText" else analysisText,
            geoData = geoData
        )

        // 2b. If the social post had an explicit tagged POI location (TikTok POI / Instagram Location tag), geocode it first!
        if (taggedPoiName.isNotBlank()) {
            val poiQuery = if (taggedPoiCity.isNotBlank() && !taggedPoiName.contains(taggedPoiCity, true)) {
                "$taggedPoiName $taggedPoiCity"
            } else if (contextDestination != null && !taggedPoiName.contains(contextDestination.city, true)) {
                "$taggedPoiName ${contextDestination.city}"
            } else {
                taggedPoiName
            }
            val poiHit = WorldPlacesService.searchPlacesWorldwide(
                query = poiQuery,
                biasLat = contextDestination?.lat,
                biasLng = contextDestination?.lng,
                sourceType = effectiveSourceType,
                sourceTitle = effectiveTitle,
                limit = 4,
                strictVenueMatch = false
            ).firstOrNull { hit ->
                contextDestination == null ||
                    contextDestination.countryCode.isBlank() ||
                    hit.countryCode.equals(contextDestination.countryCode, true) ||
                    haversineMeters(contextDestination.lat, contextDestination.lng, hit.lat, hit.lng) < 300_000
            }
            if (poiHit != null) {
                extracted[poiHit.name.lowercase(Locale.US)] = poiHit.copy(
                    imageUrl = poiHit.imageUrl.ifBlank { postThumbUrl },
                    sourceType = effectiveSourceType,
                    sourceTitle = effectiveTitle,
                    sourceUrl = sourceUrl
                )
            }
        }

        // 3. Extract candidate venue/place names from lines, inline lists, lowercase venue phrases, proper nouns, and hashtags
        val candidates = extractPlaceCandidates(analysisText)
        if (candidates.headerTitle != null && !isUrl) {
            effectiveTitle = candidates.headerTitle
        }

        for (candidate in candidates.placeQueries.take(12)) {
            // Check user's already-saved spots first for exact match
            val localMatch = existingCatalog.firstOrNull {
                it.name.equals(candidate, true) &&
                    (contextDestination == null || it.city.equals(contextDestination.city, true))
            }
            if (localMatch != null) {
                extracted[localMatch.name.lowercase(Locale.US)] = localMatch.copy(
                    sourceType = effectiveSourceType,
                    sourceTitle = effectiveTitle,
                    sourceUrl = sourceUrl.ifBlank { localMatch.sourceUrl }
                )
                continue
            }

            // Query real worldwide geocoder scoped to the detected city/country if known
            val contextLoc = contextDestination?.city.orEmpty()
            val scopedQuery = if (contextLoc.isNotBlank() && !candidate.contains(contextLoc, true)) {
                "$candidate $contextLoc"
            } else {
                candidate
            }

            val hits = WorldPlacesService.searchPlacesWorldwide(
                query = scopedQuery,
                biasLat = contextDestination?.lat,
                biasLng = contextDestination?.lng,
                sourceType = effectiveSourceType,
                sourceTitle = effectiveTitle,
                limit = 6,
                strictVenueMatch = isUrl || sourceType == SourceType.SCREENSHOT
            )
            val isCountryOnlyContext = contextDestination != null &&
                contextDestination.city.equals(contextDestination.country, true)
            // Never accept a cross-continent random match when the post's city/country is known!
            val best = if (contextDestination != null && contextDestination.countryCode.isNotBlank()) {
                hits.firstOrNull { hit ->
                    hit.countryCode.equals(contextDestination.countryCode, true) ||
                        (!isCountryOnlyContext && haversineMeters(contextDestination.lat, contextDestination.lng, hit.lat, hit.lng) < 250_000)
                }
            } else {
                hits.firstOrNull()
            }

            if (best != null) {
                val key = best.name.lowercase(Locale.US)
                if (key !in extracted) {
                    extracted[key] = best.copy(
                        imageUrl = best.imageUrl.ifBlank { postThumbUrl },
                        sourceType = effectiveSourceType,
                        sourceTitle = effectiveTitle,
                        sourceUrl = sourceUrl
                    )
                }
            }
        }

        // 4. For plain Notes (non-URL) where the user only typed a city name (e.g. "Weekend in Bruges"),
        //    offer real landmarks in that city—NEVER dump unrelated city landmarks on social video URLs!
        if (extracted.isEmpty() && contextDestination != null && !isUrl) {
            val cityRealSpots = WorldPlacesService.discoverRealSpotsForCity(
                destination = contextDestination,
                vibes = listOf(inferCategory(analysisText).label),
                desiredCount = 6
            )
            for (sp in cityRealSpots) {
                extracted[sp.name.lowercase(Locale.US)] = sp.copy(
                    sourceType = effectiveSourceType,
                    sourceTitle = effectiveTitle,
                    sourceUrl = sourceUrl
                )
            }
        }

        // 5. Last-chance direct venue search on cleaned title ONLY if it isn't a conversational sentence
        if (extracted.isEmpty()) {
            val cleanedTitle = effectiveTitle
                .replace(Regex("#\\S+"), "")
                .replace(Regex("(?i)\\b(tiktok|instagram|youtube|shorts|reel|reels)\\b"), "")
                .trim()
            if (cleanedTitle.length in 3..48 && !isGenericStopSentence(cleanedTitle)) {
                val directHits = WorldPlacesService.searchPlacesWorldwide(
                    query = if (contextDestination != null && !cleanedTitle.contains(contextDestination.city, true)) {
                        "$cleanedTitle ${contextDestination.city}"
                    } else cleanedTitle,
                    biasLat = contextDestination?.lat,
                    biasLng = contextDestination?.lng,
                    sourceType = effectiveSourceType,
                    sourceTitle = effectiveTitle,
                    limit = 4,
                    strictVenueMatch = true
                ).filter { hit ->
                    contextDestination == null ||
                        contextDestination.countryCode.isBlank() ||
                        hit.countryCode.equals(contextDestination.countryCode, true) ||
                        haversineMeters(contextDestination.lat, contextDestination.lng, hit.lat, hit.lng) < 250_000
                }
                for (sp in directHits) {
                    extracted[sp.name.lowercase(Locale.US)] = sp.copy(
                        imageUrl = sp.imageUrl.ifBlank { postThumbUrl },
                        sourceUrl = sourceUrl
                    )
                }
            }
        }

        effectiveTitle to extracted.values.toList()
    }

    private data class CandidateParseResult(
        val headerTitle: String?,
        val placeQueries: List<String>
    )

    private fun extractPlaceCandidates(text: String): CandidateParseResult {
        // Split inline numbered lists, emoji pins, and YouTube timestamps into distinct lines first!
        val normalizedBlock = text
            .replace(Regex("(?:📍|📌|✦|✨|👉|➡️|•|▪️)\\s*"), "\n📍 ")
            .replace(Regex("(?<=\\s)(\\d{1,2}[.)])\\s+"), "\n$1 ")
            .replace(Regex("(?m)^\\s*\\d{1,2}:\\d{2}(?::\\d{2})?\\s*[-–—]?\\s*"), "\n📍 ")
            .replace(" | ", "\n")
            .replace(" // ", "\n")

        val rawLines = normalizedBlock.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        var header: String? = null
        val queries = LinkedHashSet<String>()

        // 1. Explicit pin markers in captions & OCR: "📍 Cafe de Flore" or "📍Shibuya Sky, Tokyo"
        Regex("(?:📍|📌)\\s*([^\\n#|•]{3,60})").findAll(normalizedBlock).forEach { m ->
            val p = cleanCandidatePhrase(
                m.groupValues[1]
                    .substringBefore(" - ")
                    .substringBefore(" – ")
                    .substringBefore(" — ")
                    .replace(Regex("#\\S+"), "")
            )
            if (p.length >= 3 && !isGenericStopSentence(p)) queries.add(p)
        }

        // 2. Quoted venue names in captions: e.g. 'called "L'As du Fallafel"' or '"Ichiran Shibuya"'
        Regex("[\"“]([A-Za-zÀ-öø-ÿ0-9'’&.\\-\\s]{3,44})[\"”]").findAll(text).forEach { m ->
            val p = cleanCandidatePhrase(m.groupValues[1])
            if (p.length >= 3 && !isGenericStopSentence(p)) queries.add(p)
        }

        // 3. Structured bulleted or numbered lines (Notes, IG/TikTok list captions, OCR screenshots)
        rawLines.forEachIndexed { idx, line ->
            val stripped = line.replace(Regex("^(?:📍|📌|[•\\-*✦→]|\\d+[.)]|Day\\s*\\d+[:\\-]?)\\s*", RegexOption.IGNORE_CASE), "").trim()
            if (idx == 0 && rawLines.size > 1 &&
                (stripped.contains("trip", true) || stripped.contains("guide", true) || stripped.contains("list", true) || stripped.contains("places", true) || stripped.contains("itinerary", true))
            ) {
                header = stripped
                return@forEachIndexed
            }
            if (stripped.length in 3..72 && !stripped.startsWith("http", true)) {
                val venuePart = stripped
                    .substringBefore(" - ")
                    .substringBefore(" – ")
                    .substringBefore(" — ")
                    .substringBefore(" (")
                    .replace(Regex("#\\S+"), "")
                    .trim()
                val cleaned = cleanCandidatePhrase(venuePart)
                if (cleaned.length in 3..58 && !isGenericStopSentence(cleaned)) {
                    queries.add(cleaned)
                }
            }
        }

        // 4. Extract multi-word capitalized venue phrases inside paragraph captions (e.g. "visited Senso-ji Temple and Meiji Shrine")
        val properNounRegex = Regex("\\b([A-ZÀ-ÖØ-Þ][A-Za-zÀ-öø-ÿ'’-]+(?:\\s+(?:de|del|di|da|la|le|les|du|des|of|the|&|[A-ZÀ-ÖØ-Þ][A-Za-zÀ-öø-ÿ'’-]+)){1,4})\\b")
        properNounRegex.findAll(text).forEach { m ->
            val phrase = cleanCandidatePhrase(m.groupValues[1])
            if (phrase.length in 4..50 && !isGenericStopSentence(phrase)) {
                queries.add(phrase)
            }
        }

        // 5. Lowercase/casual social caption patterns: "at <venue>", "called <venue>", or "<name> cafe/ramen/market/temple/beach..."
        val venueSuffixRegex = Regex(
            "\\b([a-zA-ZÀ-öø-ÿ0-9'’-]{2,22}(?:\\s+[a-zA-ZÀ-öø-ÿ0-9'’-]{2,22}){0,3}\\s+(?:cafe|café|coffee|roastery|bakery|patisserie|boulangerie|ramen|sushi|izakaya|bistro|trattoria|osteria|gelateria|restaurant|market|mercato|temple|shrine|palace|museum|gallery|park|garden|gardens|beach|cove|waterfall|falls|tower|bridge|square|plaza|piazza|cathedral|basilica|castle|viewpoint|lookout|observatory|bar|speakeasy|rooftop|hotel|ryokan))\\b",
            RegexOption.IGNORE_CASE
        )
        venueSuffixRegex.findAll(text).forEach { m ->
            val phrase = cleanCandidatePhrase(m.groupValues[1])
            if (phrase.length in 5..52 && !isGenericStopSentence(phrase)) {
                queries.add(phrase)
            }
        }

        val prepRegex = Regex("\\b(?:at|called|named|visit|visiting|try|tried)\\s+([A-Za-zÀ-öø-ÿ0-9'’&-]{3,24}(?:\\s+[A-Za-zÀ-öø-ÿ0-9'’&-]{2,24}){0,3})(?=[,.!?;\\n#]|\\s+(?:in|for|and|is|was|on|with)\\b|$)", RegexOption.IGNORE_CASE)
        prepRegex.findAll(text).forEach { m ->
            val phrase = cleanCandidatePhrase(m.groupValues[1])
            if (phrase.length in 4..46 && !isGenericStopSentence(phrase)) {
                queries.add(phrase)
            }
        }

        // 6. Landmark & venue hashtags (e.g. #shibuyasky, #cafedeflore, #boroughmarket, #sensoji)
        val ignoredHashtags = setOf(
            "fyp", "foryou", "foryoupage", "viral", "trending", "travel", "traveltiktok", "traveltok",
            "wanderlust", "vacation", "holiday", "explore", "adventure", "foodie", "foodtiktok",
            "vlog", "travelvlog", "itinerary", "travelguide", "hiddengem", "hiddengems", "mustvisit",
            "shorts", "reels", "tiktok", "instagram", "capcut", "aesthetic", "bucketlist", "europetravel",
            "japantravel", "italytravel", "solotravel", "traveltips", "places", "placestovisit"
        )
        Regex("#([A-Za-z0-9_]{5,30})").findAll(text).forEach { m ->
            val rawTag = m.groupValues[1]
            if (rawTag.lowercase(Locale.US) !in ignoredHashtags) {
                val spaced = rawTag
                    .replace("_", " ")
                    .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                    .replace(Regex("(?i)(cafe|market|temple|shrine|tower|beach|park|palace|museum|sky|bridge|falls|island|square|garden|castle|hotel)$"), " $1")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (spaced.length >= 5 && !isGenericStopSentence(spaced)) {
                    queries.add(spaced)
                }
            }
        }

        return CandidateParseResult(header, queries.toList())
    }

    private fun cleanCandidatePhrase(s: String): String {
        return s.replace(Regex("^(?:\\d{1,2}[.):\\-]\\s*)+"), "")
            .replace(Regex("^[#@.,:;!?()\\[\\]\"'“”‘’]+|[.,:;!?()\\[\\]\"'“”‘’]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isGenericStopSentence(s: String): Boolean {
        val lower = s.lowercase(Locale.US)
        val genericExact = setOf(
            "tiktok", "tiktok make your day", "make your day", "instagram", "youtube", "google maps",
            "share", "follow", "subscribe", "part one", "part two", "travel guide", "must visit",
            "hidden gems", "hidden gem", "things to do", "read more", "save this", "link in bio", "for you",
            "all saved places", "private list", "watch till the end", "wait for it", "best places",
            "my favorite", "day in my life", "imported social post", "original sound", "original audio",
            "travel bucket list", "bucket list", "places to visit", "top places", "food guide", "city guide"
        )
        if (lower in genericExact) return true
        val words = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 7) return true

        val conversationalFirstWords = setOf(
            "this", "that", "these", "those", "here", "there", "when", "where", "what", "why", "how",
            "you", "your", "our", "my", "we", "they", "i", "im", "i'm", "ive", "i've", "dont", "don't",
            "never", "always", "every", "best", "top", "most", "literally", "honestly", "actually",
            "pov", "save", "follow", "watch", "wait", "comment", "share", "send", "tag"
        )
        if (words.first() in conversationalFirstWords && words.size >= 3) return true

        // Reject single generic words that are not specific venue names
        val singleWordGeneric = setOf(
            "best", "most", "good", "love", "view", "views", "food", "coffee", "matcha",
            "dinner", "lunch", "brunch", "breakfast", "hotel", "beach", "park", "cafe",
            "restaurant", "museum", "market", "temple", "shrine", "sunset", "sunrise",
            "morning", "night", "today", "secret", "hidden", "viral", "famous", "popular",
            "cheap", "free", "local", "guide", "trip", "vlog", "reel", "shorts", "travel",
            "vacation", "holiday", "itinerary", "places", "spots", "recommendations", "recs"
        )
        if (words.size == 1 && words[0] in singleWordGeneric) return true

        // Reject conversational / CTA social caption sentences
        val ctaPatterns = listOf(
            "follow ", "follow@", "save this", "save for", "send this", "share this", "tag ",
            "comment ", "dm me", "link in", "subscribe", "watch till", "watch until", "wait till",
            "wait until", "wait for", "part 1", "part 2", "part 3", "episode ", "pov:", "pov ",
            "you need", "you have to", "you must", "must try", "must see", "dont miss", "don't miss",
            "dont walk", "don't walk", "things to", "places to", "where to", "what i ate",
            "how to ", "how much", "why you", "come with me", "spend a day", "worth the hype",
            "in my life", "on a budget", "for your next", "before you go", "if you visit", "if you're in"
        )
        if (ctaPatterns.any { lower.contains(it) }) return true
        return false
    }

    private val AMBIGUOUS_CITY_WORDS = setOf(
        "mobile", "split", "nice", "bath", "reading", "best", "most",
        "tours", "orange", "deal", "sale", "bury", "march", "springs", "young"
    )

    private suspend fun detectRealGeographicContext(
        text: String,
        geoData: BundledGeoData
    ): DestinationOption? {
        val lower = text.lowercase(Locale.US)

        if (Regex("\\bsydney\\b").containsMatchIn(lower) && !lower.contains("nova scotia")) {
            return DestinationOption(
                city = "Sydney",
                subtitle = "Australia",
                country = "Australia",
                countryCode = "AU",
                lat = -33.8688,
                lng = 151.2093,
                coverUrl = geoData.resolvePlaceBanner("Sydney", "AU")
            )
        }

        // Check hashtags & words against our 3,040 world cities first (prefer longer city names first)
        val cityMatch = geoData.worldCities
            .asSequence()
            .filter { it.city.length >= 4 }
            .sortedByDescending { it.city.length }
            .firstOrNull { item ->
                val cleanCity = item.city.substringBefore(" (").trim()
                val cityLower = cleanCity.lowercase(Locale.US)
                if (cityLower.length < 4) return@firstOrNull false
                val tagForm = "#${cityLower.replace(" ", "")}"
                if (lower.contains(tagForm)) return@firstOrNull true
                if (cityLower in AMBIGUOUS_CITY_WORDS) {
                    Regex("\\b(?:in|visit|visiting|to)\\s+${Regex.escape(cleanCity)}\\b").containsMatchIn(text)
                } else {
                    Regex("\\b${Regex.escape(cityLower)}\\b").containsMatchIn(lower)
                }
            }

        if (cityMatch != null) {
            val cleanCity = cityMatch.city.substringBefore(" (").trim()
            val countryName = GeoAssetsLoader.countryNameForIso2(cityMatch.countryCode)
            return DestinationOption(
                city = cleanCity,
                subtitle = countryName,
                country = countryName,
                countryCode = cityMatch.countryCode,
                lat = cityMatch.lat,
                lng = cityMatch.lng,
                coverUrl = geoData.resolvePlaceBanner(cleanCity, cityMatch.countryCode)
            )
        }

        // Check "in <Location>" pattern via live Photon geocoder (catches towns/islands/regions like "in Positano" or "in Lofoten")
        val inMatch = Regex("\\b(?:in|visit|visiting|around|explore|exploring)\\s+([A-Z][A-Za-zÀ-öø-ÿ]+(?:\\s+[A-Z][A-Za-zÀ-öø-ÿ]+)?)").find(text)
        if (inMatch != null) {
            val placeName = inMatch.groupValues[1].trim()
            if (!isGenericStopSentence(placeName)) {
                val live = WorldPlacesService.searchCitiesAndTownsWorldwide(placeName, geoData, limit = 2).firstOrNull()
                if (live != null) return live
            }
        }

        // Country-level fallback when video mentions a country (e.g. "#japan", "in Italy") without naming a city yet
        val countryMatch = geoData.countryPolygons.firstOrNull { poly ->
            poly.name.length >= 4 &&
                (lower.contains("#${poly.name.lowercase(Locale.US).replace(" ", "")}") ||
                    Regex("\\b${Regex.escape(poly.name.lowercase(Locale.US))}\\b").containsMatchIn(lower))
        }
        if (countryMatch != null) {
            return DestinationOption(
                city = countryMatch.name,
                subtitle = countryMatch.name,
                country = countryMatch.name,
                countryCode = countryMatch.iso2,
                lat = countryMatch.centerLat,
                lng = countryMatch.centerLng,
                coverUrl = geoData.resolvePlaceBanner(countryMatch.name, countryMatch.iso2)
            )
        }

        // Check hashtags like #positano #amalficoast #banff
        val tags = Regex("#([a-zA-Z]{4,24})").findAll(text).map {
            it.groupValues[1].replace(Regex("(?i)(travel|food|guide|vlog|trip|spots|reels|tiktok)$"), "")
        }.filter { it.length >= 4 && !isGenericStopSentence(it) }.toList()

        for (tag in tags.take(3)) {
            val live = WorldPlacesService.searchCitiesAndTownsWorldwide(tag, geoData, limit = 1).firstOrNull()
            if (live != null) return live
        }

        return null
    }

    private val CAFE_REGEX = Regex("\\b(cafe|café|coffee|espresso|bakery|boulangerie|boulanger|tea\\s*house|matcha|gelato|pastry|roaster|roastery|patisserie)\\b", RegexOption.IGNORE_CASE)
    private val RESTAURANT_REGEX = Regex("\\b(sushi|ramen|pizza|pasta|bistro|restaurant|steak|steakhouse|tapas|trattoria|osteria|eats|dining|dinner|lunch|brunch|izakaya|taco|tacos|noodle|noodles|kitchen|grill|bbq)\\b", RegexOption.IGNORE_CASE)
    private val HOTEL_REGEX = Regex("\\b(hotel|palace|resort|hostel|airbnb|ryokan|villa|lodge|boutique\\s+stay|inn)\\b", RegexOption.IGNORE_CASE)
    private val MUSEUM_REGEX = Regex("\\b(museum|louvre|gallery|exhibition|art\\s+center|art\\s+museum)\\b", RegexOption.IGNORE_CASE)
    private val PARKS_REGEX = Regex("\\b(park|garden|gardens|terrace|beach|forest|nature|trail|hike|waterfall|lake|mountain|cliff|canyon|coast|viewpoint|lookout)\\b", RegexOption.IGNORE_CASE)
    private val SHOPPING_REGEX = Regex("\\b(market|mercato|shop|shopping|boutique|mall|bazaar|vintage|store|arcade)\\b", RegexOption.IGNORE_CASE)
    private val BAR_REGEX = Regex("\\b(bar|pub|rooftop|club|wine\\s*bar|cocktail|cocktails|speakeasy|brewery|tavern)\\b", RegexOption.IGNORE_CASE)
    private val AIRPORT_REGEX = Regex("\\b(airport|terminal|aerodrome)\\b", RegexOption.IGNORE_CASE)

    fun inferCategory(text: String): SpotCategory {
        return when {
            RESTAURANT_REGEX.containsMatchIn(text) -> SpotCategory.RESTAURANT
            CAFE_REGEX.containsMatchIn(text) -> SpotCategory.CAFE
            HOTEL_REGEX.containsMatchIn(text) -> SpotCategory.HOTEL
            MUSEUM_REGEX.containsMatchIn(text) -> SpotCategory.MUSEUM
            PARKS_REGEX.containsMatchIn(text) -> SpotCategory.PARKS
            SHOPPING_REGEX.containsMatchIn(text) -> SpotCategory.SHOPPING
            BAR_REGEX.containsMatchIn(text) -> SpotCategory.BAR
            AIRPORT_REGEX.containsMatchIn(text) -> SpotCategory.AIRPORT
            else -> SpotCategory.ATTRACTIONS
        }
    }

    fun buildOptimizedDays(
        spots: List<Spot>,
        dayCount: Int,
        preferredTransport: TransportMode = TransportMode.WALKING,
        startHour: Int = 9
    ): List<TripDay> {
        val safeDays = dayCount.coerceIn(1, 21)
        if (spots.isEmpty()) {
            return (1..safeDays).map { d ->
                TripDay(dayNumber = d, areaTitle = "Day $d", startHour = startHour)
            }
        }

        // Principal-axis geographic sort + balanced day clustering + 2-opt TSP route uncrossing
        val latSpan = (spots.maxOf { it.lat } - spots.minOf { it.lat }).absVal()
        val lngSpan = (spots.maxOf { it.lng } - spots.minOf { it.lng }).absVal()
        val geoSorted = if (latSpan >= lngSpan) {
            spots.sortedBy { it.lat }
        } else {
            spots.sortedBy { it.lng }
        }

        val perDay = ceil(geoSorted.size.toDouble() / safeDays).toInt().coerceAtLeast(1)
        val chunks = geoSorted.chunked(perDay)

        return (1..safeDays).map { d ->
            val daySpots = chunks.getOrNull(d - 1).orEmpty()
            val ordered = twoOptOrder(nearestNeighborOrder(daySpots))
            val areaTitle = if (ordered.isNotEmpty()) {
                val primaryCity = ordered.groupingBy { it.city }.eachCount().maxByOrNull { it.value }?.key ?: ordered.first().city
                val leadSpot = ordered.first().name
                if (ordered.size == 1) primaryCity else "$primaryCity · Near $leadSpot"
            } else {
                "Open Exploration"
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

    private fun Double.absVal(): Double = kotlin.math.abs(this)

    fun optimizeSingleDay(
        day: TripDay,
        spotMap: Map<String, Spot>,
        preferredTransport: TransportMode
    ): TripDay {
        val spots = day.stops.mapNotNull { spotMap[it.spotId] }
        if (spots.isEmpty()) return day
        val existingBySpotId = day.stops.associateBy { it.spotId }
        val ordered = if (spots.size == 1) spots else twoOptOrder(nearestNeighborOrder(spots))
        val reorderedStops = ordered.map { sp ->
            existingBySpotId[sp.id] ?: TripStop(spotId = sp.id, durationMinutes = sp.defaultDurationMinutes)
        }
        return recomputeDayTimeline(
            day = day.copy(stops = reorderedStops),
            spotMap = spotMap,
            preferredTransport = preferredTransport
        )
    }

    fun recomputeDayTimeline(
        day: TripDay,
        spotMap: Map<String, Spot>,
        preferredTransport: TransportMode
    ): TripDay {
        val stopsWithSpots = day.stops.mapNotNull { st -> spotMap[st.spotId]?.let { st to it } }
        var cursorMinutes = day.startHour * 60 + day.startMinute
        val recomputed = stopsWithSpots.mapIndexed { index, (existingStop, spot) ->
            val nextSpot = stopsWithSpots.getOrNull(index + 1)?.second
            val distMeters = if (nextSpot != null) {
                haversineMeters(spot.lat, spot.lng, nextSpot.lat, nextSpot.lng)
            } else 0
            val mode = when {
                nextSpot == null -> existingStop.transportToNext
                distMeters > 2600 && preferredTransport == TransportMode.WALKING -> TransportMode.TRANSIT
                else -> preferredTransport
            }
            val speed = when (mode) {
                TransportMode.WALKING -> 78.0
                TransportMode.TRANSIT -> 330.0
                TransportMode.DRIVING -> 500.0
            }
            val travelMins = if (nextSpot != null) (distMeters / speed).roundToInt().coerceAtLeast(4) else 0
            val dur = existingStop.durationMinutes.coerceAtLeast(15)
            val updatedStop = existingStop.copy(
                startTime = formatMinutesFromMidnight(cursorMinutes),
                durationMinutes = dur,
                travelMinutesToNext = travelMins,
                travelMetersToNext = distMeters,
                transportToNext = mode
            )
            cursorMinutes += dur + travelMins + 10
            cursorMinutes = ((cursorMinutes + 7) / 15) * 15
            updatedStop
        }
        return day.copy(stops = recomputed)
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

    private fun twoOptOrder(route: List<Spot>): List<Spot> {
        if (route.size < 4) return route
        val best = route.toMutableList()
        var improved = true
        var guard = 0
        while (improved && guard < 20) {
            improved = false
            guard++
            for (i in 0 until best.size - 2) {
                for (k in i + 2 until best.size) {
                    val a = best[i]
                    val b = best[i + 1]
                    val c = best[k]
                    val d = best.getOrNull(k + 1)
                    val currentDist = haversineMeters(a.lat, a.lng, b.lat, b.lng) +
                        (if (d != null) haversineMeters(c.lat, c.lng, d.lat, d.lng) else 0)
                    val swappedDist = haversineMeters(a.lat, a.lng, c.lat, c.lng) +
                        (if (d != null) haversineMeters(b.lat, b.lng, d.lat, d.lng) else 0)
                    if (swappedDist + 30 < currentDist) {
                        best.subList(i + 1, k + 1).reverse()
                        improved = true
                    }
                }
            }
        }
        return best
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
                TransportMode.TRANSIT -> 330.0
                TransportMode.DRIVING -> 500.0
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
                    allSpots.any { s -> list.id in s.listIds && s.city.equals(spot.city, true) }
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
                    targetListName = "${spot.city} Collection",
                    isNewList = true,
                    reason = "Creates a dedicated list for ${spot.city}, ${spot.country}",
                    isAccepted = true
                )
            }
        }
    }
}
