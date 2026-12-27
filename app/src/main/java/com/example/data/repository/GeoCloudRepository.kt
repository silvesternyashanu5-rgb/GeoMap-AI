package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.CachedLandmarkEntity
import com.example.data.local.CachedPathEntity
import com.example.data.local.OfflineDao
import com.example.data.model.AiLandmarkInsight
import com.example.data.model.CustomPath
import com.example.data.model.LandmarkCategory
import com.example.data.model.LatLon
import com.example.data.model.SavedLandmark
import com.example.data.model.TravelMode
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GeoCloudRepository(
    private val db: FirebaseFirestore,
    private val offlineDao: OfflineDao,
    private val auth: FirebaseAuth = Firebase.auth,
    private val isLocalGuestMode: Boolean = false
) {
    companion object {
        const val LOCAL_GUEST_UID = "__local_guest__"
    }

    constructor(context: Context, offlineDao: OfflineDao, isLocalGuestMode: Boolean = false) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        offlineDao = offlineDao,
        isLocalGuestMode = isLocalGuestMode
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeLandmarks(userId: String): Flow<List<SavedLandmark>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        if (isLocalGuestMode || userId == LOCAL_GUEST_UID) {
            emitAll(observeOfflineLandmarks(LOCAL_GUEST_UID))
            return@flow
        }
        val path = "users/$userId/landmarks"
        emitAll(
            db.collection("users").document(userId).collection("landmarks")
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        SavedLandmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

                    offlineDao.upsertLandmarks(items.map { it.toCacheEntity() })
                    items
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOfflineLandmarks(userId: String): Flow<List<SavedLandmark>> =
        offlineDao.observeCachedLandmarks(userId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeCustomPaths(userId: String): Flow<List<CustomPath>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        if (isLocalGuestMode || userId == LOCAL_GUEST_UID) {
            emitAll(observeOfflinePaths(LOCAL_GUEST_UID))
            return@flow
        }
        val path = "users/$userId/custom_paths"
        emitAll(
            db.collection("users").document(userId).collection("custom_paths")
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        CustomPath::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

                    offlineDao.upsertPaths(items.map { it.toCacheEntity() })
                    items
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOfflinePaths(userId: String): Flow<List<CustomPath>> =
        offlineDao.observeCachedPaths(userId).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun saveLandmark(
        name: String,
        category: LandmarkCategory,
        position: LatLon,
        address: String,
        notes: String,
        aiInsight: AiLandmarkInsight? = null,
        offlineCached: Boolean = true
    ): Result<String> {
        val cleanName = name.trim().take(120)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Landmark name cannot be empty"))
        val docId = "lm_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        if (isLocalGuestMode) {
            return try {
                offlineDao.upsertLandmarks(
                    listOf(
                        CachedLandmarkEntity(
                            id = docId,
                            userId = LOCAL_GUEST_UID,
                            name = cleanName,
                            category = category.name,
                            latitude = position.lat.coerceIn(-90.0, 90.0),
                            longitude = position.lon.coerceIn(-180.0, 180.0),
                            address = address.trim().take(250),
                            notes = notes.trim().take(1000),
                            aiSummary = aiInsight?.summary?.take(3000),
                            aiHighlightsJoined = aiInsight?.highlights?.take(10)?.joinToString("\n").orEmpty(),
                            aiBestTime = aiInsight?.bestTimeToVisit?.take(300),
                            offlineCached = offlineCached,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                )
                Result.success(docId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/landmarks"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("landmarks").document(docId)
            docPath = docRef.path

            val payload = buildMap<String, Any?> {
                put("userId", uid)
                put("name", cleanName)
                put("category", category.name)
                put("latitude", position.lat.coerceIn(-90.0, 90.0))
                put("longitude", position.lon.coerceIn(-180.0, 180.0))
                put("address", address.trim().take(250))
                put("notes", notes.trim().take(1000))
                put("offlineCached", offlineCached)
                if (aiInsight != null) {
                    put("aiSummary", aiInsight.summary.take(3000))
                    put("aiHighlights", aiInsight.highlights.take(10))
                    put("aiBestTime", aiInsight.bestTimeToVisit.take(300))
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLandmarkAiInsight(
        landmarkId: String,
        insight: AiLandmarkInsight
    ): Result<Unit> {
        if (isLocalGuestMode) {
            return try {
                offlineDao.updateCachedLandmarkInsight(
                    id = landmarkId,
                    summary = insight.summary.take(3000),
                    highlightsJoined = insight.highlights.take(10).joinToString("\n"),
                    bestTime = insight.bestTimeToVisit.take(300),
                    updatedAtMs = System.currentTimeMillis()
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/landmarks/$landmarkId"
        return try {
            val uid = requireUserId()
            require(landmarkId.isNotBlank()) { "Landmark ID required" }
            val docRef = db.collection("users").document(uid).collection("landmarks").document(landmarkId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "aiSummary" to insight.summary.take(3000),
                    "aiHighlights" to insight.highlights.take(10),
                    "aiBestTime" to insight.bestTimeToVisit.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLandmarkOffline(landmarkId: String, cached: Boolean): Result<Unit> {
        if (isLocalGuestMode) {
            return try {
                offlineDao.updateCachedLandmarkOffline(landmarkId, cached, System.currentTimeMillis())
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/landmarks/$landmarkId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("landmarks").document(landmarkId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "offlineCached" to cached,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteLandmark(landmarkId: String): Result<Unit> {
        if (isLocalGuestMode) {
            return try {
                offlineDao.deleteCachedLandmark(landmarkId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/landmarks/$landmarkId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("landmarks").document(landmarkId)
            docPath = docRef.path
            docRef.delete().await()
            offlineDao.deleteCachedLandmark(landmarkId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCustomPath(
        name: String,
        mode: TravelMode,
        waypoints: List<LatLon>,
        distanceMeters: Double,
        estimatedMinutes: Long,
        colorHex: String,
        aiBriefing: String?,
        offlineCached: Boolean = true
    ): Result<String> {
        val cleanName = name.trim().take(120)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Path name cannot be empty"))
        if (waypoints.size !in 2..200) return Result.failure(IllegalArgumentException("Path must have 2 to 200 waypoints"))
        val docId = "path_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        if (isLocalGuestMode) {
            return try {
                offlineDao.upsertPaths(
                    listOf(
                        CachedPathEntity(
                            id = docId,
                            userId = LOCAL_GUEST_UID,
                            name = cleanName,
                            activityType = mode.name,
                            distanceMeters = distanceMeters.coerceAtLeast(0.0),
                            estimatedMinutes = estimatedMinutes.coerceAtLeast(0L),
                            colorHex = colorHex.take(12),
                            waypointCoordsJoined = waypoints.joinToString(";") { it.toCoordString() },
                            aiBriefing = aiBriefing?.take(2000),
                            offlineCached = offlineCached,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                )
                Result.success(docId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/custom_paths"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("custom_paths").document(docId)
            docPath = docRef.path

            val payload = buildMap<String, Any?> {
                put("userId", uid)
                put("name", cleanName)
                put("activityType", mode.name)
                put("distanceMeters", distanceMeters.coerceAtLeast(0.0))
                put("estimatedMinutes", estimatedMinutes.coerceAtLeast(0L))
                put("colorHex", colorHex.take(12))
                put("waypointCoords", waypoints.map { it.toCoordString() })
                if (!aiBriefing.isNullOrBlank()) {
                    put("aiBriefing", aiBriefing.take(2000))
                }
                put("offlineCached", offlineCached)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomPath(pathId: String): Result<Unit> {
        if (isLocalGuestMode) {
            return try {
                offlineDao.deleteCachedPath(pathId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/custom_paths/$pathId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("custom_paths").document(pathId)
            docPath = docRef.path
            docRef.delete().await()
            offlineDao.deleteCachedPath(pathId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun SavedLandmark.toCacheEntity() = CachedLandmarkEntity(
        id = id,
        userId = userId,
        name = name,
        category = category,
        latitude = latitude,
        longitude = longitude,
        address = address,
        notes = notes,
        aiSummary = aiSummary,
        aiHighlightsJoined = aiHighlights.joinToString("\n"),
        aiBestTime = aiBestTime,
        offlineCached = offlineCached,
        updatedAtMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )

    private fun CachedLandmarkEntity.toDomain() = SavedLandmark(
        id = id,
        userId = userId,
        name = name,
        category = category,
        latitude = latitude,
        longitude = longitude,
        address = address,
        notes = notes,
        aiSummary = aiSummary,
        aiHighlights = aiHighlightsJoined.split("\n").filter { it.isNotBlank() },
        aiBestTime = aiBestTime,
        offlineCached = offlineCached
    )

    private fun CustomPath.toCacheEntity() = CachedPathEntity(
        id = id,
        userId = userId,
        name = name,
        activityType = activityType,
        distanceMeters = distanceMeters,
        estimatedMinutes = estimatedMinutes,
        colorHex = colorHex,
        waypointCoordsJoined = waypointCoords.joinToString(";"),
        aiBriefing = aiBriefing,
        offlineCached = offlineCached,
        updatedAtMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )

    private fun CachedPathEntity.toDomain() = CustomPath(
        id = id,
        userId = userId,
        name = name,
        activityType = activityType,
        distanceMeters = distanceMeters,
        estimatedMinutes = estimatedMinutes,
        colorHex = colorHex,
        waypointCoords = waypointCoordsJoined.split(";").filter { it.isNotBlank() },
        aiBriefing = aiBriefing,
        offlineCached = offlineCached
    )
}
