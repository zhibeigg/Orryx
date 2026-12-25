package org.gitee.orryx.command

import org.bukkit.entity.Player
import org.gitee.orryx.core.common.keyregister.KeyRegisterManager
import org.gitee.orryx.core.job.IPlayerJob
import org.gitee.orryx.core.job.JobLoaderManager
import org.gitee.orryx.core.reload.ReloadAPI
import org.gitee.orryx.core.skill.SkillLoaderManager
import org.gitee.orryx.dao.cache.MemoryCache
import org.gitee.orryx.core.editor.EditorTokenManager
import org.gitee.orryx.module.mana.IManaManager
import org.gitee.orryx.utils.*
import taboolib.common.platform.ProxyCommandSender
import taboolib.common.platform.ProxyPlayer
import taboolib.common.platform.command.*
import taboolib.expansion.createHelper
import taboolib.module.lang.sendLang
import taboolib.platform.util.sendLang

internal fun resolveEditorPlayer(sender: ProxyCommandSender): Player? {
    return if (sender is ProxyPlayer) sender.cast() else null
}

@CommandHeader("Orryx", ["or"], "Orryx技能插件主指令", permission = "Orryx.Command.Main", permissionMessage = "你没有权限使用此指令")
object OrryxCommand {

    @CommandBody
    val main = mainCommand {
        createHelper()
    }

    @CommandBody
    val test = OrryxTestCommand

    @CommandBody
    val reload = subCommandExec<ProxyCommandSender> {
        val report = ReloadAPI.reloadWithReport()
        sender.sendMessage(if (report.success) "Orryx 重载成功" else "Orryx ${report.summary()}")
    }

    @CommandBody
    val job = OrryxJobCommand

    @CommandBody
    val mana = OrryxManaCommand

    @CommandBody
    val silence = OrryxSilenceCommand

    @CommandBody
    val point = OrryxPointCommand

    @CommandBody
    val skill = OrryxSkillCommand

    @CommandBody
    val ui = OrryxUICommand

    @CommandBody
    val script = OrryxScriptCommand

    @CommandBody
    val navigation = OrryxPlayerNavigationCommand

    @CommandBody
    val info = subCommand {
        player {
            exec<ProxyCommandSender> {
                val player = ctx.bukkitPlayer() ?: return@exec
                player.orryxProfile { profile ->
                    val jobKey = profile.job
                    if (jobKey != null) {
                        IManaManager.INSTANCE.getMana(player).thenCompose { mana ->
                            IManaManager.INSTANCE.getMaxMana(player).thenCompose { maxMana ->
                                player.job(profile.id, jobKey) { job ->
                                    sender.sendLang(
                                        "info",
                                        player.name,
                                        job.job.name,
                                        job.key,
                                        job.job.skills.size,
                                        job.level,
                                        job.maxLevel,
                                        job.experienceOfLevel,
                                        job.maxExperienceOfLevel,
                                        profile.point,
                                        mana,
                                        maxMana
                                    )
                                }
                            }
                        }
                    } else {
                        sender.sendLang("info-no-job", player.name)
                        null
                    }
                }
            }
            literal("job") {
                dynamic("job") {
                    suggest { JobLoaderManager.getAllJobLoaders().map { it.key } }
                    exec<ProxyCommandSender> {
                        val player = ctx.bukkitPlayer() ?: return@exec
                        player.orryxProfile { profile ->
                            player.job(profile.id, ctx["job"]) { job ->
                                sender.sendLang(
                                    "info-job",
                                    player.name,
                                    job.key,
                                    job.job.name,
                                    job.getAttributes().joinToString(", "),
                                    job.getRegainMana(),
                                    job.getMaxMana(),
                                    job.getUpgradePoint(job.level, job.level + 1),
                                    job.getExperience().key
                                )
                                sendSkills(player, job)
                            }
                        }
                    }
                }
            }
            literal("skills") {
                exec<ProxyCommandSender> {
                    val player = ctx.bukkitPlayer() ?: return@exec
                    player.job { job ->
                        sendSkills(player, job)
                    }
                }
            }
            literal("skill") {
                dynamic("skill") {
                    suggest { SkillLoaderManager.getSkills().map { it.key } }
                    exec<ProxyCommandSender> {
                        val player = ctx.bukkitPlayer() ?: return@exec
                        player.skill(ctx["skill"]) { skill ->
                            sender.sendLang(
                                "info-skill",
                                player.name,
                                skill.key,
                                skill.skill.name,
                                skill.skill.type.uppercase(),
                                skill.skill.isLocked,
                                skill.skill.minLevel,
                                skill.level,
                                skill.skill.maxLevel,
                                skill.parameter().manaValue(),
                                skill.parameter().cooldownValue() / 20
                            )
                        }
                    }
                }
            }
        }
    }

    private fun sendSkills(player: Player, job: IPlayerJob) {
        var count = job.job.skills.size
        for (i in job.job.skills.indices) {
            player.sendLang("skill", player.name, job.job.skills[i])
            count--
            if (count != 0) {
                player.sendMessage(", ")
            }
        }
    }

    @CommandBody(permission = "Orryx.Command.Editor")
    val edit = subCommand {
        exec<ProxyCommandSender> {
            val player = resolveEditorPlayer(sender)
            val actorName = player?.name ?: EditorTokenManager.CONSOLE_ACTOR
            EditorTokenManager.generateEditorUrl(actorName).thenApplyMain { url ->
                if (url == null) {
                    sender.sendLang("editor-not-connected")
                } else if (player == null) {
                    sender.sendLang("editor-open-console", url)
                } else {
                    player.sendLang("editor-open", url)
                }
            }
        }
    }

    @CommandBody
    val printStats = subCommandExec<ProxyCommandSender> {
        MemoryCache.printStats()
    }
}
