package com.citywalk.app.core.map

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.CoordinateConverter
import com.amap.api.maps.MapView
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Circle
import com.amap.api.maps.model.CircleOptions
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.citywalk.app.data.local.RouteMomentEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.domain.LocationFix
import com.citywalk.app.domain.ReplayResult
import com.citywalk.app.domain.TrackQualityPolicy

@Composable
fun TrackMap(points: List<TrackPointEntity>, moments: List<RouteMomentEntity>, liveFix: LocationFix?, recenterToken: Int,
             modifier: Modifier = Modifier, result: ReplayResult? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(context).apply { onCreate(null) } }
    val renderer = remember(mapView) { Renderer(mapView) }
    DisposableEffect(mapView, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); renderer.dispose(); mapView.onDestroy() }
    }
    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(),
            update = { renderer.draw(points, moments, liveFix, recenterToken, result) })
    }
}

private class Renderer(view: MapView) {
    private val map = view.map
    private val decorations = RouteDecorations(view)
    private var lastResult: ReplayResult? = null
    private val converter = CoordinateConverter(view.context).from(CoordinateConverter.CoordType.GPS)
    private val lines = mutableListOf<Polyline>()
    private val markers = mutableListOf<Marker>()
    private var locationMarker: Marker? = null
    private var accuracyCircle: Circle? = null
    fun dispose() { decorations.dispose() }
    private var lastPointId: String? = null
    private var momentCount = -1
    private var lastFixTime: Long? = null
    private var lastRecenterToken = -1
    private var lastRouteId: String? = null
    private var centeredOnLive = false

    fun draw(points: List<TrackPointEntity>, moments: List<RouteMomentEntity>, liveFix: LocationFix?, recenterToken: Int, result: ReplayResult?) {
        val trailChanged = lastResult != result || lastPointId != points.lastOrNull()?.id || momentCount != moments.size
        val routeChanged = lastRouteId != points.lastOrNull()?.routeId
        val fixChanged = lastFixTime != liveFix?.receivedAt
        val recenter = lastRecenterToken != recenterToken
        if (!trailChanged && !fixChanged && !recenter) return
        lastResult = result
        lastPointId = points.lastOrNull()?.id
        lastRouteId = points.lastOrNull()?.routeId
        momentCount = moments.size
        lastFixTime = liveFix?.receivedAt
        lastRecenterToken = recenterToken
        if (trailChanged) {
        lines.forEach { it.remove() }; lines.clear()
        markers.forEach { it.remove() }; markers.clear()
        val bySequence = points.associateBy { it.sequence }
        fun position(p: TrackPointEntity) = converter.coord(LatLng(p.latitude,p.longitude)).convert()
        val paths = result?.let { RouteGeometry.sections(it.edges) }.orEmpty().mapNotNull { section ->
            val coordinates = section.map { position(bySequence[it] ?: return@mapNotNull null) }
            lines += map.addPolyline(PolylineOptions().addAll(coordinates).width(15f).color(Color.rgb(39,151,93)))
            coordinates
        }
        for (transfer in result?.displayTransfers.orEmpty()) {
            val a = bySequence[transfer.fromSequence] ?: continue
            val b = bySequence[transfer.toSequence] ?: continue
            val tiny = transfer.reason == "live_tiny_visual_bridge"
            lines += map.addPolyline(PolylineOptions().add(position(a),position(b)).width(if(tiny) 15f else 9f)
                .color(if(tiny) Color.rgb(39,151,93) else Color.rgb(225,167,31)))
        }
        decorations.update(paths)
        if(routeChanged && paths.isNotEmpty()) map.moveCamera(CameraUpdateFactory.newLatLngZoom(paths.last().last(),17f))
        for (moment in moments) {
            if (moment.latitude == null || moment.longitude == null) continue
            val position = converter.coord(LatLng(moment.latitude, moment.longitude)).convert()
            markers += map.addMarker(MarkerOptions().position(position)
                .title(moment.content?.take(32)?.ifBlank { "途中记录" } ?: "途中记录"))
        }
        }
        if (fixChanged) {
            locationMarker?.remove(); accuracyCircle?.remove()
            locationMarker = null; accuracyCircle = null
            if (liveFix != null) {
                val position = converter.coord(LatLng(liveFix.latitude, liveFix.longitude)).convert()
                val radius = (liveFix.accuracyMeters ?: 0f).coerceAtLeast(0f).toDouble()
                if (radius > 0) accuracyCircle = map.addCircle(CircleOptions().center(position).radius(radius)
                    .strokeWidth(2f).strokeColor(Color.rgb(66, 133, 230)).fillColor(Color.argb(35, 66, 133, 230)))
                locationMarker = map.addMarker(MarkerOptions().position(position).title("当前位置 · 约 ${radius.toInt()} 米"))
                if (recenter || !centeredOnLive) {
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(position, 17f))
                    centeredOnLive = true
                }
            }
        } else if (recenter && liveFix != null) {
            val position = converter.coord(LatLng(liveFix.latitude, liveFix.longitude)).convert()
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(position, 17f))
        }
    }
}
