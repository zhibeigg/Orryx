package org.gitee.orryx.core.collider

import org.gitee.orryx.api.collider.*
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.closestPointsSegmentAabb
import org.gitee.orryx.utils.colliding
import org.joml.Vector3d
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val EPS = 1e-9

/** 形状位于本周期终点。固定其朝向，让目标盒以相反的位移运动，返回第一次接触的时间比例。 */
internal fun firstContact(shape: ICollider<*>, box: IAABB<*>, travel: Vector3d): Double? {
    if (shape.disable() || box.disable()) return null
    if (travel.lengthSquared() < 1e-20) return if (colliding(shape, box)) 0.0 else null
    return when (shape) {
        is IComposite<*, *> -> {
            var best: Double? = null
            for (i in 0 until shape.collidersCount) {
                val hit = firstContact(shape.getCollider(i), box, travel) ?: continue
                if (hit == 0.0) return hit
                if (best == null || hit < best) best = hit
            }
            best
        }
        is IAABB<*> -> sweptBox(shape.center, shape.halfExtents, null, box, travel)
        is IOBB<*> -> sweptBox(shape.center, shape.halfExtents, shape.axes, box, travel)
        is ISphere<*> -> sweptSegment(shape.center, shape.center, shape.radius, box, travel)
        is IRay<*> -> sweptSegment(shape.origin, shape.end, 0.0, box, travel)
        is ICapsule<*> -> {
            val offset = Vector3d(shape.direction).mul(shape.height / 2)
            sweptSegment(Vector3d(shape.center).sub(offset), Vector3d(shape.center).add(offset), shape.radius, box, travel)
        }
        else -> if (colliding(shape, box)) 1.0 else null
    }
}

private val worldAxes = arrayOf(Vector3d(1.0, 0.0, 0.0), Vector3d(0.0, 1.0, 0.0), Vector3d(0.0, 0.0, 1.0))

/** 连续分离轴检测。各轴投影的时间区间必须存在公共部分。 */
private fun sweptBox(center: Vector3d, half: Vector3d, axes: Array<Vector3d>?, target: IAABB<*>, travel: Vector3d): Double? {
    val start = Vector3d(center).sub(travel).sub(target.center)
    val other = target.halfExtents
    var enter = 0.0
    var leave = 1.0
    fun clip(axis: Vector3d): Boolean {
        if (axis.lengthSquared() < 1e-20) return true
        val a = if (axes == null) {
            abs(axis.x) * half.x + abs(axis.y) * half.y + abs(axis.z) * half.z
        } else {
            abs(axis.dot(axes[0])) * half.x + abs(axis.dot(axes[1])) * half.y + abs(axis.dot(axes[2])) * half.z
        }
        val extent = a + abs(axis.x) * other.x + abs(axis.y) * other.y + abs(axis.z) * other.z
        val distance = axis.dot(start)
        val speed = axis.dot(travel)
        if (abs(speed) < 1e-14) return abs(distance) <= extent + EPS
        val t0 = (-extent - distance) / speed
        val t1 = (extent - distance) / speed
        enter = max(enter, min(t0, t1))
        leave = min(leave, max(t0, t1))
        return enter <= leave + EPS
    }
    for (axis in worldAxes) if (!clip(axis)) return null
    if (axes != null) {
        val cross = Vector3d()
        for (axis in axes) {
            if (!clip(axis)) return null
            for (world in worldAxes) if (!clip(axis.cross(world, cross))) return null
        }
    }
    return enter.coerceIn(0.0, 1.0)
}

/** 根据最近点的分离平面推进。球是零长胶囊，射线段是零半径胶囊。 */
private fun sweptSegment(
    a: Vector3d, b: Vector3d, radius: Double, target: IAABB<*>, travel: Vector3d,
): Double? {
    val lower = target.min
    val upper = target.max
    val start = Vector3d(a).sub(travel)
    val end = Vector3d(b).sub(travel)
    val segmentPoint = Vector3d()
    val boxPoint = Vector3d()
    var time = 0.0
    repeat(32) {
        if (a === b) {
            segmentPoint.set(start)
            boxPoint.set(start.x.coerceIn(lower.x, upper.x), start.y.coerceIn(lower.y, upper.y), start.z.coerceIn(lower.z, upper.z))
        } else {
            closestPointsSegmentAabb(start, end, lower, upper, segmentPoint, boxPoint)
        }
        val delta = boxPoint.sub(segmentPoint)
        val distance = delta.length()
        if (distance <= radius + EPS) return time
        val speed = delta.dot(travel)
        if (speed <= 0.0) return null
        time += (distance - radius) * distance / speed
        if (time > 1.0 + EPS) return null
        time = min(time, 1.0)
        start.set(travel).mul(time - 1).add(a)
        end.set(travel).mul(time - 1).add(b)
    }
    return null
}
