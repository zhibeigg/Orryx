package org.gitee.orryx.core.collider

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.LivingEntity
import org.gitee.orryx.api.collider.IAABB
import org.gitee.orryx.api.collider.ICollider
import org.gitee.orryx.api.collider.IComposite
import org.gitee.orryx.utils.isColliding
import kotlin.math.abs
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.AABBPlus
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.utils.colliding
import org.gitee.orryx.utils.toTarget
import org.joml.Vector3d

/** 生命周期仅限一次同步查询。先展开启用的叶节点，避免每个候选目标都重建整棵树的包围盒。 */
internal class ShapeQuery(private val shape: ICollider<*>, private val travel: Vector3d? = null) {
    private class Leaf(val shape: ICollider<*>, val bounds: IAABB<*>?)
    private val parts = if (shape is IComposite<*, *>) ArrayList<Leaf>() else null

    init {
        if (parts != null) collect(shape, parts)
    }

    private fun collect(node: ICollider<*>, output: MutableList<Leaf>) {
        if (node.disable()) return
        if (node is IComposite<*, *>) {
            for (i in 0 until node.collidersCount) collect(node.getCollider(i), output)
        } else {
            val bounds = node.fastCollider
            if (bounds != null && travel != null) {
                val half = Vector3d(bounds.halfExtents).add(abs(travel.x) / 2, abs(travel.y) / 2, abs(travel.z) / 2)
                val center = Vector3d(bounds.center).sub(travel.x / 2, travel.y / 2, travel.z / 2)
                output.add(Leaf(node, AABBPlus<ITargetLocation<*>>(half, center)))
            } else output.add(Leaf(node, bounds))
        }
    }

    fun intersects(box: IAABB<*>): Boolean {
        if (parts == null) return colliding(shape, box)
        for (leaf in parts) {
            if (leaf.bounds != null && !isColliding(leaf.bounds, box)) continue
            if (colliding(leaf.shape, box)) return true
        }
        return false
    }

    fun contact(box: IAABB<*>): Double? {
        val motion = checkNotNull(travel)
        if (parts == null) return firstContact(shape, box, motion)
        var best: Double? = null
        for (leaf in parts) {
            if (leaf.bounds != null && !isColliding(leaf.bounds, box)) continue
            val hit = firstContact(leaf.shape, box, motion) ?: continue
            if (hit == 0.0) return hit
            if (best == null || hit < best) best = hit
        }
        return best
    }
}

/** 先按保守包围盒筛选，精确判定时复用单个目标盒。 */
internal fun ICollider<*>.livingTargets(world: World): List<ITarget<*>> {
    if (disable() || boundWorld()?.let { it != world } == true) return emptyList()
    val bounds = fastCollider ?: return emptyList()
    val center = bounds.center
    val half = bounds.halfExtents
    if (!center.isFinite || half.x !in 0.0..512.0 || half.y !in 0.0..512.0 || half.z !in 0.0..512.0) return emptyList()
    val query = ShapeQuery(this)
    val box = AABBPlus<ITargetLocation<*>>(Vector3d(), Vector3d())
    val point = Location(world, center.x, center.y, center.z)
    val margin = 1e-6
    return world.getNearbyEntities(point, half.x + margin, half.y + margin, half.z + margin).mapNotNull { entity ->
        if (entity !is LivingEntity || !entity.isValid || entity.isDead) return@mapNotNull null
        val loc = entity.location
        val w = entity.width / 2
        val h = entity.height / 2
        box.center.set(loc.x, loc.y + h, loc.z)
        box.halfExtents.set(w, h, w)
        if (query.intersects(box)) entity.toTarget() else null
    }
}
