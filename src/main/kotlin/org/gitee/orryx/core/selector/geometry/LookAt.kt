package org.gitee.orryx.core.selector.geometry

import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.getParameter
import org.gitee.orryx.utils.read
import org.gitee.orryx.utils.toTarget
import taboolib.common.platform.function.adaptLocation
import taboolib.common.util.Location
import taboolib.module.effect.createLine
import taboolib.module.kether.ScriptContext
import kotlin.math.cos
import kotlin.math.sqrt

object LookAt: ISelectorGeometry {

    override val keys = arrayOf("lookat", "look")

    override val wiki: Selector
        get() = Selector.new("视线目标", keys, SelectorType.GEOMETRY)
            .addExample("@lookat 32 5")
            .addParm(Type.DOUBLE, "最大距离", "32.0")
            .addParm(Type.DOUBLE, "角度容差", "5.0")
            .description("选取玩家准星正对的实体（视线方向夹角最小的实体）")

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val origin = context.getParameter().origin ?: return emptyList()

        val maxDistance = parameter.read<Double>(0, 32.0)
        val tolerance = parameter.read<Double>(1, 5.0)

        if (maxDistance !in 0.0..512.0 || !tolerance.isFinite() || tolerance < 0) return emptyList()
        val eyeLoc = origin.eyeLocation
        val direction = eyeLoc.direction
        val source = origin.getSource()
        val limit = cos(Math.toRadians(tolerance.coerceAtMost(180.0)))
        var bestTarget: org.bukkit.entity.Entity? = null
        var bestCosine = -2.0
        var bestDistance = Double.POSITIVE_INFINITY
        for (entity in origin.world.getNearbyEntities(eyeLoc, maxDistance, maxDistance, maxDistance)) {
            if (entity == source || !entity.isValid || entity.isDead) continue
            val p = entity.location
            val x = p.x - eyeLoc.x
            val y = p.y + entity.height / 2 - eyeLoc.y
            val z = p.z - eyeLoc.z
            val distance = x * x + y * y + z * z
            if (distance < 0.01 || distance > maxDistance * maxDistance) continue
            val cosine = (direction.x * x + direction.y * y + direction.z * z) / sqrt(distance)
            if (cosine + 1e-12 < limit) continue
            if (cosine > bestCosine || (cosine == bestCosine && distance < bestDistance)) {
                bestCosine = cosine
                bestDistance = distance
                bestTarget = entity
            }
        }

        return bestTarget?.let { listOf(it.toTarget()) } ?: emptyList()
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<Location> {
        val origin = context.getParameter().origin ?: return emptyList()

        val maxDistance = parameter.read<Double>(0, 32.0)

        val eyeLoc = origin.eyeLocation
        if (maxDistance !in 0.0..512.0 || maxDistance == 0.0) return emptyList()
        val endPoint = eyeLoc.clone().add(eyeLoc.direction.clone().normalize().multiply(maxDistance))

        return createLine(adaptLocation(eyeLoc), adaptLocation(endPoint)).calculateLocations()
    }
}
