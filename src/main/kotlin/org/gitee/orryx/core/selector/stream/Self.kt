package org.gitee.orryx.core.selector.stream

import org.gitee.orryx.core.container.IContainer
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.ISelectorStream
import org.gitee.orryx.core.targets.ITargetEntity
import org.gitee.orryx.module.wiki.Selector
import org.gitee.orryx.module.wiki.SelectorType
import org.gitee.orryx.utils.bukkitPlayer
import org.gitee.orryx.utils.toTarget
import taboolib.module.kether.ScriptContext

object Self: ISelectorStream {

    override val keys = arrayOf("self")

    override val wiki: Selector
        get() = Selector.new("sender玩家", keys, SelectorType.STREAM)
            .addExample("@self")
            .addExample("!@self")
            .description("Sender转化为玩家")

    override fun processStream(
        container: IContainer,
        context: ScriptContext,
        parameter: StringParser.Entry
    ) {
        if (parameter.reverse) {
            val senderId by lazy(LazyThreadSafetyMode.NONE) { context.bukkitPlayer().uniqueId }
            container.removeIf { it is ITargetEntity<*> && it.entity.uniqueId == senderId }
        } else {
            container.add(context.bukkitPlayer().toTarget())
        }
    }
}
