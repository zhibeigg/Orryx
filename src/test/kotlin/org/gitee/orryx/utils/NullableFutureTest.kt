package org.gitee.orryx.utils

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.TimeUnit

class NullableFutureTest {

    @Test
    fun missingSkillOrPresetCompletesWithNull() {
        val missing = CompletableFuture.completedFuture<String?>(null)
        val result = missing.thenComposeIfPresent<String, String> { error("unexpected lookup") }
        assertNull(result.get(1, TimeUnit.SECONDS))
        val missingTransform = CompletableFuture.completedFuture("id").thenComposeIfPresent<String, String> { null }
        assertNull(missingTransform.get(1, TimeUnit.SECONDS))
    }

    @Test
    fun presetWaitsForBothScriptAndContainer() {
        val outer = CompletableFuture<Any?>()
        val script = CompletableFuture<Any?>()
        val container = CompletableFuture<String>()
        CompletableFuture.completedFuture("id").thenComposeIfPresent { script }
            .thenComposeIfPresent { container }.completeInto(outer)
        script.complete("@range 5")
        assertFalse(outer.isDone)
        container.complete("targets")
        assertEquals("targets", outer.get(1, TimeUnit.SECONDS))
    }

    @Test
    fun bothLookupAndConversionErrorsReachTheCaller() {
        for (step in 0..2) {
            val outer = CompletableFuture<Any?>()
            val failure = IllegalStateException("failed step $step")
            fun part(index: Int) = CompletableFuture<String>().apply {
                if (index == step) completeExceptionally(failure) else complete("result")
            }
            part(0).thenComposeIfPresent { part(1) }.thenComposeIfPresent { part(2) }.completeInto(outer)
            assertTrue(outer.isCompletedExceptionally)
            assertSame(failure, assertThrows(CompletionException::class.java) { outer.join() }.cause)
        }
    }
}
