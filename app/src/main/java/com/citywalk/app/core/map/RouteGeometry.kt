package com.citywalk.app.core.map

import com.citywalk.app.domain.EdgeAction
import com.citywalk.app.domain.ReplayEdge
import kotlin.math.atan2
import kotlin.math.hypot

/** The only geometry eligible for endpoint labels and direction arrows. */
object RouteGeometry {
    fun sections(edges: List<ReplayEdge>): List<List<Long>> {
        val paths = mutableListOf<MutableList<Long>>()
        var current: MutableList<Long>? = null
        for (edge in edges) {
            val start = edge.fromSequence
            if (edge.action != EdgeAction.KEEP || start == null) {
                if (edge.action != EdgeAction.REJECTED) current = null
                continue
            }
            if (edge.meters <= 0) continue
            if (current?.last() != start) {
                current = mutableListOf(start)
                paths.add(current)
            }
            current.add(edge.sequence)
        }
        return paths
    }

    data class Pixel(val x: Double, val y: Double)
    data class Arrow(val point: Pixel, val degrees: Double)

    fun overlapping(a: Pixel, b: Pixel, radius: Double) = hypot(a.x - b.x, a.y - b.y) <= radius

    /** Space by projected arc length. Cull nearby arrows on the return leg and tight bends. */
    fun arrows(paths: List<List<Pixel>>, spacing: Double, width: Int, height: Int): List<Arrow> {
        val result = mutableListOf<Arrow>()
        for (path in paths) {
            var untilNext = spacing / 2
            for (i in 1 until path.size) {
                val a = path[i - 1]
                val b = path[i]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val length = hypot(dx, dy)
                if (length < 1) continue
                var offset = untilNext
                while (offset <= length) {
                    val p = Pixel(a.x + dx * offset / length, a.y + dy * offset / length)
                    if (p.x in 0.0..width.toDouble() && p.y in 0.0..height.toDouble() &&
                        !overlapping(p, paths.first().first(), spacing * .32) &&
                        !overlapping(p, paths.last().last(), spacing * .32) &&
                        result.none { overlapping(it.point, p, spacing * .6) }) {
                        result += Arrow(p, Math.toDegrees(atan2(dy, dx)))
                    }
                    offset += spacing
                }
                untilNext = offset - length
            }
        }
        return result
    }
}
