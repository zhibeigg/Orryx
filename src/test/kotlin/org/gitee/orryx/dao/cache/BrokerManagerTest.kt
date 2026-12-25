package org.gitee.orryx.dao.cache

import org.gitee.orryx.dao.pojo.PlayerSkillPO
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.CompletableFuture

class BrokerManagerTest {
    @Test
    fun acceptsOnlyCanonicalMessagesFromOtherServers() {
        val a = InvalidationMessages()
        val b = InvalidationMessages()
        val player = UUID.randomUUID()
        val encoded = a.encode(player)
        assertEquals(player, b.fromPeer(encoded))
        assertNull(a.fromPeer(encoded))
        assertNull(b.fromPeer("bad"))
        assertNull(b.fromPeer(encoded.replace(':', '-')))
        assertNull(b.fromPeer(encoded + "x"))
        assertNull(b.fromPeer("!".repeat(36) + ":" + player))
        assertNull(b.fromPeer(encoded.take(37) + "x".repeat(36)))
    }

    @Test
    fun writesAndRemovalsForwardThePublishFuture() {
        val sent = mutableListOf<UUID>()
        val pending = CompletableFuture<Unit>()
        var closed = false
        val broker = object : InvalidationBroker {
            override fun publish(player: UUID): CompletableFuture<Unit> {
                sent += player
                return pending
            }

            override fun closeAsync(): CompletableFuture<Unit> {
                closed = true
                return CompletableFuture.completedFuture(Unit)
            }
        }
        val cache = BrokerManager(broker)
        val player = UUID.randomUUID()
        val skill = PlayerSkillPO(42, player, "job", "skill", false, 1)
        assertSame(pending, cache.savePlayerSkillAsync(player, skill))
        assertSame(pending, cache.removePlayerJobAsync(player, 42, "job"))
        cache.removePlayerKeySetting(player)
        assertEquals(List(3) { player }, sent)
        pending.complete(Unit)
        cache.closeAsync().join()
        assertTrue(closed)
    }
}
