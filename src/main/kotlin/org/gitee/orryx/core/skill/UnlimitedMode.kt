package org.gitee.orryx.core.skill

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** 测试模式由指令切换，施法和脚本只查询状态。 */
internal object UnlimitedMode {

    private val players = ConcurrentHashMap.newKeySet<UUID>()

    fun isEnabled(player: UUID): Boolean = player in players

    fun toggle(player: UUID): Boolean {
        if (players.add(player)) return true
        players.remove(player)
        return false
    }
}
