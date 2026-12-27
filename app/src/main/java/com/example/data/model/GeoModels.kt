package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.*

enum class LandmarkCategory(val label: String, val colorHex: Long) {
    LANDMARK("Landmark", 0xFF0E6E5D),
    VIEWPOINT("Viewpoint", 0xFFD98E2B),
    TRAILHEAD("Trailhead", 0xFF15803D),
    CULTURE("Culture", 0xFF7C3AED),
    CAFE("Stop & Cafe", 0xFFDC2626),
    CUSTOM("Custom Pin", 0xFF1D6FE8);

    companion object {
        fun fromRaw(raw: String?): LandmarkCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LANDMARK
    }
}

enum class TravelMode(
    val label: String,
    val osrmProfile: String,
    val fallbackSpeedMps: Double
) {
    WALK("Walk", "foot", 1.38),
    HIKE("Hike", "foot", 1.15),
    CYCLE("Cycle", "bike", 4.5),
    DRIVE("Drive", "driving", 13.8);

    companion object {
        fun fromRaw(raw: String?): TravelMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WALK
    }
}

data class LatLon(
    val lat: Double,
    val lon: Double
) {
    fun toCoordString(): String = "%.6f,%.6f".format(java.util.Locale.US, lat, lon)

    companion object {
        fun fromCoordString(raw: String): LatLon? {
            val parts = raw.split(",")
            if (parts.size != 2) return null
            val la = parts[0].trim().toDoubleOrNull() ?: return null
            val lo = parts[1].trim().toDoubleOrNull() ?: return null
            return LatLon(la, lo)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SavedLandmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = LandmarkCategory.LANDMARK.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String = "",
    val notes: String = "",
    val aiSummary: String? = null,
    val aiHighlights: List<String> = emptyList(),
    val aiBestTime: String? = null,
    val offlineCached: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): LandmarkCategory = LandmarkCategory.fromRaw(category)
    fun position(): LatLon = LatLon(latitude, longitude)
}

@Keep
@IgnoreExtraProperties
data class CustomPath(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val activityType: String = TravelMode.HIKE.name,
    val distanceMeters: Double = 0.0,
    val estimatedMinutes: Long = 0L,
    val colorHex: String = "#0E6E5D",
    val waypointCoords: List<String> = emptyList(),
    val aiBriefing: String? = null,
    val offlineCached: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun travelModeEnum(): TravelMode = TravelMode.fromRaw(activityType)
    fun parsedWaypoints(): List<LatLon> = waypointCoords.mapNotNull { LatLon.fromCoordString(it) }
}

data class SearchPlaceResult(
    val id: String,
    val name: String,
    val displayAddress: String,
    val position: LatLon,
    val category: LandmarkCategory = LandmarkCategory.LANDMARK,
    val isFromSaved: Boolean = false
)

data class NavigationStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val location: LatLon,
    val maneuverType: String = "straight"
)

data class NavigationRoute(
    val destinationName: String,
    val destination: LatLon,
    val mode: TravelMode,
    val polyline: List<LatLon>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val steps: List<NavigationStep>,
    val isOfflineEstimated: Boolean = false
)

data class AiLandmarkInsight(
    val title: String,
    val eraOrStyle: String,
    val summary: String,
    val highlights: List<String>,
    val bestTimeToVisit: String,
    val photographyTip: String,
    val nearbyGem: String
)

data class AiPhotoExploration(
    val landmarkName: String,
    val locationLabel: String,
    val estimatedLat: Double,
    val estimatedLon: Double,
    val confidenceLabel: String,
    val eraOrStyle: String,
    val story: String,
    val visitorTips: List<String>,
    val photoAngles: String
)

data class ChatTurn(
    val isUser: Boolean,
    val text: String
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val partialText: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object GeoMath {
    private const val EARTH_RADIUS_M = 6371000.0

    fun haversineMeters(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val sinDLat = sin(dLat / 2)
        val sinDLon = sin(dLon / 2)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
    }

    fun polylineDistanceMeters(points: List<LatLon>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until points.lastIndex) {
            sum += haversineMeters(points[i], points[i + 1])
        }
        return sum
    }

    fun bearingDegrees(from: LatLon, to: LatLon): Double {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun compassDirection(bearing: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((bearing + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)
        return dirs[idx]
    }

    fun latToTileY(lat: Double, zoom: Int): Double {
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val rad = Math.toRadians(clampedLat)
        val n = 2.0.pow(zoom)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
    }

    fun lonToTileX(lon: Double, zoom: Int): Double {
        val n = 2.0.pow(zoom)
        return (lon + 180.0) / 360.0 * n
    }

    fun tileXToLon(x: Double, zoom: Int): Double {
        val n = 2.0.pow(zoom)
        return x / n * 360.0 - 180.0
    }

    fun tileYToLat(y: Double, zoom: Int): Double {
        val n = 2.0.pow(zoom)
        val rad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
        return Math.toDegrees(rad)
    }

    fun formatDistance(meters: Double): String {
        return when {
            meters < 1000.0 -> "${meters.roundToInt()} m"
            meters < 10_000.0 -> String.format(java.util.Locale.US, "%.1f km", meters / 1000.0)
            else -> "${(meters / 1000.0).roundToInt()} km"
        }
    }

    fun formatDuration(seconds: Double): String {
        val mins = (seconds / 60.0).roundToInt().coerceAtLeast(1)
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) "${h}h ${m}m" else "${m} min"
    }

    fun formatCoords(pos: LatLon): String =
        String.format(java.util.Locale.US, "%.4f°, %.4f°", pos.lat, pos.lon)
}
