package org.gitee.orryx.core.selector

import org.gitee.orryx.core.collider.AxialVolume
import org.gitee.orryx.core.collider.intersectsEntityBox
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.AABBPlus
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.Sphere
import org.gitee.orryx.core.parser.SelectorExpressions
import org.gitee.orryx.core.parser.StringParser
import org.gitee.orryx.core.selector.geometry.nearestWithin
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.utils.isColliding
import org.joml.Vector3d
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SelectorExecutionTest {
    @Test
    fun aliasesAndWhitespace() {
        val first = object : ISelector { override val keys = arrayOf("sec", "SecTor") }
        val second = object : ISelector { override val keys = arrayOf("SEC", "other") }
        val index = SelectorIndex().apply { register(first); register(second) }
        val entries = StringParser("  @seC    2\t3\n!@Type PIG   @!team  ").entries
        assertEquals(listOf("2", "3"), entries.first().body)
        assertSame(first, index.lookup(entries.first().normalizedHead))
        assertSame(first, index.lookup("SECTOR"))
        assertSame(second, index.lookup("OTHER"))
        assertNull(index.lookup("UNKNOWN"))
        assertEquals(listOf("seC", "Type", "team"), entries.map { it.head })
        assertEquals(listOf(false, true, true), entries.map { it.reverse })
    }

    @Test
    fun cachedArgumentsCannotLeakBetweenCasts() {
        val text = "@range 3 !@self"
        val parsed = SelectorExpressions.parse(text)
        assertSame(parsed, SelectorExpressions.parse(text))
        assertThrows(UnsupportedOperationException::class.java) { parsed[0].body.clear() }
        val local = StringParser(text)
        local.entries[0].body[0] = "9"
        local.entries.removeAt(1)
        assertEquals("9", local.entries.single().body.single())
        val next = StringParser(text)
        assertEquals("3", next.entries[0].body.single())
        assertEquals(2, next.entries.size)
        val long = "@range " + "3".repeat(4096)
        assertNotSame(SelectorExpressions.parse(long), SelectorExpressions.parse(long))
    }

    @Test
    fun sphereMatchesOriginalCollider() {
        val random = Random(831)
        repeat(5000) {
            val x = random.nextDouble(-10.0, 10.0)
            val y = random.nextDouble(-10.0, 10.0)
            val z = random.nextDouble(-10.0, 10.0)
            val width = random.nextDouble(0.0, 3.5)
            val height = random.nextDouble(0.0, 6.0)
            val radius = random.nextDouble(0.0, 12.0)
            val sphere = Sphere<ITargetLocation<*>>(Vector3d(x, y, z), radius)
            val box = AABBPlus<ITargetLocation<*>>(Vector3d(width, height / 2, width), Vector3d(0.0, height / 2, 0.0))
            assertEquals(isColliding(sphere, box), intersectsEntityBox(x, y, z, width, height, radius * radius))
        }
        assertTrue(intersectsEntityBox(2.0, 1.0, 0.0, 1.0, 2.0, 1.0))
        assertTrue(intersectsEntityBox(0.0, 2.0, 0.0, 1.0, 2.0, 0.0))
        assertFalse(intersectsEntityBox(0.0, -1.001, 0.0, 1.0, 2.0, 1.0))
    }

    @Test
    fun axialProjectionHonorsBothCapsAndEntityWidth() {
        val cone = AxialVolume(0.0, 0.0, 1.0, 10.0, 0.0, 4.0)
        assertTrue(cone.contains(2.5, 0.0, 5.0, 0.5))
        assertFalse(cone.contains(2.51, 0.0, 5.0, 0.5))
        assertFalse(cone.contains(0.0, 0.0, -0.01, 0.5))
        assertFalse(cone.contains(0.0, 0.0, 10.01, 0.5))
        val tapered = AxialVolume(0.0, 1.0, 0.0, 8.0, 4.0, 2.0)
        assertTrue(tapered.contains(4.0, 0.0, 0.0, 0.0))
        assertFalse(tapered.contains(4.0, 8.0, 0.0, 0.0))
        val cylinder = AxialVolume(1.0, 0.0, 0.0, 5.0, 2.0, 2.0)
        assertTrue(cylinder.contains(5.0, 0.0, 2.0, 0.0))
    }

    @Test
    fun nearestMatchesStableSortWithTiesAndOnlyReadsOnce() {
        val random = Random(221)
        repeat(100) {
            val distances = List(120) { random.nextInt(15).toDouble() } + listOf(Double.NaN, Double.POSITIVE_INFINITY)
            val ids = distances.indices.toList()
            for (limit in listOf(0, 1, 2, 7, 45, 120, Int.MAX_VALUE)) {
                var calls = 0
                val expected = ids.filter { distances[it] <= 10.0 }.sortedBy { distances[it] }.take(limit)
                assertEquals(expected, nearestWithin(ids, limit, 10.0) { calls++; distances[it] })
                assertEquals(if (limit == 0) 0 else ids.size, calls)
            }
        }
    }
}
