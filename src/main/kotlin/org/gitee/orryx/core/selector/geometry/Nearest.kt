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
import taboolib.module.effect.createSphere
import taboolib.module.kether.ScriptContext
import java.util.PriorityQueue

object Nearest: ISelectorGeometry {

    override val keys = arrayOf("nearest")

    override val wiki: Selector
        get() = Selector.new("最近实体", keys, SelectorType.GEOMETRY)
            .addExample("@nearest 3 32")
            .addParm(Type.INT, "数量", "1")
            .addParm(Type.DOUBLE, "搜索半径", "32.0")
            .description("选取距离原点最近的N个实体")

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> {
        val origin = context.getParameter().origin ?: return emptyList()

        val amount = parameter.read<Int>(0, 1)
        val radius = parameter.read<Double>(1, 32.0)
        if (amount <= 0 || !radius.isFinite() || radius < 0.0) return emptyList()

        val originLoc = origin.location
        val source = origin.getSource()
        val entities = origin.world.getNearbyEntities(originLoc, radius, radius, radius)
        return nearestWithin(entities, amount, radius * radius + 1e-9) { entity ->
            if (entity == source) Double.POSITIVE_INFINITY else entity.location.distanceSquared(originLoc)
        }.map { it.toTarget() }
    }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry): List<Location> {
        val origin = context.getParameter().origin ?: return emptyList()

        val radius = parameter.read<Double>(1, 32.0)
        if (!radius.isFinite() || radius < 0.0) return emptyList()

        return createSphere(adaptLocation(origin.location), radius = radius).calculateLocations()
    }
}

private class Candidate<T>(val value: T, val distance: Double, val order: Int)

/** 只维护最近的 amount 个目标，距离相等时保留原遍历顺序。 */
internal fun <T : Any> nearestWithin(
    values: Collection<T>,
    amount: Int,
    maximumSquared: Double,
    distanceSquared: (T) -> Double,
): List<T> {
    if (amount <= 0 || values.isEmpty()) return emptyList()
    if (amount == 1) {
        var nearest: T? = null
        var best = Double.POSITIVE_INFINITY
        for (value in values) {
            val distance = distanceSquared(value)
            if (distance <= maximumSquared && distance < best) {
                nearest = value
                best = distance
            }
        }
        return listOfNotNull(nearest)
    }
    val order = compareBy<Candidate<T>> { it.distance }.thenBy { it.order }
    val heap = PriorityQueue(minOf(amount, values.size), order.reversed())
    values.forEachIndexed { index, value ->
        val distance = distanceSquared(value)
        if (!distance.isFinite() || distance > maximumSquared) return@forEachIndexed
        if (heap.size == amount) {
            if (distance >= heap.peek().distance) return@forEachIndexed
            heap.poll()
        }
        heap.add(Candidate(value, distance, index))
    }
    return heap.sortedWith(order).map { it.value }
}
