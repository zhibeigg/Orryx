package org.gitee.orryx.core.kether.actions.math.hitbox.collider.local

import org.gitee.orryx.api.collider.local.ICoordinateConverter
import org.joml.Quaterniond
import org.joml.Vector3d

class LocalCompositeCoordinateConverter(internal val composite: LocalComposite<*, *>) : ICoordinateConverter {

    private val version = ShortArray(2)
    private val cachedPosition = Vector3d(Double.NaN, Double.NaN, Double.NaN)
    private val cachedRotation = Quaterniond(Double.NaN, Double.NaN, Double.NaN, Double.NaN)

    override fun positionVersion(): Short {
        return version[0]
    }

    override val position: Vector3d
        get() = cachedPosition

    override fun rotationVersion(): Short {
        return version[1]
    }

    override val rotation: Quaterniond
        get() = cachedRotation

    override fun update() {
        composite.update()
    }

    internal fun publish(latestPosition: Vector3d, latestRotation: Quaterniond) {
        if (cachedPosition != latestPosition) {
            cachedPosition.set(latestPosition)
            version[0]++
        }
        if (cachedRotation != latestRotation) {
            cachedRotation.set(latestRotation)
            version[1]++
        }
    }
}
