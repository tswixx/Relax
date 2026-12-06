package travel.rhyme.app.data

import android.content.Context
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import travel.rhyme.app.model.MapTileStyle
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.Trip

object OfflineMapManager {

    private const val STYLE_LIBERTY = "https://tiles.openfreemap.org/styles/liberty"
    private const val STYLE_POSITRON = "https://tiles.openfreemap.org/styles/positron"
    private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

    private fun metadataTagForTrip(tripId: String): String = "relax_offline_trip:$tripId"

    private fun styleUrlForOffline(style: MapTileStyle, isDarkTheme: Boolean): String = when (style) {
        MapTileStyle.VOYAGER_HD -> STYLE_LIBERTY
        MapTileStyle.POSITRON_LIGHT -> STYLE_POSITRON
        MapTileStyle.DARK_MATTER -> STYLE_DARK
        else -> if (isDarkTheme) STYLE_DARK else STYLE_LIBERTY
    }

    fun checkTripOfflineSaved(
        context: Context,
        tripId: String,
        onResult: (Boolean) -> Unit
    ) {
        val appContext = context.applicationContext
        runCatching {
            MapLibre.getInstance(appContext)
            val tag = metadataTagForTrip(tripId)
            OfflineManager.getInstance(appContext).listOfflineRegions(
                object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        val exists = offlineRegions?.any { reg ->
                            reg.metadata.toString(Charsets.UTF_8) == tag
                        } == true
                        onResult(exists)
                    }

                    override fun onError(error: String) {
                        onResult(false)
                    }
                }
            )
        }.onFailure { onResult(false) }
    }

    fun downloadTripOfflineMap(
        context: Context,
        trip: Trip,
        spots: List<Spot>,
        mapStyle: MapTileStyle,
        isDarkTheme: Boolean,
        onProgress: (Int) -> Unit,
        onComplete: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        runCatching {
            MapLibre.getInstance(appContext)
            val validPoints = buildList {
                spots.filter { it.lat != 0.0 || it.lng != 0.0 }.forEach {
                    add(LatLng(it.lat.coerceIn(-85.0, 85.0), it.lng.coerceIn(-180.0, 180.0)))
                }
                if (trip.centerLat != 0.0 || trip.centerLng != 0.0) {
                    add(LatLng(trip.centerLat.coerceIn(-85.0, 85.0), trip.centerLng.coerceIn(-180.0, 180.0)))
                }
            }

            if (validPoints.isEmpty()) {
                onFailure("Add at least one destination or spot with coordinates first.")
                return
            }

            val minLat = (validPoints.minOf { it.latitude } - 0.08).coerceIn(-85.0, 85.0)
            val maxLat = (validPoints.maxOf { it.latitude } + 0.08).coerceIn(-85.0, 85.0)
            val minLng = (validPoints.minOf { it.longitude } - 0.09).coerceIn(-179.9, 179.9)
            val maxLng = (validPoints.maxOf { it.longitude } + 0.09).coerceIn(-179.9, 179.9)

            val bounds = LatLngBounds.from(maxLat, maxLng, minLat, minLng)
            val pixelRatio = appContext.resources.displayMetrics.density.coerceIn(1f, 2f)
            val definition = OfflineTilePyramidRegionDefinition(
                styleUrlForOffline(mapStyle, isDarkTheme),
                bounds,
                10.0,
                15.0,
                pixelRatio
            )
            val metadata = metadataTagForTrip(trip.id).toByteArray(Charsets.UTF_8)

            OfflineManager.getInstance(appContext).createOfflineRegion(
                definition,
                metadata,
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) {
                        offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                            override fun onStatusChanged(status: OfflineRegionStatus) {
                                val pct = if (status.requiredResourceCount > 0) {
                                    ((100.0 * status.completedResourceCount) / status.requiredResourceCount)
                                        .toInt()
                                        .coerceIn(0, 100)
                                } else 5
                                onProgress(pct)
                                if (status.isComplete) {
                                    offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                    offlineRegion.setObserver(null)
                                    onComplete()
                                }
                            }

                            override fun onError(error: OfflineRegionError) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                offlineRegion.setObserver(null)
                                onFailure(error.message.ifBlank { "Offline map tile download failed" })
                            }

                            override fun mapboxTileCountLimitExceeded(limit: Long) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                offlineRegion.setObserver(null)
                                onComplete()
                            }
                        })
                        offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                    }

                    override fun onError(error: String) {
                        onFailure(error)
                    }
                }
            )
        }.onFailure { e ->
            onFailure(e.message ?: "Unable to initialize offline map storage")
        }
    }

    fun deleteTripOfflineMap(
        context: Context,
        tripId: String,
        onDone: () -> Unit
    ) {
        val appContext = context.applicationContext
        runCatching {
            MapLibre.getInstance(appContext)
            val tag = metadataTagForTrip(tripId)
            OfflineManager.getInstance(appContext).listOfflineRegions(
                object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        val matching = offlineRegions?.filter {
                            it.metadata.toString(Charsets.UTF_8) == tag
                        }.orEmpty()
                        if (matching.isEmpty()) {
                            onDone()
                            return
                        }
                        var remaining = matching.size
                        for (reg in matching) {
                            reg.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                                override fun onDelete() {
                                    remaining -= 1
                                    if (remaining <= 0) onDone()
                                }

                                override fun onError(error: String) {
                                    remaining -= 1
                                    if (remaining <= 0) onDone()
                                }
                            })
                        }
                    }

                    override fun onError(error: String) {
                        onDone()
                    }
                }
            )
        }.onFailure { onDone() }
    }
}
