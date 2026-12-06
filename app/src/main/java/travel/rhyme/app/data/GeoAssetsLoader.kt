package travel.rhyme.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

@Serializable
data class AirportAsset(
    val iata: String = "",
    val icao: String = "",
    val name: String = "",
    val city: String = "",
    val country: String = ""
)

@Serializable
data class AirlineAsset(
    val iata: String = "",
    val icao: String = "",
    val name: String = ""
)

@Serializable
data class CountryPhotoAsset(
    val url: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0
)

data class CountryPolygonRing(
    val pointsLonLat: FloatArray // [lon0, lat0, lon1, lat1, ...]
)

data class CountryGeoPolygon(
    val iso2: String,
    val iso3: String,
    val name: String,
    val flag: String,
    val centerLat: Double,
    val centerLng: Double,
    val rings: List<CountryPolygonRing>
)

data class BundledGeoData(
    val airports: List<AirportAsset> = emptyList(),
    val airlines: List<AirlineAsset> = emptyList(),
    val countryPolygons: List<CountryGeoPolygon> = emptyList(),
    val countryPhotos: Map<String, CountryPhotoAsset> = emptyMap()
)

object GeoAssetsLoader {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var cached: BundledGeoData? = null

    fun iso2ToFlag(iso2: String): String {
        if (iso2.length != 2) return "🌍"
        val upper = iso2.uppercase(Locale.US)
        val first = Character.codePointAt(upper, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(upper, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    suspend fun load(context: Context): BundledGeoData = withContext(Dispatchers.IO) {
        cached?.let { return@withContext it }

        val iso3ToIso2 = buildMap {
            for (iso2 in Locale.getISOCountries()) {
                runCatching {
                    val iso3 = Locale("", iso2).isO3Country.uppercase(Locale.US)
                    if (iso3.isNotBlank()) put(iso3, iso2.uppercase(Locale.US))
                }
            }
            put("FRA", "FR")
            put("NOR", "NO")
            put("XKX", "XK")
        }

        val airports = runCatching {
            context.assets.open("airports.json").bufferedReader().use {
                json.decodeFromString<List<AirportAsset>>(it.readText())
            }.filter { it.iata.isNotBlank() }
        }.getOrDefault(emptyList())

        val airlines = runCatching {
            context.assets.open("airlines.json").bufferedReader().use {
                json.decodeFromString<List<AirlineAsset>>(it.readText())
            }.filter { it.iata.isNotBlank() }
        }.getOrDefault(emptyList())

        val photos = runCatching {
            context.assets.open("country_photos.json").bufferedReader().use {
                json.decodeFromString<Map<String, CountryPhotoAsset>>(it.readText())
            }
        }.getOrDefault(emptyMap())

        val polygons = runCatching {
            val rawText = context.assets.open("world_countries.geojson").bufferedReader().use { it.readText() }
            val root = json.parseToJsonElement(rawText).jsonObject
            val features = root["features"]?.jsonArray ?: JsonArray(emptyList())
            val parsed = ArrayList<CountryGeoPolygon>(features.size)
            for (featEl in features) {
                val feat = featEl.jsonObject
                val props = feat["properties"]?.jsonObject ?: continue
                val geom = feat["geometry"]?.jsonObject ?: continue
                val gType = geom["type"]?.jsonPrimitive?.content ?: continue
                val coords = geom["coordinates"]?.jsonArray ?: continue
                val iso3 = (props["ISO_A3"]?.jsonPrimitive?.content ?: "").uppercase(Locale.US)
                val name = props["NAME_EN"]?.jsonPrimitive?.content
                    ?: props["NAME"]?.jsonPrimitive?.content
                    ?: "Unknown"
                val iso2 = iso3ToIso2[iso3] ?: nameToFallbackIso2(name)
                val rings = ArrayList<CountryPolygonRing>()

                fun parseRing(ringArray: JsonArray) {
                    if (ringArray.size < 3) return
                    // Subsample dense coastlines lightly for 60fps Canvas globe rendering
                    val step = when {
                        ringArray.size > 400 -> 4
                        ringArray.size > 160 -> 2
                        else -> 1
                    }
                    val pts = ArrayList<Float>((ringArray.size / step + 2) * 2)
                    var i = 0
                    while (i < ringArray.size) {
                        val pt = ringArray[i].jsonArray
                        val lon = pt.getOrNull(0)?.jsonPrimitive?.doubleOrNull?.toFloat()
                        val lat = pt.getOrNull(1)?.jsonPrimitive?.doubleOrNull?.toFloat()
                        if (lon != null && lat != null) {
                            pts.add(lon)
                            pts.add(lat)
                        }
                        i += step
                    }
                    if (pts.size >= 6) {
                        rings.add(CountryPolygonRing(pts.toFloatArray()))
                    }
                }

                when (gType) {
                    "Polygon" -> coords.firstOrNull()?.jsonArray?.let { parseRing(it) }
                    "MultiPolygon" -> {
                        for (poly in coords) {
                            poly.jsonArray.firstOrNull()?.jsonArray?.let { parseRing(it) }
                        }
                    }
                }
                if (rings.isNotEmpty()) {
                    val photoCenter = photos[iso2]
                    val firstRing = rings.maxBy { it.pointsLonLat.size }
                    var sumLon = 0.0
                    var sumLat = 0.0
                    val count = firstRing.pointsLonLat.size / 2
                    for (k in 0 until count) {
                        sumLon += firstRing.pointsLonLat[k * 2]
                        sumLat += firstRing.pointsLonLat[k * 2 + 1]
                    }
                    parsed.add(
                        CountryGeoPolygon(
                            iso2 = iso2,
                            iso3 = iso3,
                            name = name,
                            flag = iso2ToFlag(iso2),
                            centerLat = photoCenter?.lat ?: (sumLat / count),
                            centerLng = photoCenter?.lng ?: (sumLon / count),
                            rings = rings
                        )
                    )
                }
            }
            parsed
        }.getOrDefault(emptyList())

        BundledGeoData(
            airports = airports,
            airlines = airlines,
            countryPolygons = polygons,
            countryPhotos = photos
        ).also { cached = it }
    }

    private fun nameToFallbackIso2(name: String): String = when {
        name.contains("France", ignoreCase = true) -> "FR"
        name.contains("Norway", ignoreCase = true) -> "NO"
        else -> ""
    }
}
