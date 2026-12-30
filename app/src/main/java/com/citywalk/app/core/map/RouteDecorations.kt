package com.citywalk.app.core.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import com.amap.api.maps.AMap
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.citywalk.app.core.map.RouteGeometry.Pixel
import kotlin.math.roundToInt

/** Labels and chevrons are screen-sized. Only update after a zoom, pan, or rotation settles. */
internal class RouteDecorations(private val view: MapView) : AMap.OnCameraChangeListener {
    private val map = view.map
    private val density = view.resources.displayMetrics.density
    private val markers = mutableListOf<Marker>()
    private var paths: List<List<LatLng>> = emptyList()
    private val icons = mutableMapOf<String, BitmapDescriptor>()
    private val redraw = Runnable { render() }

    init {
        map.addOnCameraChangeListener(this)
        map.addOnMapLoadedListener { schedule() }
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> schedule() }
    }

    fun update(lines: List<List<LatLng>>) {
        paths = lines
        clear()
        schedule()
    }

    private fun schedule() {
        view.removeCallbacks(redraw)
        view.postOnAnimation(redraw)
    }

    private fun clear() {
        markers.forEach { it.remove() }
        markers.clear()
    }

    fun dispose() {
        paths = emptyList()
        map.removeOnCameraChangeListener(this)
        view.removeCallbacks(redraw)
        clear()
        icons.values.forEach { it.recycle() }
        icons.clear()
    }

    override fun onCameraChange(position: CameraPosition?) = Unit
    override fun onCameraChangeFinish(position: CameraPosition?) = schedule()

    private fun render() {
        if (paths.isEmpty() || view.width == 0 || view.height == 0) return
        val projection = map.projection ?: return
        val pixels = paths.map { path -> path.map { coordinate ->
            val p = projection.toScreenLocation(coordinate) ?: return
            Pixel(p.x.toDouble(), p.y.toDouble())
        } }
        clear()
        fun place(at: LatLng, label: String, angle: Float = 0f) {
            val icon = icons.getOrPut(label) { makeIcon(label) }
            markers += map.addMarker(MarkerOptions().position(at).anchor(.5f, .5f)
                .icon(icon).rotateAngle(angle).zIndex(if (label.isEmpty()) 2f else 5f))
        }
        if (RouteGeometry.overlapping(pixels.first().first(), pixels.last().last(), 32.0 * density)) {
            place(paths.first().first(), "起终")
        } else {
            place(paths.first().first(), "起")
            place(paths.last().last(), "终")
        }
        for (arrow in RouteGeometry.arrows(pixels, 78.0 * density, view.width, view.height)) {
            val point = Point(arrow.point.x.roundToInt(), arrow.point.y.roundToInt())
            val at = projection.fromScreenLocation(point) ?: continue
            place(at, "", -arrow.degrees.toFloat())
        }
    }

    private fun makeIcon(label: String): BitmapDescriptor {
        val size = (density * when (label.length) { 0 -> 12; 1 -> 29; else -> 35 }).roundToInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        canvas.translate(r, r)
        if (label.isEmpty()) {
            val chevron = Path().apply { moveTo(-.48f*r, -.62f*r); lineTo(.32f*r, 0f); lineTo(-.48f*r, .62f*r) }
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = Color.rgb(20, 124, 83)
            paint.strokeWidth = r * .64f
            canvas.drawPath(chevron, paint)
            paint.color = Color.WHITE
            paint.strokeWidth = r * .36f
            canvas.drawPath(chevron, paint)
        } else {
            paint.color = Color.WHITE
            canvas.drawCircle(0f, 0f, r, paint)
            paint.color = if (label == "终") Color.rgb(210, 75, 37) else Color.rgb(16, 121, 82)
            canvas.drawCircle(0f, 0f, r - 1.6f*density, paint)
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = true
            paint.textSize = density * if (label.length == 1) 14f else 12f
            canvas.drawText(label, 0f, -(paint.ascent()+paint.descent())/2, paint)
        }
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}
