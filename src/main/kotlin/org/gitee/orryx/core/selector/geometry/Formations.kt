package org.gitee.orryx.core.selector.geometry

import org.bukkit.Location
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.targets.ITarget
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.getParameter
import org.gitee.orryx.utils.toTarget
import taboolib.common.platform.function.adaptLocation
import taboolib.module.kether.ScriptContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 水平坐标系。所有生成点保留原点的世界、偏航和俯仰。 */
internal class FormationFrame(private val base: Location) {
    private val yaw = Math.toRadians(base.yaw.toDouble())
    private val x = -sin(yaw)
    private val z = cos(yaw)

    fun point(forward: Double, right: Double, up: Double = 0.0): Location =
        base.clone().add(x * forward - z * right, up, z * forward + x * right)
}

internal abstract class Formation(
    key: String, private val label: String, private val example: String, private vararg val params: String,
) : ISelectorGeometry {
    final override val keys = arrayOf(key)
    override val wiki get() = Selector.new(label, keys, SelectorType.GEOMETRY)
        .apply { params.forEach { addParm(if (it.endsWith("数")) Type.INT else Type.DOUBLE, it) } }
        .addExample("@${keys.first()} $example").description("以原点生成$label，单次最多 512 个坐标")

    abstract fun points(frame: FormationFrame, args: List<Double>): List<Location>

    internal fun generate(base: Location, input: List<String>): List<Location> {
        val numbers = params.indices.map { i ->
            val value = input.getOrNull(i)?.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return emptyList()
            if (params[i].endsWith("数") && (value !in 1.0..512.0 || value % 1.0 != 0.0)) return emptyList()
            value
        }
        return points(FormationFrame(base), numbers)
    }

    private fun resolve(context: ScriptContext, entry: StringParser.Entry): List<Location> {
        val base = context.getParameter().origin?.location ?: return emptyList()
        return generate(base, entry.body)
    }

    override fun getTargets(context: ScriptContext, parameter: StringParser.Entry): List<ITarget<*>> =
        resolve(context, parameter).map { it.toTarget() }

    override fun aFrameShowLocations(context: ScriptContext, parameter: StringParser.Entry) =
        resolve(context, parameter).map { adaptLocation(it) }
}

internal object Grid : Formation("grid", "矩形阵列", "3 4 1.5", "列数", "行数", "间距") {
    override fun points(frame: FormationFrame, args: List<Double>): List<Location> {
        val cols = args[0].toInt()
        val rows = args[1].toInt()
        if (cols * rows > 512) return emptyList()
        return List(cols * rows) {
            frame.point((it / cols - (rows - 1) * 0.5) * args[2], (it % cols - (cols - 1) * 0.5) * args[2])
        }
    }
}

internal object PathPoints : Formation("path", "前方等距落点", "8 1.5", "点数", "间距") {
    override fun points(frame: FormationFrame, args: List<Double>) =
        List(args[0].toInt()) { frame.point((it + 1) * args[1], 0.0) }
}

internal object FanPoints : Formation("fanpoints", "扇形弧线落点", "5 8 90", "点数", "半径", "角度") {
    override fun points(frame: FormationFrame, args: List<Double>): List<Location> {
        val count = args[0].toInt()
        val arc = Math.toRadians(args[2].coerceIn(0.0, 360.0))
        return List(count) {
            val t = if (count == 1) 0.0 else arc * (it.toDouble() / (if (args[2] >= 360) count else count - 1) - 0.5)
            frame.point(cos(t) * args[1], sin(t) * args[1])
        }
    }
}

internal object SpiralPoints : Formation("spiral", "螺旋落点", "24 3 2 5", "点数", "半径", "旋转圈", "高度") {
    override fun points(frame: FormationFrame, args: List<Double>): List<Location> {
        val count = args[0].toInt()
        return List(count) {
            val fraction = it.toDouble() / (count - 1).coerceAtLeast(1)
            val t = fraction * 2 * PI * args[2]
            frame.point(cos(t) * args[1], sin(t) * args[1], fraction * args[3])
        }
    }
}

internal object SpherePoints : Formation("spherepoints", "球面均匀落点", "32 4", "点数", "半径") {
    override fun points(frame: FormationFrame, args: List<Double>): List<Location> {
        val count = args[0].toInt()
        return List(count) {
            val y = 1 - (2.0 * it + 1) / count
            val radius = sqrt(1 - y * y) * args[1]
            val angle = it * PI * (3 - sqrt(5.0))
            frame.point(cos(angle) * radius, sin(angle) * radius, y * args[1])
        }
    }
}
