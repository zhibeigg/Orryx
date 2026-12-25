package org.gitee.orryx.core.selector

import org.bukkit.Bukkit
import org.gitee.orryx.module.wiki.ScriptMetadata
import org.gitee.orryx.core.station.Plugin
import org.gitee.orryx.utils.debug
import taboolib.common.LifeCycle
import taboolib.common.inject.ClassVisitor
import taboolib.common.platform.Awake
import taboolib.library.reflex.ReflexClass
import java.util.concurrent.ConcurrentHashMap

/** 别名冲突时保留先注册的实现，和原有按注册顺序查找一致。 */
internal class SelectorIndex {
    private val byAlias = ConcurrentHashMap<String, ISelector>()

    fun register(selector: ISelector) {
        selector.keys.forEach { byAlias.putIfAbsent(it.uppercase(), selector) }
    }

    fun lookup(normalizedKey: String): ISelector? = byAlias[normalizedKey]
}

@Awake
object SelectorInit: ClassVisitor(3) {

    private val selectors = SelectorIndex()

    override fun getLifeCycle(): LifeCycle {
        return LifeCycle.LOAD
    }

    override fun visitStart(clazz: ReflexClass) {
        if (ISelector::class.java.isAssignableFrom(clazz.toClass())) {
            clazz.getInstance().let { instance ->
                if (instance is ISelector) {
                    if (instance is WikiSelector) {
                        ScriptMetadata.selectors += instance.wiki
                    }
                    clazz.getAnnotationIfPresent(Plugin::class.java)?.let { annotation ->
                        val pluginLoaded = Bukkit.getPluginManager().getPlugin(annotation.property<String>("plugin")!!) != null
                        debug { "&e┣&7Selector loaded &e${instance.keys.map { it }} ${if (pluginLoaded) "&a√" else "&4×"}" }
                        if (!pluginLoaded) return
                    } ?: run {
                        debug { "&e┣&7Selector loaded &e${instance.keys.map { it }} &a√" }
                    }
                    selectors.register(instance)
                }
            }
        }
    }

    fun getSelector(key: String): ISelector? = selectors.lookup(key.uppercase())

    internal fun getNormalized(key: String): ISelector? = selectors.lookup(key)
}
