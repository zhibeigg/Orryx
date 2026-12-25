package org.gitee.orryx.core.selector.geometry

import org.gitee.orryx.api.collider.*
import org.gitee.orryx.core.collider.CombatShape
import org.gitee.orryx.core.collider.boundWorld
import org.gitee.orryx.core.collider.livingTargets
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.coordinateConverter
import org.gitee.orryx.utils.getParameter
import org.joml.Quaterniond
import org.joml.Vector3d
import taboolib.common.util.Location
import taboolib.module.kether.ScriptContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal abstract class HitboxSelector(vararg aliases: String) : ISelectorGeometry {
    final override val keys = arrayOf(*aliases)

    abstract fun shape(context: ScriptContext, parameter: StringParser.Entry): ICollider<*>?

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val box = shape(context, parameter) ?: return emptyList()
        val world = box.boundWorld() ?: context.getParameter().origin?.world ?: return emptyList()
        return box.livingTargets(world)
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<Location> {
        val box = shape(context, parameter) ?: return emptyList()
        val world = box.boundWorld() ?: context.getParameter().origin?.world ?: return emptyList()
        val points = mutableListOf<Location>()
        fun point(v: Vector3d) {
            if (points.size < 512) points += Location(world.name, v.x, v.y, v.z)
        }
        fun draw(node: ICollider<*>) {
            if (points.size >= 512 || node.disable()) return
            when (node) {
                is IComposite<*, *> -> for (i in 0 until node.collidersCount) draw(node.getCollider(i))
                is IOBB<*> -> node.vertices.forEach(::point)
                is IAABB<*> -> {
                    val min = node.min
                    val max = node.max
                    for (i in 0..7) point(Vector3d(if (i and 1 == 0) min.x else max.x,
                        if (i and 2 == 0) min.y else max.y, if (i and 4 == 0) min.z else max.z))
                }
                is IRay<*> -> for (i in 0..32) point(Vector3d(node.origin).lerp(node.end, i / 32.0))
                is ICapsule<*> -> {
                    val center = node.center
                    val rotation = node.rotation
                    for (end in listOf(-0.5, 0.5)) repeat(5) { i ->
                        val t = i * 2 * PI / 5
                        point(rotation.transform(Vector3d(cos(t) * node.radius, end * node.height, sin(t) * node.radius)).add(center))
                    }
                }
                is ISphere<*> -> repeat(32) { i ->
                    val t = i * 2 * PI / 32
                    val a = node.radius * cos(t)
                    val b = node.radius * sin(t)
                    point(Vector3d(a, b, 0.0).add(node.center))
                    point(Vector3d(a, 0.0, b).add(node.center))
                    point(Vector3d(0.0, a, b).add(node.center))
                }
            }
        }
        draw(box)
        return points
    }
}

internal object BoundHitbox : HitboxSelector("hitbox", "collider") {
    override val wiki get() = Selector.new("碰撞箱选取", keys, SelectorType.GEOMETRY)
        .addParm(Type.STRING, "存储碰撞箱的变量名")
        .addExample("@hitbox area")
        .description("以脚本变量中的碰撞箱查询命中的存活实体")

    override fun shape(context: ScriptContext, parameter: StringParser.Entry): ICollider<*>? {
        val name = parameter.body.firstOrNull()?.removePrefix("&") ?: return null
        return context.get<Any>(name) as? ICollider<*>
    }
}

internal abstract class CombatArea(private val kind: CombatShape, key: String = kind.key) : HitboxSelector(key) {
    override val wiki get() = Selector.new(kind.label, keys, SelectorType.GEOMETRY)
        .apply { kind.dimensions.forEach { addParm(Type.DOUBLE, it) } }
        .addParm(Type.DOUBLE, "前移距离", "0")
        .addParm(Type.DOUBLE, "竖直偏移", "0")
        .addExample("@${keys.first()} ${kind.example}")
        .description("使用 ${kind.label} 碰撞箱选取存活实体，沿原点水平朝向展开")

    override fun shape(context: ScriptContext, parameter: StringParser.Entry): ICollider<*>? {
        val origin = context.getParameter().origin ?: return null
        val args = parameter.body
        val count = kind.dimensions.size
        val sizes = kind.dimensions.indices.map { args.getOrNull(it)?.toDoubleOrNull() ?: return null }
        val forward = (args.getOrNull(count) ?: "0").toDoubleOrNull() ?: return null
        val up = (args.getOrNull(count + 1) ?: "0").toDoubleOrNull() ?: return null
        if (!forward.isFinite() || !up.isFinite()) return null
        return try {
            kind.create(origin.coordinateConverter(), Vector3d(0.0, up, forward), Quaterniond(), sizes)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

internal object BoxArea : CombatArea(CombatShape.BOX)
internal object BeamArea : CombatArea(CombatShape.BEAM)
internal object CrossArea : CombatArea(CombatShape.CROSS)
internal object RingWall : CombatArea(CombatShape.RING, "wallring")
internal object ArcArea : CombatArea(CombatShape.ARC)
internal object FanArea : CombatArea(CombatShape.SECTOR, "fan")
internal object PillarArea : CombatArea(CombatShape.CYLINDER, "pillar")
internal object ConeArea : CombatArea(CombatShape.CONE, "conehit")
internal object FrustumArea : CombatArea(CombatShape.FRUSTUM, "frustumhit")
internal object StairArea : CombatArea(CombatShape.STAIR)
internal object HelixArea : CombatArea(CombatShape.HELIX)
