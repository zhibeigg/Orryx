package org.gitee.orryx.core.selector.stream

import org.bukkit.Location
import org.gitee.orryx.core.container.IContainer
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorStream
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type as Param
import org.gitee.orryx.utils.getParameter
import org.gitee.orryx.utils.read
import taboolib.module.kether.ScriptContext

internal object Chain : ISelectorStream {
    override val keys = arrayOf("chain", "bounce")
    override val wiki get() = Selector.new("连锁目标", keys, SelectorType.STREAM)
        .description("在已有目标中从原点逐跳选择最近目标，不重复命中，反选移除整条路径")
        .addParm(Param.INT, "最多命中数", "4")
        .addParm(Param.DOUBLE, "每跳最大距离", "6")
        .addExample("@range 24 !@self @chain 4 6")

    override fun processStream(container: IContainer, context: ScriptContext, parameter: StringParser.Entry) {
        val origin = context.getParameter().origin?.location ?: return
        val path = select(container.targets, origin, parameter.read(0, 4), parameter.read(1, 6.0))
        if (parameter.reverse) {
            container.targets.removeAll(path.toSet())
        } else {
            container.targets.clear()
            container.targets.addAll(path)
        }
    }

    internal fun select(targets: Collection<ITarget<*>>, origin: Location, count: Int, radius: Double): List<ITarget<*>> {
        if (count <= 0 || !radius.isFinite() || radius < 0) return emptyList()
        val candidates = targets.mapNotNull { target ->
            val point = (target as? ITargetLocation<*>)?.location ?: return@mapNotNull null
            if (point.world == origin.world) target to point else null
        }.toMutableList()
        val path = mutableListOf<ITarget<*>>()
        var last = origin
        while (path.size < count.coerceAtMost(128) && candidates.isNotEmpty()) {
            var nearest = -1
            var best = Double.POSITIVE_INFINITY
            for (index in candidates.indices) {
                val point = candidates[index].second
                val x = point.x - last.x
                val y = point.y - last.y
                val z = point.z - last.z
                val distance = x * x + y * y + z * z
                if (distance <= radius * radius && distance < best) {
                    nearest = index
                    best = distance
                }
            }
            if (nearest < 0) break
            val (target, point) = candidates.removeAt(nearest)
            path += target
            last = point
        }
        return path
    }
}
