package org.gitee.orryx.core.kether.actions

import org.gitee.orryx.core.kether.ScriptManager.addOrryxCloseable
import org.gitee.orryx.core.reload.Reload
import org.gitee.orryx.module.ai.OpenAI
import org.gitee.orryx.module.wiki.Action
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.ORRYX_NAMESPACE
import org.gitee.orryx.utils.bukkitPlayer
import org.gitee.orryx.utils.combinationParser
import org.gitee.orryx.utils.consoleMessage
import taboolib.common.LifeCycle
import taboolib.common.platform.Awake
import taboolib.module.chat.colored
import taboolib.module.configuration.Config
import taboolib.module.configuration.ConfigFile
import taboolib.module.kether.KetherParser

object AiActions {

    @Config("npc.yml")
    lateinit var config: ConfigFile
        private set

    class Npc(val key: String, val name: String, val system: String, val model: String, val maxTokens: Int, val temperature: Double)

    @Volatile
    private var npcMap: Map<String, Npc> = emptyMap()

    @Awake(LifeCycle.ENABLE)
    @Reload(1)
    private fun reload() {
        val loaded = mutableMapOf<String, Npc>()
        config.reload()
        config.getKeys(false).forEach { key ->
            val name = config.getString("$key.name")?.colored()
            val system = config.getString("$key.system")
            val model = config.getString("$key.model")
            if (name == null || system == null || model == null) {
                consoleMessage("&c[AI] 跳过配置不完整的 NPC: $key")
                return@forEach
            }
            val maxTokens = config.getInt("$key.maxTokens", 64).coerceAtLeast(1)
            val configuredTemperature = config.getDouble("$key.temperature", 1.0)
            val temperature = configuredTemperature.takeIf(Double::isFinite)?.coerceIn(0.0, 2.0) ?: 1.0
            loaded[key] = Npc(key, name, system, model, maxTokens, temperature)
        }
        npcMap = loaded
        consoleMessage("&e┣&7Npc loaded &e${npcMap.size} &a√")
    }

    @KetherParser(["aiChat"], namespace = ORRYX_NAMESPACE, shared = true)
    private fun aiChat() = combinationParser(
        Action.new("AI智能", "模拟Npc对话", "aiChat", true)
            .description("模拟Npc对话，不同Npc人设请在npc.yml中配置，等待直到AI返回内容")
            .addEntry("模拟的npc", Type.STRING)
            .addEntry("对话信息", Type.STRING)
            .result("回复信息", Type.STRING)
    ) {
        it.group(
            text(),
            text()
        ).apply(it) { key, message ->
            future {
                val npc = npcMap[key] ?: error("not found npc $key")
                val player = bukkitPlayer()
                val request = OpenAI.npcChat(
                    playerId = player.uniqueId,
                    playerName = player.name,
                    npcKey = npc.key,
                    npcName = npc.name,
                    npcDescription = npc.system,
                    message = message,
                    model = npc.model,
                    maxTokens = npc.maxTokens,
                    temperature = npc.temperature,
                )
                addOrryxCloseable(request) { request.cancel(true) }
                request
            }
        }
    }

}
