package org.gitee.orryx.core.selector.stream

import org.bukkit.Bukkit
import org.bukkit.entity.*
import org.gitee.orryx.api.collider.ICollider
import org.gitee.orryx.core.collider.boundWorld
import org.gitee.orryx.core.container.IContainer
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.AABBPlus
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorStream
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type as Param
import org.gitee.orryx.core.collider.ShapeQuery
import org.gitee.orryx.utils.getParameter
import org.joml.Vector3d
import taboolib.module.kether.ScriptContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal typealias Match = (ITarget<*>) -> Boolean

/** 参数和施法者状态每次执行只解析一次。反选取同一谓词的补集。 */
internal abstract class CombatFilter(
    key: String,
    private val description: String,
    private val exampleArgs: String = "",
    private val arguments: List<Selector.Entry> = emptyList(),
) : ISelectorStream {
    final override val keys = arrayOf(key)
    override val wiki get() = Selector.new(description, keys, SelectorType.STREAM)
        .apply { entries.addAll(arguments) }
        .description(description)
        .addExample("@range 12 @${keys.first()} $exampleArgs".trim())
        .addExample("@range 12 !@${keys.first()} $exampleArgs".trim())

    abstract fun predicate(context: ScriptContext, args: List<String>): Match

    final override fun processStream(container: IContainer, context: ScriptContext, parameter: StringParser.Entry) {
        if (container.targets.isEmpty()) return
        val matches = predicate(context, parameter.body)
        container.removeIf { matches(it) == parameter.reverse }
    }
}

internal abstract class EntityFilter(key: String, description: String, private val test: (Entity) -> Boolean) :
    CombatFilter(key, description) {
    private val match: Match = { target -> (target.getSource() as? Entity)?.let(test) == true }
    override fun predicate(context: ScriptContext, args: List<String>): Match = match
}

internal object OnlyPlayers : EntityFilter("player", "仅保留玩家", { it is Player })
internal object Living : EntityFilter("living", "仅保留生物实体（包含玩家）", { it is LivingEntity })
internal object Monsters : EntityFilter("monster", "仅保留 Bukkit Monster 怪物", { it is Monster })
internal object AnimalsOnly : EntityFilter("animal", "仅保留动物", { it is Animals })
internal object NonPlayers : EntityFilter("mob", "仅保留非玩家生物，排除盔甲架", { it is LivingEntity && it !is Player && it !is ArmorStand })
internal object Grounded : EntityFilter("grounded", "仅保留着地实体", { it.isOnGround })
internal object Burning : EntityFilter("burning", "仅保留燃烧实体", { it.fireTicks > 0 })
internal object Sneaking : EntityFilter("sneaking", "仅保留潜行玩家", { it is Player && it.isSneaking })
internal object Sprinting : EntityFilter("sprinting", "仅保留疾跑玩家", { it is Player && it.isSprinting })
internal object Blocking : EntityFilter("blocking", "仅保留正在格挡的玩家", { it is Player && it.isBlocking })
internal object Flying : EntityFilter("flying", "仅保留飞行或滑翔中的玩家", { it is Player && (it.isFlying || it.isGliding) })
internal object Riding : EntityFilter("riding", "仅保留乘坐载具的实体", { it.isInsideVehicle })
internal object Vulnerable : EntityFilter("vulnerable", "有效且未处于原版无敌、创造或旁观模式的存活生物", {
    it is LivingEntity && it.isValid && !it.isDead && !it.isInvulnerable &&
        (it !is Player || (it.gameMode != org.bukkit.GameMode.CREATIVE && it.gameMode != org.bukkit.GameMode.SPECTATOR))
})
internal object Injured : EntityFilter("injured", "仅保留受伤且存活的生物", {
    it is LivingEntity && !it.isDead && it.health < it.maxHealth
})

internal abstract class NamedFilter(
    key: String, description: String, example: String,
    private val test: (Entity, Set<String>) -> Boolean,
) : CombatFilter(key, description, example, listOf(Selector.Entry(Param.STRING, "逗号分隔的匹配项"))) {
    override fun predicate(context: ScriptContext, args: List<String>): Match {
        val values = args.firstOrNull().orEmpty().split(',').filter(String::isNotBlank).toSet()
        require(values.isNotEmpty()) { "@${keys.first()} 缺少参数" }
        return { target -> (target.getSource() as? Entity)?.let { test(it, values) } == true }
    }
}

