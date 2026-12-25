package org.gitee.orryx.core.selector.geometry

import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.getParameter
import org.gitee.orryx.utils.read
import org.gitee.orryx.utils.segmentIntersectsAabb
import org.gitee.orryx.utils.taboo
import org.gitee.orryx.utils.toTarget
import org.gitee.orryx.utils.vector
import org.joml.Vector3d
import taboolib.common.platform.function.adaptLocation
import taboolib.module.kether.ScriptContext

object RayHit: ISelectorGeometry {

    override val keys = arrayOf("rayhit")

    override val wiki: Selector
        get() = Selector.new("射线实体", keys, SelectorType.GEOMETRY)
            .addExample("@rayhit a 10")
            .addParm(Type.STRING, "存储方向向量的键名", "a")
            .addParm(Type.DOUBLE, "长度", "0.0")
            .description("选中从原点沿向量方向、给定有限长度内穿过的所有实体")

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val origin = context.getParameter().origin ?: return emptyList()
        val vectorKey = parameter.read<String>(0, "a")
        val distance = parameter.read<Double>(1, 0.0)
        val sourceDirection = context.vector(vectorKey)?.joml ?: return emptyList()
        if (distance !in 0.0..512.0 || distance == 0.0 || sourceDirection.lengthSquared() !in 1e-12..Double.MAX_VALUE) {
            return emptyList()
        }

        val start = origin.eyeLocation.toVector()
        val direction = Vector3d(sourceDirection).normalize(distance)
        val end = start.clone().add(org.bukkit.util.Vector(direction.x, direction.y, direction.z))
        val bounds = GeometryBroadPhase.segmentBounds(start, end)
        val segmentStart = Vector3d(start.x, start.y, start.z)
        val segmentEnd = Vector3d(end.x, end.y, end.z)

        val min = Vector3d()
        val max = Vector3d()
        val source = origin.getSource()
        return GeometryBroadPhase.nearbyLivingEntities(origin.world, bounds)
            .filter { entity ->
                if (entity == source || entity.isDead || !entity.isValid) return@filter false
                val p = entity.location
                val w = entity.width / 2
                min.set(p.x - w, p.y, p.z - w)
                max.set(p.x + w, p.y + entity.height, p.z + w)
                segmentIntersectsAabb(segmentStart, segmentEnd, min, max)
            }
            .map { it.toTarget() }
            .toList()
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<taboolib.common.util.Location> {
        val origin = context.getParameter().origin ?: return emptyList()
        val vectorKey = parameter.read<String>(0, "a")
        val distance = parameter.read<Double>(1, 0.0)
        val vector = context.vector(vectorKey)?.joml ?: return emptyList()
        if (distance !in 0.0..512.0 || distance == 0.0 || vector.lengthSquared() !in 1e-12..Double.MAX_VALUE) {
            return emptyList()
        }

        val count = kotlin.math.ceil(distance * 10).toInt().coerceIn(1, 512)
        val step = vector.normalize(distance / count, Vector3d()).taboo()
        val start = adaptLocation(origin.eyeLocation)
        return List(count) { start.add(step).clone() }
    }
}
