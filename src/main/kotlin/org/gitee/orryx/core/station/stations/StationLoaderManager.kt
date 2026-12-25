package org.gitee.orryx.core.station.stations

import kotlinx.coroutines.launch
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.gitee.orryx.core.kether.compileScript
import org.gitee.orryx.api.OrryxAPI.Companion.pluginScope
import org.gitee.orryx.core.common.timer.StationTimer
import org.gitee.orryx.core.kether.PlayerRunningSpace
import org.gitee.orryx.core.kether.ScriptManager
import org.gitee.orryx.core.kether.parameter.StationParameter
import org.gitee.orryx.core.reload.RuntimeCatalog
import org.gitee.orryx.core.reload.DefinitionLoader
import org.gitee.orryx.core.reload.RuntimeLoader
import org.gitee.orryx.core.station.TriggerManager
import taboolib.common.platform.ProxyCommandSender
import taboolib.common.platform.event.EventPriority
import taboolib.common.platform.event.ProxyListener
import taboolib.common.platform.function.registerBukkitListener
import taboolib.common.platform.function.warning
import taboolib.module.kether.Script
import taboolib.module.kether.ScriptContext

object StationLoaderManager {

    internal fun getStationLoader(stationLoader: String): IStation? = RuntimeLoader.current.stations[stationLoader]

    internal fun getStationLoaders(): Map<String, IStation> = RuntimeLoader.current.stations

    internal fun loadScript(station: StationLoader): Script = compileScript(station.key, station.actions)

    internal fun register(catalog: RuntimeCatalog, listeners: MutableList<ProxyListener>, loader: DefinitionLoader) {
        val groups = catalog.stations.values.groupBy { it.event to it.priority }
        groups.forEach { (key, stations) ->
            val (event, priority) = key
            val trigger = TriggerManager.stationTriggersMap[event]
            if (trigger == null) {
                // 允许未安装对应软依赖的服务器共用一套中转站配置。
                warning("未注册触发器 $event，跳过中转站 ${stations.joinToString { it.key }}")
                return@forEach
            }
            loader.read("中转站 $event ($priority)") {
                trigger.register(catalog, priority, stations.sortedByDescending { it.weight })
            }?.let { listeners += it }
        }
    }

    private fun <E> IStationTrigger<E>.register(
        catalog: RuntimeCatalog,
        priority: EventPriority,
        stations: List<IStation>,
    ): ProxyListener {
        stations.forEach { station ->
            station.map = specialKeys.associateWith { (station as? StationLoader)?.options?.get(it) }
            onRegister(station, station.map)
        }
        return registerBukkitListener(clazz, priority, false) { event ->
            if (RuntimeLoader.current !== catalog) return@registerBukkitListener
            stations.forEach { station ->
                if (station.ignoreCancelled && event is Cancellable && event.isCancelled) return@forEach
                if (onCheck(station, event, station.map)) {
                    val sender = onJoin(event, station.map)
                    if (StationTimer.hasNext(sender, station.key)) {
                        val parameter = StationParameter(station.key, sender, event)
                        StationTimer.reset(sender, parameter)
                        startStation(sender, station, station.map, event, parameter)
                    }
                }
            }
        }
    }

    private fun <E> IStationTrigger<E>.startStation(sender: ProxyCommandSender, station: IStation, map: Map<String, Any?>, event: E, parameter: StationParameter<E>) {
        val player = (sender.origin as? Player)
        fun run() {
            if (getStationLoader(station.key) !== station) return
            val playerRunningSpace =
                if (player != null) {
                    ScriptManager.runningStationScriptsMap.getOrPut(player.uniqueId) { PlayerRunningSpace(player) }
                } else {
                    null
                }

            var context: ScriptContext? = null
            ScriptManager.runScript(sender, parameter, station.script ?: error("请修复中转站${station.key}的脚本配置")) {
                context = this
                onStart(this, event, map)
                playerRunningSpace?.invoke(this, station.key)
            }.whenComplete { _, scriptFailure ->
                var failure = scriptFailure
                try {
                    context?.let { onEnd(it, event, map) }
                } catch (throwable: Throwable) {
                    if (failure == null) failure = throwable else if (failure !== throwable) failure?.addSuppressed(throwable)
                } finally {
                    try {
                        context?.let { playerRunningSpace?.release(it, station.key) }
                    } catch (throwable: Throwable) {
                        if (failure == null) failure = throwable else if (failure !== throwable) failure?.addSuppressed(throwable)
                    }
                }
                failure?.printStackTrace()
            }
        }

        if (station.async) {
            pluginScope.launch { run() }
        } else {
            run()
        }
    }
}
