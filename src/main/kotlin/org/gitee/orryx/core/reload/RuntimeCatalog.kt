package org.gitee.orryx.core.reload

import org.gitee.orryx.api.Orryx
import org.gitee.orryx.api.events.OrryxSkillReloadEvent
import org.gitee.orryx.core.job.IJob
import org.gitee.orryx.core.job.JobLoader
import org.gitee.orryx.core.key.BindKeyLoaderManager
import org.gitee.orryx.core.key.IBindKey
import org.gitee.orryx.core.key.IGroup
import org.gitee.orryx.core.selector.presets.PresetsLoader
import org.gitee.orryx.core.selector.presets.SelectorPresetsLoaderManager
import org.gitee.orryx.core.skill.ISkill
import org.gitee.orryx.core.skill.SkillLoaderManager
import org.gitee.orryx.core.station.TriggerManager
import org.gitee.orryx.core.station.stations.IStation
import org.gitee.orryx.core.station.stations.StationLoader
import org.gitee.orryx.core.station.stations.StationLoaderManager
import org.gitee.orryx.dao.cache.MemoryCache
import org.gitee.orryx.module.experience.ExperienceLoader
import org.gitee.orryx.module.experience.IExperience
import org.gitee.orryx.module.state.IActionState
import org.gitee.orryx.module.state.StateManager
import org.gitee.orryx.module.state.Status
import org.gitee.orryx.utils.consoleMessage
import org.gitee.orryx.utils.files
import taboolib.common.LifeCycle
import taboolib.common.platform.Awake
import taboolib.common.platform.event.ProxyListener
import taboolib.common.platform.function.unregisterListener
import taboolib.common.platform.function.warning
import taboolib.module.configuration.Configuration
import java.util.Collections

/** 每次加载创建一份新索引。异步读者始终能看到完整版本。 */
internal class RuntimeCatalog(
    val skills: Map<String, ISkill> = emptyMap(),
    val jobs: Map<String, IJob> = emptyMap(),
    val experiences: Map<String, IExperience> = emptyMap(),
    val keys: Map<String, IBindKey> = emptyMap(),
    val groups: Map<String, IGroup> = emptyMap(),
    val selectors: Map<String, PresetsLoader> = emptyMap(),
    val stations: Map<String, IStation> = emptyMap(),
    val globalStates: Map<String, IActionState> = emptyMap(),
    val controllers: Map<String, Configuration> = emptyMap(),
    val statuses: List<Status> = emptyList(),
) {
    fun validate(loader: DefinitionLoader = DefinitionLoader()) {
        for (job in jobs.values) {
            loader.read("职业 ${job.key}") {
                require(job.experience in experiences) { "找不到经验配置 ${job.experience}" }
                val missing = job.skills.filterNot(skills::containsKey)
                require(missing.isEmpty()) { "找不到技能 ${missing.joinToString()}" }
            }
        }
    }
}

/** 启动时记录有问题的条目并继续，在线重载时拒绝整次变更。 */
internal class DefinitionLoader(private val onInvalid: ((String) -> Unit)? = null) {
    fun <T : Any> read(source: String, load: () -> T): T? {
        return try {
            load()
        } catch (failure: Exception) {
            val message = "$source 加载失败，${failure.message ?: failure.javaClass.simpleName}"
            if (onInvalid == null) throw IllegalArgumentException(message, failure)
            onInvalid.invoke(message)
            null
        }
    }

    fun <T : Any> directory(
        directory: String,
        defaultFile: String,
        load: (String, Configuration) -> T,
    ): Map<String, T> {
        val definitions = linkedMapOf<String, T>()
        files(directory, defaultFile) { file ->
            val key = file.nameWithoutExtension
            read(file.path) {
                require(key !in definitions) { "$directory 中存在重复文件名 $key" }
                load(key, Configuration.loadFromFile(file))
            }?.let { definitions[key] = it }
        }
        return Collections.unmodifiableMap(definitions)
    }
}

internal object RuntimeLoader {
    private val versions = PublishedVersion<RuntimeCatalog, ProxyListener>(RuntimeCatalog(), ::unregisterListener)
    val current: RuntimeCatalog get() = versions.current

    @Awake(LifeCycle.ENABLE)
    private fun enable() {
        TriggerManager.pluginRegister()
        load(startup = true, loadSkills = OrryxSkillReloadEvent().call())
        StateManager.refreshPlayers()
    }

    fun reload() = load(startup = false, loadSkills = true)

    /** 只在主线程执行。准备阶段不修改正在使用的索引，也不停止旧脚本。 */
    private fun load(startup: Boolean, loadSkills: Boolean) {
        val loader = if (startup) DefinitionLoader { warning(it) } else DefinitionLoader()
        val configs = ConfigUpdates()
        fun config(target: Configuration) = if (startup) target else configs.read(target)
        val main = config(Orryx.config)
        val keys = BindKeyLoaderManager.prepare(config(BindKeyLoaderManager.keys), loader)
        val skills = if (loadSkills) SkillLoaderManager.prepare(loader) else emptyMap()
        val catalog = RuntimeCatalog(
            skills = skills,
            experiences = loader.directory("experiences", "default.yml", ::ExperienceLoader),
            jobs = loader.directory("jobs", "example.yml", ::JobLoader),
            keys = keys,
            groups = BindKeyLoaderManager.groups(main),
            selectors = SelectorPresetsLoaderManager.prepare(config(SelectorPresetsLoaderManager.selectors), loader),
            globalStates = StateManager.prepareGlobal(config(StateManager.state), skills, loader),
            controllers = loader.directory("controllers", "example.yml") { _, config -> config },
            statuses = loader.directory("status", "example.yml", ::Status).values
                .sortedWith(compareByDescending<Status> { it.options.priority }.thenBy { it.key }),
            stations = loader.directory("stations", "example.yml", ::StationLoader),
        )
        catalog.validate(loader)
        versions.replace(catalog) { listeners ->
            StationLoaderManager.register(catalog, listeners, loader)
            configs.apply()
        }
        MemoryCache.invalidatePlayerSkills()
        BindKeyLoaderManager.registerArcartXKeyBinds()
        consoleMessage("&e┣&7技能 ${catalog.skills.size}，职业 ${catalog.jobs.size}，经验 ${catalog.experiences.size}，" +
            "按键 ${catalog.keys.size}，选择器预设 ${catalog.selectors.size}，中转站 ${catalog.stations.size}，" +
            "全局状态 ${catalog.globalStates.size}，控制器 ${catalog.controllers.size}，状态 ${catalog.statuses.size} &a√")
    }
}
