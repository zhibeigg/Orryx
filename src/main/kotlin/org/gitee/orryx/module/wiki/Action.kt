package org.gitee.orryx.module.wiki

import org.gitee.orryx.module.wiki.lark.renderBlocks

enum class ExecutionThread {
    MAIN, ASYNC, ANY, UNKNOWN
}

class Action(
    val group: String,
    val name: String,
    val key: String,
    val sharded: Boolean,
    val entries: MutableList<Entry> = mutableListOf(),
    var description: String = "",
    var example: MutableList<String> = mutableListOf()
): WikiBlock {

    class Entry(
        val description: String,
        val type: Type,
        val optional: Boolean,
        val default: String? = null,
        val head: String? = null,
        acceptedTypes: Set<Type> = setOf(type),
        val valueCatalog: InputValueCatalog? = null
    ) {

        val acceptedTypes: Set<Type> = Type.minimalAcceptedTypes(acceptedTypes)
    }

    val aliases: MutableSet<String> = linkedSetOf()

    val contexts: MutableSet<String> = linkedSetOf("generic")

    val explicitRequirements: MutableSet<String> = linkedSetOf()

    var namespace: String? = null

    var shared: Boolean = sharded

    var executionThread: ExecutionThread = ExecutionThread.UNKNOWN

    var suspends: Boolean? = null

    var result: Type = Type.NULL

    var resultDescription: String? = null

    companion object {

        fun new(group: String, name: String, key: String, sharded: Boolean = false): Action {
            return Action(group, name, key, sharded)
        }

    }

    fun addEntry(
        description: String,
        type: Type,
        optional: Boolean = false,
        default: String? = null,
        head: String? = null,
        acceptedTypes: Set<Type> = setOf(type),
        valueCatalog: InputValueCatalog? = null
    ): Action {
        require(acceptedTypes.isNotEmpty()) { "Action 输入至少需要一个可接受类型" }
        entries += Entry(description, type, optional, default, head, acceptedTypes, valueCatalog)
        return this
    }

    fun addContainerEntry(description: String = "目标容器", optional: Boolean = false, default: String? = null, head: String? = "they"): Action {
        entries += Entry(description, Type.CONTAINER, optional, default, head)
        return this
    }

    fun addDest(type: Type, description: String = "结果存储Key", optional: Boolean = false, default: String? = null, head: String? = "dest"): Action {
        entries += Entry(description, type, optional, default, head)
        return this
    }

    fun addJob(type: Type = Type.STRING, description: String = "获取的玩家职业", optional: Boolean = false, default: String? = null, head: String? = "job"): Action {
        entries += Entry(description, type, optional, default, head)
        return this
    }

    fun description(description: String): Action {
        this.description = description
        return this
    }

    fun aliases(vararg aliases: String): Action {
        this.aliases += aliases.filter(String::isNotBlank)
        return this
    }

    fun namespace(namespace: String): Action {
        this.namespace = namespace
        return this
    }

    fun shared(shared: Boolean = true): Action {
        this.shared = shared
        return this
    }

    fun context(vararg contexts: String): Action {
        this.contexts += contexts.filter(String::isNotBlank)
        return this
    }

    fun requires(vararg requirements: String): Action {
        explicitRequirements += requirements.filter(String::isNotBlank)
        return this
    }

    fun execution(thread: ExecutionThread, suspends: Boolean? = null): Action {
        executionThread = thread
        this.suspends = suspends
        return this
    }

    fun result(description: String, result: Type): Action {
        this.result = result
        this.resultDescription = description
        return this
    }

    fun example(example: String): Action {
        this.example += example
        return this
    }

    fun id(): String {
        return "$key $name"
    }

    override fun createBlocks() = renderBlocks()
}
