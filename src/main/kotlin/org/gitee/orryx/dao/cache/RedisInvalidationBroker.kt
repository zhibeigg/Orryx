package org.gitee.orryx.dao.cache

import com.gitee.redischannel.RedisChannelPlugin
import com.gitee.redischannel.api.RedisDeploymentMode
import io.lettuce.core.pubsub.RedisPubSubAdapter
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection
import org.gitee.orryx.utils.runOnMainThread
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/** RedisChannel 管理连接和自动重连。这里只管理 Orryx 专用频道的监听器。 */
internal class RedisInvalidationBroker(private val channel: String, private val cluster: Boolean) : InvalidationBroker {
    private val codec = InvalidationMessages()
    private val pending = ConcurrentHashMap.newKeySet<UUID>()
    private var connection: StatefulRedisPubSubConnection<String, String>? = null
    @Volatile private var closed = false

    private val listener = object : RedisPubSubAdapter<String, String>() {
        override fun message(channel: String, message: String) {
            if (closed || channel != this@RedisInvalidationBroker.channel) return
            val player = codec.fromPeer(message) ?: return
            if (!pending.add(player)) return
            runOnMainThread {
                pending.remove(player)
                if (!closed) MemoryCache.removePlayerProfile(player)
            }
        }
    }

    fun subscribe(): CompletableFuture<Unit> = command {
        RedisChannelPlugin.pubSubAPI().executePubSubAsync { commands ->
            synchronized(this) {
                check(!closed) { "Orryx 缓存通道已关闭" }
                connection = commands.statefulConnection.also { it.addListener(listener) }
                commands.subscribe(channel)
            }
        }
    }

    override fun publish(player: UUID): CompletableFuture<Unit> = command {
        check(!closed) { "Orryx 缓存通道已关闭" }
        val message = codec.encode(player)
        if (cluster) RedisChannelPlugin.clusterCommandAPI().executeClusterAsync { it.publish(channel, message) }
        else RedisChannelPlugin.commandAPI().executeAsync { it.publish(channel, message) }
    }

    @Synchronized
    override fun closeAsync(): CompletableFuture<Unit> {
        if (closed) return CompletableFuture.completedFuture(Unit)
        closed = true
        pending.clear()
        val active = connection ?: return CompletableFuture.completedFuture(Unit)
        connection = null
        active.removeListener(listener)
        return command {
            RedisChannelPlugin.pubSubAPI().executePubSubAsync { commands ->
                if (commands.statefulConnection === active) commands.unsubscribe(channel)
                else CompletableFuture.completedFuture<Void>(null)
            }
        }
    }

    private inline fun command(block: () -> java.util.concurrent.CompletionStage<*>): CompletableFuture<Unit> =
        try {
            block().thenApply { Unit }.toCompletableFuture()
        } catch (failure: Exception) {
            CompletableFuture<Unit>().also { it.completeExceptionally(failure) }
        }
}

internal fun runningRedisClusterMode(): Boolean? {
    val state = RedisChannelPlugin.api.lifecycle()
    return if (state.initialized) state.mode == RedisDeploymentMode.CLUSTER else null
}
