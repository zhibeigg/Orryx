package org.gitee.orryx.core.reload

import taboolib.module.configuration.Configuration

/** 单写者。新监听器全部注册成功后才切换版本，失败时只撤销本次新增的监听器。 */
internal class PublishedVersion<T, R>(initial: T, private val close: (R) -> Unit) {
    @Volatile
    var current = initial
        private set
    private var resources: List<R> = emptyList()

    fun replace(next: T, prepare: (MutableList<R>) -> Unit) {
        val pending = mutableListOf<R>()
        try {
            prepare(pending)
        } catch (failure: Throwable) {
            pending.asReversed().forEach { resource ->
                runCatching { close(resource) }.onFailure { if (it !== failure) failure.addSuppressed(it) }
            }
            throw failure
        }
        val old = resources
        resources = pending
        current = next
        old.forEach { resource -> runCatching { close(resource) }.onFailure(Throwable::printStackTrace) }
    }
}

/** 先解析独立副本。更新注入对象时保留其回调和文件绑定，避免二次读取变化中的文件。 */
internal class ConfigUpdates {
    private class Update(val previous: String, val next: String, val write: (String) -> Unit)
    private val updates = mutableListOf<Update>()

    fun read(config: Configuration): Configuration {
        val file = checkNotNull(config.file) { "配置未绑定文件" }
        val candidate = Configuration.loadFromFile(file)
        stage(config.saveToString(), candidate.saveToString()) { text ->
            config.loadFromReader(text.reader())
        }
        return candidate
    }

    internal fun stage(previous: String, next: String, write: (String) -> Unit) {
        updates += Update(previous, next, write)
    }

    fun apply() {
        var count = 0
        try {
            for (update in updates) {
                count++
                update.write(update.next)
            }
        } catch (failure: Throwable) {
            for (index in count - 1 downTo 0) {
                val update = updates[index]
                runCatching { update.write(update.previous) }
                    .onFailure { if (it !== failure) failure.addSuppressed(it) }
            }
            throw failure
        }
    }
}
