package org.gitee.orryx.core.skill

import org.bukkit.entity.Player
import org.gitee.orryx.api.ProfileAPI
import org.gitee.orryx.api.TimedStatusApplication
import org.gitee.orryx.api.events.player.state.OrryxPlayerStateSkillEvents
import org.gitee.orryx.core.kether.parameter.SkillParameter
import org.gitee.orryx.module.state.StateManager
import org.gitee.orryx.module.state.StateManager.statusData
import org.gitee.orryx.module.state.states.SkillState

internal data class SkillSilenceApplication(
    val timeout: Long,
    val plannedState: SkillState.Running?,
    val timedStatus: TimedStatusApplication?,
)

internal fun ICastSkill.silence(skillParameter: SkillParameter, player: Player, timeout: Long): Long {
    val application = applySilence(skillParameter, player, timeout)
    try {
        commitSilenceState(player, skillParameter, application)
    } catch (throwable: Throwable) {
        application.timedStatus?.let { receipt ->
            ProfileAPI.restoreSilenceTransaction(player, receipt)
        }
        throw throwable
    }
    return application.timeout
}

internal fun ICastSkill.applySilence(
    skillParameter: SkillParameter,
    player: Player,
    timeout: Long,
): SkillSilenceApplication {
    val data = player.statusData()
    if (timeout >= 0) {
        val configured = StateManager.getGlobalState(key) as? SkillState
            ?: error("技能 $key 缺少对应的 SkillState")
        val state = SkillState.Running(data, configured, timeout / 50)
        val event = OrryxPlayerStateSkillEvents.Pre(player, skillParameter, timeout, state)
        if (event.call()) {
            event.state.duration = event.silence.coerceAtLeast(0L) / 50L
            val timedStatus = ProfileAPI.applySilenceTransaction(player, event.silence)
            return SkillSilenceApplication(event.silence, event.state, timedStatus)
        }
        return SkillSilenceApplication(event.silence, null, null)
    }
    return SkillSilenceApplication(0L, null, ProfileAPI.cancelSilenceTransaction(player))
}

internal fun commitSilenceState(
    player: Player,
    skillParameter: SkillParameter,
    application: SkillSilenceApplication,
) {
    val state = application.plannedState ?: return
    player.statusData().commitPreparedState(state)
    runCatching {
        OrryxPlayerStateSkillEvents.Post(player, skillParameter, application.timeout, state).call()
    }.onFailure(Throwable::printStackTrace)
}
