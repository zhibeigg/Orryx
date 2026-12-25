package org.gitee.orryx.core.selector.geometry

import org.bukkit.entity.LivingEntity
import org.gitee.orryx.core.collider.intersectsEntityBox
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.*
import taboolib.common.platform.function.adaptLocation
import taboolib.module.effect.createSphere
import taboolib.module.kether.ScriptContext

object Range: ISelectorGeometry {

    override val keys = arrayOf("range")

    override val wiki: Selector
        get() = Selector.new("球形范围", keys, SelectorType.GEOMETRY)
            .addExample("@range 10")
            .addParm(Type.DOUBLE, "半径", "10.0")
            .description("球形范围内的所有实体")

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val origin = context.getParameter().origin ?: return emptyList()

        val r = parameter.read<Double>(0, 10.0)

        if (!r.isFinite() || r < 0.0) return emptyList()
        val center = origin.location
        val source = origin.getSource()
        val radiusSquared = r * r
        return origin.world.getNearbyEntities(center, r, r, r).mapNotNull { entity ->
            if (entity == source) return@mapNotNull entity.toTarget()
            if (entity !is LivingEntity) return@mapNotNull null
            val point = entity.location
            val hit = intersectsEntityBox(
                center.x - point.x, center.y - point.y, center.z - point.z,
                entity.width / 2.0, entity.height, radiusSquared,
            )
            if (hit) entity.toTarget() else null
        }
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<taboolib.common.util.Location> {
        val origin = context.getParameter().origin ?: return emptyList()

        val r = parameter.read<Double>(0, 10.0)

        if (!r.isFinite() || r < 0.0) return emptyList()
        return createSphere(adaptLocation(origin.location), radius = r).calculateLocations()
    }
}
