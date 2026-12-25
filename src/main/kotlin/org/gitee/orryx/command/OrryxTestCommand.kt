package org.gitee.orryx.command

import org.bukkit.entity.Player
import taboolib.common.platform.command.CommandBody
import taboolib.common.platform.command.subCommand
import taboolib.platform.util.sendLang
import org.gitee.orryx.core.skill.UnlimitedMode

object OrryxTestCommand {

    fun isUnlimited(player: Player): Boolean = UnlimitedMode.isEnabled(player.uniqueId)

    @CommandBody
    val unlimit = subCommand {
        exec<Player> {
            val enabled = UnlimitedMode.toggle(sender.uniqueId)
            sender.sendLang(if (enabled) "in-unlimit-mode" else "out-unlimit-mode")
        }
    }
}
