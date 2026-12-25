package org.gitee.orryx.core.collider

import org.gitee.orryx.api.collider.IComposite
import org.gitee.orryx.api.collider.local.ICoordinateConverter
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.*
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.local.LocalSphere
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.local.TargetCoordinateConverter
import org.gitee.orryx.core.message.collider.ColliderRenderColor
import org.gitee.orryx.core.message.collider.ColliderWireCodec
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.utils.colliding
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.joml.Quaterniond
import org.joml.Vector3d

private typealias Target = ITargetLocation<*>

class CombatShapeTest {
    private val parent = object : ICoordinateConverter {
        override val position = Vector3d()
        override val rotation = Quaterniond()
        var version: Short = 0
        override fun positionVersion() = version
        override fun rotationVersion() = version
        override fun update() = Unit
    }

    private fun group() = ShapeGroup(Vector3d(), Quaterniond(), parent)
    private fun CombatShape.sample() = create(parent, Vector3d(), Quaterniond(), example.split(' ').map(String::toDouble))
    private fun sphere(x: Double, y: Double, z: Double, radius: Double) = Sphere<Target>(Vector3d(x, y, z), radius)

    @Test
    fun allExamplesAreBoundedAndEncodable() {
        for (kind in CombatShape.entries) {
            val shape = kind.sample()
            assertNotNull(shape.fastCollider, kind.name)
            val near = shape.fastCollider!!
            assertTrue(near.center.isFinite && near.halfExtents.isFinite)
            assertTrue(colliding(shape, near), kind.name)
            assertTrue(colliding(near, shape), kind.name)
            assertFalse(colliding(shape, sphere(500.0, 0.0, 0.0, 1.0)))
            assertNotNull(ColliderWireCodec.snapshot(kind.key, shape, ColliderRenderColor.WHITE))
            if (shape is IComposite<*, *>) assertTrue(shape.collidersCount in 1..50)
            shape.setDisable(true)
            assertFalse(colliding(shape, near))
            assertNull(ColliderWireCodec.snapshot(kind.key, shape, ColliderRenderColor.WHITE))
        }
    }

    @Test
    fun circleHoleAndArcBackAreExcluded() {
        val ring = CombatShape.RING.sample()
        assertFalse(colliding(ring, sphere(0.0, 0.0, 0.0, 0.1)))
        assertTrue(colliding(ring, sphere(0.0, 0.0, 4.5, 0.1)))
        val arc = CombatShape.ARC.sample()
        assertTrue(colliding(arc, sphere(0.0, 0.0, 5.5, 0.1)))
        assertFalse(colliding(arc, sphere(0.0, 0.0, -5.5, 0.1)))
        assertFalse(colliding(CombatShape.CROSS.sample(), sphere(3.0, 0.0, 3.0, 0.1)))
    }

    @Test
    fun childCopyFollowsParentWithoutChangingOriginal() {
        val group = group()
        val source = LocalSphere<Target>(Vector3d(0.0, 0.0, 1.0), 0.5, parent)
        group.addCollider("tip", source.copyFor(group.converter))
        val tip = group.getCollider(0) as LocalSphere<*>
        group.localPosition = Vector3d(5.0, 0.0, 0.0)
        group.localRotation = Quaterniond().rotateY(Math.PI / 2)
        assertEquals(6.0, tip.center.x, 1e-8)
        assertEquals(0.0, source.center.x, 1e-8)
        parent.position.set(2.0, 0.0, 0.0)
        parent.version++
        assertEquals(8.0, tip.center.x, 1e-8)
        assertEquals(2.0, source.center.x, 1e-8)
        assertEquals(8.0, group.fastCollider!!.center.x, 1e-8)
        tip.setDisable(true)
        assertNull(group.fastCollider)
    }

    @Test
    fun cyclesAreRejectedBeforeMutation() {
        val a = group()
        val b = group()
        assertThrows(IllegalArgumentException::class.java) { a.addCollider(a) }
        a.addCollider(b)
        b.addCollider(CombatShape.BOX.sample())
        assertThrows(IllegalArgumentException::class.java) { b.setCollider(0, a) }
        assertThrows(IllegalArgumentException::class.java) { b.addCollider("loop", a) }
        assertEquals(1, b.collidersCount)
        assertFalse(b.contains("loop"))
        assertNotNull(a.fastCollider)
        assertFalse(colliding(group(), group()))
    }

