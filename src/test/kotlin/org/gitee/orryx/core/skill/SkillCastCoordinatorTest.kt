package org.gitee.orryx.core.skill

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class SkillCastCoordinatorTest {

    @Test
    fun `serializes the complete cast transaction per player`() {
        val player = UUID.randomUUID()
        val gate = CompletableFuture<Unit>()
        val starts = mutableListOf<String>()

        val first = SkillCastCoordinator.enqueue(player) {
            starts += "first"
            gate.thenApply { "first-result" }
        }
        val second = SkillCastCoordinator.enqueue(player) {
            starts += "second"
            CompletableFuture.completedFuture("second-result")
        }

        assertEquals(listOf("first"), starts)
        assertFalse(second.isDone)

        gate.complete(Unit)
        assertEquals("first-result", first.get(1, TimeUnit.SECONDS))
        assertEquals("second-result", second.get(1, TimeUnit.SECONDS))
        assertEquals(listOf("first", "second"), starts)
    }

    @Test
    fun `continues later casts after a failed transaction`() {
        val player = UUID.randomUUID()
        val failure = IllegalStateException("cast failed")
        val failedFuture = CompletableFuture<String>().also { it.completeExceptionally(failure) }

        val failed = SkillCastCoordinator.enqueue(player) { failedFuture }
        val continued = SkillCastCoordinator.enqueue(player) {
            CompletableFuture.completedFuture("ok")
        }

        val thrown = assertThrows(ExecutionException::class.java) {
            failed.get(1, TimeUnit.SECONDS)
        }
        assertEquals(failure, thrown.cause)
        assertEquals("ok", continued.get(1, TimeUnit.SECONDS))
    }

    @Test
    fun synchronousReentryIsQueuedBehindParent() {
        val player = UUID.randomUUID()
        val gate = CompletableFuture<Unit>()
        val starts = mutableListOf<String>()
        lateinit var nested: CompletableFuture<Int>
        val outer = SkillCastCoordinator.enqueue(player) {
            starts += "outer"
            nested = SkillCastCoordinator.enqueue(player) {
                starts += "nested"
                CompletableFuture.completedFuture(2)
            }
            gate
        }
        assertEquals(listOf("outer"), starts)
        gate.complete(Unit)
        outer.get(1, TimeUnit.SECONDS)
        assertEquals(2, nested.get(1, TimeUnit.SECONDS))
        assertEquals(listOf("outer", "nested"), starts)
    }

    @Test
    fun cancellationCannotReleaseRunningTransactionOrStartCancelledOne() {
        val player = UUID.randomUUID()
        val gate = CompletableFuture<Int>()
        val first = SkillCastCoordinator.enqueue(player) { gate }
        var skippedRan = false
        val skipped = SkillCastCoordinator.enqueue(player) {
            skippedRan = true
            CompletableFuture.completedFuture(2)
        }
        first.cancel(false)
        skipped.cancel(false)
        val third = SkillCastCoordinator.enqueue(player) { CompletableFuture.completedFuture(3) }
        assertFalse(third.isDone)
        gate.complete(1)
        assertEquals(3, third.get(1, TimeUnit.SECONDS))
        assertFalse(skippedRan)
    }

    @Test
    fun unlimitedModeIsIsolatedByPlayer() {
        val id = UUID.randomUUID()
        assertEquals(true, UnlimitedMode.toggle(id))
        assertEquals(true, UnlimitedMode.isEnabled(id))
        assertFalse(UnlimitedMode.isEnabled(UUID.randomUUID()))
        assertFalse(UnlimitedMode.toggle(id))
        assertFalse(UnlimitedMode.isEnabled(id))
    }

    @Test
    fun longBurstDrainsInSubmissionOrder() {
        val player = UUID.randomUUID()
        val gate = CompletableFuture<Unit>()
        val first = SkillCastCoordinator.enqueue(player) { gate }
        val starts = mutableListOf<Int>()
        val pending = (1..5000).map { index ->
            SkillCastCoordinator.enqueue(player) {
                starts += index
                CompletableFuture.completedFuture(index)
            }
        }
        val other = SkillCastCoordinator.enqueue(UUID.randomUUID()) { CompletableFuture.completedFuture("ok") }
        assertEquals("ok", other.get(1, TimeUnit.SECONDS))
        assertEquals(0, starts.size)
        gate.complete(Unit)
        first.get(2, TimeUnit.SECONDS)
        assertEquals(5000, pending.last().get(2, TimeUnit.SECONDS))
        assertEquals((1..5000).toList(), starts)
    }
}
