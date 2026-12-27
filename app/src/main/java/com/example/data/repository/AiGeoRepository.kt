package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiLandmarkInsight
import com.example.data.model.AiPhotoExploration
import com.example.data.model.ChatTurn
import com.example.data.model.LatLon
import com.example.data.model.TravelMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiGeoRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiGeoRepository {

    private val landmarkInsightSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Official or recognized name of the landmark or area"),
            "eraOrStyle" to Schema.string(description = "Architectural style, geological formation, or historical era"),
            "summary" to Schema.string(description = "Rich 2-3 sentence cultural, historical, or geographic summary"),
            "highlights" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 specific notable details, viewpoints, or features"
            ),
            "bestTimeToVisit" to Schema.string(description = "Best time of day or season for lighting and crowds"),
            "photographyTip" to Schema.string(description = "Actionable framing or camera angle tip for travelers"),
            "nearbyGem" to Schema.string(description = "One compelling nearby viewpoint, street, or stop within walking distance")
        )
    )

    private val photoExploreSchema = Schema.obj(
        properties = mapOf(
            "landmarkName" to Schema.string(description = "Identified landmark, building, natural feature, or scene title"),
            "locationLabel" to Schema.string(description = "City, region, and country"),
            "estimatedLat" to Schema.double(description = "Estimated WGS84 latitude in decimal degrees"),
            "estimatedLon" to Schema.double(description = "Estimated WGS84 longitude in decimal degrees"),
            "confidenceLabel" to Schema.string(description = "High, Medium, or Exploratory visual match"),
            "eraOrStyle" to Schema.string(description = "Architectural style, natural classification, or historical period"),
            "story" to Schema.string(description = "Engaging 3-4 sentence story and geographic context behind what is shown"),
            "visitorTips" to Schema.array(
                items = Schema.string(),
                description = "3 practical exploration or visitor tips"
            ),
            "photoAngles" to Schema.string(description = "Recommended perspective or composition notes")
        )
    )

    private fun insightConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = landmarkInsightSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun photoConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = photoExploreSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = insightConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = insightConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryPhotoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = photoConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPhotoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = photoConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeLandmark(
        name: String,
        position: LatLon,
        address: String
    ): AiLandmarkInsight {
        val prompt = """
            Analyze this geographic location for an expedition map traveler:
            Place Name: $name
            Address/Region: ${address.ifBlank { "Coordinates only" }}
            Coordinates: ${position.lat}, ${position.lon}
            Provide accurate historical/geographic context, 3-4 concrete highlights, best time to visit, a photography tip, and one nearby gem.
        """.trimIndent()

        val jsonString = runWithFallback(primaryInsightModel, fallbackInsightModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty landmark analysis.")
        }

        val json = JSONObject(jsonString)
        val highlightsArr = json.optJSONArray("highlights")
        val highlights = buildList {
            if (highlightsArr != null) {
                for (i in 0 until highlightsArr.length()) {
                    val item = highlightsArr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return AiLandmarkInsight(
            title = json.optString("title", name),
            eraOrStyle = json.optString("eraOrStyle", "Geographic Landmark"),
            summary = json.optString("summary"),
            highlights = highlights,
            bestTimeToVisit = json.optString("bestTimeToVisit", "Morning or golden hour"),
            photographyTip = json.optString("photographyTip"),
            nearbyGem = json.optString("nearbyGem")
        )
    }

    suspend fun explorePhoto(
        bitmap: Bitmap,
        userHint: String
    ): AiPhotoExploration {
        val scaled = scaleBitmapForAi(bitmap)
        val prompt = content {
            image(scaled)
            text(
                buildString {
                    append("Identify the landmark, architectural site, or natural landscape in this photo. ")
                    append("Provide its most likely location name, estimated WGS84 latitude and longitude, era/style, story, 3 visitor tips, and photo composition notes. ")
                    if (userHint.isNotBlank()) {
                        append("User context hint: $userHint")
                    }
                }
            )
        }

        val jsonString = runWithFallback(primaryPhotoModel, fallbackPhotoModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty photo analysis.")
        }

        val json = JSONObject(jsonString)
        val tipsArr = json.optJSONArray("visitorTips")
        val tips = buildList {
            if (tipsArr != null) {
                for (i in 0 until tipsArr.length()) {
                    val item = tipsArr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return AiPhotoExploration(
            landmarkName = json.optString("landmarkName", "Unidentified Landmark"),
            locationLabel = json.optString("locationLabel", "Unknown Region"),
            estimatedLat = json.optDouble("estimatedLat", 37.8199).coerceIn(-85.0, 85.0),
            estimatedLon = json.optDouble("estimatedLon", -122.4783).coerceIn(-180.0, 180.0),
            confidenceLabel = json.optString("confidenceLabel", "Exploratory"),
            eraOrStyle = json.optString("eraOrStyle", "Landmark"),
            story = json.optString("story"),
            visitorTips = tips,
            photoAngles = json.optString("photoAngles")
        )
    }

    suspend fun streamPathBriefing(
        pathName: String,
        mode: TravelMode,
        distanceText: String,
        waypoints: List<LatLon>,
        onPartial: (String) -> Unit
    ): String {
        val start = waypoints.first()
        val end = waypoints.last()
        val prompt = """
            Write a concise, practical 3-sentence expedition briefing for a custom ${mode.label.lowercase()} route named "$pathName".
            Distance: $distanceText.
            Start coordinates: ${start.lat}, ${start.lon}.
            End coordinates: ${end.lat}, ${end.lon}.
            Waypoints count: ${waypoints.size}.
            Mention pacing, terrain awareness, and a scenic tip without inventing fake street names.
        """.trimIndent()

        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) throw IllegalStateException("AI returned an empty route briefing.")
        return result
    }

    suspend fun streamPhotoFollowUp(
        question: String,
        landmarkContext: String,
        history: List<ChatTurn>,
        onPartial: (String) -> Unit
    ): String {
        val chatHistory = buildList {
            add(content("user") { text("Context for the place we are exploring: $landmarkContext") })
            add(content("model") { text("Got it. Ask me anything about this landmark, nearby spots, routes, or history.") })
            history.forEach { turn ->
                add(content(if (turn.isUser) "user" else "model") { text(turn.text) })
            }
        }

        val reply = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (reply.isBlank()) throw IllegalStateException("AI returned an empty reply.")
        return reply
    }

    suspend fun streamAreaGuide(
        areaName: String,
        position: LatLon,
        zoomLevel: Double,
        userQuestion: String,
        onPartial: (String) -> Unit
    ): String {
        val scaleHint = when {
            zoomLevel < 6.0 -> "country/continental overview"
            zoomLevel < 11.0 -> "regional/city overview"
            else -> "neighborhood and street-level"
        }
        val prompt = """
            You are an expert geographic guide inside GeoMap AI.
            Location context: ${areaName.ifBlank { "Coordinates ${position.lat}, ${position.lon}" }}
            Coordinates: ${position.lat}, ${position.lon} (map view: $scaleHint, zoom ${String.format(java.util.Locale.US, "%.1f", zoomLevel)})
            Traveler question: $userQuestion
            Give a helpful, grounded, concise answer (3-5 crisp sentences or short bullets) tailored to this area and scale. Do not fabricate street numbers or opening hours.
        """.trimIndent()

        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) throw IllegalStateException("AI returned an empty area guide.")
        return result
    }

    private fun scaleBitmapForAi(bitmap: Bitmap): Bitmap {
        val maxDim = 1280
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
