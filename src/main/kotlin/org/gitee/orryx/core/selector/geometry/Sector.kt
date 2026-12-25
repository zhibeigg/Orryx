package org.gitee.orryx.core.selector.geometry

import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.*
import taboolib.common.platform.function.adaptLocation
import taboolib.module.kether.ScriptContext
import kotlin.math.*

object Sector: ISelectorGeometry {

    override val keys = arrayOf("sec", "sector")

    override val wiki: Selector
        get() = Selector.new("扇形范围", keys, SelectorType.GEOMETRY)
            .addExample("@sector 10 120 2 0")
            .addExample("@sec 10 120 2")
            .addParm(Type.DOUBLE, "半径", "10.0")
            .addParm(Type.DOUBLE, "角度", "120.0")
            .addParm(Type.DOUBLE, "高度", "2")
            .addParm(Type.DOUBLE, "y轴偏移", "0.0")
            .description("前方扇形范围的实体")

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val origin = context.getParameter().origin ?: return emptyList()

        val r = abs(parameter.read<Double>(0, 10.0))
        val angle = parameter.read<Double>(1, 120.0)
        val halfHeight = abs(parameter.read<Double>(2, 2.0)) / 2
        val offsetY = parameter.read<Double>(3, 0.0)
        if (r !in 0.0..512.0 || !angle.isFinite() || halfHeight !in 0.0..512.0 || !offsetY.isFinite()) return emptyList()

        val center = origin.eyeLocation.clone().add(0.0, offsetY, 0.0)
        val source = origin.getSource()
        val yaw = Math.toRadians(origin.location.yaw.toDouble())
        val forwardX = -sin(yaw)
        val forwardZ = cos(yaw)
        val limit = cos(Math.toRadians(angle.coerceIn(0.0, 360.0) / 2))
        val radiusSquared = r * r
        return origin.world.getNearbyEntities(center, r, halfHeight, r).mapNotNull { entity ->
            if (entity == source) return@mapNotNull null
            val p = entity.location
            if (p.y > center.y + halfHeight || p.y + entity.height < center.y - halfHeight) return@mapNotNull null
            val dx = p.x - center.x
            val dz = p.z - center.z
            val squared = dx * dx + dz * dz
            if (squared > radiusSquared + 1e-9) return@mapNotNull null
            if (squared <= 1e-12 || dx * forwardX + dz * forwardZ + 1e-9 >= limit * sqrt(squared)) entity.toTarget() else null
        }
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<taboolib.common.util.Location> {
        val origin = context.getParameter().origin ?: return emptyList()

        val r = abs(parameter.read<Double>(0, 10.0))
        val angle = parameter.read<Double>(1, 120.0)
        val h = abs(parameter.read<Double>(2, 2.0))
        val offsetY = parameter.read<Double>(3, 0.0)
        if (r !in 0.0..512.0 || !angle.isFinite() || h !in 0.0..1024.0 || !offsetY.isFinite()) return emptyList()
        val center = origin.eyeLocation.clone().add(0.0, offsetY, 0.0)
        val yaw = Math.toRadians(origin.location.yaw.toDouble())
        val span = Math.toRadians(angle.coerceIn(0.0, 360.0))
        val segments = ceil(angle.coerceIn(0.0, 360.0) / 5).toInt().coerceAtLeast(1)
        fun point(a: Double, distance: Double, y: Double) =
            adaptLocation(center.clone().add(-sin(a) * distance, y, cos(a) * distance))
        return buildList {
            for (side in listOf(-0.5, 0.5)) {
                for (i in 0..segments) add(point(yaw + span * (i.toDouble() / segments - 0.5), r, side * h))
                for (i in 0..24) {
                    if (span < 2 * PI) {
                        add(point(yaw - span / 2, r * i / 24, side * h))
                        add(point(yaw + span / 2, r * i / 24, side * h))
                    }
                    add(point(yaw + span * side, r, h * (i / 24.0 - 0.5)))
                }
            }
        }
    }
}
