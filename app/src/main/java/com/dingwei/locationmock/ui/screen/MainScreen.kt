package com.dingwei.locationmock.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.dingwei.locationmock.data.FavoriteLocation
import com.dingwei.locationmock.data.LocationRepository
import com.dingwei.locationmock.ui.theme.Green500
import com.dingwei.locationmock.ui.theme.Red500
import com.dingwei.locationmock.util.GeocodingHelper
import com.dingwei.locationmock.util.SearchResult
import kotlinx.coroutines.*
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    isMockActive: Boolean,
    isServiceBound: Boolean,
    currentLocation: Pair<Double, Double>?,
    onStartMock: (Double, Double) -> Unit,
    onStopMock: () -> Unit,
    onUpdateLocation: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { LocationRepository(context) }

    var selectedLat by remember { mutableStateOf(30.0) }
    var selectedLng by remember { mutableStateOf(120.0) }
    var markerAddress by remember { mutableStateOf("点击地图选择位置") }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showFavorites by remember { mutableStateOf(false) }
    var showRouteMode by remember { mutableStateOf(false) }
    var routePoints by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }

    var walkSpeed by remember { mutableDoubleStateOf(5.0) }
    var isWalking by remember { mutableStateOf(false) }
    var walkJob by remember { mutableStateOf<Job?>(null) }

    val favorites by repository.favorites.collectAsState(initial = emptyList())

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var locationMarker by remember { mutableStateOf<Marker?>(null) }
    var routePolyline by remember { mutableStateOf<Polyline?>(null) }

    // 同步 marker 位置
    LaunchedEffect(selectedLat, selectedLng) {
        locationMarker?.position = GeoPoint(selectedLat, selectedLng)
        locationMarker?.title = "%.6f, %.6f".format(selectedLat, selectedLng)
        mapView?.invalidate()
    }

    // 同步路线折线
    LaunchedEffect(routePoints) {
        routePolyline?.let { poly ->
            if (routePoints.size >= 2) {
                poly.setPoints(routePoints)
                poly.isVisible = true
            } else {
                poly.isVisible = false
            }
            mapView?.invalidate()
        }
    }

    // 反向地理编码（debounce 防止频繁请求）
    LaunchedEffect(selectedLat, selectedLng) {
        delay(1500)
        markerAddress = GeocodingHelper.reverseGeocode(selectedLat, selectedLng)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 地图
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(15.0)
                    controller.setCenter(GeoPoint(selectedLat, selectedLng))
                    minZoomLevel = 3.0
                    maxZoomLevel = 19.0

                    // 创建定位标记
                    val marker = Marker(this).apply {
                        position = GeoPoint(selectedLat, selectedLng)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "%.6f, %.6f".format(selectedLat, selectedLng)
                        setDraggable(true)
                        setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                            override fun onMarkerDrag(marker: Marker) {}
                            override fun onMarkerDragEnd(marker: Marker) {
                                marker.position?.let { pos ->
                                    selectedLat = pos.latitude
                                    selectedLng = pos.longitude
                                    if (isMockActive) {
                                        onUpdateLocation(pos.latitude, pos.longitude)
                                    }
                                }
                            }
                            override fun onMarkerDragStart(marker: Marker) {}
                        })
                    }
                    overlays.add(marker)
                    locationMarker = marker

                    // 创建路线折线
                    val polyline = Polyline().apply {
                        outlinePaint.apply {
                            color = 0xFF4CAF50.toInt()
                            strokeWidth = 8f
                            isAntiAlias = true
                        }
                        isVisible = false
                    }
                    overlays.add(polyline)
                    routePolyline = polyline

                    // 地图点击事件
                    val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            selectedLat = p.latitude
                            selectedLng = p.longitude

                            if (isMockActive) {
                                onUpdateLocation(p.latitude, p.longitude)
                            }

                            if (showRouteMode) {
                                routePoints = routePoints + p
                            }

                            return true
                        }

                        override fun longPressHelper(p: GeoPoint): Boolean {
                            if (showRouteMode) {
                                routePoints = listOf(p)
                                return true
                            }
                            return false
                        }
                    })
                    overlays.add(0, eventsOverlay)

                    mapView = this
                }
            },
            update = { view ->
                // AndroidView 重绘时更新
            },
            modifier = Modifier.fillMaxSize()
        )

        // 顶部信息栏
        TopInfoBar(
            isMockActive = isMockActive,
            selectedLat = selectedLat,
            selectedLng = selectedLng,
            markerAddress = markerAddress
        )

        // 路线模式指示
        AnimatedVisibility(
            visible = showRouteMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 120.dp)
        ) {
            AssistChip(
                onClick = { },
                label = { Text("路线模式: 已选 ${routePoints.size} 个点", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(20.dp)
            )
        }

        // 底部控制面板
        BottomControlPanel(
            isMockActive = isMockActive,
            showRouteMode = showRouteMode,
            routePoints = routePoints,
            isWalking = isWalking,
            walkSpeed = walkSpeed,
            selectedLat = selectedLat,
            selectedLng = selectedLng,
            onStartMock = { onStartMock(selectedLat, selectedLng) },
            onStopMock = onStopMock,
            onSearchClick = { showSearchDialog = true },
            onFavoritesClick = { showFavorites = true },
            onRouteToggle = { showRouteMode = !showRouteMode },
            onMyLocationClick = {
                mapView?.controller?.animateTo(GeoPoint(selectedLat, selectedLng))
            },
            onWalkSpeedChange = { walkSpeed = it },
            onStartWalk = {
                isWalking = true
                walkJob = scope.launch {
                    simulateWalk(
                        points = routePoints,
                        speedMs = walkSpeed,
                        onUpdate = { lat, lng ->
                            selectedLat = lat
                            selectedLng = lng
                            mapView?.controller?.setCenter(GeoPoint(lat, lng))
                            if (isMockActive) {
                                onUpdateLocation(lat, lng)
                            }
                        }
                    )
                    isWalking = false
                }
            },
            onStopWalk = {
                walkJob?.cancel()
                isWalking = false
            },
            onCancelRoute = {
                routePoints = emptyList()
                showRouteMode = false
                isWalking = false
                walkJob?.cancel()
            }
        )
    }

    // 对话框
    if (showSearchDialog) {
        SearchDialog(
            onDismiss = { showSearchDialog = false },
            onSelect = { result ->
                selectedLat = result.latitude
                selectedLng = result.longitude
                mapView?.controller?.animateTo(GeoPoint(result.latitude, result.longitude))
                showSearchDialog = false
            }
        )
    }

    if (showFavorites) {
        FavoritesSheet(
            favorites = favorites,
            onDismiss = { showFavorites = false },
            onSelect = { fav ->
                selectedLat = fav.latitude
                selectedLng = fav.longitude
                mapView?.controller?.animateTo(GeoPoint(fav.latitude, fav.longitude))
                showFavorites = false
            },
            onDelete = { fav ->
                scope.launch { repository.removeFavorite(fav) }
            },
            onSaveCurrent = {
                scope.launch {
                    repository.addFavorite(
                        FavoriteLocation(
                            name = markerAddress,
                            latitude = selectedLat,
                            longitude = selectedLng
                        )
                    )
                }
            }
        )
    }
}

