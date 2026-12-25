package org.gitee.orryx.core.skill.caster

import org.bukkit.entity.Player
import org.gitee.orryx.core.kether.parameter.SkillParameter
import org.gitee.orryx.core.skill.CastResult
import org.gitee.orryx.core.skill.ISkill
import org.gitee.orryx.core.skill.startCast
import org.gitee.orryx.core.skill.skills.DirectSkill
import java.util.concurrent.CompletableFuture

/** 直接技能释放器。 */
object DirectSkillCaster : ISkillCaster {

    override fun supports(skill: ISkill): Boolean = skill is DirectSkill

    override fun cast(
        skill: ISkill,
        player: Player,
        parameter: SkillParameter,
        consume: Boolean,
    ): CompletableFuture<CastResult> {
        return (skill as DirectSkill).startCast(player, parameter, consume)
    }
}
