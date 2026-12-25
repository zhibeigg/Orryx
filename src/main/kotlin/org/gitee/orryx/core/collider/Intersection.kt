package org.gitee.orryx.core.collider

import kotlin.math.abs

/** 球心相对于实体底面中心的位置。每个轴只保留超出 AABB 的距离，接触边界也算命中。 */
internal fun intersectsEntityBox(
    x: Double, y: Double, z: Double,
    halfWidth: Double, height: Double, radiusSquared: Double,
): Boolean {
    val dx = (abs(x) - halfWidth).coerceAtLeast(0.0)
    val dy = when {
        y < 0 -> y
        y > height -> y - height
        else -> 0.0
    }
    val dz = (abs(z) - halfWidth).coerceAtLeast(0.0)
    return dx * dx + dy * dy + dz * dz <= radiusSquared
}

/** 圆锥、圆台和圆柱共用的轴向投影检测。轴向量已经单位化。 */
internal class AxialVolume(
    private val axisX: Double,
    private val axisY: Double,
    private val axisZ: Double,
    private val length: Double,
    private val startRadius: Double,
    private val endRadius: Double,
) {
    fun contains(x: Double, y: Double, z: Double, halfWidth: Double): Boolean {
        val projection = x * axisX + y * axisY + z * axisZ
        if (projection < 0.0 || projection > length) return false
        val t = if (length == 0.0) 0.0 else projection / length
        val radius = startRadius + (endRadius - startRadius) * t + halfWidth
        val dx = x - projection * axisX
        val dy = y - projection * axisY
        val dz = z - projection * axisZ
        return dx * dx + dy * dy + dz * dz <= radius * radius
    }
}
