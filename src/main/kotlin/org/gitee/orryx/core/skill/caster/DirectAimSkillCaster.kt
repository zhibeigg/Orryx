package org.gitee.orryx.core.skill.caster

import org.bukkit.entity.Player
import org.gitee.orryx.core.kether.parameter.SkillParameter
import org.gitee.orryx.core.message.PluginMessageHandler
import org.gitee.orryx.core.skill.CastResult
import org.gitee.orryx.core.skill.ISkill
import org.gitee.orryx.core.skill.startCast
import org.gitee.orryx.core.skill.skills.DirectAimSkill
import org.gitee.orryx.utils.DEFAULT_PICTURE
import org.gitee.orryx.utils.completeInto
import org.gitee.orryx.utils.runCustomAction
import org.gitee.orryx.utils.thenComposeMain
import org.gitee.orryx.utils.toTarget
import taboolib.common5.cdouble
import java.util.concurrent.CompletableFuture

/** 直接指向性技能释放器。 */
object DirectAimSkillCaster : ISkillCaster {

    override fun supports(skill: ISkill): Boolean = skill is DirectAimSkill

    override fun cast(
        skill: ISkill,
        player: Player,
        parameter: SkillParameter,
        consume: Boolean,
    ): CompletableFuture<CastResult> {
        skill as DirectAimSkill
        val radius = parameter.runCustomAction(skill.aimRadiusAction).thenApply { it.cdouble }
        val size = parameter.runCustomAction(skill.aimSizeAction).thenApply { it.cdouble }
        return CompletableFuture.allOf(radius, size).thenComposeMain {
            val aimRadius = radius.getNow(Double.NaN)
            val aimSize = size.getNow(Double.NaN)
            require(aimRadius.isFinite() && aimRadius >= 0.0) { "技能瞄准半径必须是非负有限数字" }
            require(aimSize.isFinite() && aimSize >= 0.0) { "技能瞄准尺寸必须是非负有限数字" }
            requestAim(skill, player, parameter, consume, aimRadius, aimSize)
        }
    }

    private fun requestAim(
        skill: DirectAimSkill,
        player: Player,
        parameter: SkillParameter,
        consume: Boolean,
        aimRadius: Double,
        aimSize: Double,
    ): CompletableFuture<CastResult> {
        val result = CompletableFuture<CastResult>()
        PluginMessageHandler.requestAiming(player, skill.key, DEFAULT_PICTURE, aimSize, aimRadius) { aimInfo ->
            aimInfo.mapCatching { info ->
                if (info.skillId != skill.key) {
                    result.complete(CastResult.CANCELED)
                    return@mapCatching
                }
                parameter.origin = info.location.toTarget()
                skill.startCast(player, parameter, consume, mapOf("aimRadius" to aimRadius, "aimSize" to aimSize)).completeInto(result)
            }.onFailure { result.completeExceptionally(it) }
        }
        return result
    }
}