internal object Tags : NamedFilter("tag", "匹配任意原版计分板标签，区分大小写", "boss,elite", { entity, args ->
    entity.scoreboardTags.any(args::contains)
})
internal object Names : NamedFilter("name", "按自定义名称或实体名称精确匹配", "守卫", { entity, args ->
    entity.name in args || entity.customName in args
})
internal object GameModes : NamedFilter("gamemode", "按玩家游戏模式过滤", "survival,adventure", { entity, args ->
    entity is Player && args.any { it.equals(entity.gameMode.name, true) }
})
internal object Effects : NamedFilter("potion", "按生物当前的药水效果过滤", "speed,poison", { entity, args ->
    entity is LivingEntity && entity.activePotionEffects.any { effect -> args.any { it.equals(effect.type.name, true) } }
})
internal object Permissions : NamedFilter("permission", "仅保留具有任意指定权限的玩家", "orryx.heal", { entity, args ->
    entity is Player && args.any { entity.hasPermission(it) }
})

private val noMatch: Match = { false }

internal abstract class TeamRelation(key: String, private val allied: Boolean) : CombatFilter(
    key, if (allied) "主计分板同队生物和自己" else "主计分板非同队生物，排除自己和盔甲架",
) {
    override fun predicate(context: ScriptContext, args: List<String>): Match {
        val caster = context.sender?.origin as? Entity ?: context.getParameter().origin?.getSource() as? Entity ?: return noMatch
        val board = Bukkit.getScoreboardManager()?.mainScoreboard ?: return noMatch
        val team = board.getEntryTeam(caster.scoreboardEntry())
        return match@{ target ->
            val other = target.getSource() as? LivingEntity ?: return@match false
            if (other is ArmorStand) return@match false
            val same = other.uniqueId == caster.uniqueId || (team != null && team.hasEntry(other.scoreboardEntry()))
            same == allied
        }
    }

    private fun Entity.scoreboardEntry() = if (this is Player) name else uniqueId.toString()
}

internal object Ally : TeamRelation("ally", true)
internal object Enemy : TeamRelation("enemy", false)

internal abstract class FacingFilter(key: String, private val front: Boolean) : CombatFilter(
    key, if (front) "原点前方水平夹角内的目标" else "原点后方水平夹角内的目标",
    "120", listOf(Selector.Entry(Param.DOUBLE, "完整开角（度）", "180")),
) {
    override fun predicate(context: ScriptContext, args: List<String>): Match {
        val origin = context.getParameter().origin?.location ?: return noMatch
        val angle = (args.firstOrNull() ?: "180").toDoubleOrNull() ?: return noMatch
        if (angle !in 0.0..360.0) return noMatch
        val yaw = Math.toRadians(origin.yaw.toDouble())
        val dx = -sin(yaw)
        val dz = cos(yaw)
        val limit = cos(Math.toRadians(angle / 2))
        return match@{ target ->
            val p = (target as? ITargetLocation<*>)?.location ?: return@match false
            if (p.world != origin.world) return@match false
            val x = p.x - origin.x
            val z = p.z - origin.z
            val length = sqrt(x * x + z * z)
            val dot = (x * dx + z * dz) * if (front) 1 else -1
            length > 1e-9 && dot + 1e-9 >= limit * length
        }
    }
}

internal object Front : FacingFilter("front", true)
internal object Behind : FacingFilter("behind", false)

internal object Elevation : CombatFilter("elevation", "按目标与原点脚底的高度差过滤", "-1 3", listOf(
    Selector.Entry(Param.DOUBLE, "最小高度差", "-2"), Selector.Entry(Param.DOUBLE, "最大高度差", "2"),
)) {
    override fun predicate(context: ScriptContext, args: List<String>): Match {
        val base = context.getParameter().origin?.location ?: return noMatch
        val low = (args.getOrNull(0) ?: "-2").toDoubleOrNull() ?: return noMatch
        val high = (args.getOrNull(1) ?: "2").toDoubleOrNull() ?: return noMatch
        return { target ->
            val p = (target as? ITargetLocation<*>)?.location
            p != null && p.world == base.world && p.y - base.y in low..high
        }
    }
}

internal object Inside : CombatFilter("inside", "在已有容器内按碰撞箱过滤实体或坐标", "area",
    listOf(Selector.Entry(Param.STRING, "碰撞箱变量名"))) {
    override fun predicate(context: ScriptContext, args: List<String>): Match {
        val key = args.firstOrNull()?.removePrefix("&") ?: return noMatch
        val shape = context.get<Any>(key) as? ICollider<*> ?: return noMatch
        val world = shape.boundWorld() ?: context.getParameter().origin?.world ?: return noMatch
        val query = ShapeQuery(shape)
        val box = AABBPlus<ITargetLocation<*>>(Vector3d(), Vector3d())
        return match@{ target ->
            val p = (target as? ITargetLocation<*>)?.location ?: return@match false
            if (p.world != world) return@match false
            val source = target.getSource() as? Entity
            val w = (source?.width ?: 0.0) / 2
            val h = (source?.height ?: 0.0) / 2
            box.center.set(p.x, p.y + h, p.z)
            box.halfExtents.set(w, h, w)
            query.intersects(box)
        }
    }
}
