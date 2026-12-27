package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditRoad
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Museum
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.GeoMath
import com.example.data.model.LandmarkCategory
import com.example.data.model.LatLon
import com.example.data.model.NavigationRoute
import com.example.data.model.TravelMode
import com.example.data.model.UiState
import com.example.data.remote.MapTileStyle
import com.example.ui.components.InteractiveMapCanvas
import com.example.ui.viewmodel.GeoMapViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreMapScreen(
    viewModel: GeoMapViewModel,
    modifier: Modifier = Modifier
) {
    val mapCenter by viewModel.mapCenter.collectAsStateWithLifecycle()
    val zoomLevel by viewModel.zoomLevel.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val offlineMode by viewModel.offlineMode.collectAsStateWithLifecycle()
    val mapTileStyle by viewModel.mapTileStyle.collectAsStateWithLifecycle()
    val showSatelliteLabels by viewModel.showSatelliteLabels.collectAsStateWithLifecycle()
    val showSavedPins by viewModel.showSavedPins.collectAsStateWithLifecycle()
    val showCustomPaths by viewModel.showCustomPaths.collectAsStateWithLifecycle()
    val showCoordGrid by viewModel.showCoordGrid.collectAsStateWithLifecycle()
    val areaAiState by viewModel.areaAiState.collectAsStateWithLifecycle()

    val landmarksState by viewModel.landmarksState.collectAsStateWithLifecycle()
    val customPathsState by viewModel.customPathsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val selectedSpot by viewModel.selectedSpot.collectAsStateWithLifecycle()
    val landmarkAiState by viewModel.landmarkAiState.collectAsStateWithLifecycle()
    val activeRoute by viewModel.activeRoute.collectAsStateWithLifecycle()
    val selectedTravelMode by viewModel.selectedTravelMode.collectAsStateWithLifecycle()
    val isCalculatingRoute by viewModel.isCalculatingRoute.collectAsStateWithLifecycle()
    val navPointIndex by viewModel.navPointIndex.collectAsStateWithLifecycle()
    val isDrawingPath by viewModel.isDrawingPath.collectAsStateWithLifecycle()
    val draftWaypoints by viewModel.draftWaypoints.collectAsStateWithLifecycle()
    val draftBriefingState by viewModel.draftPathBriefingState.collectAsStateWithLifecycle()
    val offlineRegions by viewModel.offlineRegions.collectAsStateWithLifecycle()
    val cachedTileCount by viewModel.cachedTileCount.collectAsStateWithLifecycle()
    val cachedTileBytes by viewModel.cachedTileBytes.collectAsStateWithLifecycle()
    val offlineProgress by viewModel.offlineDownloadProgress.collectAsStateWithLifecycle()

    var showOfflineSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showAskAiSheet by remember { mutableStateOf(false) }
    var showSavePathDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.startLocationTracking()
        }
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    val allLandmarks = (landmarksState as? UiState.Success)?.data.orEmpty()
    val filteredLandmarks = remember(allLandmarks, categoryFilter) {
        if (categoryFilter == null) allLandmarks
        else allLandmarks.filter { it.categoryEnum() == categoryFilter }
    }
    val allPaths = (customPathsState as? UiState.Success)?.data.orEmpty()

    val keyboardController = LocalSoftwareKeyboardController.current

    Box(modifier = modifier.fillMaxSize()) {
        InteractiveMapCanvas(
            center = mapCenter,
            zoomLevel = zoomLevel,
            tileStyle = mapTileStyle,
            showSatelliteLabels = showSatelliteLabels,
            showSavedPins = showSavedPins,
            showCustomPaths = showCustomPaths,
            showCoordGrid = showCoordGrid,
            offlineMode = offlineMode,
            userLocation = userLocation,
            landmarks = filteredLandmarks,
            customPaths = allPaths,
            selectedSpot = selectedSpot,
            activeRoute = activeRoute,
            navPointIndex = navPointIndex,
            draftWaypoints = draftWaypoints,
            isDarkTheme = isSystemInDarkTheme(),
            getMemoryTile = { z, x, y -> viewModel.getMemoryTile(z, x, y) },
            loadTile = { z, x, y -> viewModel.loadTile(z, x, y) },
            getMemoryOverlayTile = { layer, z, x, y -> viewModel.getMemoryOverlayTile(layer, z, x, y) },
            loadOverlayTile = { layer, z, x, y -> viewModel.loadOverlayTile(layer, z, x, y) },
            onCameraChanged = viewModel::updateCamera,
            onMapTapped = viewModel::onMapTapped
        )

        // Top Search HUD + Category Pills + Upper-Right Layers & Compass
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeRoute != null) {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    ActiveNavigationBanner(
                        route = activeRoute!!,
                        navPointIndex = navPointIndex,
                        onStop = viewModel::stopNavigation
                    )
                }
            } else {
                // Google Maps style pill search bar with Ask AI pill & Atlas badge
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                keyboardController?.hide()
                                viewModel.executeSearch()
                            },
                            modifier = Modifier.testTag("search_submit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = "Search places",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        TextField(
                            value = searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                keyboardController?.hide()
                                viewModel.executeSearch()
                            }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_place_input")
                        )

                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }

                        // Inline "Ask" Gemini AI Pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    keyboardController?.hide()
                                    showAskAiSheet = true
                                }
                                .testTag("ask_ai_pill_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Ask Gemini AI about map",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Ask",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        // Trailing Atlas Status / Offline Manager Circle
                        IconButton(
                            onClick = { showOfflineSheet = true },
                            modifier = Modifier.testTag("offline_mode_pill")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (offlineMode) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (offlineMode) Icons.Default.CloudOff else Icons.Default.CloudDone,
                                        contentDescription = if (offlineMode) "Offline mode active" else "Live atlas & offline packs",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (offlineMode) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating white pill Category Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LandmarkCategory.entries.forEach { cat ->
                        val catIcon = when (cat) {
                            LandmarkCategory.LANDMARK -> Icons.Default.Place
                            LandmarkCategory.VIEWPOINT -> Icons.Default.Landscape
                            LandmarkCategory.TRAILHEAD -> Icons.Default.Terrain
                            LandmarkCategory.CULTURE -> Icons.Default.Museum
                            LandmarkCategory.CAFE -> Icons.Default.LocalCafe
                            LandmarkCategory.CUSTOM -> Icons.Default.PushPin
                        }
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { viewModel.setCategoryFilter(cat) },
                            shape = RoundedCornerShape(50),
                            leadingIcon = {
                                Icon(
                                    imageVector = catIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.label, fontWeight = FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                iconColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            border = null,
                            elevation = FilterChipDefaults.filterChipElevation(elevation = 4.dp)
                        )
                    }
                }

                // Search dropdown results
                AnimatedVisibility(visible = searchResults.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                        ) {
                            items(searchResults, key = { "${it.id}_${it.position.lat}" }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keyboardController?.hide()
                                            viewModel.selectSearchResult(item)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (item.isFromSaved) Icons.Default.Bookmark else Icons.Default.Place,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.displayAddress,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            }
                        }
                    }
                }

                // Upper-right Layers & Compass circular buttons (matches Google Maps layout)
                if (searchResults.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 14.dp, top = 4.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (mapTileStyle != MapTileStyle.DEFAULT) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                            },
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { showLayersSheet = true }
                                .testTag("map_toggle_style")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = "Map layers (${mapTileStyle.label})",
                                    tint = if (mapTileStyle != MapTileStyle.DEFAULT) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { viewModel.resetCompassView() }
                                .testTag("map_compass_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CompassNeedleIcon(modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls Stack: Zoom + My Location + Teal Route/Path FAB above Bottom Peek Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Lower-right floating controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 14.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Zoom Pill (+/-)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 5.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { viewModel.zoomBy(1.0) },
                            modifier = Modifier.testTag("map_zoom_in")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom in")
                        }
                        HorizontalDivider(
                            modifier = Modifier.width(28.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                        IconButton(
                            onClick = { viewModel.zoomBy(-1.0) },
                            modifier = Modifier.testTag("map_zoom_out")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                        }
                    }
                }

                // Google Maps style My Location rounded-square
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(52.dp)
                        .clickable { viewModel.centerOnUserLocation() }
                        .testTag("map_my_location")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(24.dp)) {
                            drawCircle(Color(0x331A73E8), radius = size.minDimension / 2f)
                            drawCircle(Color(0xFF1A73E8), radius = size.minDimension / 4f)
                        }
                    }
                }

                // Primary Teal Draw Path / Route FAB
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDrawingPath) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(52.dp)
                        .clickable {
                            if (isDrawingPath) viewModel.cancelDrawingPath() else viewModel.startDrawingPath()
                        }
                        .testTag("map_draw_path")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isDrawingPath) Icons.Default.Close else Icons.Default.EditRoad,
                            contentDescription = if (isDrawingPath) "Cancel drawing path" else "Draw custom path"
                        )
                    }
                }
            }

            // Bottom Dock: Calculating Route / Active Nav / Path Builder / Local Vibe Peek Sheet
            if (isCalculatingRoute) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Calculating route & ETA…", style = MaterialTheme.typography.titleSmall)
                    }
                }
            } else if (activeRoute != null) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    ActiveNavigationFooter(
                        route = activeRoute!!,
                        navPointIndex = navPointIndex,
                        selectedMode = selectedTravelMode,
                        onModeSelected = viewModel::setTravelMode,
                        onAdvancePreview = viewModel::advanceNavigationPreview,
                        onEnd = viewModel::stopNavigation
                    )
                }
            } else if (isDrawingPath) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    CustomPathBuilderCard(
                        waypoints = draftWaypoints,
                        onUndo = viewModel::undoLastWaypoint,
                        onCancel = viewModel::cancelDrawingPath,
                        onSaveClick = { showSavePathDialog = true }
                    )
                }
            } else {
                LocalVibePeekCard(
                    center = mapCenter,
                    zoomLevel = zoomLevel,
                    tileStyle = mapTileStyle,
                    savedCount = filteredLandmarks.size,
                    onClick = { showAskAiSheet = true }
                )
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            MapLayersSheetContent(
                currentStyle = mapTileStyle,
                showSatelliteLabels = showSatelliteLabels,
                showSavedPins = showSavedPins,
                showCustomPaths = showCustomPaths,
                showCoordGrid = showCoordGrid,
                offlineMode = offlineMode,
                onSelectStyle = viewModel::setMapTileStyle,
                onToggleSatelliteLabels = viewModel::toggleSatelliteLabels,
                onToggleSavedPins = viewModel::toggleSavedPins,
                onToggleCustomPaths = viewModel::toggleCustomPaths,
                onToggleCoordGrid = viewModel::toggleCoordGrid,
                onToggleOfflineMode = viewModel::toggleOfflineMode,
                onOpenOfflinePacks = {
                    showLayersSheet = false
                    showOfflineSheet = true
                },
                onClose = { showLayersSheet = false }
            )
        }
    }

    if (showAskAiSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAskAiSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            AskAreaAiSheetContent(
                center = mapCenter,
                zoomLevel = zoomLevel,
                aiState = areaAiState,
                onAskQuestion = viewModel::askAreaAi,
                onClose = { showAskAiSheet = false }
            )
        }
    }

    if (selectedSpot != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissSelectedSpot,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            LandmarkDetailSheetContent(
                spot = selectedSpot!!,
                userLocation = userLocation ?: mapCenter,
                aiState = landmarkAiState,
                onAnalyzeAi = viewModel::analyzeSelectedSpotWithAi,
                onNavigate = {
                    viewModel.startNavigationTo(selectedSpot!!.position, selectedSpot!!.name)
                },
                onSave = { viewModel.saveSelectedSpot() },
                onDelete = {
                    selectedSpot!!.savedLandmark?.let { viewModel.deleteLandmark(it) }
                }
            )
        }
    }

    if (showOfflineSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOfflineSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            OfflineRegionsSheetContent(
                offlineMode = offlineMode,
                onToggleOfflineMode = viewModel::toggleOfflineMode,
                cachedTileCount = cachedTileCount,
                cachedTileBytes = cachedTileBytes,
                regions = offlineRegions,
                downloadProgress = offlineProgress,
                onDownloadCurrentRegion = { name -> viewModel.downloadCurrentRegionOffline(name) },
                onSelectRegion = {
                    viewModel.jumpToRegion(it)
                    showOfflineSheet = false
                },
                onDeleteRegion = viewModel::deleteOfflineRegion
            )
        }
    }

    if (showSavePathDialog) {
        SaveCustomPathDialog(
            waypointCount = draftWaypoints.size,
            distanceMeters = GeoMath.polylineDistanceMeters(draftWaypoints),
            briefingState = draftBriefingState,
            onGenerateAiBriefing = { name, mode ->
                viewModel.generateDraftPathBriefing(name, mode)
            },
            onSave = { name, mode, colorHex ->
                viewModel.saveDraftPath(name, mode, colorHex)
                showSavePathDialog = false
            },
            onDismiss = { showSavePathDialog = false }
        )
    }
}