    @Test
    fun containedSpheresAndDegenerateRays() {
        val origin = sphere(0.0, 0.0, 0.0, 4.0)
        assertTrue(colliding(origin, sphere(0.0, 0.0, 0.0, 0.5)))
        assertTrue(colliding(origin, sphere(0.1, 0.0, 0.0, 0.5)))
        fun ray(x: Double, length: Double) = Ray<Target>(Vector3d(x, 0.0, 0.0), length, Vector3d(1.0, 0.0, 0.0))
        assertTrue(colliding(ray(0.0, 0.0), origin))
        assertTrue(colliding(ray(0.0, 2.0), ray(1.0, 2.0)))
        assertFalse(colliding(ray(0.0, 2.0), ray(2.1, 3.0)))
        assertFalse(colliding(ray(0.0, 2.0), Ray<Target>(Vector3d(1.0, -1.0, 0.001), 2.0, Vector3d(0.0, 1.0, 0.0))))
    }

    @Test
    fun sweepsFindThinContactsAndRejectCornerMisses() {
        val wall = AABBPlus<Target>(Vector3d(0.5), Vector3d(8.5, 245.5, 11.5))
        val travel = Vector3d(0.0, 0.0, 8.0)
        val end = Vector3d(8.0, 245.0, 16.0)
        val moving = listOf(
            Sphere<Target>(end, 0.2), Capsule<Target>(end, Quaterniond(), 0.2, 1.0),
            AABBPlus<Target>(Vector3d(0.2), end), OBB<Target>(Vector3d(0.2), end, Quaterniond()),
        )
        for (shape in moving) {
            assertEquals(0.35, firstContact(shape, wall, travel)!!, 1e-7)
            assertNull(firstContact(shape, wall, Vector3d()))
            assertNull(firstContact(shape, wall, Vector3d(travel).negate()))
            shape.setDisable(true)
            assertNull(firstContact(shape, wall, travel))
        }
        assertNull(firstContact(sphere(7.82, 244.82, 16.0, 0.2), wall, travel))
        assertEquals(0.375, firstContact(Ray<Target>(end, 1.0, Vector3d(1.0, 0.0, 0.0)), wall, travel)!!, 1e-7)
    }

    @Test
    fun queryMatchesDirectChecksForStaticAndMovingShapes() {
        val motion = Vector3d(0.0, 0.5, 10.0)
        val target = AABBPlus<Target>(Vector3d(0.25, 0.9, 0.25), Vector3d())
        for (kind in CombatShape.entries) {
            val shape = kind.sample()
            val still = ShapeQuery(shape)
            val sweep = ShapeQuery(shape, motion)
            for (i in -12..12) {
                target.center.set(i / 2.0, 0.5, i / 3.0)
                assertEquals(colliding(shape, target), still.intersects(target), kind.name)
                assertEquals(firstContact(shape, target, motion), sweep.contact(target), kind.name)
            }
        }
    }

    @Test
    fun scriptInsertionChecksTheWholeTreeBeforeCopying() {
        val tree = group()
        val node = group()
        assertEquals(0, tree.appendCopy(node))
        val first = tree.getCollider(0) as ShapeGroup
        first.appendCopy(node)
        val second = first.getCollider(0) as ShapeGroup
        assertThrows(IllegalArgumentException::class.java) { second.appendCopy(node) }
        assertThrows(IllegalArgumentException::class.java) { first.appendCopy(tree) }
        repeat(50) { second.appendCopy(CombatShape.BOX.sample()) }
        assertThrows(IllegalArgumentException::class.java) { second.appendCopy(CombatShape.BOX.sample()) }
        assertEquals(50, second.collidersCount)
        val many = group()
        repeat(4) { many.appendCopy(CombatShape.CONE.sample()) }
        assertThrows(IllegalArgumentException::class.java) { many.appendCopy(CombatShape.CONE.sample()) }
        assertEquals(4, many.collidersCount)
    }

    @Test
    fun localForwardFollowsMinecraftYawAtBothQuarterTurns() {
        val loc = org.bukkit.Location(null, 0.0, 0.0, 0.0, 90f, 45f)
        val target = org.gitee.orryx.core.targets.LocationTarget(loc)
        val shape = LocalSphere<Target>(Vector3d(0.0, 0.0, 3.0), 1.0, TargetCoordinateConverter(target))
        assertEquals(-3.0, shape.center.x, 1e-8)
        loc.yaw = -90f
        assertEquals(3.0, shape.center.x, 1e-8)
        assertEquals(0.0, shape.center.y, 1e-8)
    }

    @Test
    fun invalidSizesNeverBuildUnboundedGeometry() {
        fun invalid(kind: CombatShape, vararg args: Double) {
            assertThrows(IllegalArgumentException::class.java) {
                kind.create(parent, Vector3d(), Quaterniond(), args.toList())
            }
        }
        invalid(CombatShape.RING, 1.0, 2.0, 1.0)
        invalid(CombatShape.ARC, 4.0, 1.0, 1.0, 400.0)
        invalid(CombatShape.HELIX, 1.0, Double.NaN, 1.0, 2.0)
        invalid(CombatShape.STAIR, 1.0, 1.0, 1.0, 51.0)
        invalid(CombatShape.BEAM, -1.0, 1.0)
    }
}
