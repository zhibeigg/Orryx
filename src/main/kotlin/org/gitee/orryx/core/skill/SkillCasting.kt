package org.gitee.orryx.core.skill

import org.bukkit.entity.Player
import org.gitee.orryx.core.kether.KetherScript
import org.gitee.orryx.core.kether.parameter.SkillParameter
import org.gitee.orryx.core.kether.parameter.SkillTrigger
import org.gitee.orryx.core.skill.caster.SkillCasterRegistry
import org.gitee.orryx.utils.composeOnMainThread
import org.gitee.orryx.utils.debug
import org.gitee.orryx.utils.parameter
import org.gitee.orryx.utils.silence
import org.gitee.orryx.utils.thenApplyMain
import org.gitee.orryx.utils.thenComposeMain
import java.util.concurrent.CompletableFuture

internal fun IPlayerSkill.tryCastChecked(trigger: SkillTrigger): CompletableFuture<CastResult> {
    val parameter = parameter().apply { this.trigger = trigger }
    val caster = parameter.player
    val definition = parameter.getSkill()
    debug { "玩家 ${caster.name} try cast skill $key" }
    return SkillCastCoordinator.enqueue(uuid) {
        composeOnMainThread {
            if (!caster.isOnline || (this is PlayerSkill && (definition == null || parameter.getSkill() !== definition))) {
                CompletableFuture.completedFuture(CastResult.CANCELED)
            } else {
                castCheck(parameter)
            }
        }.thenComposeMain { checkResult ->
            when {
                checkResult != CastResult.SUCCESS -> CompletableFuture.completedFuture(checkResult)
                this !is PlayerSkill -> castAsync(parameter, true)
                definition == null -> CompletableFuture.completedFuture(CastResult.CANCELED)
                else -> castWithinTransactionAsync(parameter, !UnlimitedMode.isEnabled(uuid), definition)
            }
        }
    }.thenApplyMain { result ->
        debug { "玩家 ${caster.name} try cast skill result ${result.name}" }
        if (caster.isOnline && !silence) result.sendLang(caster)
        result
    }
}

internal fun ISkill.castSkillRawAsync(
    player: Player,
    parameter: SkillParameter,
    consume: Boolean,
): CompletableFuture<CastResult> {
    if (key != parameter.skill || player.uniqueId != parameter.player.uniqueId) {
        return CompletableFuture.completedFuture(CastResult.PARAMETER)
    }
    return SkillCasterRegistry.getCaster(this)?.cast(this, player, parameter, consume)
        ?: CompletableFuture.completedFuture(CastResult.PARAMETER)
}

/** 施法可能跨越瞄准、蓄力和异步扣费，在启动前确认配置仍是同一份。 */
internal fun ICastSkill.startCast(
    player: Player,
    parameter: SkillParameter,
    consume: Boolean,
    variables: Map<String, Any?> = emptyMap(),
): CompletableFuture<CastResult> {
    if (parameter.getSkill() !== this) return CompletableFuture.completedFuture(CastResult.CANCELED)
    return SkillCastCoordinator.start(player, parameter, this, consume) {
        check(parameter.getSkill() === this) { "技能 $key 在启动前发生重载" }
        val action = checkNotNull(script) { "技能 $key 的主脚本未加载" }
        KetherScript(key, action).startActions(parameter, parameter.buildTriggerVariables() + variables)
    }
}
