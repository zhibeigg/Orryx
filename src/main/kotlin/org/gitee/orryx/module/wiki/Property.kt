package org.gitee.orryx.module.wiki

import org.gitee.orryx.module.wiki.lark.renderBlocks
import taboolib.common.util.unsafeLazy

/**
 * ScriptProperty 文档模型
 *
 * @param group 分组名
 * @param name 属性名称（如 IPlayerJob）
 * @param id 属性ID（如 orryx.player.job.operator）
 * @param description 描述
 */
class Property(
    val group: String,
    val name: String,
    val id: String,
    var description: String = ""
): WikiBlock {

    internal val entries by unsafeLazy { mutableListOf<Entry>() }

    /**
     * 属性条目
     *
     * @param key 属性键名
     * @param type 返回值类型
     * @param description 描述
     * @param writable 是否可写
     */
    class Entry(val key: String, val type: Type, val description: String, val writable: Boolean = false)

    companion object {

        fun new(group: String, name: String, id: String): Property {
            return Property(group, name, id)
        }

    }

    fun addEntry(key: String, type: Type, description: String, writable: Boolean = false): Property {
        entries += Entry(key, type, description, writable)
        return this
    }

    fun description(description: String): Property {
        this.description = description
        return this
    }

    override fun createBlocks() = renderBlocks()
}
