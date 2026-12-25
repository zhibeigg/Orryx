package org.gitee.orryx.module.wiki

import org.gitee.orryx.module.wiki.lark.renderBlocks

class Selector(val name: String, val keys: Array<String>, val type: SelectorType, var description: String = "", val example: MutableList<String> = mutableListOf(), val entries: MutableList<Entry> = mutableListOf()): WikiBlock {

    class Entry(val type: Type, val description: String, val default: String? = null)

    companion object {

        fun new(name: String, keys: Array<String>, type: SelectorType): Selector {
            return Selector(name, keys, type)
        }

    }

    fun description(description: String): Selector {
        this.description = description
        return this
    }

    fun addExample(example: String): Selector {
        this.example += example
        return this
    }

    fun addParm(type: Type, description: String = "", default: String? = null): Selector {
        entries.add(Entry(type, description, default))
        return this
    }

    override fun createBlocks() = renderBlocks()
}
