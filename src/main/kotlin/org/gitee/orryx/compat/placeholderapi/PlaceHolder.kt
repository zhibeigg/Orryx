package org.gitee.orryx.compat.placeholderapi

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.gitee.orryx.core.kether.compileScript
import org.gitee.orryx.core.common.NanoId
import org.gitee.orryx.core.kether.ScriptManager.runKether
import org.gitee.orryx.core.reload.Reload
import org.gitee.orryx.utils.*
import taboolib.common.LifeCycle
import taboolib.common.platform.Awake
import taboolib.common.platform.function.adaptCommandSender
import taboolib.module.configuration.Configuration
import taboolib.module.kether.Script
import taboolib.module.kether.ScriptContext
import taboolib.module.kether.orNull
import taboolib.platform.compat.PlaceholderExpansion
import java.util.concurrent.CompletableFuture

object PlaceHolder: PlaceholderExpansion {

    @Volatile
    private var scriptsMap: Map<String, Script> = emptyMap()

    @Reload(1)
    @Awake(LifeCycle.ENABLE)
    private fun reload() {
        val loaded = mutableMapOf<String, Script>()
        files("placeholders", "example.yml") {
            val config = Configuration.loadFromFile(it)
            config.getKeys(false).forEach { key ->
                config.getString(key)?.let { action ->
                    loaded[key] = compileScript("placeholder@$key", action)
                }
            }
        }
        scriptsMap = loaded
        consoleMessage("&e┣&7PlaceHolders loaded &e${scriptsMap.size} &a√")
    }

    override val identifier: String
        get() = "orryx"

    override fun onPlaceholderRequest(player: Player?, args: String): String {
        val script = scriptsMap[args] ?: return ""
        return runKether(CompletableFuture.completedFuture(null)) {
            ScriptContext.create(script).also {
                it.sender = adaptCommandSender(player ?: Bukkit.getConsoleSender())
                it.id = NanoId.generate()
            }.runActions()
        }.orNull().toString()
    }
}
