package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.ui.platform.LocalContext
import com.example.core.AppLinkAccessManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OfflineRegionEntity
import com.example.data.model.AiLandmarkInsight
import com.example.data.model.GeoMath
import com.example.data.model.LatLon
import com.example.data.model.TravelMode
import com.example.data.model.UiState
import com.example.data.remote.MapTileStyle
import com.example.ui.viewmodel.SelectedSpot

@Composable
internal fun MapLayersSheetContent(
    currentStyle: MapTileStyle,
    showSatelliteLabels: Boolean,
    showSavedPins: Boolean,
    showCustomPaths: Boolean,
    showCoordGrid: Boolean,
    offlineMode: Boolean,
    onSelectStyle: (MapTileStyle) -> Unit,
    onToggleSatelliteLabels: () -> Unit,
    onToggleSavedPins: () -> Unit,
    onToggleCustomPaths: () -> Unit,
    onToggleCoordGrid: () -> Unit,
    onToggleOfflineMode: () -> Unit,
    onOpenOfflinePacks: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Map type", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = onClose, modifier = Modifier.testTag("close_map_layers_button")) {
                Icon(Icons.Default.Close, contentDescription = "Close map type sheet")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MapTileStyle.entries.forEach { style ->
                MapTypePreviewTile(
                    style = style,
                    selected = currentStyle == style,
                    onClick = { onSelectStyle(style) }
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

        Text("Map details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MapDetailToggleTile(
                label = "Road Labels",
                icon = Icons.Default.Label,
                active = showSatelliteLabels,
                onClick = onToggleSatelliteLabels,
                modifier = Modifier.weight(1f)
            )
            MapDetailToggleTile(
                label = "Saved Pins",
                icon = Icons.Default.Place,
                active = showSavedPins,
                onClick = onToggleSavedPins,
                modifier = Modifier.weight(1f)
            )
            MapDetailToggleTile(
                label = "Paths",
                icon = Icons.Default.Timeline,
                active = showCustomPaths,
                onClick = onToggleCustomPaths,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MapDetailToggleTile(
                label = "Coord Grid",
                icon = Icons.Default.GridOn,
                active = showCoordGrid,
                onClick = onToggleCoordGrid,
                modifier = Modifier.weight(1f)
            )
            MapDetailToggleTile(
                label = "Offline Mode",
                icon = Icons.Default.CloudOff,
                active = offlineMode,
                onClick = onToggleOfflineMode,
                modifier = Modifier.weight(1f)
            )
            MapDetailToggleTile(
                label = "Offline Packs",
                icon = Icons.Default.Download,
                active = false,
                onClick = onOpenOfflinePacks,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun MapTypePreviewTile(
    style: MapTileStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("map_style_${style.name.lowercase()}")
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
            else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier.size(82.dp),
            tonalElevation = 2.dp
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (style) {
                    MapTileStyle.DEFAULT -> {
                        drawRect(Color(0xFFF3F6F4))
                        drawCircle(Color(0xFF9FE1FA), radius = w * 0.42f, center = Offset(w * 0.2f, h * 0.25f))
                        val park = Path().apply {
                            moveTo(w * 0.45f, 0f)
                            lineTo(w, 0f)
                            lineTo(w, h * 0.55f)
                            lineTo(w * 0.6f, h * 0.42f)
                            close()
                        }
                        drawPath(park, Color(0xFFBDEBCB))
                        drawLine(Color(0xFF7B9CC9), Offset(w * 0.1f, h), Offset(w * 0.85f, h * 0.12f), strokeWidth = 10f, cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.1f, h), Offset(w * 0.85f, h * 0.12f), strokeWidth = 5f, cap = StrokeCap.Round)
                    }
                    MapTileStyle.SATELLITE -> {
                        drawRect(Color(0xFF3E4B3E))
                        drawCircle(Color(0xFF283A2D), radius = w * 0.35f, center = Offset(w * 0.25f, h * 0.75f))
                        drawCircle(Color(0xFF566853), radius = w * 0.3f, center = Offset(w * 0.78f, h * 0.25f))
                        drawLine(Color(0xFF90969B), Offset(0f, h * 0.25f), Offset(w, h * 0.8f), strokeWidth = 11f)
                        drawLine(Color(0xFFCBD2D6), Offset(0f, h * 0.25f), Offset(w, h * 0.8f), strokeWidth = 3f)
                        drawLine(Color(0xFF8C9297), Offset(w * 0.55f, 0f), Offset(w * 0.72f, h), strokeWidth = 7f)
                    }
                    MapTileStyle.TERRAIN -> {
                        drawRect(Color(0xFFD5E2D0))
                        val ridge = Path().apply {
                            moveTo(0f, h * 0.72f)
                            lineTo(w * 0.35f, h * 0.3f)
                            lineTo(w * 0.68f, h * 0.52f)
                            lineTo(w, h * 0.18f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(ridge, Color(0xFFA7C1A2))
                        val trail = Path().apply {
                            moveTo(w * 0.18f, h)
                            cubicTo(w * 0.15f, h * 0.4f, w * 0.7f, h * 0.65f, w * 0.78f, 0f)
                        }
                        drawPath(trail, Color.White, style = Stroke(width = 9f, cap = StrokeCap.Round))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = style.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MapDetailToggleTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier.size(60.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
internal fun AskAreaAiSheetContent(
    center: LatLon,
    zoomLevel: Double,
    aiState: UiState<String>,
    onAskQuestion: (String) -> Unit,
    onClose: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    val presets = listOf(
        "What is the local vibe and geography here?",
        "Best scenic viewpoints or landmarks nearby?",
        "Suggest a walking route around this area"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Ask GeoMap AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Ask AI sheet")
            }
        }

        Text(
            text = "Context: ${GeoMath.formatCoords(center)} • Z${String.format(java.util.Locale.US, "%.1f", zoomLevel)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                AssistChip(
                    onClick = {
                        question = preset
                        onAskQuestion(preset)
                    },
                    label = { Text(preset) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                placeholder = { Text("Ask anything about this area…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onAskQuestion(question) }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ask_area_ai_input")
            )
            FilledTonalButton(
                onClick = { onAskQuestion(question) },
                modifier = Modifier.height(54.dp).testTag("ask_area_ai_send")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question")
            }
        }

        when (aiState) {
            UiState.Idle -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Tap a quick prompt or ask your own question about landmarks, history, terrain, or walking ideas near the current map view.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            UiState.Loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Exploring area with Gemini AI…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Streaming -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = aiState.partialText,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            is UiState.Success -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = aiState.data,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            is UiState.Error -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = aiState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = { onAskQuestion(question) }) {
                            Text("Retry")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
internal fun LandmarkDetailSheetContent(
    spot: SelectedSpot,
    userLocation: LatLon,
    aiState: UiState<AiLandmarkInsight>,
    onAnalyzeAi: () -> Unit,
    onNavigate: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val distance = GeoMath.haversineMeters(userLocation, spot.position)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AssistChip(
                    onClick = {},
                    label = { Text(spot.category.label) },
                    leadingIcon = {
                        Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Text(text = spot.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${spot.address.ifBlank { GeoMath.formatCoords(spot.position) }} • ${GeoMath.formatDistance(distance)} away",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = GeoMath.formatCoords(spot.position),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row {
                IconButton(
                    onClick = {
                        AppLinkAccessManager.shareInviteLink(
                            context = context,
                            position = spot.position,
                            spotLabel = spot.name
                        )
                    },
                    modifier = Modifier.testTag("share_spot_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share link to ${spot.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (spot.savedLandmark != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete saved landmark",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onNavigate,
                modifier = Modifier.weight(1f).testTag("navigate_spot_button")
            ) {
                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.navigate_here))
            }

            FilledTonalButton(
                onClick = onAnalyzeAi,
                modifier = Modifier.weight(1f).testTag("analyze_spot_ai_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Guide")
            }
        }

        if (spot.savedLandmark == null) {
            OutlinedButton(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth().testTag("save_spot_button")
            ) {
                Icon(Icons.Default.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Landmark to Cloud & Offline")
            }
        }

        when (aiState) {
            UiState.Idle -> Unit
            UiState.Loading, is UiState.Streaming -> {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Gemini AI is analyzing this landmark…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is UiState.Error -> {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(aiState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = onAnalyzeAi) { Text("Retry AI Analysis") }
                    }
                }
            }
            is UiState.Success -> {
                val insight = aiState.data
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(insight.eraOrStyle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(insight.summary, style = MaterialTheme.typography.bodyLarge)
                        if (insight.highlights.isNotEmpty()) {
                            Text("Highlights", style = MaterialTheme.typography.titleSmall)
                            insight.highlights.forEach { bullet ->
                                Text("• $bullet", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (insight.bestTimeToVisit.isNotBlank()) {
                            Text("Best time: ${insight.bestTimeToVisit}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (insight.photographyTip.isNotBlank()) {
                            Text("Photo tip: ${insight.photographyTip}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (insight.nearbyGem.isNotBlank()) {
                            Text("Nearby gem: ${insight.nearbyGem}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
internal fun OfflineRegionsSheetContent(
    offlineMode: Boolean,
    onToggleOfflineMode: () -> Unit,
    cachedTileCount: Int,
    cachedTileBytes: Long,
    regions: List<OfflineRegionEntity>,
    downloadProgress: Pair<Int, Int>?,
    onDownloadCurrentRegion: (String) -> Unit,
    onSelectRegion: (OfflineRegionEntity) -> Unit,
    onDeleteRegion: (OfflineRegionEntity) -> Unit
) {
    var regionName by remember { mutableStateOf("") }
    val mb = String.format(java.util.Locale.US, "%.2f MB", cachedTileBytes / (1024.0 * 1024.0))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Offline Atlas & Map Packs", style = MaterialTheme.typography.headlineSmall)

        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Offline Mode", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "$cachedTileCount cached tiles ($mb) ready offline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = offlineMode,
                    onCheckedChange = { onToggleOfflineMode() },
                    modifier = Modifier.testTag("offline_mode_switch")
                )
            }
        }

        OutlinedTextField(
            value = regionName,
            onValueChange = { regionName = it },
            label = { Text("Region label (e.g. Marin Headlands)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (downloadProgress != null) {
            val (done, total) = downloadProgress
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { if (total > 0) done.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Downloading tiles $done / $total…", style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Button(
                onClick = {
                    onDownloadCurrentRegion(regionName)
                    regionName = ""
                },
                modifier = Modifier.fillMaxWidth().testTag("download_region_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.download_offline))
            }
        }

        if (regions.isNotEmpty()) {
            Text("Saved Regions", style = MaterialTheme.typography.titleSmall)
            regions.forEach { region ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().clickable { onSelectRegion(region) }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(region.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${region.tileCount} tiles • Z${region.zoomMin}-${region.zoomMax}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteRegion(region) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete region")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
internal fun SaveCustomPathDialog(
    waypointCount: Int,
    distanceMeters: Double,
    briefingState: UiState<String>,
    onGenerateAiBriefing: (String, TravelMode) -> Unit,
    onSave: (String, TravelMode, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(TravelMode.HIKE) }
    val palette = listOf("#0E6E5D", "#D98E2B", "#1D6FE8", "#DC2626")
    var selectedColor by remember { mutableStateOf(palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Custom Path") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "$waypointCount waypoints • ${GeoMath.formatDistance(distanceMeters)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Path Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TravelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    palette.forEach { hex ->
                        val color = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier.size(48.dp).clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = color,
                                modifier = Modifier.size(if (selectedColor == hex) 34.dp else 26.dp),
                                border = if (selectedColor == hex) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null
                            ) {}
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { onGenerateAiBriefing(name, selectedMode) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate AI Trail Briefing")
                }
                when (briefingState) {
                    UiState.Idle -> Unit
                    UiState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    is UiState.Streaming -> Text(briefingState.partialText, style = MaterialTheme.typography.bodyMedium)
                    is UiState.Success -> Text(briefingState.data, style = MaterialTheme.typography.bodyMedium)
                    is UiState.Error -> Text(briefingState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(name, selectedMode, selectedColor) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
