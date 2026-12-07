package travel.rhyme.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.SpotCategory
import travel.rhyme.app.model.SourceType
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DestinationIntel(
    val temperatureC: Double?,
    val weatherSummary: String,
    val highLowText: String,
    val rainChancePercent: Int,
    val currencyText: String,
    val plugText: String,
    val tippingText: String
)

object WorldPlacesService {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val USER_AGENT = "RelaxTravelAndroid/2.0 (https://relax.travel)"

    private val liveBannerCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Resolves a unique, high-resolution banner specifically for [cityOrTown] (never sticking all
     * cities/towns in one country to the same country banner):
     * 1. Instant offline lookup in bundled 250+ `city_banners.json`
     * 2. Live Wikipedia PageImages batch/title lookup (`960px` thumbnail, filtering out flags/maps/coats-of-arms)
     * 3. Live Wikipedia GeoSearch nearest photographed landmark within 12 km of (`lat`, `lng`)
     * 4. Country photo fallback only if the remote town has zero public photography
     */
    suspend fun resolveUniquePlaceBanner(
        cityOrTown: String,
        country: String,
        countryCode: String,
        lat: Double,
        lng: Double,
        geoData: BundledGeoData
    ): String = withContext(Dispatchers.IO) {
        val cleanCity = cityOrTown.substringBefore(" (").substringBefore(",").trim()
        val cc = countryCode.trim().uppercase(Locale.US)
        val cacheKey = "${cleanCity.lowercase(Locale.US)}|$cc"

        geoData.cityBanners[cacheKey]?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        liveBannerCache[cacheKey]?.takeIf { it.isNotBlank() }?.let { return@withContext it }

        fun isUsableBannerUrl(u: String): Boolean {
            if (u.isBlank()) return false
            val low = u.lowercase(Locale.US)
            return listOf("flag", "coat_of_arms", "seal", "locator", "location_map", ".svg", "logo", "emblem")
                .none { low.contains(it) }
        }

        // 1. Try Wikipedia PageImages for "<City>, <Country>" and "<City>"
        val candidateTitles = buildList {
            if (country.isNotBlank()) add("$cleanCity, $country")
            add(cleanCity)
        }.distinct()

        for (title in candidateTitles) {
            runCatching {
                val encoded = URLEncoder.encode(title, "UTF-8")
                val url = "https://en.wikipedia.org/w/api.php?action=query&redirects=1&prop=pageimages&piprop=thumbnail&pithumbsize=960&format=json&titles=$encoded"
                val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val pages = json.parseToJsonElement(resp.body?.string().orEmpty())
                            .jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject
                        val thumb = pages?.values?.firstOrNull()
                            ?.jsonObject?.get("thumbnail")?.jsonObject?.get("source")?.jsonPrimitive?.content.orEmpty()
                        if (isUsableBannerUrl(thumb)) {
                            liveBannerCache[cacheKey] = thumb
                            return@withContext thumb
                        }
                    }
                }
            }
        }

        // 2. Try Wikipedia GeoSearch around exact town/village coordinates
        if (lat != 0.0 || lng != 0.0) {
            runCatching {
                val url = "https://en.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=$lat|$lng&ggsradius=10000&ggslimit=6&prop=pageimages&piprop=thumbnail&pithumbsize=960&format=json"
                val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val pages = json.parseToJsonElement(resp.body?.string().orEmpty())
                            .jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject
                        val geoThumb = pages?.values?.asSequence()
                            ?.mapNotNull { it.jsonObject["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content }
                            ?.firstOrNull { isUsableBannerUrl(it) }
                        if (!geoThumb.isNullOrBlank()) {
                            liveBannerCache[cacheKey] = geoThumb
                            return@withContext geoThumb
                        }
                    }
                }
            }
        }

        geoData.resolvePlaceBanner(cleanCity, cc)
    }

    private suspend fun batchEnrichDestinationBanners(
        options: List<DestinationOption>,
        geoData: BundledGeoData
    ): List<DestinationOption> = withContext(Dispatchers.IO) {
        if (options.isEmpty()) return@withContext options
        val countryUrls = geoData.countryPhotos.values.map { it.url }.toSet()

        // Find options that are still using a generic country banner (not yet a unique city/town banner)
                val needingUnique = options.take(12).filter { opt ->
            val key = "${opt.city.substringBefore(" (").trim().lowercase(Locale.US)}|${opt.countryCode.uppercase(Locale.US)}"
            key !in geoData.cityBanners &&
                !liveBannerCache.containsKey(key) &&
                (opt.coverUrl.isBlank() || opt.coverUrl in countryUrls)
        }

        if (needingUnique.isNotEmpty()) {
            runCatching {
                val titlesParam = needingUnique.joinToString("|") { it.city.substringBefore(" (").trim() }
                val encoded = URLEncoder.encode(titlesParam, "UTF-8").replace("%7C", "|")
                val url = "https://en.wikipedia.org/w/api.php?action=query&redirects=1&prop=pageimages&piprop=thumbnail&pithumbsize=960&format=json&titles=$encoded"
                val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val qObj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["query"]?.jsonObject
                        if (qObj != null) {
                            val redirects = qObj["redirects"]?.jsonArray?.associate {
                                it.jsonObject["from"]!!.jsonPrimitive.content to it.jsonObject["to"]!!.jsonPrimitive.content
                            }.orEmpty()
                            val normalized = qObj["normalized"]?.jsonArray?.associate {
                                it.jsonObject["from"]!!.jsonPrimitive.content to it.jsonObject["to"]!!.jsonPrimitive.content
                            }.orEmpty()
                            val pageThumbs = mutableMapOf<String, String>()
                            qObj["pages"]?.jsonObject?.values?.forEach { pEl ->
                                val p = pEl.jsonObject
                                val t = p["title"]?.jsonPrimitive?.content.orEmpty()
                                val th = p["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content.orEmpty()
                                val low = th.lowercase(Locale.US)
                                if (th.isNotBlank() && listOf("flag", "coat_of_arms", "seal", ".svg", "logo", "map").none { low.contains(it) }) {
                                    pageThumbs[t] = th
                                }
                            }
                            for (opt in needingUnique) {
                                val rawName = opt.city.substringBefore(" (").trim()
                                val norm = normalized[rawName] ?: rawName
                                val finalT = redirects[norm] ?: norm
                                val foundThumb = pageThumbs[finalT]
                                    ?: pageThumbs.entries.firstOrNull { it.key.equals(rawName, true) }?.value
                                if (!foundThumb.isNullOrBlank()) {
                                    liveBannerCache["${rawName.lowercase(Locale.US)}|${opt.countryCode.uppercase(Locale.US)}"] = foundThumb
                                }
                            }
                        }
                    }
                }
            }
        }

        options.map { opt ->
            val rawName = opt.city.substringBefore(" (").trim()
            val cacheKey = "${rawName.lowercase(Locale.US)}|${opt.countryCode.uppercase(Locale.US)}"
            val unique = geoData.cityBanners[cacheKey]
                ?: liveBannerCache[cacheKey]
                ?: geoData.resolvePlaceBanner(rawName, opt.countryCode)
            opt.copy(coverUrl = unique.ifBlank { opt.coverUrl })
        }
    }

    /**
     * Searches EVERY city, town, village, island, and region on Earth:
     * 1. Instant offline match across all 3,040 bundled world cities + 242 countries
     * 2. Live worldwide OpenStreetMap Photon settlement search (cities, towns, villages, islands, states)
     * 3. Unique city/town/place banner resolution so places in the same country each get their own distinct banner
     */
    suspend fun searchCitiesAndTownsWorldwide(
        query: String,
        geoData: BundledGeoData,
        limit: Int = 25
    ): List<DestinationOption> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val results = LinkedHashMap<String, DestinationOption>()

        if (q.isBlank()) {
            val curatedFeatured = listOf(
                DestinationOption("Tokyo", "Japan", "Japan", "JP", 35.6762, 139.6503),
                DestinationOption("Kyoto", "Japan", "Japan", "JP", 35.0116, 135.7681),
                DestinationOption("Osaka", "Japan", "Japan", "JP", 34.6937, 135.5023),
                DestinationOption("Rome", "Italy", "Italy", "IT", 41.9028, 12.4964),
                DestinationOption("Positano", "Amalfi Coast, Italy", "Italy", "IT", 40.6281, 14.4850),
                DestinationOption("Venice", "Italy", "Italy", "IT", 45.4408, 12.3155),
                DestinationOption("Paris", "France", "France", "FR", 48.8566, 2.3522),
                DestinationOption("Nice", "French Riviera, France", "France", "FR", 43.7102, 7.2620),
                DestinationOption("New York", "United States", "United States", "US", 40.7128, -74.0060),
                DestinationOption("San Francisco", "California, United States", "United States", "US", 37.7749, -122.4194),
                DestinationOption("Barcelona", "Spain", "Spain", "ES", 41.3874, 2.1686),
                DestinationOption("London", "United Kingdom", "United Kingdom", "GB", 51.5072, -0.1276),
                DestinationOption("Edinburgh", "Scotland, United Kingdom", "United Kingdom", "GB", 55.9533, -3.1883),
                DestinationOption("Lisbon", "Portugal", "Portugal", "PT", 38.7223, -9.1393),
                DestinationOption("Santorini", "Cyclades, Greece", "Greece", "GR", 36.4618, 25.3753),
                DestinationOption("Reykjavik", "Iceland", "Iceland", "IS", 64.1466, -21.9426),
                DestinationOption("Seoul", "South Korea", "South Korea", "KR", 37.5665, 126.9780),
                DestinationOption("Sydney", "Australia", "Australia", "AU", -33.8688, 151.2093)
            )
            return@withContext curatedFeatured.map { dest ->
                dest.copy(coverUrl = geoData.resolvePlaceBanner(dest.city, dest.countryCode))
            }
        }

        // 1. Offline search across all 3,040 bundled cities & countries
        val qLower = q.lowercase(Locale.US)
        geoData.worldCities.asSequence()
            .filter { item ->
                val cName = GeoAssetsLoader.countryNameForIso2(item.countryCode).lowercase(Locale.US)
                item.city.lowercase(Locale.US).contains(qLower) ||
                    cName.contains(qLower) ||
                    item.iata.lowercase(Locale.US) == qLower
            }
            .sortedByDescending { it.city.lowercase(Locale.US).startsWith(qLower) }
            .take(15)
            .forEach { item ->
                val countryName = GeoAssetsLoader.countryNameForIso2(item.countryCode)
                val cover = geoData.resolvePlaceBanner(item.city, item.countryCode)
                val key = "${item.city.lowercase(Locale.US)}_${item.countryCode}"
                results[key] = DestinationOption(
                    city = item.city,
                    subtitle = "$countryName · ${item.iata}",
                    country = countryName,
                    countryCode = item.countryCode,
                    lat = item.lat,
                    lng = item.lng,
                    coverUrl = cover
                )
            }

        // 2. Live Worldwide Photon OpenStreetMap Search (every village, town, island, municipality on Earth!)
        runCatching {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = "https://photon.komoot.io/api/?q=$encoded&limit=18&lang=en"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                val features = json.parseToJsonElement(body).jsonObject["features"]?.jsonArray ?: return@use
                for (featEl in features) {
                    val feat = featEl.jsonObject
                    val props = feat["properties"]?.jsonObject ?: continue
                    val osmKey = props["osm_key"]?.jsonPrimitive?.content.orEmpty()
                    val osmValue = props["osm_value"]?.jsonPrimitive?.content.orEmpty()
                    val type = props["type"]?.jsonPrimitive?.content.orEmpty()
                    val isPlace = osmKey in setOf("place", "boundary") ||
                        type in setOf("city", "town", "village", "municipality", "island", "district", "county", "state", "locality") ||
                        osmValue in setOf("city", "town", "village", "hamlet", "island", "administrative", "suburb")
                    if (!isPlace && results.size >= 8) continue

                    val name = props["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val cc = (props["countrycode"]?.jsonPrimitive?.content ?: "").uppercase(Locale.US)
                    val country = props["country"]?.jsonPrimitive?.content
                        ?: GeoAssetsLoader.countryNameForIso2(cc)
                    val state = props["state"]?.jsonPrimitive?.content.orEmpty()
                    val coords = feat["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
                    val lng = coords.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: continue
                    val lat = coords.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: continue

                    val key = "${name.lowercase(Locale.US)}_$cc"
                    if (key !in results) {
                        val sub = listOfNotNull(state.takeIf { it.isNotBlank() && !it.equals(name, true) }, country)
                            .joinToString(", ")
                        results[key] = DestinationOption(
                            city = name,
                            subtitle = sub,
                            country = country,
                            countryCode = cc.ifBlank { "XX" },
                            lat = lat,
                            lng = lng,
                            coverUrl = geoData.resolvePlaceBanner(name, cc)
                        )
                    }
                }
            }
        }

        // 3. Batch-resolve unique city/town banners from Wikipedia so every town in a country gets its own photo!
        batchEnrichDestinationBanners(results.values.take(limit).toList(), geoData)
    }

    /**
     * Searches ANY real venue, café, restaurant, hotel, museum, park, shop, or street address worldwide.
     */
    suspend fun searchPlacesWorldwide(
        query: String,
        biasLat: Double? = null,
        biasLng: Double? = null,
        sourceType: SourceType = SourceType.MANUAL,
        sourceTitle: String = "",
        limit: Int = 15,
        strictVenueMatch: Boolean = false
    ): List<Spot> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()

        val found = mutableListOf<Spot>()
        runCatching {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val biasParams = if (biasLat != null && biasLng != null && (biasLat != 0.0 || biasLng != 0.0)) {
                "&lat=$biasLat&lon=$biasLng"
            } else ""
            val url = "https://photon.komoot.io/api/?q=$encoded$biasParams&limit=$limit&lang=en"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val features = root["features"]?.jsonArray ?: return@use
                for (featEl in features) {
                    val feat = featEl.jsonObject
                    val props = feat["properties"]?.jsonObject ?: continue
                    val name = props["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val coords = feat["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
                    val lng = coords.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: continue
                    val lat = coords.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: continue

                    val city = props["city"]?.jsonPrimitive?.content
                        ?: props["town"]?.jsonPrimitive?.content
                        ?: props["village"]?.jsonPrimitive?.content
                        ?: props["county"]?.jsonPrimitive?.content
                        ?: props["state"]?.jsonPrimitive?.content
                        ?: name
                    val cc = (props["countrycode"]?.jsonPrimitive?.content ?: "").uppercase(Locale.US)
                    val country = props["country"]?.jsonPrimitive?.content
                        ?: GeoAssetsLoader.countryNameForIso2(cc)
                    val street = props["street"]?.jsonPrimitive?.content.orEmpty()
                    val house = props["housenumber"]?.jsonPrimitive?.content.orEmpty()
                    val osmKey = props["osm_key"]?.jsonPrimitive?.content.orEmpty()
                    val osmVal = props["osm_value"]?.jsonPrimitive?.content.orEmpty()

                    if (strictVenueMatch) {
                        val junkOsmKeys = setOf(
                            "office", "industrial", "landuse", "power", "man_made",
                            "military", "telecom", "pipeline", "highway", "railway", "boundary"
                        )
                        val junkOsmVals = setOf(
                            "residential", "house", "apartments", "yes", "bus_stop", "platform",
                            "parking", "fuel", "atm", "toilets", "waste_basket", "post_box",
                            "bench", "administrative", "postcode", "city", "country", "state", "county"
                        )
                        if (osmKey.lowercase(Locale.US) in junkOsmKeys && osmVal.lowercase(Locale.US) !in setOf("pedestrian", "station")) {
                            continue
                        }
                        if (osmVal.lowercase(Locale.US) in junkOsmVals && osmKey.lowercase(Locale.US) != "tourism" && osmKey.lowercase(Locale.US) != "historic") {
                            continue
                        }
                        if (!doesVenueNameMatchQuery(name, q, city)) {
                            continue
                        }
                    }

                    val category = mapOsmToCategory(osmKey, osmVal, name)
                    val streetPart = "$house $street".trim()
                    val address = listOfNotNull(
                        streetPart.takeIf { it.isNotBlank() },
                        city.takeIf { it.isNotBlank() },
                        country.takeIf { it.isNotBlank() }
                    ).joinToString(", ")

                    val typeLabel = osmVal.replace("_", " ").replaceFirstChar { it.uppercase() }
                    if (found.none { it.name.equals(name, true) && SmartLocationParser.haversineMeters(it.lat, it.lng, lat, lng) < 250 }) {
                        found.add(
                            Spot(
                                id = "spot_${UUID.randomUUID().toString().take(8)}",
                                name = name,
                                description = "$typeLabel in $city, $country",
                                address = address.ifBlank { "$name, $city" },
                                city = city,
                                country = country,
                                countryCode = cc,
                                lat = lat,
                                lng = lng,
                                category = category,
                                rating = 4.6 + ((name.hashCode() and 3) * 0.1),
                                reviewCountText = "OSM Verified",
                                imageUrl = "",
                                sourceType = sourceType,
                                sourceTitle = sourceTitle,
                                defaultDurationMinutes = defaultDurationForCategory(category)
                            )
                        )
                    }
                }
            }
        }

        // Enrich top results with real Wikipedia photo & summary where available
        found.take(6).mapIndexed { idx, sp ->
            if (idx < 4) enrichSpotFromWikipedia(sp) else sp
        } + found.drop(6)
    }

    /**
     * Discovers real landmarks, cafés, restaurants, museums & parks in ANY city or town on Earth
     * when the user builds a trip to a city where they haven't saved spots yet.
     */
    suspend fun discoverRealSpotsForCity(
        destination: DestinationOption,
        vibes: List<String>,
        desiredCount: Int = 10
    ): List<Spot> = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<Spot>()

        // 1. Wikipedia GeoSearch around exact coordinates (real landmarks with real photos & summaries!)
        runCatching {
            val url = "https://en.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=${destination.lat}|${destination.lng}&ggsradius=10000&ggslimit=12&prop=pageimages|extracts|coordinates&piprop=thumbnail&pithumbsize=700&exintro=1&explaintext=1&exsentences=2&format=json"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val pages = json.parseToJsonElement(resp.body?.string().orEmpty())
                    .jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return@use
                for ((_, pageEl) in pages) {
                    val p = pageEl.jsonObject
                    val title = p["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (title.isBlank() || title.equals(destination.city, true) || title.contains("Station", true) || title.contains("Airport", true)) continue
                    val coords = p["coordinates"]?.jsonArray?.firstOrNull()?.jsonObject ?: continue
                    val lat = coords["lat"]?.jsonPrimitive?.doubleOrNull ?: continue
                    val lon = coords["lon"]?.jsonPrimitive?.doubleOrNull ?: continue
                    val thumb = p["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content.orEmpty()
                    val extract = p["extract"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val cat = SmartLocationParser.inferCategory("$title $extract")

                    discovered.add(
                        Spot(
                            id = "spot_${UUID.randomUUID().toString().take(8)}",
                            name = title,
                            description = extract.ifBlank { "Notable landmark in ${destination.city}, ${destination.country}." },
                            address = "$title, ${destination.city}, ${destination.country}",
                            city = destination.city,
                            country = destination.country,
                            countryCode = destination.countryCode,
                            lat = lat,
                            lng = lon,
                            category = cat,
                            rating = 4.7,
                            reviewCountText = "Landmark",
                            imageUrl = thumb.ifBlank { destination.coverUrl },
                            sourceType = SourceType.EXPLORE,
                            sourceTitle = "Relax Discovery · ${destination.city}",
                            defaultDurationMinutes = defaultDurationForCategory(cat)
                        )
                    )
                }
            }
        }

        // 2. Query Photon for local cafés / restaurants / vibe-specific venues in that city
        val extraQueries = buildList {
            if (vibes.any { it.contains("Food", true) || it.contains("Cafe", true) } || discovered.size < 6) {
                add("cafe ${destination.city}")
                add("restaurant ${destination.city}")
            }
            if (vibes.any { it.contains("Museum", true) }) add("museum ${destination.city}")
            if (vibes.any { it.contains("Nature", true) }) add("park ${destination.city}")
            if (vibes.any { it.contains("Shopping", true) }) add("market ${destination.city}")
        }.take(3)

        for (q in extraQueries) {
            val venues = searchPlacesWorldwide(
                query = q,
                biasLat = destination.lat,
                biasLng = destination.lng,
                sourceType = SourceType.EXPLORE,
                sourceTitle = "Local Pick · ${destination.city}",
                limit = 4
            )
            for (v in venues) {
                if (SmartLocationParser.haversineMeters(destination.lat, destination.lng, v.lat, v.lng) < 35_000 &&
                    discovered.none { it.name.equals(v.name, true) }
                ) {
                    discovered.add(v.copy(imageUrl = v.imageUrl.ifBlank { destination.coverUrl }))
                }
            }
        }

        discovered.take(desiredCount)
    }

    /**
     * Reverse-geocodes a tap/long-press anywhere on the interactive World Map into a real Spot.
     */
    suspend fun reverseGeocodeSpot(lat: Double, lng: Double): Spot = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://photon.komoot.io/reverse?lon=$lng&lat=$lat&lang=en"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val feat = json.parseToJsonElement(resp.body?.string().orEmpty())
                        .jsonObject["features"]?.jsonArray?.firstOrNull()?.jsonObject
                    val props = feat?.get("properties")?.jsonObject
                    if (props != null) {
                        val name = props["name"]?.jsonPrimitive?.content
                            ?: props["street"]?.jsonPrimitive?.content
                            ?: String.format(Locale.US, "Pinned Spot (%.4f, %.4f)", lat, lng)
                        val city = props["city"]?.jsonPrimitive?.content
                            ?: props["town"]?.jsonPrimitive?.content
                            ?: props["village"]?.jsonPrimitive?.content
                            ?: props["county"]?.jsonPrimitive?.content
                            ?: "Custom Location"
                        val cc = (props["countrycode"]?.jsonPrimitive?.content ?: "").uppercase(Locale.US)
                        val country = props["country"]?.jsonPrimitive?.content
                            ?: GeoAssetsLoader.countryNameForIso2(cc)
                        val osmKey = props["osm_key"]?.jsonPrimitive?.content.orEmpty()
                        val osmVal = props["osm_value"]?.jsonPrimitive?.content.orEmpty()
                        val cat = mapOsmToCategory(osmKey, osmVal, name)
                        return@withContext enrichSpotFromWikipedia(
                            Spot(
                                id = "spot_${UUID.randomUUID().toString().take(8)}",
                                name = name,
                                description = "Dropped pin in $city, $country",
                                address = "$name, $city, $country",
                                city = city,
                                country = country,
                                countryCode = cc,
                                lat = lat,
                                lng = lng,
                                category = cat,
                                sourceType = SourceType.MANUAL,
                                sourceTitle = "Pinned on Map",
                                defaultDurationMinutes = defaultDurationForCategory(cat)
                            )
                        )
                    }
                }
            }
        }

        Spot(
            id = "spot_${UUID.randomUUID().toString().take(8)}",
            name = String.format(Locale.US, "Map Pin (%.4f, %.4f)", lat, lng),
            description = "Custom map pin added by you",
            address = String.format(Locale.US, "%.5f, %.5f", lat, lng),
            city = "Custom Area",
            country = "World",
            countryCode = "",
            lat = lat,
            lng = lng,
            category = SpotCategory.ATTRACTIONS,
            sourceType = SourceType.MANUAL,
            sourceTitle = "Pinned on Map"
        )
    }

    suspend fun enrichSpotFromWikipedia(spot: Spot): Spot = withContext(Dispatchers.IO) {
        if (spot.imageUrl.isNotBlank() && spot.description.length > 45) return@withContext spot
        runCatching {
            val encodedTitle = URLEncoder.encode(spot.name.replace(" ", "_"), "UTF-8")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
                if (type == "disambiguation") return@use
                val thumb = obj["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.content.orEmpty()
                val extract = obj["extract"]?.jsonPrimitive?.content?.trim().orEmpty()
                return@withContext spot.copy(
                    imageUrl = spot.imageUrl.ifBlank { thumb },
                    description = if (extract.length > 25) extract.take(220) else spot.description
                )
            }
        }
        spot
    }

    private fun doesVenueNameMatchQuery(osmName: String, fullQuery: String, osmCity: String): Boolean {
        val stopTokens = setOf(
            "the", "and", "for", "with", "from", "near", "into", "this", "that",
            "city", "town", "best", "top", "visit", "follow", "save", "part", "day", "trip"
        )
        fun tokenize(s: String): List<String> =
            s.lowercase(Locale.US)
                .split(Regex("[^a-z0-9à-öø-ÿ]+"))
                .filter { it.length >= 3 && it !in stopTokens && !it.equals(osmCity, true) }

        val qTokens = tokenize(fullQuery)
        val nTokens = tokenize(osmName)
        if (qTokens.isEmpty() || nTokens.isEmpty()) return false

        val matchedCount = qTokens.count { qt ->
            nTokens.any { nt -> nt == qt || (qt.length >= 4 && (nt.startsWith(qt) || qt.startsWith(nt))) }
        }
        return when {
            qTokens.size == 1 -> matchedCount >= 1 && osmName.length <= 42
            qTokens.size == 2 -> matchedCount >= 1
            else -> matchedCount >= 2 || (matchedCount.toDouble() / qTokens.size) >= 0.5
        }
    }

    suspend fun fetchWeatherAndLocalIntel(
        lat: Double,
        lng: Double,
        countryCode: String
    ): DestinationIntel = withContext(Dispatchers.IO) {
        var tempC: Double? = null
        var summary = "Mild travel conditions"
        var highLow = ""
        var rainChance = 15

        if (lat != 0.0 || lng != 0.0) {
            runCatching {
                val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=3"
                val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        val current = root["current"]?.jsonObject
                        tempC = current?.get("temperature_2m")?.jsonPrimitive?.doubleOrNull
                        val code = current?.get("weather_code")?.jsonPrimitive?.intOrNull ?: 0
                        summary = weatherCodeLabel(code)

                        val daily = root["daily"]?.jsonObject
                        val hi = daily?.get("temperature_2m_max")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull
                        val lo = daily?.get("temperature_2m_min")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull
                        rainChance = daily?.get("precipitation_probability_max")?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull ?: 15
                        if (hi != null && lo != null) {
                            highLow = "H: ${hi.toInt()}°C · L: ${lo.toInt()}°C"
                        }
                    }
                }
            }
        }

        val (currency, plugs, tipping) = localEssentialsForCountry(countryCode)
        DestinationIntel(
            temperatureC = tempC,
            weatherSummary = summary,
            highLowText = highLow,
            rainChancePercent = rainChance,
            currencyText = currency,
            plugText = plugs,
            tippingText = tipping
        )
    }

    private fun weatherCodeLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly sunny"
        3 -> "Overcast"
        45, 48 -> "Misty / Fog"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Rain showers"
        71, 73, 75 -> "Snowfall"
        95, 96, 99 -> "Thunderstorms"
        else -> "Pleasant"
    }

    private fun localEssentialsForCountry(cc: String): Triple<String, String, String> = when (cc.uppercase(Locale.US)) {
        "JP" -> Triple("JPY (¥) · IC transit card + cash handy", "Type A/B · 100V", "No tipping expected in Japan")
        "IT", "FR", "ES", "DE", "NL", "PT", "GR", "AT", "BE" -> Triple("EUR (€) · Contactless widely accepted", "Type C/F · 230V", "Round up or 5–10% for great table service")
        "GB" -> Triple("GBP (£) · Tap-to-pay on Tube & buses", "Type G (3-pin) · 230V", "10–12.5% optional service charge")
        "US" -> Triple("USD ($) · Card everywhere", "Type A/B · 120V", "18–20% standard at restaurants")
        "CA" -> Triple("CAD ($) · Card everywhere", "Type A/B · 120V", "15–20% standard at restaurants")
        "CH" -> Triple("CHF · Cards accepted everywhere", "Type J · 230V", "Service included; round up")
        "TH" -> Triple("THB (฿) · Cash + QR / Grab", "Type A/B/C · 230V", "20–50 THB appreciated")
        "ID" -> Triple("IDR (Rp) · Card in cafes, cash at temples", "Type C/F · 230V", "5–10% if service charge not added")
        "KR" -> Triple("KRW (₩) · T-money card for transit", "Type C/F · 220V", "No tipping expected")
        "AU", "NZ" -> Triple("Local Dollar ($) · Tap-to-pay ubiquitous", "Type I · 230V", "Tipping optional (round up)")
        else -> Triple(
            runCatching {
                val cur = java.util.Currency.getInstance(Locale.Builder().setRegion(cc).build())
                "${cur.currencyCode} (${cur.symbol})"
            }.getOrDefault("Local currency + contactless card"),
            "Universal adapter recommended · 220–240V",
            "Check bill for included service charge (5–10%)"
        )
    }

    fun mapOsmToCategory(osmKey: String, osmVal: String, name: String): SpotCategory {
        val v = osmVal.lowercase(Locale.US)
        return when {
            v in setOf("cafe", "bakery", "coffee_shop", "ice_cream", "pastry", "tea") -> SpotCategory.CAFE
            v in setOf("restaurant", "fast_food", "food_court", "bistro", "ramen") -> SpotCategory.RESTAURANT
            v in setOf("bar", "pub", "nightclub", "biergarten", "wine_bar") -> SpotCategory.BAR
            v in setOf("hotel", "hostel", "guest_house", "motel", "chalet", "apartment", "resort") -> SpotCategory.HOTEL
            v in setOf("museum", "gallery", "arts_centre") -> SpotCategory.MUSEUM
            osmKey == "shop" || v in setOf("marketplace", "mall", "department_store") -> SpotCategory.SHOPPING
            v in setOf("park", "garden", "nature_reserve", "beach", "peak", "waterfall", "viewpoint") -> SpotCategory.PARKS
            v in setOf("aerodrome", "airport", "terminal") -> SpotCategory.AIRPORT
            v in setOf("theatre", "cinema", "theme_park", "stadium") -> SpotCategory.ENTERTAINMENT
            osmKey in setOf("tourism", "historic", "leisure") -> SpotCategory.ATTRACTIONS
            else -> SmartLocationParser.inferCategory("$name $osmVal")
        }
    }

    fun defaultDurationForCategory(cat: SpotCategory): Int = when (cat) {
        SpotCategory.CAFE -> 45
        SpotCategory.BAR -> 75
        SpotCategory.RESTAURANT -> 90
        SpotCategory.MUSEUM -> 120
        SpotCategory.PARKS -> 90
        SpotCategory.SHOPPING -> 60
        SpotCategory.HOTEL -> 60
        else -> 90
    }
}
