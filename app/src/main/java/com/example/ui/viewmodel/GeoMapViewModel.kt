package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.OfflineDao
import com.example.data.local.OfflineRegionEntity
import com.example.data.model.AiLandmarkInsight
import com.example.data.model.CustomPath
import com.example.data.model.GeoMath
import com.example.data.model.LandmarkCategory
import com.example.data.model.LatLon
import com.example.data.model.NavigationRoute
import com.example.data.model.SavedLandmark
import com.example.data.model.SearchPlaceResult
import com.example.data.model.TravelMode
import com.example.data.model.UiState
import com.example.data.remote.MapNetworkService
import com.example.data.remote.MapOverlayLayer
import com.example.data.remote.MapTileStyle
import com.example.data.repository.AiGeoRepository
import com.example.data.repository.GeoCloudRepository
import com.example.data.repository.LocationRepository
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TAG = "GeoMapVM"

data class SelectedSpot(
    val id: String?,
    val name: String,
    val address: String,
    val position: LatLon,
    val category: LandmarkCategory,
    val notes: String = "",
    val savedLandmark: SavedLandmark? = null
)

class GeoMapViewModel(
    private val currentUserId: String,
    private val cloudRepository: GeoCloudRepository,
    private val offlineDao: OfflineDao,
    private val mapNetworkService: MapNetworkService,
    private val locationRepository: LocationRepository,
    private val aiGeoRepository: AiGeoRepository
) : ViewModel() {

    private val _mapCenter = MutableStateFlow(LatLon(37.8080, -122.4760))
    val mapCenter: StateFlow<LatLon> = _mapCenter.asStateFlow()

    private val _zoomLevel = MutableStateFlow(13.2)
    val zoomLevel: StateFlow<Double> = _zoomLevel.asStateFlow()

    private val _userLocation = MutableStateFlow<LatLon?>(null)
    val userLocation: StateFlow<LatLon?> = _userLocation.asStateFlow()

    private val _offlineMode = MutableStateFlow(false)
    val offlineMode: StateFlow<Boolean> = _offlineMode.asStateFlow()

    private val _mapTileStyle = MutableStateFlow(MapTileStyle.DEFAULT)
    val mapTileStyle: StateFlow<MapTileStyle> = _mapTileStyle.asStateFlow()

    private val _showSatelliteLabels = MutableStateFlow(true)
    val showSatelliteLabels: StateFlow<Boolean> = _showSatelliteLabels.asStateFlow()

    private val _showSavedPins = MutableStateFlow(true)
    val showSavedPins: StateFlow<Boolean> = _showSavedPins.asStateFlow()

    private val _showCustomPaths = MutableStateFlow(true)
    val showCustomPaths: StateFlow<Boolean> = _showCustomPaths.asStateFlow()

    private val _showCoordGrid = MutableStateFlow(false)
    val showCoordGrid: StateFlow<Boolean> = _showCoordGrid.asStateFlow()

    private val _areaAiState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val areaAiState: StateFlow<UiState<String>> = _areaAiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchPlaceResult>>(emptyList())
    val searchResults: StateFlow<List<SearchPlaceResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<LandmarkCategory?>(null)
    val selectedCategoryFilter: StateFlow<LandmarkCategory?> = _selectedCategoryFilter.asStateFlow()

    private val _selectedSpot = MutableStateFlow<SelectedSpot?>(null)
    val selectedSpot: StateFlow<SelectedSpot?> = _selectedSpot.asStateFlow()

    private val _landmarkAiState = MutableStateFlow<UiState<AiLandmarkInsight>>(UiState.Idle)
    val landmarkAiState: StateFlow<UiState<AiLandmarkInsight>> = _landmarkAiState.asStateFlow()

    private val _activeRoute = MutableStateFlow<NavigationRoute?>(null)
    val activeRoute: StateFlow<NavigationRoute?> = _activeRoute.asStateFlow()

    private val _selectedTravelMode = MutableStateFlow(TravelMode.WALK)
    val selectedTravelMode: StateFlow<TravelMode> = _selectedTravelMode.asStateFlow()

    private val _isCalculatingRoute = MutableStateFlow(false)
    val isCalculatingRoute: StateFlow<Boolean> = _isCalculatingRoute.asStateFlow()

    private val _navPointIndex = MutableStateFlow(0)
    val navPointIndex: StateFlow<Int> = _navPointIndex.asStateFlow()

    private val _isDrawingPath = MutableStateFlow(false)
    val isDrawingPath: StateFlow<Boolean> = _isDrawingPath.asStateFlow()

    private val _draftWaypoints = MutableStateFlow<List<LatLon>>(emptyList())
    val draftWaypoints: StateFlow<List<LatLon>> = _draftWaypoints.asStateFlow()

    private val _draftPathBriefingState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val draftPathBriefingState: StateFlow<UiState<String>> = _draftPathBriefingState.asStateFlow()

    private val _offlineDownloadProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val offlineDownloadProgress: StateFlow<Pair<Int, Int>?> = _offlineDownloadProgress.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var locationJob: Job? = null

    private val cloudLandmarksState: StateFlow<UiState<List<SavedLandmark>>> =
        cloudRepository.observeLandmarks(currentUserId)
            .map<List<SavedLandmark>, UiState<List<SavedLandmark>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing landmarks", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync landmarks"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val offlineLandmarks = cloudRepository.observeOfflineLandmarks(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val landmarksState: StateFlow<UiState<List<SavedLandmark>>> =
        combine(cloudLandmarksState, offlineLandmarks, _offlineMode) { cloud, offline, isOffline ->
            if (isOffline) {
                UiState.Success(offline)
            } else {
                when (cloud) {
                    is UiState.Error -> if (offline.isNotEmpty()) UiState.Success(offline) else cloud
                    else -> cloud
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val cloudPathsState: StateFlow<UiState<List<CustomPath>>> =
        cloudRepository.observeCustomPaths(currentUserId)
            .map<List<CustomPath>, UiState<List<CustomPath>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing custom paths", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync custom paths"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val offlinePaths = cloudRepository.observeOfflinePaths(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val customPathsState: StateFlow<UiState<List<CustomPath>>> =
        combine(cloudPathsState, offlinePaths, _offlineMode) { cloud, offline, isOffline ->
            if (isOffline) {
                UiState.Success(offline)
            } else {
                when (cloud) {
                    is UiState.Error -> if (offline.isNotEmpty()) UiState.Success(offline) else cloud
                    else -> cloud
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val offlineRegions: StateFlow<List<OfflineRegionEntity>> =
        offlineDao.observeRegions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cachedTileCount: StateFlow<Int> =
        offlineDao.observeTileCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val cachedTileBytes: StateFlow<Long> =
        offlineDao.observeTotalTileBytes()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    fun getMemoryTile(z: Int, x: Int, y: Int): Bitmap? =
        mapNetworkService.getMemoryTile(_mapTileStyle.value, z, x, y)

    suspend fun loadTile(z: Int, x: Int, y: Int): Bitmap? =
        mapNetworkService.loadOrFetchTile(_mapTileStyle.value, z, x, y, _offlineMode.value)

    fun getMemoryOverlayTile(layer: MapOverlayLayer, z: Int, x: Int, y: Int): Bitmap? =
        mapNetworkService.getMemoryOverlayTile(layer, z, x, y)

    suspend fun loadOverlayTile(layer: MapOverlayLayer, z: Int, x: Int, y: Int): Bitmap? =
        mapNetworkService.loadOrFetchOverlayTile(layer, z, x, y, _offlineMode.value)

    fun setMapTileStyle(style: MapTileStyle) {
        _mapTileStyle.value = style
    }

    fun toggleMapStyle() {
        val all = MapTileStyle.entries
        val next = all[(_mapTileStyle.value.ordinal + 1) % all.size]
        _mapTileStyle.value = next
        _snackbarMessage.value = "Map view: ${next.label}"
    }

    fun toggleSatelliteLabels() {
        _showSatelliteLabels.value = !_showSatelliteLabels.value
    }

    fun toggleSavedPins() {
        _showSavedPins.value = !_showSavedPins.value
    }

    fun toggleCustomPaths() {
        _showCustomPaths.value = !_showCustomPaths.value
    }

    fun toggleCoordGrid() {
        _showCoordGrid.value = !_showCoordGrid.value
    }

    fun askAreaAi(question: String) {
        val cleanQ = question.trim().ifBlank { "What is the local vibe, geography, and best things to explore near this location?" }
        val center = _mapCenter.value
        val zoom = _zoomLevel.value
        viewModelScope.launch {
            _areaAiState.value = UiState.Loading
            try {
                val areaName = if (_offlineMode.value) {
                    GeoMath.formatCoords(center)
                } else {
                    mapNetworkService.reverseGeocode(center)
                }
                val answer = aiGeoRepository.streamAreaGuide(
                    areaName = areaName,
                    position = center,
                    zoomLevel = zoom,
                    userQuestion = cleanQ
                ) { partial ->
                    _areaAiState.value = UiState.Streaming(partial)
                }
                _areaAiState.value = UiState.Success(answer)
            } catch (e: TimeoutCancellationException) {
                _areaAiState.value = UiState.Error("Area AI request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: QuotaExceededException) {
                _areaAiState.value = UiState.Error("Gemini quota reached. Please try again shortly.")
            } catch (e: Exception) {
                _areaAiState.value = UiState.Error(e.localizedMessage ?: "Failed to load AI area guide.")
            }
        }
    }

    fun resetAreaAi() {
        _areaAiState.value = UiState.Idle
    }

    fun startLocationTracking() {
        if (locationJob != null) return
        locationJob = viewModelScope.launch {
            val last = locationRepository.getLastKnownLocation()
            if (last != null) {
                _userLocation.value = last
                _mapCenter.value = last
            }
            locationRepository.observeLocationUpdates()
                .catch { e ->
                    Log.w(TAG, "Location updates unavailable: ${e.message}")
                }
                .collect { pos ->
                    _userLocation.value = pos
                }
        }
    }

    fun centerOnUserLocation() {
        val loc = _userLocation.value
        if (loc != null) {
            _mapCenter.value = loc
            if (_zoomLevel.value < 14.5) _zoomLevel.value = 15.2
        } else {
            _snackbarMessage.value = "Waiting for GPS fix — or tap anywhere on the map to explore."
        }
    }

    fun resetCompassView() {
        val loc = _userLocation.value
        if (loc != null && _zoomLevel.value < 4.0) {
            _mapCenter.value = loc
            _zoomLevel.value = 13.2
        } else if (_zoomLevel.value > 15.0) {
            _zoomLevel.value = 13.0
        } else {
            _zoomLevel.value = 3.2
        }
    }

    fun updateCamera(center: LatLon, zoom: Double) {
        _mapCenter.value = LatLon(center.lat.coerceIn(-85.0, 85.0), ((center.lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0)
        _zoomLevel.value = zoom.coerceIn(2.0, 18.5)
    }

    fun zoomBy(delta: Double) {
        _zoomLevel.value = (_zoomLevel.value + delta).coerceIn(2.0, 18.5)
    }

    fun jumpToCoordinate(position: LatLon, label: String, zoom: Double = 15.2) {
        _mapCenter.value = position
        _zoomLevel.value = zoom
        _selectedSpot.value = SelectedSpot(
            id = null,
            name = label,
            address = GeoMath.formatCoords(position),
            position = position,
            category = LandmarkCategory.LANDMARK
        )
        _landmarkAiState.value = UiState.Idle
    }

    fun toggleOfflineMode() {
        val next = !_offlineMode.value
        _offlineMode.value = next
        _snackbarMessage.value = if (next) {
            "Offline Mode enabled — serving cached tiles, landmarks, and paths."
        } else {
            "Live Atlas enabled — syncing maps and cloud places."
        }
    }

    fun setCategoryFilter(category: LandmarkCategory?) {
        _selectedCategoryFilter.value = if (_selectedCategoryFilter.value == category) null else category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _searchResults.value = emptyList()
        }
    }

    fun executeSearch() {
        val query = _searchQuery.value.trim()
        if (query.isEmpty()) return

        viewModelScope.launch {
            _isSearching.value = true
            try {
                val savedMatches = (landmarksState.value as? UiState.Success)?.data.orEmpty()
                    .filter {
                        it.name.contains(query, ignoreCase = true) ||
                            it.address.contains(query, ignoreCase = true)
                    }
                    .map {
                        SearchPlaceResult(
                            id = it.id,
                            name = it.name,
                            displayAddress = it.address.ifBlank { GeoMath.formatCoords(it.position()) },
                            position = it.position(),
                            category = it.categoryEnum(),
                            isFromSaved = true
                        )
                    }

                val remoteMatches = if (_offlineMode.value) {
                    emptyList()
                } else {
                    mapNetworkService.searchPlaces(query)
                }

                _searchResults.value = (savedMatches + remoteMatches).distinctBy {
                    "${it.name}_${String.format(java.util.Locale.US, "%.3f", it.position.lat)}"
                }
                if (_searchResults.value.isEmpty()) {
                    _snackbarMessage.value = if (_offlineMode.value) {
                        "No saved offline places match \"$query\"."
                    } else {
                        "No places found for \"$query\"."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Place search failed."
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun selectSearchResult(result: SearchPlaceResult) {
        _searchResults.value = emptyList()
        _mapCenter.value = result.position
        _zoomLevel.value = 15.0
        val existing = (landmarksState.value as? UiState.Success)?.data.orEmpty()
            .firstOrNull { it.id == result.id }
        if (existing != null) {
            selectSavedLandmark(existing)
        } else {
            _selectedSpot.value = SelectedSpot(
                id = null,
                name = result.name,
                address = result.displayAddress,
                position = result.position,
                category = result.category
            )
            _landmarkAiState.value = UiState.Idle
        }
    }

    fun selectSavedLandmark(landmark: SavedLandmark) {
        _mapCenter.value = landmark.position()
        if (_zoomLevel.value < 14.0) _zoomLevel.value = 14.8
        _selectedSpot.value = SelectedSpot(
            id = landmark.id,
            name = landmark.name,
            address = landmark.address,
            position = landmark.position(),
            category = landmark.categoryEnum(),
            notes = landmark.notes,
            savedLandmark = landmark
        )
        if (!landmark.aiSummary.isNullOrBlank()) {
            _landmarkAiState.value = UiState.Success(
                AiLandmarkInsight(
                    title = landmark.name,
                    eraOrStyle = landmark.categoryEnum().label,
                    summary = landmark.aiSummary,
                    highlights = landmark.aiHighlights,
                    bestTimeToVisit = landmark.aiBestTime.orEmpty(),
                    photographyTip = "",
                    nearbyGem = ""
                )
            )
        } else {
            _landmarkAiState.value = UiState.Idle
        }
    }

    fun onMapTapped(position: LatLon) {
        if (_isDrawingPath.value) {
            if (_draftWaypoints.value.size < 200) {
                _draftWaypoints.value = _draftWaypoints.value + position
            }
            return
        }

        // Check if tap is near an existing saved landmark
        val landmarks = (landmarksState.value as? UiState.Success)?.data.orEmpty()
        val tapThresholdMeters = (35_000.0 / Math.pow(2.0, (_zoomLevel.value - 10.0).coerceAtLeast(0.0))).coerceIn(45.0, 4500.0)
        val nearest = landmarks.minByOrNull { GeoMath.haversineMeters(position, it.position()) }
        if (nearest != null && GeoMath.haversineMeters(position, nearest.position()) <= tapThresholdMeters) {
            selectSavedLandmark(nearest)
            return
        }

        viewModelScope.launch {
            val address = if (_offlineMode.value) {
                GeoMath.formatCoords(position)
            } else {
                mapNetworkService.reverseGeocode(position)
            }
            val shortName = address.substringBefore(",").trim().ifBlank { "Dropped Pin" }
            _selectedSpot.value = SelectedSpot(
                id = null,
                name = shortName,
                address = address,
                position = position,
                category = LandmarkCategory.CUSTOM
            )
            _landmarkAiState.value = UiState.Idle
        }
    }

    fun dismissSelectedSpot() {
        _selectedSpot.value = null
        _landmarkAiState.value = UiState.Idle
    }

    fun analyzeSelectedSpotWithAi() {
        val spot = _selectedSpot.value ?: return
        viewModelScope.launch {
            _landmarkAiState.value = UiState.Loading
            try {
                val insight = aiGeoRepository.analyzeLandmark(
                    name = spot.name,
                    position = spot.position,
                    address = spot.address
                )
                _landmarkAiState.value = UiState.Success(insight)

                val savedId = spot.savedLandmark?.id
                if (!savedId.isNullOrBlank()) {
                    cloudRepository.updateLandmarkAiInsight(savedId, insight)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Landmark AI analysis timed out", e)
                _landmarkAiState.value = UiState.Error("AI analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "AI quota exceeded", e)
                _landmarkAiState.value = UiState.Error("Gemini quota reached. Please try again shortly.")
            } catch (e: Exception) {
                Log.e(TAG, "Landmark AI analysis failed", e)
                _landmarkAiState.value = UiState.Error(e.localizedMessage ?: "Failed to analyze landmark.")
            }
        }
    }

    fun saveSelectedSpot(customName: String? = null, notes: String = "", category: LandmarkCategory? = null) {
        val spot = _selectedSpot.value ?: return
        val aiInsight = (_landmarkAiState.value as? UiState.Success)?.data
        viewModelScope.launch {
            val res = cloudRepository.saveLandmark(
                name = customName?.ifBlank { null } ?: spot.name,
                category = category ?: spot.category,
                position = spot.position,
                address = spot.address,
                notes = notes.ifBlank { spot.notes },
                aiInsight = aiInsight,
                offlineCached = true
            )
            res.onSuccess {
                _snackbarMessage.value = "Saved \"${customName ?: spot.name}\" to cloud & offline cache."
                _selectedSpot.value = null
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save landmark."
            }
        }
    }

    fun toggleLandmarkOffline(landmark: SavedLandmark) {
        viewModelScope.launch {
            val next = !landmark.offlineCached
            cloudRepository.toggleLandmarkOffline(landmark.id, next)
                .onSuccess {
                    _snackbarMessage.value = if (next) "Pinned for offline access" else "Unpinned from offline cache"
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Failed to update offline pin"
                }
        }
    }

    fun deleteLandmark(landmark: SavedLandmark) {
        viewModelScope.launch {
            cloudRepository.deleteLandmark(landmark.id)
                .onSuccess {
                    if (_selectedSpot.value?.id == landmark.id) _selectedSpot.value = null
                    _snackbarMessage.value = "Removed \"${landmark.name}\""
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not delete landmark"
                }
        }
    }

    fun setTravelMode(mode: TravelMode) {
        _selectedTravelMode.value = mode
        val route = _activeRoute.value ?: return
        startNavigationTo(route.destination, route.destinationName, mode)
    }

    fun startNavigationTo(
        destination: LatLon,
        destinationName: String,
        mode: TravelMode = _selectedTravelMode.value
    ) {
        val origin = _userLocation.value ?: _mapCenter.value
        viewModelScope.launch {
            _isCalculatingRoute.value = true
            try {
                val route = mapNetworkService.calculateRoute(
                    origin = origin,
                    destination = destination,
                    destinationName = destinationName,
                    mode = mode,
                    offlineMode = _offlineMode.value
                )
                _activeRoute.value = route
                _navPointIndex.value = 0
                _selectedSpot.value = null
                _mapCenter.value = origin
                _zoomLevel.value = 14.5
                if (route.isOfflineEstimated) {
                    _snackbarMessage.value = "Offline route calculated (direct bearing & ETA)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Route calculation failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Unable to calculate route."
            } finally {
                _isCalculatingRoute.value = false
            }
        }
    }

    fun advanceNavigationPreview() {
        val route = _activeRoute.value ?: return
        val next = (_navPointIndex.value + (route.polyline.size / 6).coerceAtLeast(1))
            .coerceAtMost(route.polyline.lastIndex)
        _navPointIndex.value = next
        _mapCenter.value = route.polyline[next]
        if (next == route.polyline.lastIndex) {
            _snackbarMessage.value = "Arrived at ${route.destinationName}!"
        }
    }

    fun stopNavigation() {
        _activeRoute.value = null
        _navPointIndex.value = 0
    }

    fun startDrawingPath() {
        _isDrawingPath.value = true
        _draftWaypoints.value = emptyList()
        _draftPathBriefingState.value = UiState.Idle
        _selectedSpot.value = null
    }

    fun undoLastWaypoint() {
        if (_draftWaypoints.value.isNotEmpty()) {
            _draftWaypoints.value = _draftWaypoints.value.dropLast(1)
        }
    }

    fun cancelDrawingPath() {
        _isDrawingPath.value = false
        _draftWaypoints.value = emptyList()
        _draftPathBriefingState.value = UiState.Idle
    }

    fun generateDraftPathBriefing(name: String, mode: TravelMode) {
        val points = _draftWaypoints.value
        if (points.size < 2) return
        val dist = GeoMath.polylineDistanceMeters(points)
        viewModelScope.launch {
            _draftPathBriefingState.value = UiState.Loading
            try {
                val full = aiGeoRepository.streamPathBriefing(
                    pathName = name.ifBlank { "Custom Trail" },
                    mode = mode,
                    distanceText = GeoMath.formatDistance(dist),
                    waypoints = points
                ) { partial ->
                    _draftPathBriefingState.value = UiState.Streaming(partial)
                }
                _draftPathBriefingState.value = UiState.Success(full)
            } catch (e: TimeoutCancellationException) {
                _draftPathBriefingState.value = UiState.Error("AI briefing timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _draftPathBriefingState.value = UiState.Error(e.localizedMessage ?: "Failed to generate briefing.")
            }
        }
    }

    fun saveDraftPath(name: String, mode: TravelMode, colorHex: String) {
        val points = _draftWaypoints.value
        if (points.size < 2) {
            _snackbarMessage.value = "Tap at least 2 waypoints on the map first."
            return
        }
        val dist = GeoMath.polylineDistanceMeters(points)
        val estMins = ((dist / mode.fallbackSpeedMps) / 60.0).roundToInt().coerceAtLeast(1).toLong()
        val briefing = (_draftPathBriefingState.value as? UiState.Success)?.data
        viewModelScope.launch {
            cloudRepository.saveCustomPath(
                name = name.ifBlank { "Custom ${mode.label} Path" },
                mode = mode,
                waypoints = points,
                distanceMeters = dist,
                estimatedMinutes = estMins,
                colorHex = colorHex,
                aiBriefing = briefing,
                offlineCached = true
            ).onSuccess {
                _isDrawingPath.value = false
                _draftWaypoints.value = emptyList()
                _draftPathBriefingState.value = UiState.Idle
                _snackbarMessage.value = "Custom path saved & cached offline."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save custom path."
            }
        }
    }

    fun deleteCustomPath(path: CustomPath) {
        viewModelScope.launch {
            cloudRepository.deleteCustomPath(path.id)
                .onSuccess { _snackbarMessage.value = "Deleted \"${path.name}\"" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete path" }
        }
    }

    fun focusCustomPath(path: CustomPath) {
        val pts = path.parsedWaypoints()
        if (pts.isEmpty()) return
        _mapCenter.value = pts[pts.size / 2]
        _zoomLevel.value = 14.2
    }

    fun downloadCurrentRegionOffline(regionName: String) {
        if (_offlineDownloadProgress.value != null) return
        val center = _mapCenter.value
        val zoom = _zoomLevel.value.roundToInt()
        viewModelScope.launch {
            _offlineDownloadProgress.value = 0 to 1
            try {
                val region = mapNetworkService.downloadOfflineRegion(
                    name = regionName,
                    center = center,
                    baseZoom = zoom,
                    style = _mapTileStyle.value
                ) { done, total ->
                    _offlineDownloadProgress.value = done to total
                }
                _snackbarMessage.value = "Downloaded \"${region.name}\" (${region.tileCount} tiles) for offline use."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "Offline download failed."
            } finally {
                _offlineDownloadProgress.value = null
            }
        }
    }

    fun deleteOfflineRegion(region: OfflineRegionEntity) {
        viewModelScope.launch {
            offlineDao.deleteRegion(region.id)
            _snackbarMessage.value = "Removed offline region \"${region.name}\"."
        }
    }

    fun jumpToRegion(region: OfflineRegionEntity) {
        _mapCenter.value = LatLon(region.centerLat, region.centerLon)
        _zoomLevel.value = region.zoomMin.toDouble().coerceAtLeast(13.0)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }
}
