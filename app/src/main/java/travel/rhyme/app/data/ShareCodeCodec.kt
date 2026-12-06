package travel.rhyme.app.data

import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import travel.rhyme.app.model.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed interface DecodedSharePayload {
    data class TripPayload(val bundle: ShareableTripBundle) : DecodedSharePayload
    data class ListPayload(val bundle: ShareableListBundle) : DecodedSharePayload
}

object ShareCodeCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private const val TRIP_PREFIX = "RLXT-"
    private const val LIST_PREFIX = "RLXL-"

    fun encodeTripShareCode(trip: Trip, allSpots: List<Spot>, sharedBy: String): String {
        val tripSpotIds = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds).toSet()
        val tripSpots = allSpots.filter { it.id in tripSpotIds }
        val bundle = ShareableTripBundle(
            version = 1,
            sharedBy = sharedBy.ifBlank { "Relax Traveller" },
            trip = trip.copy(inviteCode = ""), // omit recursive code inside payload
            spots = tripSpots
        )
        val rawBytes = json.encodeToString(bundle).toByteArray(Charsets.UTF_8)
        return TRIP_PREFIX + compressBase64(rawBytes)
    }

    fun encodeListShareCode(list: SpotList, allSpots: List<Spot>, sharedBy: String): String {
        val listSpots = allSpots.filter { list.id in it.listIds }
        val bundle = ShareableListBundle(
            version = 1,
            sharedBy = sharedBy.ifBlank { "Relax Traveller" },
            list = list.copy(shareCode = ""),
            spots = listSpots
        )
        val rawBytes = json.encodeToString(bundle).toByteArray(Charsets.UTF_8)
        return LIST_PREFIX + compressBase64(rawBytes)
    }

    fun buildShareableUrl(code: String): String {
        return "relax://join?code=$code"
    }

    fun decodeShareInput(rawInput: String): DecodedSharePayload? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        // Extract code from URL, deep link, or multi-line share message if pasted whole
        val codeCandidate = when {
            trimmed.contains("code=") -> trimmed.substringAfter("code=").substringBefore("&").substringBefore(" ").trim()
            trimmed.contains(TRIP_PREFIX) -> TRIP_PREFIX + trimmed.substringAfter(TRIP_PREFIX).substringBefore(" ").substringBefore("\n").trim()
            trimmed.contains(LIST_PREFIX) -> LIST_PREFIX + trimmed.substringAfter(LIST_PREFIX).substringBefore(" ").substringBefore("\n").trim()
            else -> trimmed
        }

        return runCatching {
            when {
                codeCandidate.startsWith(TRIP_PREFIX) -> {
                    val jsonStr = decompressBase64(codeCandidate.removePrefix(TRIP_PREFIX))
                    val bundle = json.decodeFromString<ShareableTripBundle>(jsonStr)
                    DecodedSharePayload.TripPayload(bundle)
                }
                codeCandidate.startsWith(LIST_PREFIX) -> {
                    val jsonStr = decompressBase64(codeCandidate.removePrefix(LIST_PREFIX))
                    val bundle = json.decodeFromString<ShareableListBundle>(jsonStr)
                    DecodedSharePayload.ListPayload(bundle)
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun compressBase64(data: ByteArray): String {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(data)
        }
        return Base64.encodeToString(
            bos.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    private fun decompressBase64(encoded: String): String {
        val compressed = Base64.decode(encoded, Base64.URL_SAFE)
        return GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
    }
}
