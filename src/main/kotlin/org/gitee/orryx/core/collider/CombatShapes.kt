package org.gitee.orryx.core.collider

import org.gitee.orryx.api.collider.local.ICoordinateConverter
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.local.*
import org.gitee.orryx.core.message.collider.ColliderWireCodec
import org.joml.Quaterniond
import org.joml.Vector3d
import kotlin.math.*

/** 参数顺序同时用于 Kether 和选择器。局部 +Z 朝前，+Y 朝上。 */
internal enum class CombatShape(val label: String, val dimensions: List<String>, val example: String) {
    BOX("三轴定向盒", listOf("宽", "高", "深"), "3 2 5"),
    BEAM("前向胶囊射束", listOf("半径", "长度"), "0.4 8"),
    CROSS("十字攻击区", listOf("臂长", "宽", "高"), "5 1 2"),
    RING("环形围墙", listOf("外半径", "厚度", "高"), "5 1 2"),
    ARC("弧形斩击", listOf("外半径", "厚度", "高", "角度"), "6 1 2 120"),
    SECTOR("扇形攻击区", listOf("半径", "高", "角度"), "6 2 100"),
    CYLINDER("竖直圆柱", listOf("半径", "高"), "3 4"),
    CONE("前向圆锥", listOf("底半径", "长度"), "3 8"),
    FRUSTUM("前向圆台", listOf("起点半径", "终点半径", "长度"), "1 4 8"),
    STAIR("阶梯", listOf("宽", "每级高度", "每级深度", "级数"), "3 0.5 1 6"),
    HELIX("螺旋轨道", listOf("轨道半径", "管半径", "高", "圈数"), "3 0.4 5 2");

    val key get() = name.lowercase()

    fun create(parent: ICoordinateConverter, offset: Vector3d, rotation: Quaterniond, values: List<Double>): Shape {
        require(values.size == dimensions.size && values.all { it.isFinite() && it > 0 }) { "$key 参数必须是正的有限数" }
        val a = values[0]
        val b = values[1]
        val group by lazy(LazyThreadSafetyMode.NONE) { ShapeGroup(Vector3d(offset), Quaterniond(rotation), parent) }
        fun box(x: Double, y: Double, z: Double, w: Double, h: Double, d: Double, yaw: Double = 0.0) {
            group.addCollider(LocalOBB(Vector3d(w / 2, h / 2, d / 2), Vector3d(x, y, z),
                Quaterniond().rotateY(yaw), group.converter))
        }
        fun disc(radius: Double, depth: Double, z: Double, strips: Int, vertical: Boolean) {
            val step = 2.0 * radius / strips
            repeat(strips) { i ->
                val x = (i + 0.5) * step - radius
                val width = 2 * sqrt(max(0.0, radius * radius - x * x))
                if (vertical) box(x, 0.0, z, step, depth, width)
                else box(x, 0.0, z, step, width, depth)
            }
        }
        when (this) {
            BOX -> return LocalOBB(Vector3d(a, b, values[2]).mul(0.5), Vector3d(offset), Quaterniond(rotation), parent)
            BEAM -> return LocalCapsule(b, a, rotation.transform(Vector3d(0.0, 0.0, b / 2)).add(offset),
                Quaterniond(rotation).rotateX(PI / 2), parent)
            CROSS -> {
                box(0.0, 0.0, 0.0, a * 2, values[2], b)
                box(0.0, 0.0, 0.0, b, values[2], a * 2)
            }
            RING, ARC, SECTOR -> {
                val degrees = if (this == RING) 360.0 else values.last()
                require(degrees <= 360.0) { "角度必须在 (0, 360] 内" }
                val height = if (this == SECTOR) b else values[2]
                val thickness = if (this == SECTOR) a else b
                require(thickness <= a) { "厚度不能超过外半径" }
                val angle = Math.toRadians(degrees)
                val layers = if (this == SECTOR) 4 else 1
                val count = ceil(degrees / 12).toInt().coerceIn(1, 48 / layers)
                val step = angle / count
                val depth = thickness / layers
                repeat(layers) { layer ->
                    val outer = a - layer * depth
                    val radius = outer - depth / 2
                    repeat(count) { index ->
                        val yaw = (index + 0.5) * step - angle / 2
                        box(sin(yaw) * radius, 0.0, cos(yaw) * radius, 2 * outer * tan(step / 2), height, depth, yaw)
                    }
                }
            }
            CYLINDER -> disc(a, b, 0.0, 16, true)
            CONE, FRUSTUM -> {
                val start = if (this == CONE) 0.0 else a
                val end = if (this == CONE) a else b
                val length = values.last()
                repeat(8) { index ->
                    val t = (index + 0.5) / 8.0
                    disc(start + (end - start) * t, length / 8, length * t, 6, false)
                }
            }
            STAIR -> {
                val count = values.last()
                require(count <= ColliderWireCodec.MAX_COMPOSITE_CHILDREN && count % 1.0 == 0.0) { "级数必须为 1 到 50 的整数" }
                repeat(count.toInt()) { i ->
                    box(0.0, (i + 0.5) * b, (i + 0.5) * values[2], a, b, values[2])
                }
            }
            HELIX -> {
                val turns = values.last()
                require(turns <= 4) { "螺旋最多 4 圈" }
                val count = ceil(turns * 16).toInt().coerceIn(4, 48)
                fun point(t: Double) = Vector3d(a * sin(t * turns * 2 * PI), values[2] * t, a * cos(t * turns * 2 * PI))
                var start = point(0.0)
                for (index in 1..count) {
                    val end = point(index.toDouble() / count)
                    val axis = Vector3d(end).sub(start)
                    val length = axis.length()
                    val q = Quaterniond().rotationTo(Vector3d(0.0, 1.0, 0.0), axis.normalize())
                    group.addCollider(LocalCapsule(length, b, Vector3d(start).add(end).mul(0.5), q, group.converter))
                    start = end
                }
            }
        }
        return group
    }
}