@Composable
private fun TopInfoBar(
    isMockActive: Boolean,
    selectedLat: Double,
    selectedLng: Double,
    markerAddress: String
) {
    Card(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (isMockActive) Icons.Default.MyLocation else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = if (isMockActive) Green500 else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isMockActive) "模拟定位运行中" else "模拟定位未启动",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "%.6f, %.6f".format(selectedLat, selectedLng),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = markerAddress,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun BottomControlPanel(
    isMockActive: Boolean,
    showRouteMode: Boolean,
    routePoints: List<GeoPoint>,
    isWalking: Boolean,
    walkSpeed: Double,
    selectedLat: Double,
    selectedLng: Double,
    onStartMock: () -> Unit,
    onStopMock: () -> Unit,
    onSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onRouteToggle: () -> Unit,
    onMyLocationClick: () -> Unit,
    onWalkSpeedChange: (Double) -> Unit,
    onStartWalk: () -> Unit,
    onStopWalk: () -> Unit,
    onCancelRoute: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 路线模拟控制面板
        AnimatedVisibility(visible = showRouteMode && routePoints.size >= 2) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("模拟速度", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("慢", fontSize = 12.sp)
                        Slider(
                            value = walkSpeed.toFloat(),
                            onValueChange = { onWalkSpeedChange(it.toDouble()) },
                            valueRange = 1f..20f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("快", fontSize = 12.sp)
                    }
                    Text(
                        text = "%.1f m/s (%.1f km/h)".format(walkSpeed, walkSpeed * 3.6),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (isWalking) onStopWalk() else onStartWalk() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isWalking) Red500 else Green500
                            )
                        ) {
                            Text(if (isWalking) "停止模拟" else "开始行走")
                        }
                        OutlinedButton(onClick = onCancelRoute) {
                            Text("取消")
                        }
                    }
                }
            }
        }

        // 主控制按钮栏
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlButton(
                    icon = Icons.Default.Search,
                    label = "搜索",
                    onClick = onSearchClick
                )
                ControlButton(
                    icon = Icons.Default.Star,
                    label = "收藏",
                    onClick = onFavoritesClick
                )
                ControlButton(
                    icon = Icons.Default.Route,
                    label = "路线",
                    tint = if (showRouteMode) Green500 else MaterialTheme.colorScheme.onSurface,
                    onClick = onRouteToggle
                )
                ControlButton(
                    icon = Icons.Default.GpsFixed,
                    label = "定位",
                    onClick = onMyLocationClick
                )

                // 开始/停止按钮
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isMockActive) Red500 else Green500)
                        .clickable { if (isMockActive) onStopMock() else onStartMock() }
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMockActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(text = label, fontSize = 11.sp, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDialog(
    onDismiss: () -> Unit,
    onSelect: (SearchResult) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("搜索地点") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("输入地点名称...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            if (query.isNotBlank()) {
                                isSearching = true
                                scope.launch {
                                    results = GeocodingHelper.search(query)
                                    isSearching = false
                                }
                            }
                        }
                    ),
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (results.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(results) { result ->
                            ListItem(
                                headlineContent = {
                                    Text(result.displayName, fontSize = 13.sp, maxLines = 2)
                                },
                                supportingContent = {
                                    Text(
                                        "%.6f, %.6f".format(result.latitude, result.longitude),
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.clickable { onSelect(result) }
                            )
                            HorizontalDivider()
                        }
                    }
                } else if (!isSearching && query.isNotBlank()) {
                    Text(
                        "未找到结果，尝试更具体的关键词",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesSheet(
    favorites: List<FavoriteLocation>,
    onDismiss: () -> Unit,
    onSelect: (FavoriteLocation) -> Unit,
    onDelete: (FavoriteLocation) -> Unit,
    onSaveCurrent: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("收藏地点", modifier = Modifier.weight(1f))
                IconButton(onClick = onSaveCurrent) {
                    Icon(Icons.Default.Add, contentDescription = "保存当前位置")
                }
            }
        },
        text = {
            if (favorites.isEmpty()) {
                Text(
                    "暂无收藏，点击右上角 + 按钮保存当前位置",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 350.dp)) {
                    items(favorites) { fav ->
                        ListItem(
                            headlineContent = {
                                Text(fav.name, fontSize = 13.sp, maxLines = 1)
                            },
                            supportingContent = {
                                Text(
                                    "%.6f, %.6f".format(fav.latitude, fav.longitude),
                                    fontSize = 11.sp
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { onDelete(fav) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "删除",
                                        tint = Red500,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            modifier = Modifier.clickable { onSelect(fav) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

/**
 * 沿路线模拟移动
 */
private suspend fun simulateWalk(
    points: List<GeoPoint>,
    speedMs: Double,
    onUpdate: (Double, Double) -> Unit
) {
    if (points.size < 2) return

    withContext(Dispatchers.Default) {
        for (i in 0 until points.size - 1) {
            val start = points[i]
            val end = points[i + 1]
            val distance = start.distanceToAsDouble(end)
            val steps = (distance / speedMs).toInt().coerceAtLeast(1)

            for (step in 0..steps) {
                val fraction = step.toDouble() / steps
                val lat = start.latitude + (end.latitude - start.latitude) * fraction
                val lng = start.longitude + (end.longitude - start.longitude) * fraction
                onUpdate(lat, lng)
                delay(1000)
            }
        }
    }
}
