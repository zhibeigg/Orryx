package org.gitee.orryx.core.kether.actions.game.projectile

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.gitee.orryx.api.collider.ICollider
import org.gitee.orryx.core.collider.ShapeQuery
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.AABBPlus
import org.gitee.orryx.core.targets.ITargetLocation
import org.joml.Vector3d
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal class ProjectileHit(
    val fraction: Double,
    val block: Block? = null,
    val entity: Entity? = null,
    val followingBlock: ProjectileHit? = null,
)

/** 保留最早命中以及同一段路径上的首个障碍，接触时间相同则方块优先。 */
internal fun traceProjectile(
    world: World,
    shape: ICollider<*>,
    travel: Vector3d,
    source: UUID,
    owner: UUID?,
    blocks: Boolean,
    entities: Boolean,
): ProjectileHit? {
    if ((!blocks && !entities) || shape.disable()) return null
    val bounds = shape.fastCollider ?: return null
    val center = Vector3d(bounds.center).sub(Vector3d(travel).mul(0.5))
    val half = Vector3d(bounds.halfExtents).add(abs(travel.x) / 2, abs(travel.y) / 2, abs(travel.z) / 2)
    require(center.isFinite && half.isFinite && half.x in 0.0..256.0 && half.y in 0.0..256.0 && half.z in 0.0..256.0) {
        "投射物本次扫掠范围无效或超过单轴半长 256 格"
    }
    val query = ShapeQuery(shape, travel)
    var best: ProjectileHit? = null
    val target = AABBPlus<ITargetLocation<*>>(Vector3d(), Vector3d())
    if (blocks) {
        val minY = try { world.minHeight } catch (_: NoSuchMethodError) { 0 }
        val x0 = floor(center.x - half.x - 1e-7).toInt()
        val x1 = floor(center.x + half.x + 1e-7).toInt()
        // 栅栏等方块的碰撞面可以伸出上边界。
        val y0 = max(minY, floor(center.y - half.y - 1e-7).toInt() - 1)
        val y1 = min(world.maxHeight - 1, floor(center.y + half.y + 1e-7).toInt())
        val z0 = floor(center.z - half.z - 1e-7).toInt()
        val z1 = floor(center.z + half.z + 1e-7).toInt()
        require((x1 - x0 + 1L) * (y1 - y0 + 1L) * (z1 - z0 + 1L) <= 32768) { "投射物单次方块检查超过 32768 格" }
        for (x in x0..x1) for (z in z0..z1) {
            if (!world.isChunkLoaded(x shr 4, z shr 4)) continue
            for (y in y0..y1) {
                val block = world.getBlockAt(x, y, z)
                if (block.isEmpty || block.isLiquid) continue
                block.forEachCollisionBox(target) {
                    val t = query.contact(target)
                    if (t != null && t < (best?.fraction ?: Double.POSITIVE_INFINITY)) best = ProjectileHit(t, block = block)
                }
                if (best?.fraction == 0.0) return best
            }
        }
    }
    if (entities) {
        val obstacle = best
        val near = world.getNearbyEntities(Location(world, center.x, center.y, center.z), half.x + 1e-6, half.y + 1e-6, half.z + 1e-6)
        for (entity in near) {
            if (!entity.isValid || entity.isDead || entity.uniqueId == source || entity.uniqueId == owner) continue
            val p = entity.location
            val w = entity.width / 2
            val h = entity.height / 2
            target.center.set(p.x, p.y + h, p.z)
            target.halfExtents.set(w, h, w)
            val t = query.contact(target) ?: continue
            if (t < (best?.fraction ?: Double.POSITIVE_INFINITY)) best = ProjectileHit(t, entity = entity, followingBlock = obstacle)
        }
    }
    return best
}

private val hasBlockShapes = Block::class.java.methods.any { it.name == "getCollisionShape" }

private inline fun Block.forEachCollisionBox(target: AABBPlus<*>, visit: () -> Unit) {
    if (hasBlockShapes) {
        for (box in collisionShape.boundingBoxes) {
            target.center.set(x + (box.minX + box.maxX) / 2, y + (box.minY + box.maxY) / 2, z + (box.minZ + box.maxZ) / 2)
            target.halfExtents.set(box.widthX / 2, box.height / 2, box.widthZ / 2)
            visit()
        }
    } else if (type.isSolid) {
        target.center.set(x + 0.5, y + 0.5, z + 0.5)
        target.halfExtents.set(0.5, 0.5, 0.5)
        visit()
    }
}
