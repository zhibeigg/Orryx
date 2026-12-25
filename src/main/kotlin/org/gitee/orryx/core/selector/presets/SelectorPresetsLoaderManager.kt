package org.gitee.orryx.core.selector.presets

import org.gitee.orryx.core.reload.DefinitionLoader
import org.gitee.orryx.core.reload.RuntimeLoader
import taboolib.module.configuration.Config
import taboolib.module.configuration.ConfigFile
import taboolib.module.configuration.Configuration

object SelectorPresetsLoaderManager {

    @Config("selectors.yml")
    lateinit var selectors: ConfigFile
        private set

    internal fun getSelectorPreset(key: String): PresetsLoader? = RuntimeLoader.current.selectors[key]

    internal fun prepare(config: Configuration, loader: DefinitionLoader): Map<String, PresetsLoader> {
        val result = linkedMapOf<String, PresetsLoader>()
        config.getKeys(false).forEach { key ->
            loader.read("selectors.yml $key") {
                val section = config.getConfigurationSection(key) ?: error("预设配置无效")
                PresetsLoader(arrayOf(key), section)
            }?.let { result[key] = it }
        }
        return result
    }
}
