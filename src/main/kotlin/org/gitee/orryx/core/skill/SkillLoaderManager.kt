package org.gitee.orryx.core.skill

import org.gitee.orryx.core.kether.compileScript
import org.gitee.orryx.core.reload.RuntimeLoader
import org.gitee.orryx.core.reload.DefinitionLoader
import org.gitee.orryx.core.skill.skills.*
import org.gitee.orryx.utils.*
import taboolib.module.kether.Script

object SkillLoaderManager {
    internal fun getSkillLoader(key: String): ISkill? = RuntimeLoader.current.skills[key]

    internal fun getSkills(): Map<String, ISkill> = RuntimeLoader.current.skills

    internal fun prepare(loader: DefinitionLoader): Map<String, ISkill> {
        return loader.directory("skills", "操翻诸神拳.yml") { key, configuration ->
            val type = (configuration.getString("Options.Type") ?: DIRECT).trim().uppercase()
            val skill = when (type) {
                PASSIVE.uppercase() -> PassiveSkill(key, configuration)
                DIRECT_AIM.uppercase() -> DirectAimSkill(key, configuration)
                DIRECT.uppercase() -> DirectSkill(key, configuration)
                PRESSING_AIM.uppercase() -> PressingAimSkill(key, configuration)
                PRESSING.uppercase() -> PressingSkill(key, configuration)
                else -> error("未知技能类型 $type")
            }
            require(skill.minLevel <= skill.maxLevel) { "技能 $key 的 MinLevel 大于 MaxLevel" }
            skill
        }
    }

    internal fun loadScript(skill: ICastSkill): Script = compileScript(skill.key, skill.actions)

    internal fun loadExtendScript(skill: ICastSkill): Map<String, Script> {
        return skill.extendActions.mapValues { (key, action) -> compileScript("${skill.key}@$key", action) }
    }
}