@Composable
private fun CompassNeedleIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val topHalf = size.height * 0.42f
        val halfW = size.width * 0.16f

        val north = Path().apply {
            moveTo(cx, cy - topHalf)
            lineTo(cx + halfW, cy)
            lineTo(cx - halfW, cy)
            close()
        }
        val south = Path().apply {
            moveTo(cx, cy + topHalf)
            lineTo(cx + halfW, cy)
            lineTo(cx - halfW, cy)
            close()
        }
        drawPath(north, Color(0xFFEA4335))
        drawPath(south, Color(0xFF94A3B8))
        drawCircle(Color.White, radius = halfW * 0.35f, center = Offset(cx, cy))
    }
}

@Composable
private fun LocalVibePeekCard(
    center: LatLon,
    zoomLevel: Double,
    tileStyle: MapTileStyle,
    savedCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("local_vibe_peek_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Drag handle bar
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                    modifier = Modifier.size(width = 36.dp, height = 4.dp)
                ) {}
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Local vibe",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${tileStyle.label} • Z${String.format(java.util.Locale.US, "%.1f", zoomLevel)} • ${GeoMath.formatCoords(center)} • $savedCount pins",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Explore",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveNavigationBanner(
    route: NavigationRoute,
    navPointIndex: Int,
    onStop: () -> Unit
) {
    val progress = if (route.polyline.size > 1) {
        navPointIndex.toFloat() / route.polyline.lastIndex.toFloat()
    } else 0f
    val stepIdx = ((route.steps.lastIndex) * progress).roundToInt().coerceIn(0, route.steps.lastIndex)
    val currentStep = route.steps[stepIdx]

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.TurnRight,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentStep.instruction,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${GeoMath.formatDistance(currentStep.distanceMeters)} • To ${route.destinationName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
            }
            IconButton(onClick = onStop, modifier = Modifier.testTag("stop_navigation_button")) {
                Icon(Icons.Default.Close, contentDescription = "End navigation")
            }
        }
    }
}

