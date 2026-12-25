package org.gitee.orryx.core.kether.actions.game.projectile

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.gitee.orryx.api.adapters.entity.AbstractNoneEntity
import org.gitee.orryx.core.collider.copyFor
import org.gitee.orryx.core.message.collider.ColliderRenderColor
import org.gitee.orryx.core.message.collider.ColliderSyncManager
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.gitee.orryx.api.adapters.IEntity
import org.gitee.orryx.api.adapters.IVector
import org.gitee.orryx.api.collider.local.ILocalCollider
import org.gitee.orryx.core.kether.actions.game.projectile.Projectile.ProjectileType.*
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.utils.*
import org.joml.Vector3d
import taboolib.common.platform.function.submit
import taboolib.common.platform.service.PlatformExecutor
import taboolib.library.kether.ParsedAction
import taboolib.library.kether.QuestContext
import taboolib.module.kether.run
import taboolib.module.kether.script
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class Projectile<T: ITargetLocation<*>>(
    val type: ProjectileType,
    val period: Long,
    val timeout: Long,
    parent: T,
    hitbox: ILocalCollider<*>,
    val vector: ParsedAction<*>,
    val onHit: ParsedAction<*>?,
    val onPeriod: ParsedAction<*>?,
    val hitBlock: Boolean,
    val hitEntity: Boolean,
    val through: Boolean
) {

    var isSyncClient = false

    val source: IEntity = when {
        type == NONE -> parent as? AbstractNoneEntity ?: AbstractNoneEntity(parent.location.clone())
        parent.getSource() is Player -> error("不能将玩家作为投射物实体，请使用 projectile none")
        parent is IEntity -> parent
        else -> error("实体投射物必须绑定到已生成的实体")
    }

    val hitbox: ILocalCollider<*> = hitbox.copyFor((source as? ITargetLocation<*> ?: parent).coordinateConverter())
    private val emitter = if (type == NONE) (parent.getSource() as? org.bukkit.entity.Entity)?.uniqueId else null
    private val syncId by lazy { "projectile-${UUID.randomUUID()}" }
    private val viewers = mutableSetOf<UUID>()
    private var owner: UUID? = null
    private var previous = source.location.clone()
    private var stopOnImpact = false

    val removed = CompletableFuture<Boolean>()

    private val lifecycle = SingleFlightLifecycle()
    private val started = AtomicBoolean(false)
    private val lifetime = ProjectileLifetime(period, timeout)
    private var task: PlatformExecutor.PlatformTask? = null
    private var currentCycle: CompletableFuture<*>? = null
    private val activeActions = ConcurrentHashMap.newKeySet<CompletableFuture<*>>()
    private val ticked: Long
        get() = lifetime.ticked
    private var hitCount = 0
    private val hitCountMap = HashMap<UUID, Int>()

    fun start(frame: QuestContext.Frame) {
        if (!started.compareAndSet(false, true)) return
        ensureSync {
            if (!lifecycle.isActive) return@ensureSync
            owner = (frame.script().sender?.origin as? Player)?.uniqueId ?: emitter
            source.getBukkitLivingEntity()?.let { entity ->
                entity.setGravity(true)
                val potionDuration = timeout.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
                entity.addPotionEffect(PotionEffect(PotionEffectType.LEVITATION, potionDuration, -1, false, false))
            }
            task = submit(delay = lifetime.period, period = lifetime.period) {
                nextTick(frame)
            }
            nextTick(frame)
        }.whenComplete { _, failure ->
            if (failure != null) {
                failure.printStackTrace()
                remove()
            }
        }
    }

    fun validCheck() {
        if (!source.isValid) remove()
    }

    fun nextTick(frame: QuestContext.Frame) {
        if (!lifecycle.isActive) return
        if (!source.isValid || !lifetime.advance()) {
            remove()
            return
        }
        if (!lifecycle.tryStart()) return

        val variables = frame.variables()
        variables.remove("@hitType")
        variables.remove("@hitLocation")
        variables.remove("@hitEntity")
        variables.remove("@hitBlock")
        variables.remove("entityHitCount")
        variables.set("hitCount", hitCount)
        variables.set("@ticked", ticked)
        frame.variables().set("@projectile", this)
        currentCycle = invokeAction(frame, vector).vector { it }
            .thenApplyMain { nextVector ->
                if (!lifecycle.isActive || !source.isValid) return@thenApplyMain null
                lookAndMove(nextVector)
                hitbox.update()
                val location = source.location
                val motion = if (previous.world == location.world) {
                    Vector3d(location.x - previous.x, location.y - previous.y, location.z - previous.z)
                } else Vector3d()
                val impact = traceProjectile(source.world, hitbox, motion, source.uniqueId, owner, hitBlock, hitEntity)
                fun contactPoint(hit: ProjectileHit) = location.clone().subtract(
                    motion.x * (1 - hit.fraction), motion.y * (1 - hit.fraction), motion.z * (1 - hit.fraction),
                )
                val obstacle = if (through) null else impact?.let { if (it.block != null) it else it.followingBlock }
                stopOnImpact = obstacle != null
                if (obstacle != null) {
                    source.teleport(contactPoint(obstacle))
                    source.velocity = org.bukkit.util.Vector()
                }
                if (impact != null) recordHit(frame, impact, contactPoint(impact))
                previous = source.location.clone()
                if (isSyncClient || viewers.isNotEmpty()) syncClient()
                impact
            }.thenComposeMain { impact ->
                if (!lifecycle.isActive || !source.isValid) return@thenComposeMain CompletableFuture.completedFuture(null)
                val periodAction = onPeriod?.let { invokeAction(frame, it) } ?: CompletableFuture.completedFuture(null)
                periodAction.thenComposeMain {
                    if (impact != null && lifecycle.isActive && onHit != null) invokeAction(frame, onHit)
                    else CompletableFuture.completedFuture(null)
                }.thenComposeMain {
                    val obstacle = impact?.followingBlock
                    if (stopOnImpact && obstacle != null && lifecycle.isActive && source.isValid) {
                        recordHit(frame, obstacle, previous.clone())
                        if (onHit != null) return@thenComposeMain invokeAction(frame, onHit)
                    }
                    CompletableFuture.completedFuture(null)
                }
            }.whenComplete { _, throwable ->
                try {
                    runOnMainThread {
                        try {
                            if (throwable != null && lifecycle.isActive) {
                                throwable.printStackTrace()
                                remove()
                            } else if (lifecycle.isActive && (!source.isValid || stopOnImpact)) {
                                remove()
                            }
                        } finally {
                            lifecycle.finish()
                        }
                    }
                } catch (scheduleFailure: Throwable) {
                    lifecycle.finish()
                    scheduleFailure.printStackTrace()
                    remove()
                }
            }
    }

    private fun invokeAction(frame: QuestContext.Frame, action: ParsedAction<*>): CompletableFuture<Any?> {
        val actionFuture = invokeFuture { frame.run(action) }
        if (!lifecycle.isActive) {
            actionFuture.cancel(true)
            return actionFuture
        }
        activeActions += actionFuture
        actionFuture.whenComplete { _, _ -> activeActions.remove(actionFuture) }
        return actionFuture
    }

    private fun <R> invokeFuture(block: () -> CompletionStage<R>): CompletableFuture<R> {
        return try {
            block().toCompletableFuture()
        } catch (throwable: Throwable) {
            CompletableFuture<R>().also { it.completeExceptionally(throwable) }
        }
    }

    fun lookAndMove(vector: IVector) {
        if (!lifecycle.isActive || !source.isValid) return
        val movement = vector.bukkit()
        require(movement.lengthSquared().isFinite()) { "投射物位移无效" }
        val current = source.location
        val face = if (movement.lengthSquared() > 1e-12) movement.clone().normalize() else current.direction
        if (through || source is AbstractNoneEntity) {
            source.teleport(current.clone().add(movement).setDirection(face))
        } else {
            source.teleport(current.clone().setDirection(face))
            source.velocity = movement
        }
    }

    fun checkHitBlock(onHit: (Block) -> Unit): Boolean {
        if (!hitBlock || !lifecycle.isActive || !source.isValid) return false
        val block = traceProjectile(source.world, hitbox, Vector3d(), source.uniqueId, owner, true, false)?.block ?: return false
        onHit(block)
        return true
    }

    fun checkHitEntity(onHit: (IEntity) -> Unit): Boolean {
        if (!hitEntity || !lifecycle.isActive || !source.isValid) return false
        val entity = traceProjectile(source.world, hitbox, Vector3d(), source.uniqueId, owner, false, true)?.entity ?: return false
        onHit(entity.abstract())
        return true
    }

    private fun recordHit(frame: QuestContext.Frame, impact: ProjectileHit, point: Location) {
        val variables = frame.variables()
        variables.set("hitCount", ++hitCount)
        variables.set("@hitLocation", point)
        variables.set("@hitType", if (impact.block != null) "BLOCK" else "ENTITY")
        if (impact.block != null) {
            variables.remove("@hitEntity")
            variables.remove("entityHitCount")
            variables.set("@hitBlock", impact.block)
        } else {
            val entity = checkNotNull(impact.entity)
            variables.remove("@hitBlock")
            variables.set("@hitEntity", entity.abstract())
            val count = hitCountMap.getOrDefault(entity.uniqueId, 0) + 1
            hitCountMap[entity.uniqueId] = count
            variables.set("entityHitCount", count)
        }
    }

    fun hit(frame: QuestContext.Frame) {
        if (!lifecycle.isActive) return
        hitCount++
        frame.variables().set("hitCount", hitCount)
        onHit?.also { invokeAction(frame, it) }
    }

    fun syncClient() {
        runOnMainThread {
            if (!lifecycle.isActive || !source.isValid) return@runOnMainThread
            val location = source.location
            val nearby = hashSetOf<UUID>()
            if (isSyncClient) {
                for (viewer in source.world.players) {
                    if (!viewer.isOnline || viewer.location.distanceSquared(location) > 64.0 * 64.0) continue
                    val id = viewer.uniqueId
                    nearby += id
                    if (viewers.add(id) || !ColliderSyncManager.tracked(id, syncId)) {
                        ColliderSyncManager.show(viewer, syncId, hitbox, ColliderRenderColor.WHITE)
                    }
                }
            }
            viewers.removeIf { id ->
                if (id in nearby) false else {
                    Bukkit.getPlayer(id)?.let { ColliderSyncManager.remove(it, syncId) }
                    true
                }
            }
        }
    }

    fun remove() {
        if (!lifecycle.close()) return
        removed.complete(true)
        task?.cancel()
        currentCycle?.cancel(true)
        currentCycle = null
        activeActions.toList().forEach { it.cancel(true) }
        activeActions.clear()
        ensureSync {
            viewers.forEach { id -> Bukkit.getPlayer(id)?.let { ColliderSyncManager.remove(it, syncId) } }
            viewers.clear()
            if (source.isValid) source.remove()
        }
    }

    enum class ProjectileType {
        BUKKIT_ENTITY, ADY_ENTITY, BUKKIT_PROJECTILE, NONE;

        companion object {

            fun parseIgnoreCase(type: String): ProjectileType {
                return when (type.uppercase()) {
                    "ENTITY" -> BUKKIT_ENTITY
                    "ADY", "ADYESHACH" -> ADY_ENTITY
                    "BUKKIT" -> BUKKIT_PROJECTILE
                    "NONE" -> NONE
                    else -> error("Unknown projectile type: $type")
                }
            }
        }
    }

    override fun toString(): String {
        return "Projectile(" +
                "type=$type, " +
                "period=${period}, " +
                "timeout=${timeout}, " +
                "parent=$source, " +
                "hitbox=${hitbox}, " +
                "vector=${vector}, " +
                "hitBlock=$hitBlock, " +
                "hitEntity=$hitEntity" +
                ")"
    }
}
