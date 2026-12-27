package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import com.example.data.local.CachedTileEntity
import com.example.data.local.OfflineDao
import com.example.data.local.OfflineRegionEntity
import com.example.data.model.GeoMath
import com.example.data.model.LandmarkCategory
import com.example.data.model.LatLon
import com.example.data.model.NavigationRoute
import com.example.data.model.NavigationStep
import com.example.data.model.SearchPlaceResult
import com.example.data.model.TravelMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private const val TAG = "MapNetworkService"

enum class MapTileStyle(val label: String) {
    DEFAULT("Default"),
    SATELLITE("Satellite"),
    TERRAIN("Terrain")
}

enum class MapOverlayLayer(val keyPrefix: String) {
    ROADS("sat_roads"),
    LABELS("sat_labels")
}

class MapNetworkService(
    context: Context,
    private val offlineDao: OfflineDao
) {
    private val appContext = context.applicationContext
    private val tilesDir = File(appContext.filesDir, "map_tiles_v2").apply {
        if (!exists()) mkdirs()
    }
    @Volatile
    private var legacyPurged = false

    init {
        val legacyDir = File(appContext.filesDir, "map_tiles")
        if (legacyDir.exists()) {
            legacyDir.deleteRecursively()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "GeoMapAI/1.0 (Android Expedition Atlas)")
                .build()
            chain.proceed(req)
        }
        .build()

    private val memoryCache = object : LruCache<String, Bitmap>(96) {}
    private val inFlightMutex = Mutex()
    private val inFlightKeys = mutableSetOf<String>()

    suspend fun searchPlaces(query: String): List<SearchPlaceResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=json&q=$encoded&limit=8&addressdetails=1"
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Search request failed (${response.code})")
            }
            val body = response.body?.string().orEmpty()
            val array = JSONArray(body)
            val results = mutableListOf<SearchPlaceResult>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val displayName = obj.optString("display_name")
                val shortName = obj.optString("name").ifBlank {
                    displayName.substringBefore(",").trim()
                }
                val categoryStr = obj.optString("class").lowercase()
                val category = when {
                    categoryStr.contains("tourism") || categoryStr.contains("historic") -> LandmarkCategory.LANDMARK
                    categoryStr.contains("natural") || categoryStr.contains("peak") -> LandmarkCategory.VIEWPOINT
                    categoryStr.contains("amenity") -> LandmarkCategory.CAFE
                    categoryStr.contains("highway") || categoryStr.contains("leisure") -> LandmarkCategory.TRAILHEAD
                    else -> LandmarkCategory.LANDMARK
                }
                results.add(
                    SearchPlaceResult(
                        id = obj.optString("place_id", UUID.randomUUID().toString()),
                        name = shortName.take(100),
                        displayAddress = displayName.take(220),
                        position = LatLon(lat, lon),
                        category = category
                    )
                )
            }
            results
        }
    }

    suspend fun reverseGeocode(position: LatLon): String = withContext(Dispatchers.IO) {
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?format=json&lat=${position.lat}&lon=${position.lon}"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext GeoMath.formatCoords(position)
                val obj = JSONObject(response.body?.string().orEmpty())
                obj.optString("display_name").ifBlank { GeoMath.formatCoords(position) }.take(200)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            GeoMath.formatCoords(position)
        }
    }

    suspend fun calculateRoute(
        origin: LatLon,
        destination: LatLon,
        destinationName: String,
        mode: TravelMode,
        offlineMode: Boolean
    ): NavigationRoute = withContext(Dispatchers.IO) {
        if (!offlineMode) {
            try {
                val url =
                    "https://router.project-osrm.org/route/v1/${mode.osrmProfile}/" +
                        "${origin.lon},${origin.lat};${destination.lon},${destination.lat}" +
                        "?overview=full&geometries=geojson&steps=true"
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val json = JSONObject(response.body?.string().orEmpty())
                        val routes = json.optJSONArray("routes")
                        if (routes != null && routes.length() > 0) {
                            val r0 = routes.getJSONObject(0)
                            val distance = r0.optDouble("distance", 0.0)
                            val duration = r0.optDouble("duration", 0.0)
                            val coords = r0.getJSONObject("geometry").getJSONArray("coordinates")
                            val polyline = ArrayList<LatLon>(coords.length())
                            for (i in 0 until coords.length()) {
                                val pair = coords.getJSONArray(i)
                                polyline.add(LatLon(pair.getDouble(1), pair.getDouble(0)))
                            }
                            val steps = mutableListOf<NavigationStep>()
                            val legs = r0.optJSONArray("legs")
                            if (legs != null && legs.length() > 0) {
                                val rawSteps = legs.getJSONObject(0).optJSONArray("steps")
                                if (rawSteps != null) {
                                    for (s in 0 until rawSteps.length()) {
                                        val stepObj = rawSteps.getJSONObject(s)
                                        val maneuver = stepObj.optJSONObject("maneuver")
                                        val mType = maneuver?.optString("type", "turn") ?: "turn"
                                        val modifier = maneuver?.optString("modifier", "").orEmpty()
                                        val locArr = maneuver?.optJSONArray("location")
                                        val loc = if (locArr != null && locArr.length() >= 2) {
                                            LatLon(locArr.getDouble(1), locArr.getDouble(0))
                                        } else {
                                            origin
                                        }
                                        val roadName = stepObj.optString("name", "").trim()
                                        val instr = buildStepInstruction(mType, modifier, roadName, destinationName)
                                        steps.add(
                                            NavigationStep(
                                                instruction = instr,
                                                distanceMeters = stepObj.optDouble("distance", 0.0),
                                                durationSeconds = stepObj.optDouble("duration", 0.0),
                                                location = loc,
                                                maneuverType = if (modifier.isNotBlank()) modifier else mType
                                            )
                                        )
                                    }
                                }
                            }
                            if (polyline.size >= 2) {
                                return@withContext NavigationRoute(
                                    destinationName = destinationName,
                                    destination = destination,
                                    mode = mode,
                                    polyline = polyline,
                                    totalDistanceMeters = distance,
                                    totalDurationSeconds = duration,
                                    steps = steps.ifEmpty { buildFallbackSteps(origin, destination, destinationName, distance, duration) },
                                    isOfflineEstimated = false
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "OSRM route fetch failed, falling back to offline geodesic route", e)
            }
        }

        // Offline / geodesic fallback route
        val dist = GeoMath.haversineMeters(origin, destination)
        val duration = (dist / mode.fallbackSpeedMps).coerceAtLeast(60.0)
        val mid1 = LatLon(
            origin.lat + (destination.lat - origin.lat) * 0.33,
            origin.lon + (destination.lon - origin.lon) * 0.33
        )
        val mid2 = LatLon(
            origin.lat + (destination.lat - origin.lat) * 0.66,
            origin.lon + (destination.lon - origin.lon) * 0.66
        )
        NavigationRoute(
            destinationName = destinationName,
            destination = destination,
            mode = mode,
            polyline = listOf(origin, mid1, mid2, destination),
            totalDistanceMeters = dist,
            totalDurationSeconds = duration,
            steps = buildFallbackSteps(origin, destination, destinationName, dist, duration),
            isOfflineEstimated = true
        )
    }

    private fun buildStepInstruction(
        type: String,
        modifier: String,
        roadName: String,
        destinationName: String
    ): String {
        val onto = if (roadName.isNotBlank()) " onto $roadName" else ""
        return when (type) {
            "depart" -> "Head ${modifier.ifBlank { "forward" }}$onto"
            "arrive" -> "Arrive at $destinationName"
            "turn", "new name", "end of road" -> "Turn ${modifier.ifBlank { "ahead" }}$onto"
            "roundabout", "rotary" -> "Enter roundabout and exit${onto}"
            "fork" -> "Keep ${modifier.ifBlank { "right" }}$onto"
            else -> "Continue ${modifier.ifBlank { "straight" }}$onto"
        }.trim()
    }

    private fun buildFallbackSteps(
        origin: LatLon,
        destination: LatLon,
        destinationName: String,
        distance: Double,
        duration: Double
    ): List<NavigationStep> {
        val bearing = GeoMath.bearingDegrees(origin, destination)
        val dir = GeoMath.compassDirection(bearing)
        return listOf(
            NavigationStep(
                instruction = "Head $dir toward $destinationName",
                distanceMeters = distance,
                durationSeconds = duration,
                location = origin,
                maneuverType = "depart"
            ),
            NavigationStep(
                instruction = "Arrive at $destinationName",
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                location = destination,
                maneuverType = "arrive"
            )
        )
    }

    fun getMemoryTile(style: MapTileStyle, zoom: Int, x: Int, y: Int): Bitmap? {
        return memoryCache.get("${style.name}/$zoom/$x/$y")
    }

    fun getMemoryOverlayTile(layer: MapOverlayLayer, zoom: Int, x: Int, y: Int): Bitmap? {
        return memoryCache.get("${layer.keyPrefix}/$zoom/$x/$y")
    }

    suspend fun loadOrFetchOverlayTile(
        layer: MapOverlayLayer,
        zoom: Int,
        x: Int,
        y: Int,
        offlineMode: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        val maxIndex = 2.0.pow(zoom).toInt()
        if (y < 0 || y >= maxIndex) return@withContext null
        val wrappedX = ((x % maxIndex) + maxIndex) % maxIndex
        val key = "${layer.keyPrefix}/$zoom/$wrappedX/$y"

        memoryCache.get(key)?.let { return@withContext it }

        val file = File(tilesDir, "${layer.keyPrefix}_${zoom}_${wrappedX}_${y}.tile")
        if (file.exists() && file.length() > 0) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
                memoryCache.put(key, bmp)
                return@withContext bmp
            }
        }

        if (offlineMode) return@withContext null

        val shouldFetch = inFlightMutex.withLock {
            if (key in inFlightKeys) false else {
                inFlightKeys.add(key)
                true
            }
        }
        if (!shouldFetch) return@withContext null

        try {
            val url = when (layer) {
                MapOverlayLayer.ROADS ->
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$zoom/$y/$wrappedX"
                MapOverlayLayer.LABELS ->
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$zoom/$y/$wrappedX"
            }
            val request = Request.Builder().url(url).get().build()
            val bytes = client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (contentType.startsWith("image/") || contentType.isEmpty()) {
                        resp.body?.bytes()?.takeIf { it.size > 100 }
                    } else null
                } else null
            } ?: return@withContext null

            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            file.writeBytes(bytes)
            memoryCache.put(key, bmp)
            bmp
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            inFlightMutex.withLock {
                inFlightKeys.remove(key)
            }
        }
    }

    suspend fun loadOrFetchTile(
        style: MapTileStyle,
        zoom: Int,
        x: Int,
        y: Int,
        offlineMode: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!legacyPurged) {
            legacyPurged = true
            try {
                offlineDao.purgeLegacyTiles()
            } catch (_: Exception) {
            }
        }
        val maxIndex = 2.0.pow(zoom).toInt()
        if (y < 0 || y >= maxIndex) return@withContext null
        val wrappedX = ((x % maxIndex) + maxIndex) % maxIndex
        val key = "${style.name}/$zoom/$wrappedX/$y"

        memoryCache.get(key)?.let { return@withContext it }

        val file = File(tilesDir, "${style.name.lowercase()}_${zoom}_${wrappedX}_${y}.tile")
        if (file.exists() && file.length() > 0) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
                memoryCache.put(key, bmp)
                return@withContext bmp
            }
        }

        if (offlineMode) return@withContext null

        val shouldFetch = inFlightMutex.withLock {
            if (key in inFlightKeys) false else {
                inFlightKeys.add(key)
                true
            }
        }
        if (!shouldFetch) return@withContext null

        try {
            val bytes = downloadTileBytes(style, zoom, wrappedX, y) ?: return@withContext null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            file.writeBytes(bytes)
            offlineDao.insertTile(
                CachedTileEntity(
                    tileKey = key,
                    zoom = zoom,
                    x = wrappedX,
                    y = y,
                    filePath = file.absolutePath,
                    sizeBytes = bytes.size.toLong(),
                    cachedAtMs = System.currentTimeMillis()
                )
            )
            memoryCache.put(key, bmp)
            bmp
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Tile load error for $key: ${e.message}")
            null
        } finally {
            inFlightMutex.withLock {
                inFlightKeys.remove(key)
            }
        }
    }

    private fun downloadTileBytes(style: MapTileStyle, zoom: Int, x: Int, y: Int): ByteArray? {
        val urls = when (style) {
            MapTileStyle.DEFAULT -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$zoom/$y/$x",
                "https://tile.openstreetmap.org/$zoom/$x/$y.png"
            )
            MapTileStyle.SATELLITE -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$y/$x"
            )
            MapTileStyle.TERRAIN -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$zoom/$y/$x",
                "https://tile.openstreetmap.org/$zoom/$x/$y.png"
            )
        }
        for (url in urls) {
            try {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val contentType = resp.header("Content-Type").orEmpty().lowercase()
                        if (contentType.startsWith("image/") || contentType.isEmpty()) {
                            val data = resp.body?.bytes()
                            if (data != null && data.size > 100) return data
                        }
                    }
                }
            } catch (_: Exception) {
                // try next tile mirror
            }
        }
        return null
    }

    suspend fun downloadOfflineRegion(
        name: String,
        center: LatLon,
        baseZoom: Int,
        style: MapTileStyle = MapTileStyle.DEFAULT,
        onProgress: (Int, Int) -> Unit
    ): OfflineRegionEntity = withContext(Dispatchers.IO) {
        val zMin = baseZoom.coerceIn(11, 14)
        val zMax = (zMin + 2).coerceAtMost(16)
        val coordsToFetch = mutableListOf<Triple<Int, Int, Int>>()

        for (z in zMin..zMax) {
            val cx = floor(GeoMath.lonToTileX(center.lon, z)).toInt()
            val cy = floor(GeoMath.latToTileY(center.lat, z)).toInt()
            val radius = if (z == zMax) 2 else 1
            val maxIdx = 2.0.pow(z).toInt()
            for (dx in -radius..radius) {
                for (dy in -radius..radius) {
                    val ty = cy + dy
                    if (ty in 0 until maxIdx) {
                        val tx = ((cx + dx) % maxIdx + maxIdx) % maxIdx
                        coordsToFetch.add(Triple(z, tx, ty))
                    }
                }
            }
        }

        var totalBytes = 0L
        var downloaded = 0
        val total = coordsToFetch.size
        for ((z, x, y) in coordsToFetch) {
            val file = File(tilesDir, "${style.name.lowercase()}_${z}_${x}_${y}.tile")
            if (file.exists() && file.length() > 0) {
                totalBytes += file.length()
            } else {
                val bytes = downloadTileBytes(style, z, x, y)
                if (bytes != null) {
                    file.writeBytes(bytes)
                    totalBytes += bytes.size
                    offlineDao.insertTile(
                        CachedTileEntity(
                            tileKey = "${style.name}/$z/$x/$y",
                            zoom = z,
                            x = x,
                            y = y,
                            filePath = file.absolutePath,
                            sizeBytes = bytes.size.toLong(),
                            cachedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
            downloaded++
            onProgress(downloaded, total)
        }

        val region = OfflineRegionEntity(
            id = "region_${System.currentTimeMillis()}",
            name = name.ifBlank { "Sector ${GeoMath.formatCoords(center)}" },
            centerLat = center.lat,
            centerLon = center.lon,
            zoomMin = zMin,
            zoomMax = zMax,
            tileCount = downloaded,
            sizeBytes = totalBytes,
            downloadedAtMs = System.currentTimeMillis()
        )
        offlineDao.insertRegion(region)
        region
    }
}
