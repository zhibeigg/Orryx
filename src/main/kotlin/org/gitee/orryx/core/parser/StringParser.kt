package org.gitee.orryx.core.parser

import com.github.benmanes.caffeine.cache.Caffeine
import org.bukkit.Color
import org.bukkit.Particle
import org.gitee.orryx.core.container.Container
import org.gitee.orryx.core.container.IContainer
import org.gitee.orryx.core.selector.ISelectorGeometry
import org.gitee.orryx.core.selector.ISelectorStream
import org.gitee.orryx.core.selector.SelectorInit
import org.gitee.orryx.utils.bukkitPlayer
import org.gitee.orryx.utils.ensureSync
import taboolib.common.platform.function.adaptPlayer
import taboolib.common.platform.function.info
import taboolib.common.util.Vector
import taboolib.library.xseries.particles.XParticle
import taboolib.module.kether.ScriptContext
import taboolib.module.nms.MinecraftVersion
import java.util.Collections
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class StringParser(val value: String) {

    class Entry(val reverse: Boolean, val head: String, val body: MutableList<String>) {
        internal val normalizedHead = head.uppercase()
    }

    // 兼容公开的可变列表。只有显式访问 entries 的调用方才需要一份独立副本。
    private var edited: MutableList<Entry>? = null
    private val parsed = SelectorExpressions.parse(value)
    val entries: MutableList<Entry>
        get() = edited ?: parsed.mapTo(ArrayList(parsed.size)) {
            Entry(it.reverse, it.head, it.body.toMutableList())
        }.also { edited = it }

    fun syncContainer(context: ScriptContext): IContainer = stream(Container(), context)

    fun container(context: ScriptContext): CompletableFuture<IContainer> = ensureSync { syncContainer(context) }

    fun stream(container: IContainer, context: ScriptContext): IContainer {
        for (entry in edited ?: parsed) {
            when (val selector = SelectorInit.getNormalized(entry.normalizedHead)) {
                is ISelectorStream -> selector.processStream(container, context, entry)
                is ISelectorGeometry -> container.targets.addAll(selector.getTargets(context, entry))
                null -> info("选择器${entry.head}未注册")
            }
        }
        return container
    }

    fun showAFrame(context: ScriptContext): IContainer {
        val viewer = adaptPlayer(context.bukkitPlayer())
        val offset = Vector()
        val particle = XParticle.DUST.name
        val data = if (MinecraftVersion.isHigher(MinecraftVersion.V1_12)) {
            Particle.DustOptions(Color.RED, 1.0f)
        } else {
            null
        }
        for (entry in edited ?: parsed) {
            when (val selector = SelectorInit.getNormalized(entry.normalizedHead)) {
                is ISelectorGeometry -> {
                    selector.aFrameShowLocations(context, entry).forEach {
                        viewer.sendParticle(particle, it, offset, 1, 0.0, data)
                    }
                }
                null -> {
                    info("选择器${entry.head}未注册")
                }
            }
        }
        return Container()
    }
}

/** 仅缓存不可变的词法结果。实体、脚本上下文和选择器实例始终在执行时取得。 */
internal object SelectorExpressions {
    private const val MAX_LENGTH = 2048
    private val cache = Caffeine.newBuilder()
        .maximumSize(1024)
        .expireAfterAccess(10, TimeUnit.MINUTES)
        .build<String, List<StringParser.Entry>>()

    fun parse(expression: String): List<StringParser.Entry> {
        if (expression.length > MAX_LENGTH) return tokenize(expression)
        return checkNotNull(cache.get(expression) { tokenize(it) })
    }

    private fun tokenize(text: String): List<StringParser.Entry> {
        val entries = ArrayList<StringParser.Entry>()
        var args: MutableList<String>? = null
        var index = 0
        while (index < text.length) {
            if (text[index].isWhitespace()) {
                index++
                continue
            }
            val start = index
            while (index < text.length && !text[index].isWhitespace()) index++
            val reverse = text.startsWith("!@", start) || text.startsWith("@!", start)
            if (reverse || text[start] == '@') {
                val head = text.substring(start + if (reverse) 2 else 1, index)
                args = ArrayList()
                entries.add(StringParser.Entry(reverse, head, Collections.unmodifiableList(args)))
            } else {
                args?.add(text.substring(start, index))
            }
        }
        return Collections.unmodifiableList(entries)
    }
}
