package org.gitee.orryx.core.selector.stream

import org.bukkit.entity.LivingEntity
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.core.container.IContainer
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorStream
import org.gitee.orryx.core.targets.ITargetEntity
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.getParameter
import org.gitee.orryx.utils.read
import taboolib.module.kether.ScriptContext

object Sort: ISelectorStream {

    override val keys = arrayOf("sort")

    override val wiki: Selector
        get() = Selector.new("排序", keys, SelectorType.STREAM)
            .addExample("@sort near")
            .addExample("@sort health")
            .addParm(Type.STRING, "排序模式: near=按距离从近到远, far=从远到近, random=随机打乱, health=按血量从低到高", "near")
            .description("对容器中的目标进行排序")

    override fun processStream(container: IContainer, context: ScriptContext, parameter: StringParser.Entry) {
        val mode = parameter.read<String>(0, "near").lowercase()
        val origin = context.getParameter().origin ?: return

        val originLoc = origin.location

        if (mode == "random") {
            val shuffled = container.targets.shuffled()
            container.targets.clear()
            container.targets.addAll(shuffled)
            return
        }
        if (mode != "near" && mode != "far" && mode != "health") return

        // 每个目标只读取一次 Bukkit 坐标或生命值，排序过程中不再调用实体 API。
        val ranked = container.targets.mapTo(ArrayList(container.targets.size)) { target ->
            val rank = if (mode == "health") {
                ((target as? ITargetEntity<*>)?.getSource() as? LivingEntity)?.health ?: Double.MAX_VALUE
            } else {
                val point = (target as? ITargetLocation<*>)?.location
                if (point != null && point.world == originLoc.world) {
                    point.distanceSquared(originLoc)
                } else if (mode == "far") 0.0 else Double.MAX_VALUE
            }
            RankedTarget(target, rank)
        }
        if (mode == "far") ranked.sortByDescending { it.rank } else ranked.sortBy { it.rank }
        container.targets.clear()
        ranked.forEach { container.add(it.target) }
    }

    private class RankedTarget(val target: ITarget<*>, val rank: Double)
}
