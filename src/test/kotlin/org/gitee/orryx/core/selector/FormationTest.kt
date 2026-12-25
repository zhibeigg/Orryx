package org.gitee.orryx.core.selector

import org.bukkit.Location
import org.gitee.orryx.core.selector.geometry.*
import org.gitee.orryx.core.selector.stream.Chain
import org.gitee.orryx.core.targets.LocationTarget
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class FormationTest {
    private val base = Location(null, 10.0, 60.0, 20.0, 90f, 10f)

    @Test
    fun formationsHaveFiniteCoordinatesAndKeepOrigin() {
        val path = PathPoints.generate(base, listOf("4", "2"))
        assertEquals(2.0, path.last().x, 1e-8)
        assertEquals(10.0, base.x)
        assertEquals(12, Grid.generate(base, listOf("3", "4", "1")).size)
        assertEquals(5, FanPoints.generate(base, listOf("5", "4", "90")).size)
        val spiral = SpiralPoints.generate(base, listOf("17", "2", "2", "5"))
        assertEquals(65.0, spiral.last().y)
        val ball = SpherePoints.generate(base, listOf("50", "3"))
        assertEquals(50, ball.size)
        ball.forEach { assertEquals(9.0, it.toVector().distanceSquared(base.toVector()), 1e-8) }
    }

    @Test
    fun invalidCountsAreRejected() {
        assertTrue(Grid.generate(base, listOf("64", "64", "1")).isEmpty())
        assertTrue(PathPoints.generate(base, listOf("513", "1")).isEmpty())
        assertTrue(PathPoints.generate(base, listOf("2", "NaN")).isEmpty())
        assertTrue(PathPoints.generate(base, listOf("0.5", "1")).isEmpty())
    }

    @Test
    fun randomSampleIsDistinctAndBounded() {
        val values = (0..999).toCollection(linkedSetOf())
        val sampler = org.gitee.orryx.core.selector.stream.Random
        val selected = sampler.sample(values, 5, kotlin.random.Random(7))
        assertEquals(5, selected.distinct().size)
        assertTrue(selected.any { it >= 5 })
        assertTrue(values.containsAll(selected))
        assertEquals(1000, values.size)
        assertTrue(sampler.sample(values, -1).isEmpty())
        assertEquals(values.toList(), sampler.sample(values, Int.MAX_VALUE))
    }

    @Test
    fun chainIsStableAndSkipsUnreachableTargets() {
        val values = listOf(2.0, 1.0, -1.0, 3.0, 20.0).map { LocationTarget(base.clone().add(it, 0.0, 0.0)) }
        assertEquals(listOf(values[1], values[0], values[3]), Chain.select(values, base, 6, 1.0))
        assertEquals(listOf(values[1]), Chain.select(values, base, 1, 1.0))
        assertTrue(Chain.select(values, base, 4, 0.5).isEmpty())
    }
}
