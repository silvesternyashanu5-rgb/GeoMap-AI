package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CameraEnhance
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CameraEnhance
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.AppLinkAccessManager
import com.example.core.authStateFlow
import com.example.data.local.OfflineDatabase
import com.example.data.remote.MapNetworkService
import com.example.data.repository.AiGeoRepository
import com.example.data.repository.GeoCloudRepository
import com.example.data.repository.LocationRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExploreMapScreen
import com.example.ui.screens.PhotoExplorerScreen
import com.example.ui.screens.SavedTripsScreen
import com.example.ui.viewmodel.GeoMapViewModel
import com.example.ui.viewmodel.PhotoExplorerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class GeoDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    MAP(R.string.tab_map, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_tab_explore"),
    LENS(R.string.tab_lens, Icons.Filled.CameraEnhance, Icons.Outlined.CameraEnhance, "nav_tab_lens"),
    TRIPS(R.string.tab_saved, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_tab_trips")
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val accessState by AppLinkAccessManager.state.collectAsStateWithLifecycle()
    val user = currentUser
    val effectiveUid = user?.uid ?: if (accessState.guestSessionActive) GeoCloudRepository.LOCAL_GUEST_UID else null

    if (!accessState.hasAccess || effectiveUid == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(effectiveUid) {
            AuthenticatedWorkspace(
                currentUserId = effectiveUid,
                isGuestMode = user == null
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    isGuestMode: Boolean
) {
    val geoMapViewModel: GeoMapViewModel = viewModel(
        key = "map_${currentUserId}_$isGuestMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val offlineDao = OfflineDatabase.getInstance(app).offlineDao()
                val cloudRepo = GeoCloudRepository(firestore, offlineDao, isLocalGuestMode = isGuestMode)
                val netService = MapNetworkService(app, offlineDao)
                val locRepo = LocationRepository(app)
                val aiRepo = AiGeoRepository()
                GeoMapViewModel(currentUserId, cloudRepo, offlineDao, netService, locRepo, aiRepo)
            }
        }
    )

    val photoExplorerViewModel: PhotoExplorerViewModel = viewModel(
        key = "photo_${currentUserId}_$isGuestMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val offlineDao = OfflineDatabase.getInstance(app).offlineDao()
                val cloudRepo = GeoCloudRepository(firestore, offlineDao, isLocalGuestMode = isGuestMode)
                val aiRepo = AiGeoRepository()
                PhotoExplorerViewModel(aiRepo, cloudRepo)
            }
        }
    )

    var selectedTab by rememberSaveable { mutableStateOf(GeoDestination.MAP) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by geoMapViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val accessState by AppLinkAccessManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(accessState.pendingDestination) {
        val dest = AppLinkAccessManager.consumePendingDestination()
        if (dest != null) {
            geoMapViewModel.jumpToCoordinate(dest.position, dest.label, dest.zoom)
            selectedTab = GeoDestination.MAP
            snackbarHostState.showSnackbar("Opened shared spot: ${dest.label}")
        }
    }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            snackbarHostState.showSnackbar(snackbarMessage!!)
            geoMapViewModel.clearSnackbar()
        }
    }

    if (selectedTab != GeoDestination.MAP) {
        BackHandler { selectedTab = GeoDestination.MAP }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        GeoDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = selectedTab == dest,
                                onClick = { selectedTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == dest) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        GeoDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = selectedTab == dest,
                                onClick = { selectedTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == dest) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        GeoDestination.MAP -> ExploreMapScreen(viewModel = geoMapViewModel)
                        GeoDestination.LENS -> PhotoExplorerScreen(
                            viewModel = photoExplorerViewModel,
                            onShowOnMap = { pos, title ->
                                geoMapViewModel.jumpToCoordinate(pos, title)
                                selectedTab = GeoDestination.MAP
                            },
                            onNavigateTo = { pos, title ->
                                geoMapViewModel.startNavigationTo(pos, title)
                                selectedTab = GeoDestination.MAP
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                        GeoDestination.TRIPS -> SavedTripsScreen(
                            viewModel = geoMapViewModel,
                            onOpenLandmarkOnMap = { lm ->
                                geoMapViewModel.selectSavedLandmark(lm)
                                selectedTab = GeoDestination.MAP
                            },
                            onNavigateToLandmark = { lm ->
                                geoMapViewModel.startNavigationTo(lm.position(), lm.name)
                                selectedTab = GeoDestination.MAP
                            },
                            onOpenPathOnMap = { path ->
                                geoMapViewModel.focusCustomPath(path)
                                selectedTab = GeoDestination.MAP
                            },
                            onOpenRegionOnMap = { region ->
                                geoMapViewModel.jumpToRegion(region)
                                selectedTab = GeoDestination.MAP
                            }
                        )
                    }
                }
            }
        }
    }
}
