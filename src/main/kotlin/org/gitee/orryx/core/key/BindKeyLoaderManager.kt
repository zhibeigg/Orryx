package org.gitee.orryx.core.key

import org.gitee.orryx.core.reload.DefinitionLoader
import org.gitee.orryx.core.reload.RuntimeLoader
import org.gitee.orryx.utils.ArcartXPlugin
import org.gitee.orryx.utils.DEFAULT
import org.gitee.orryx.utils.consoleMessage
import priv.seventeen.artist.arcartx.api.ArcartXAPI
import taboolib.module.configuration.Configuration
import taboolib.common.platform.function.warning
import taboolib.module.configuration.Config
import taboolib.module.configuration.ConfigFile

object BindKeyLoaderManager {

    @Config("keys.yml")
    lateinit var keys: ConfigFile
        private set

    private val bindKeyLoaderMap get() = RuntimeLoader.current.keys
    private val groupMap get() = RuntimeLoader.current.groups

    internal fun prepare(config: Configuration, loader: DefinitionLoader): Map<String, IBindKey> {
        val result = linkedMapOf<String, IBindKey>()
        config.getConfigurationSection("Keys")?.getKeys(false)?.forEach { name ->
            val key = name.uppercase()
            loader.read("keys.yml Keys.$name") {
                require(key !in result) { "按键 $name 重复" }
                val section = config.getConfigurationSection("Keys.$name") ?: error("无效按键")
                BindKeyLoader(key, section)
            }?.let { result[key] = it }
        }
        return java.util.Collections.unmodifiableMap(result)
    }

    internal fun groups(config: Configuration): Map<String, IGroup> =
        java.util.Collections.unmodifiableMap((config.getStringList("Group") + DEFAULT).associateWith(::GroupLoader))

    fun registerArcartXKeyBinds() {
        if (ArcartXPlugin.isEnabled) {
            try {
                val clientKeyBindIds = mutableSetOf<String>()
                bindKeyLoaderMap.values.forEach { bindKey ->
                    if (bindKey.isClientKeyBind) {
                        clientKeyBindIds.add(bindKey.key)
                        ArcartXAPI.getKeyBindRegistry().registerClientKeyBind(bindKey.key, bindKey.category!!, bindKey.defaultKey!!)
                    }
                }
                if (clientKeyBindIds.isNotEmpty()) {
                    consoleMessage("&e┣&7ArcartX Client KeyBinds registered &e${clientKeyBindIds.size} &a√")
                }
                bindKeyLoaderMap.keys.filter { it !in clientKeyBindIds }.forEach {
                    ArcartXAPI.getKeyBindRegistry().registerSimpleKeyBind(it, mutableListOf(it))
                }
            } catch (ex: Throwable) {
                warning("ArcartX按键注册失败: ${ex.message}")
            }
        }
    }

    internal fun getGroup(key: String): IGroup? = groupMap[key]

    internal fun getBindKey(key: String): IBindKey? = bindKeyLoaderMap[key]

    internal fun getGroups(): Map<String, IGroup> = groupMap

    internal fun getBindKeys(): Map<String, IBindKey> = bindKeyLoaderMap
}
