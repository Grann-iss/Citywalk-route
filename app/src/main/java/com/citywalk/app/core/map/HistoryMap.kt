package com.citywalk.app.core.map

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.CoordinateConverter
import com.amap.api.maps.MapView
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.citywalk.app.data.local.RouteMomentEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.domain.DisplayTransfer
import com.citywalk.app.domain.ReplayEdge
import com.citywalk.app.domain.StayCandidate

internal class HistoryViewport {
    var key: String? = null
    var camera: CameraPosition? = null
}

@Composable
internal fun HistoryMap(points: List<TrackPointEntity>, baseline: List<ReplayEdge>, selected: List<ReplayEdge>,
               transfers: List<DisplayTransfer>, stays: List<StayCandidate>,
               moments: List<RouteMomentEntity>, renderKey: String, viewport: HistoryViewport,
               modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember { MapView(context).apply { onCreate(null) } }
    val renderer = remember(view, viewport) { HistoryRenderer(view, viewport) }
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); renderer.dispose(); view.onDestroy() }
    }
    AndroidView(factory = { view }, modifier = modifier,
        update = { renderer.draw(points, baseline, selected, transfers, stays, moments, renderKey) })
}

private class HistoryRenderer(view: MapView, private val viewport: HistoryViewport) {
    private val view = view
    private val map = view.map
    private val converter = CoordinateConverter(view.context).from(CoordinateConverter.CoordType.GPS)
    private val lines = mutableListOf<Polyline>()
    private val markers = mutableListOf<Marker>()
    private val decorations = RouteDecorations(view)
    fun dispose() {
        if (lastKey != null && view.width > 0) {
            viewport.camera = map.cameraPosition
            viewport.key = lastKey
        }
        lastKey = null
        decorations.dispose()
    }
    private var lastKey: String? = null

    fun draw(points: List<TrackPointEntity>, baseline: List<ReplayEdge>, selected: List<ReplayEdge>,
             transfers: List<DisplayTransfer>, stays: List<StayCandidate>,
             moments: List<RouteMomentEntity>, key: String) {
        if (lastKey == key) return
        lastKey = key
        lines.forEach { it.remove() }; lines.clear()
        markers.forEach { it.remove() }; markers.clear()
        val bySequence = points.associateBy { it.sequence }
        val visible = mutableListOf<LatLng>()
        fun position(p: TrackPointEntity): LatLng = converter.coord(LatLng(p.latitude, p.longitude)).convert()
        fun addEdges(edges: List<ReplayEdge>, color: Int, width: Float): List<List<LatLng>> =
            RouteGeometry.sections(edges).mapNotNull { sequences ->
                val section = sequences.map { position(bySequence[it] ?: return@mapNotNull null) }
                lines += map.addPolyline(PolylineOptions().addAll(section).width(width).color(color))
                visible.addAll(section)
                section
            }
        if (baseline !== selected) addEdges(baseline, Color.argb(105, 92, 105, 101), 7f)
        for (transfer in transfers) {
            val from = bySequence[transfer.fromSequence] ?: continue
            val to = bySequence[transfer.toSequence] ?: continue
            val a = position(from); val b = position(to)
            lines += map.addPolyline(PolylineOptions().add(a, b).width(8f)
                .color(if(transfer.reason=="live_tiny_visual_bridge") Color.rgb(39,151,93)
                    else if(transfer.reason.startsWith("live_")) Color.rgb(225,167,31) else Color.argb(180,105,111,112))
                .setDottedLine(!transfer.reason.startsWith("live_")))
            visible += a; visible += b
        }
        decorations.update(addEdges(selected, Color.rgb(39, 151, 93), 15f))
        for (stay in stays.filter { it.confirmed }) {
            val anchor = bySequence[stay.anchorSequence] ?: continue
            val location = position(anchor)
            markers += map.addMarker(MarkerOptions().position(location)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
                .title("停留候选参考点").snippet("GPS 估计位置；内部漂移未绘制"))
            visible += location
        }
        for (moment in moments) {
            if (moment.latitude == null || moment.longitude == null) continue
            val p = converter.coord(LatLng(moment.latitude, moment.longitude)).convert()
            markers += map.addMarker(MarkerOptions().position(p).title(moment.content?.take(32) ?: "途中记录"))
            visible += p
        }
        val saved = viewport.camera?.takeIf { viewport.key == key }
        viewport.key = null
        viewport.camera = null
        if (saved != null) {
            view.doOnLayout { if (lastKey == key) map.moveCamera(CameraUpdateFactory.newCameraPosition(saved)) }
        } else if (visible.isNotEmpty()) {
            if (visible.size == 1) map.moveCamera(CameraUpdateFactory.newLatLngZoom(visible.first(), 16f))
            else {
                val bounds = LatLngBounds.Builder().apply { visible.forEach(::include) }.build()
                view.doOnLayout {
                    if (lastKey != key) return@doOnLayout
                    val density = view.resources.displayMetrics.density
                    val side = (30 * density).toInt().coerceAtMost(view.width / 5)
                    val top = (94 * density).toInt().coerceAtMost(view.height / 3)
                    val bottom = (38 * density).toInt().coerceAtMost(view.height / 5)
                    map.moveCamera(CameraUpdateFactory.newLatLngBoundsRect(bounds, side, side, top, bottom))
                }
            }
        }
    }
}

