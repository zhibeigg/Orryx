package org.gitee.orryx.core.kether.actions.math.hitbox.collider.local

import org.gitee.orryx.api.collider.IAABB
import org.gitee.orryx.core.collider.requireAcyclic
import org.gitee.orryx.api.collider.local.ICoordinateConverter
import org.gitee.orryx.api.collider.local.ILocalCollider
import org.gitee.orryx.api.collider.local.ILocalComposite
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.basic.AABBPlus
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.utils.Tuple2
import org.gitee.orryx.utils.paired
import org.joml.Quaterniond
import org.joml.Vector3d

open class LocalComposite<T : ITargetLocation<*>, C : ILocalCollider<T>>(
    localPosition: Vector3d,
    localRotation: Quaterniond,
    internal val parent: ICoordinateConverter
) : ILocalComposite<T, C> {

    private val colliderMap = hashMapOf<String, Tuple2<Int, C>>()
    private val colliders = ArrayList<C>()
    private val colliderNames = ArrayList<String>()
    private val globalPosition = Vector3d()
    private val globalRotation = Quaterniond()
    private val fastCenter = Vector3d()
    private val fastExtents = Vector3d()
    private val fastBounds = AABBPlus<T>(fastExtents, fastCenter)

    /** 0 - 中心点, 1 - 旋转 */
    private val version = ShortArray(2)
    private val dirty = booleanArrayOf(true, true)
    private val child = LocalCompositeCoordinateConverter(this)

    private var disable: Boolean = false

    private fun reindexFrom(startIndex: Int) {
        for (index in startIndex.coerceAtLeast(0)..<colliderNames.size) {
            val name = colliderNames[index]
            colliderMap[name] = index paired colliders[index]
        }
    }

    private fun nextDefaultName(): String {
        var index = colliders.size + 1
        while (colliderMap.containsKey(index.toString())) index++
        return index.toString()
    }

    init {
        version[0] = (parent.positionVersion() - 1).toShort()
        version[1] = (parent.rotationVersion() - 1).toShort()
    }

    override var localPosition = localPosition
        set(value) {
            dirty[0] = true
            field = value
        }

    override var localRotation = localRotation
        set(value) {
            dirty[1] = true
            field = value
        }

    override val position: Vector3d
        get() {
            update()
            return globalPosition
        }

    override val rotation: Quaterniond
        get() {
            update()
            return globalRotation
        }

    override val converter: ICoordinateConverter
        get() = child

    override val collidersCount: Int
        get() = colliders.size

    override fun getCollider(index: Int): C {
        update()
        return colliders[index]
    }

    fun getCollider(name: String): C? {
        update()
        return colliderMap.get(name)?.second
    }

    /** 设置指定索引碰撞箱
     *
     * 仅修改碰撞箱，不会影响碰撞箱名称
     *
     * @see LocalComposite.setCollider
     */
    override fun setCollider(index: Int, collider: C) {
        requireAcyclic(this, collider)
        colliders[index] = collider
        colliderMap.replace(colliderNames[index], index paired collider)
    }

    fun setCollider(name: String, collider: C) {
        val index = colliderMap[name]?.first
        if (index == null) {
            addCollider(name, collider)
            return
        }
        requireAcyclic(this, collider)
        colliderMap[name] = index paired collider
        colliders[index] = collider
        colliderNames[index] = name
    }

    /** 设置指定索引碰撞箱
     *
     * 同时修改碰撞箱与名称 */
    fun setCollider(index: Int, name: String, collider: C) {
        require(!contains(name) || colliderNames[index] == name) { "子碰撞箱名称已存在 $name" }
        requireAcyclic(this, collider)
        colliders[index] = collider
        colliderMap.remove(colliderNames[index])
        colliderMap.put(name, index paired collider)
        colliderNames[index] = name
    }

    /** 添加碰撞箱
     *
     * 名称为碰撞箱的索引
     *
     * @see LocalComposite.addCollider
     */
    override fun addCollider(collider: C) {
        addCollider(nextDefaultName(), collider)
    }

    /** 添加碰撞箱 */
    fun addCollider(name: String, collider: C) {
        if (contains(name)) {
            setCollider(name, collider)
            return
        }

        requireAcyclic(this, collider)
        colliders.add(collider)
        colliderNames.add(name)
        colliderMap[name] = colliders.lastIndex paired collider
    }

    /** 添加碰撞箱
     *
     * 将碰撞箱添加到指定索引
     *
     * 尽量避免使用这个方法，因为需要对所有指定索引之后的缓存进行修改 */
    fun addCollider(index: Int, name: String, collider: C) {
        if (contains(name)) {
            setCollider(name, collider)
            return
        }
        val insertionIndex = index.coerceIn(0, colliders.size)
        requireAcyclic(this, collider)
        colliders.add(insertionIndex, collider)
        colliderNames.add(insertionIndex, name)
        reindexFrom(insertionIndex)
    }

    /** 移除指定索引碰撞箱
     *
     * 尽量避免使用这个方法，因为需要对所有指定索引之后的缓存进行修改 */
    override fun removeCollider(index: Int) {
        if (index !in colliders.indices) return
        val name = colliderNames[index]
        colliders.removeAt(index)
        colliderNames.removeAt(index)
        colliderMap.remove(name)
        reindexFrom(index)
    }

    /** 移除名称碰撞箱
     *
     * 尽量避免使用这个方法，因为需要对所有名称索引之后的缓存进行修改 */
    open fun removeCollider(name: String?) {
        val pair = colliderMap[name] ?: return
        removeCollider(pair.first)
    }

    fun getColliderName(index: Int): String {
        return colliderNames[index]
    }

    fun getColliderIndex(name: String): Int {
        return colliderMap.get(name)!!.first
    }

    fun contains(name: String): Boolean {
        return colliderMap.containsKey(name)
    }

    private fun hasEnabledLeaf(): Boolean = colliders.any {
        !it.disable() && (it !is LocalComposite<*, *> || it.hasEnabledLeaf())
    }

    override val fastCollider: IAABB<T>?
        get() {
            update()
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var minZ = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            var maxZ = Double.NEGATIVE_INFINITY
            var hasCollider = false
            for (collider in colliders) {
                if (collider.disable()) continue
                val bounds = collider.fastCollider
                if (bounds == null) {
                    if (collider is LocalComposite<*, *> && !collider.hasEnabledLeaf()) continue
                    return null
                }
                val center = bounds.center
                val half = bounds.halfExtents
                minX = kotlin.math.min(minX, center.x - half.x)
                minY = kotlin.math.min(minY, center.y - half.y)
                minZ = kotlin.math.min(minZ, center.z - half.z)
                maxX = kotlin.math.max(maxX, center.x + half.x)
                maxY = kotlin.math.max(maxY, center.y + half.y)
                maxZ = kotlin.math.max(maxZ, center.z + half.z)
                hasCollider = true
            }
            if (!hasCollider) return null
            fastCenter.set((minX + maxX) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0)
            fastExtents.set((maxX - minX) / 2.0, (maxY - minY) / 2.0, (maxZ - minZ) / 2.0)
            return fastBounds
        }

    override fun setDisable(disable: Boolean) {
        this.disable = disable
    }

    override fun disable(): Boolean {
        return disable
    }

    protected fun setPositionDirty() {
        dirty[0] = true
    }

    protected fun setRotationDirty() {
        dirty[1] = true
    }

    override fun update() {
        parent.update()

        if (parent.positionVersion() != version[0] || parent.rotationVersion() != version[1] || dirty[0] || dirty[1]) {
            dirty[0] = false
            dirty[1] = false
            version[0] = parent.positionVersion()
            version[1] = parent.rotationVersion()
            val position = parent.position
            val rotation = parent.rotation
            rotation.transform(localPosition, globalPosition).add(position)
            rotation.mul(localRotation, globalRotation)
            child.publish(globalPosition, globalRotation)
        }
    }
}
