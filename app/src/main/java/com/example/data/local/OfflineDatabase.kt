package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_regions")
data class OfflineRegionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val centerLat: Double,
    val centerLon: Double,
    val zoomMin: Int,
    val zoomMax: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val downloadedAtMs: Long
)

@Entity(tableName = "cached_tiles")
data class CachedTileEntity(
    @PrimaryKey val tileKey: String,
    val zoom: Int,
    val x: Int,
    val y: Int,
    val filePath: String,
    val sizeBytes: Long,
    val cachedAtMs: Long
)

@Entity(tableName = "cached_landmarks")
data class CachedLandmarkEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val notes: String,
    val aiSummary: String?,
    val aiHighlightsJoined: String,
    val aiBestTime: String?,
    val offlineCached: Boolean,
    val updatedAtMs: Long
)

@Entity(tableName = "cached_paths")
data class CachedPathEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val activityType: String,
    val distanceMeters: Double,
    val estimatedMinutes: Long,
    val colorHex: String,
    val waypointCoordsJoined: String,
    val aiBriefing: String?,
    val offlineCached: Boolean,
    val updatedAtMs: Long
)

@Dao
interface OfflineDao {
    @Query("SELECT * FROM offline_regions ORDER BY downloadedAtMs DESC")
    fun observeRegions(): Flow<List<OfflineRegionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRegion(region: OfflineRegionEntity)

    @Query("DELETE FROM offline_regions WHERE id = :regionId")
    suspend fun deleteRegion(regionId: String)

    @Query("SELECT * FROM cached_tiles WHERE tileKey = :key LIMIT 1")
    suspend fun getTile(key: String): CachedTileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTile(tile: CachedTileEntity)

    @Query("SELECT COUNT(*) FROM cached_tiles")
    fun observeTileCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM cached_tiles")
    fun observeTotalTileBytes(): Flow<Long>

    @Query("DELETE FROM cached_tiles WHERE filePath NOT LIKE '%map_tiles_v2%'")
    suspend fun purgeLegacyTiles()

    @Query("SELECT * FROM cached_landmarks WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeCachedLandmarks(userId: String): Flow<List<CachedLandmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLandmarks(items: List<CachedLandmarkEntity>)

    @Query("DELETE FROM cached_landmarks WHERE id = :id")
    suspend fun deleteCachedLandmark(id: String)

    @Query("UPDATE cached_landmarks SET aiSummary = :summary, aiHighlightsJoined = :highlightsJoined, aiBestTime = :bestTime, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateCachedLandmarkInsight(id: String, summary: String, highlightsJoined: String, bestTime: String, updatedAtMs: Long)

    @Query("UPDATE cached_landmarks SET offlineCached = :cached, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateCachedLandmarkOffline(id: String, cached: Boolean, updatedAtMs: Long)

    @Query("SELECT * FROM cached_paths WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeCachedPaths(userId: String): Flow<List<CachedPathEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPaths(items: List<CachedPathEntity>)

    @Query("DELETE FROM cached_paths WHERE id = :id")
    suspend fun deleteCachedPath(id: String)
}

@Database(
    entities = [
        OfflineRegionEntity::class,
        CachedTileEntity::class,
        CachedLandmarkEntity::class,
        CachedPathEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OfflineDatabase : RoomDatabase() {
    abstract fun offlineDao(): OfflineDao

    companion object {
        @Volatile
        private var instance: OfflineDatabase? = null

        fun getInstance(context: Context): OfflineDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfflineDatabase::class.java,
                    "geomap_offline.db"
                ).build().also { instance = it }
            }
        }
    }
}
