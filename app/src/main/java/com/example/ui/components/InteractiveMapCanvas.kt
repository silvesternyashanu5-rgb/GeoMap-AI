package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomPath
import com.example.data.model.GeoMath
import com.example.data.model.LatLon
import com.example.data.model.NavigationRoute
import com.example.data.model.SavedLandmark
import com.example.data.remote.MapOverlayLayer
import com.example.data.remote.MapTileStyle
import com.example.ui.viewmodel.SelectedSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private const val TILE_SIZE_PX = 256f

@Composable
fun InteractiveMapCanvas(
    center: LatLon,
    zoomLevel: Double,
    tileStyle: MapTileStyle,
    showSatelliteLabels: Boolean,
    showSavedPins: Boolean,
    showCustomPaths: Boolean,
    showCoordGrid: Boolean,
    offlineMode: Boolean,
    userLocation: LatLon?,
    landmarks: List<SavedLandmark>,
    customPaths: List<CustomPath>,
    selectedSpot: SelectedSpot?,
    activeRoute: NavigationRoute?,
    navPointIndex: Int,
    draftWaypoints: List<LatLon>,
    isDarkTheme: Boolean,
    getMemoryTile: (Int, Int, Int) -> Bitmap?,
    loadTile: suspend (Int, Int, Int) -> Bitmap?,
    getMemoryOverlayTile: (MapOverlayLayer, Int, Int, Int) -> Bitmap?,
    loadOverlayTile: suspend (MapOverlayLayer, Int, Int, Int) -> Bitmap?,
    onCameraChanged: (LatLon, Double) -> Unit,
    onMapTapped: (LatLon) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCenter by rememberUpdatedState(center)
    val currentZoom by rememberUpdatedState(zoomLevel)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnMapTapped by rememberUpdatedState(onMapTapped)

    val tileBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    var tileTick by remember { mutableIntStateOf(0) }
    val textMeasurer = rememberTextMeasurer()

    val mapBgColor = when {
        tileStyle == MapTileStyle.SATELLITE -> Color(0xFF0C1A1D)
        isDarkTheme -> Color(0xFF0A1715)
        else -> Color(0xFFD6EEF7)
    }
    val gridLineColor = when {
        tileStyle == MapTileStyle.SATELLITE -> Color(0x33FFFFFF)
        isDarkTheme -> Color(0xFF19352F)
        else -> Color(0x336C8C84)
    }
    val labelBgColor = if (isDarkTheme || tileStyle == MapTileStyle.SATELLITE) {
        Color(0xD80D1F1B)
    } else {
        Color(0xF0FFFFFF)
    }
    val labelTextColor = if (isDarkTheme || tileStyle == MapTileStyle.SATELLITE) {
        Color(0xFFEAF5F1)
    } else {
        Color(0xFF0E1B18)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(mapBgColor)
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        val intZoom = floor(zoomLevel).toInt().coerceIn(2, 18)
        val tileScale = 2.0.pow(zoomLevel - intZoom).toFloat() * (density.density.coerceIn(1.5f, 2.5f))
        val drawnTilePx = TILE_SIZE_PX * tileScale

        val centerTileX = GeoMath.lonToTileX(center.lon, intZoom)
        val centerTileY = GeoMath.latToTileY(center.lat, intZoom)

        val halfTilesX = (widthPx / 2f) / drawnTilePx
        val halfTilesY = (heightPx / 2f) / drawnTilePx

        val minTileX = floor(centerTileX - halfTilesX).toInt()
        val maxTileX = ceil(centerTileX + halfTilesX).toInt()
        val minTileY = floor(centerTileY - halfTilesY).toInt()
        val maxTileY = ceil(centerTileY + halfTilesY).toInt()
        val maxTileIdx = 2.0.pow(intZoom).toInt()

        val needSatOverlays = tileStyle == MapTileStyle.SATELLITE && showSatelliteLabels

        LaunchedEffect(tileStyle, needSatOverlays, intZoom, minTileX, maxTileX, minTileY, maxTileY, offlineMode) {
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    if (ty in 0 until maxTileIdx) {
                        val wrappedX = ((tx % maxTileIdx) + maxTileIdx) % maxTileIdx
                        val baseKey = "${tileStyle.name}/$intZoom/$wrappedX/$ty"
                        if (!tileBitmaps.containsKey(baseKey)) {
                            val mem = getMemoryTile(intZoom, wrappedX, ty)
                            if (mem != null) {
                                tileBitmaps[baseKey] = mem
                            } else {
                                launch(Dispatchers.IO) {
                                    val fetched = loadTile(intZoom, wrappedX, ty)
                                    if (fetched != null) {
                                        tileBitmaps[baseKey] = fetched
                                        tileTick++
                                    }
                                }
                            }
                        }

                        if (needSatOverlays) {
                            listOf(MapOverlayLayer.ROADS, MapOverlayLayer.LABELS).forEach { layer ->
                                val oKey = "${layer.keyPrefix}/$intZoom/$wrappedX/$ty"
                                if (!tileBitmaps.containsKey(oKey)) {
                                    val mem = getMemoryOverlayTile(layer, intZoom, wrappedX, ty)
                                    if (mem != null) {
                                        tileBitmaps[oKey] = mem
                                    } else {
                                        launch(Dispatchers.IO) {
                                            val fetched = loadOverlayTile(layer, intZoom, wrappedX, ty)
                                            if (fetched != null) {
                                                tileBitmaps[oKey] = fetched
                                                tileTick++
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (tileBitmaps.size > 240) {
                val keysToDrop = tileBitmaps.keys.take(tileBitmaps.size - 180)
                keysToDrop.forEach { tileBitmaps.remove(it) }
            }
        }

        fun latLonToScreen(pos: LatLon): Offset {
            val tx = GeoMath.lonToTileX(pos.lon, intZoom)
            val ty = GeoMath.latToTileY(pos.lat, intZoom)
            // Shortest horizontal wrap delta across antimeridian
            var dx = tx - centerTileX
            if (dx > maxTileIdx / 2.0) dx -= maxTileIdx
            if (dx < -maxTileIdx / 2.0) dx += maxTileIdx
            val sx = widthPx / 2f + (dx * drawnTilePx).toFloat()
            val sy = heightPx / 2f + ((ty - centerTileY) * drawnTilePx).toFloat()
            return Offset(sx, sy)
        }

        fun screenToLatLon(offset: Offset): LatLon {
            val dxTiles = (offset.x - widthPx / 2f) / drawnTilePx
            val dyTiles = (offset.y - heightPx / 2f) / drawnTilePx
            val tx = centerTileX + dxTiles
            val ty = (centerTileY + dyTiles).coerceIn(0.01, maxTileIdx - 0.01)
            val rawLon = GeoMath.tileXToLon(tx, intZoom)
            val wrappedLon = ((rawLon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            return LatLon(
                lat = GeoMath.tileYToLat(ty, intZoom),
                lon = wrappedLon
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val z = currentZoom
                        val iz = floor(z).toInt().coerceIn(2, 18)
                        val mIdx = 2.0.pow(iz)
                        val tScale = 2.0.pow(z - iz).toFloat() * (density.density.coerceIn(1.5f, 2.5f))
                        val tPx = TILE_SIZE_PX * tScale

                        val cTx = GeoMath.lonToTileX(currentCenter.lon, iz)
                        val cTy = GeoMath.latToTileY(currentCenter.lat, iz)

                        val newCTx = cTx - pan.x / tPx
                        val newCTy = (cTy - pan.y / tPx).coerceIn(0.05, mIdx - 0.05)
                        val newCenter = LatLon(
                            lat = GeoMath.tileYToLat(newCTy, iz),
                            lon = GeoMath.tileXToLon(newCTx, iz)
                        )
                        val zoomDelta = if (zoomChange != 1f) kotlin.math.ln(zoomChange.toDouble()) / kotlin.math.ln(2.0) else 0.0
                        currentOnCameraChanged(newCenter, (z + zoomDelta).coerceIn(2.0, 18.5))
                    }
                }
                .pointerInput(widthPx, heightPx) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            val tapped = screenToLatLon(tapOffset)
                            currentOnMapTapped(tapped)
                        },
                        onDoubleTap = { tapOffset ->
                            val tapped = screenToLatLon(tapOffset)
                            currentOnCameraChanged(tapped, (currentZoom + 1.4).coerceAtMost(18.5))
                        }
                    )
                }
        ) {
            // 1. Render base map tiles + optional Satellite road/label overlays
            val unusedTick = tileTick
            if (unusedTick >= 0) {
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY..maxTileY) {
                        if (ty in 0 until maxTileIdx) {
                            val wrappedX = ((tx % maxTileIdx) + maxTileIdx) % maxTileIdx
                            val left = (widthPx / 2f + (tx - centerTileX) * drawnTilePx).roundToInt()
                            val top = (heightPx / 2f + (ty - centerTileY) * drawnTilePx).roundToInt()
                            val right = (widthPx / 2f + (tx + 1 - centerTileX) * drawnTilePx).roundToInt()
                            val bottom = (heightPx / 2f + (ty + 1 - centerTileY) * drawnTilePx).roundToInt()
                            val dstSize = IntSize((right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))

                            val key = "${tileStyle.name}/$intZoom/$wrappedX/$ty"
                            val bmp = tileBitmaps[key]
                            if (bmp != null) {
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstOffset = IntOffset(left, top),
                                    dstSize = dstSize,
                                    alpha = if (isDarkTheme && tileStyle != MapTileStyle.SATELLITE) 0.85f else 1.0f
                                )
                            }

                            if (needSatOverlays) {
                                val roadBmp = tileBitmaps["${MapOverlayLayer.ROADS.keyPrefix}/$intZoom/$wrappedX/$ty"]
                                if (roadBmp != null) {
                                    drawImage(
                                        image = roadBmp.asImageBitmap(),
                                        dstOffset = IntOffset(left, top),
                                        dstSize = dstSize,
                                        alpha = 0.82f
                                    )
                                }
                                val labelBmp = tileBitmaps["${MapOverlayLayer.LABELS.keyPrefix}/$intZoom/$wrappedX/$ty"]
                                if (labelBmp != null) {
                                    drawImage(
                                        image = labelBmp.asImageBitmap(),
                                        dstOffset = IntOffset(left, top),
                                        dstSize = dstSize,
                                        alpha = 0.95f
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Optional cartography coordinate grid overlay
            if (showCoordGrid) {
                val stepPx = drawnTilePx / 2f
                if (stepPx > 24f) {
                    var gx = (widthPx / 2f) % stepPx
                    while (gx < widthPx) {
                        drawLine(gridLineColor, Offset(gx, 0f), Offset(gx, heightPx), strokeWidth = 1f)
                        gx += stepPx
                    }
                    var gy = (heightPx / 2f) % stepPx
                    while (gy < heightPx) {
                        drawLine(gridLineColor, Offset(0f, gy), Offset(widthPx, gy), strokeWidth = 1f)
                        gy += stepPx
                    }
                }
            }

            // 3. Saved Custom Paths
            if (showCustomPaths) {
                customPaths.forEach { customPath ->
                    val pts = customPath.parsedWaypoints()
                    if (pts.size >= 2) {
                        val path = Path()
                        pts.forEachIndexed { idx, p ->
                            val s = latLonToScreen(p)
                            if (idx == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
                        }
                        val parsedColor = try {
                            Color(android.graphics.Color.parseColor(customPath.colorHex))
                        } catch (_: Exception) {
                            Color(0xFF0E6E5D)
                        }
                        drawPath(
                            path = path,
                            color = Color.Black.copy(alpha = 0.25f),
                            style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = path,
                            color = parsedColor,
                            style = Stroke(
                                width = 6f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f)
                            )
                        )
                        val startScreen = latLonToScreen(pts.first())
                        drawCircle(parsedColor, radius = 9f, center = startScreen)
                        drawCircle(Color.White, radius = 4f, center = startScreen)
                    }
                }
            }

            // 4. Draft Custom Path being drawn
            if (draftWaypoints.isNotEmpty()) {
                if (draftWaypoints.size >= 2) {
                    val draftPath = Path()
                    draftWaypoints.forEachIndexed { idx, p ->
                        val s = latLonToScreen(p)
                        if (idx == 0) draftPath.moveTo(s.x, s.y) else draftPath.lineTo(s.x, s.y)
                    }
                    drawPath(
                        path = draftPath,
                        color = Color(0xFFD98E2B),
                        style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                draftWaypoints.forEachIndexed { idx, wp ->
                    val s = latLonToScreen(wp)
                    drawCircle(Color(0xFFD98E2B), radius = 14f, center = s)
                    drawCircle(Color.White, radius = 6f, center = s)
                    if (idx == 0 || idx == draftWaypoints.lastIndex) {
                        val tag = if (idx == 0) "START" else "WP ${idx + 1}"
                        val layout = textMeasurer.measure(
                            tag,
                            TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        )
                        drawRoundRect(
                            color = Color(0xCC082B25),
                            topLeft = Offset(s.x - layout.size.width / 2f - 6f, s.y - 36f),
                            size = androidx.compose.ui.geometry.Size(layout.size.width + 12f, layout.size.height + 6f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                        )
                        drawText(
                            layout,
                            topLeft = Offset(s.x - layout.size.width / 2f, s.y - 33f)
                        )
                    }
                }
            }

            // 5. Active Turn-by-Turn Navigation Route
            if (activeRoute != null && activeRoute.polyline.size >= 2) {
                val poly = activeRoute.polyline
                val clampedNavIdx = navPointIndex.coerceIn(0, poly.lastIndex)

                if (clampedNavIdx > 0) {
                    val pastPath = Path()
                    for (i in 0..clampedNavIdx) {
                        val s = latLonToScreen(poly[i])
                        if (i == 0) pastPath.moveTo(s.x, s.y) else pastPath.lineTo(s.x, s.y)
                    }
                    drawPath(
                        path = pastPath,
                        color = Color(0xFF64748B).copy(alpha = 0.6f),
                        style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                val remPath = Path()
                for (i in clampedNavIdx..poly.lastIndex) {
                    val s = latLonToScreen(poly[i])
                    if (i == clampedNavIdx) remPath.moveTo(s.x, s.y) else remPath.lineTo(s.x, s.y)
                }
                drawPath(
                    path = remPath,
                    color = Color(0xFF082B25).copy(alpha = 0.45f),
                    style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = remPath,
                    color = Color(0xFF1D6FE8),
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                val curScreen = latLonToScreen(poly[clampedNavIdx])
                drawCircle(Color(0xFF1D6FE8).copy(alpha = 0.25f), radius = 28f, center = curScreen)
                drawCircle(Color.White, radius = 15f, center = curScreen)
                drawCircle(Color(0xFF1D6FE8), radius = 10f, center = curScreen)

                val destScreen = latLonToScreen(activeRoute.destination)
                drawCircle(Color(0xFFEA4335), radius = 16f, center = destScreen)
                drawCircle(Color.White, radius = 6f, center = destScreen)
            }

            // 6. Saved Landmark Pins
            if (showSavedPins) {
                landmarks.forEach { lm ->
                    val screen = latLonToScreen(lm.position())
                    if (screen.x in -60f..(widthPx + 60f) && screen.y in -60f..(heightPx + 60f)) {
                        val cat = lm.categoryEnum()
                        val pinColor = Color(cat.colorHex)
                        val isSelected = selectedSpot?.id == lm.id

                        drawCircle(
                            color = Color.Black.copy(alpha = 0.28f),
                            radius = if (isSelected) 22f else 17f,
                            center = Offset(screen.x, screen.y + 3f)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = if (isSelected) 20f else 15f,
                            center = screen
                        )
                        drawCircle(
                            color = pinColor,
                            radius = if (isSelected) 15f else 11f,
                            center = screen
                        )

                        if (zoomLevel >= 10.5 || isSelected) {
                            val shortTitle = lm.name.take(22)
                            val textLayout = textMeasurer.measure(
                                shortTitle,
                                TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelTextColor)
                            )
                            val pillW = textLayout.size.width + 16f
                            val pillH = textLayout.size.height + 8f
                            drawRoundRect(
                                color = labelBgColor,
                                topLeft = Offset(screen.x - pillW / 2f, screen.y + 18f),
                                size = androidx.compose.ui.geometry.Size(pillW, pillH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
                            )
                            drawText(
                                textLayout,
                                topLeft = Offset(screen.x - textLayout.size.width / 2f, screen.y + 22f)
                            )
                        }
                    }
                }
            }

            // 7. Selected Temporary Pin (Search / Tap)
            if (selectedSpot != null && selectedSpot.savedLandmark == null) {
                val screen = latLonToScreen(selectedSpot.position)
                drawCircle(Color(0xFFEA4335).copy(alpha = 0.22f), radius = 34f, center = screen)
                drawCircle(Color.White, radius = 19f, center = screen)
                drawCircle(Color(0xFFEA4335), radius = 14f, center = screen)
                drawCircle(Color.White, radius = 5f, center = screen)
            }

            // 8. Live User Location Puck (Google Maps style soft glow + crisp ring)
            if (userLocation != null) {
                val uScreen = latLonToScreen(userLocation)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x661D6FE8), Color(0x181D6FE8), Color.Transparent),
                        center = uScreen,
                        radius = 58f
                    ),
                    radius = 58f,
                    center = uScreen
                )
                drawCircle(Color.White, radius = 16f, center = uScreen)
                drawCircle(Color(0xFF1A73E8), radius = 11f, center = uScreen)
            }
        }
    }
}