@Composable
private fun ActiveNavigationFooter(
    route: NavigationRoute,
    navPointIndex: Int,
    selectedMode: TravelMode,
    onModeSelected: (TravelMode) -> Unit,
    onAdvancePreview: () -> Unit,
    onEnd: () -> Unit
) {
    val fractionRemaining = if (route.polyline.size > 1) {
        (1.0 - navPointIndex.toDouble() / route.polyline.lastIndex).coerceIn(0.0, 1.0)
    } else 1.0
    val remDist = route.totalDistanceMeters * fractionRemaining
    val remSecs = route.totalDurationSeconds * fractionRemaining

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (remDist < 30.0) "Arrived!" else GeoMath.formatDuration(remSecs) + " ETA",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${GeoMath.formatDistance(remDist)} remaining" +
                            if (route.isOfflineEstimated) " (Offline ETA)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onAdvancePreview,
                        modifier = Modifier.testTag("advance_nav_step_button")
                    ) {
                        Text("Step")
                    }
                    OutlinedButton(onClick = onEnd) {
                        Text("End")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TravelMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        TravelMode.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
                        TravelMode.HIKE -> Icons.Default.Terrain
                        TravelMode.CYCLE -> Icons.AutoMirrored.Filled.DirectionsBike
                        TravelMode.DRIVE -> Icons.Default.DirectionsCar
                    }
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onModeSelected(mode) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(mode.label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomPathBuilderCard(
    waypoints: List<LatLon>,
    onUndo: () -> Unit,
    onCancel: () -> Unit,
    onSaveClick: () -> Unit
) {
    val distance = GeoMath.polylineDistanceMeters(waypoints)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom Path Studio", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (waypoints.isEmpty()) "Tap points on the map to trace your path"
                        else "${waypoints.size} waypoints • ${GeoMath.formatDistance(distance)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onUndo, enabled = waypoints.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo waypoint")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = onSaveClick,
                    enabled = waypoints.size >= 2,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_custom_path_button")
                ) {
                    Text("Save Path")
                }
            }
        }
    }
}
