package org.gitee.orryx.core.collider

import org.bukkit.World
import org.gitee.orryx.api.collider.ICollider
import org.gitee.orryx.api.collider.IComposite
import org.gitee.orryx.api.collider.local.*
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.local.*
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.core.message.collider.ColliderWireCodec
import org.joml.Quaterniond
import org.joml.Vector3d
import java.util.Collections
import java.util.IdentityHashMap

internal typealias Shape = ILocalCollider<ITargetLocation<*>>
internal typealias ShapeGroup = LocalComposite<ITargetLocation<*>, Shape>

/** 共享叶节点合法，沿同一条路径回到父节点会导致包围盒和序列化无限递归。 */
internal fun requireAcyclic(parent: IComposite<*, *>, child: ICollider<*>) {
    if (child !is IComposite<*, *>) return
    val visiting = Collections.newSetFromMap(IdentityHashMap<ICollider<*>, Boolean>())
    fun visit(node: IComposite<*, *>) {
        require(node !== parent && visiting.add(node)) { "复合碰撞箱不能循环引用" }
        for (index in 0 until node.collidersCount) {
            val nested = node.getCollider(index)
            if (nested is IComposite<*, *>) visit(nested)
        }
        visiting.remove(node)
    }
    visit(child)
}

/** 在克隆前检查整棵脚本碰撞树，包含通过 get 取得的嵌套父节点。 */
internal fun ShapeGroup.appendCopy(child: ILocalCollider<*>): Int {
    var root: LocalComposite<*, *> = this
    while (true) {
        val converter = root.parent as? LocalCompositeCoordinateConverter ?: break
        root = converter.composite
    }
    var checked = false
    var nodes = 0
    fun check(node: ICollider<*>, depth: Int, inserting: Boolean) {
        require(++nodes <= ColliderWireCodec.MAX_COLLIDER_NODES) { "复合碰撞箱最多 200 个节点" }
        if (inserting) require(node !== this) { "复合碰撞箱不能循环引用" }
        if (node !is IComposite<*, *>) return
        require(depth < ColliderWireCodec.MAX_COMPOSITE_DEPTH) { "复合碰撞箱最多嵌套 3 层" }
        val count = node.collidersCount + if (node === this) 1 else 0
        require(count <= ColliderWireCodec.MAX_COMPOSITE_CHILDREN) { "复合碰撞箱最多 50 个子节点" }
        for (index in 0 until node.collidersCount) check(node.getCollider(index), depth + 1, inserting)
        if (node === this) {
            checked = true
            check(child, depth + 1, true)
        }
    }
    check(root, 0, false)
    // 已从父节点移除的子形状依然可以独立编辑。
    if (!checked) {
        nodes = 0
        check(this, 0, false)
    }
    addCollider(child.copyFor(converter))
    return collidersCount - 1
}

/** 克隆局部几何而非共享可变向量。用于复合体接入子形状和无实体投射物重新绑定。 */
internal fun ILocalCollider<*>.copyFor(parent: ICoordinateConverter): Shape {
    val copy: Shape = when (this) {
        is ILocalAABB<*> -> LocalAABB(Vector3d(localCenter), Vector3d(halfExtents), parent)
        is ILocalOBB<*> -> LocalOBB(Vector3d(halfExtents), Vector3d(localCenter), Quaterniond(localRotation), parent)
        is ILocalSphere<*> -> LocalSphere(Vector3d(localCenter), radius, parent)
        is ILocalCapsule<*> -> LocalCapsule(height, radius, Vector3d(localCenter), Quaterniond(localRotation), parent)
        is ILocalRay<*> -> LocalRay(Vector3d(localOrigin), Vector3d(localDirection), length, parent)
        is ILocalComposite<*, *> -> {
            val group = ShapeGroup(Vector3d(localPosition), Quaterniond(localRotation), parent)
            for (index in 0 until collidersCount) {
                val child = getCollider(index).copyFor(group.converter)
                if (this is LocalComposite<*, *>) group.addCollider(getColliderName(index), child)
                else group.addCollider(child)
            }
            group
        }
        is None -> None()
        else -> error("无法重新绑定碰撞箱 ${this.javaClass.name}")
    }
    copy.setDisable(disable())
    return copy
}

internal fun ICollider<*>.boundWorld(): World? {
    val converter = when (this) {
        is LocalAABB<*> -> parent
        is LocalOBB<*> -> parent
        is LocalSphere<*> -> parent
        is LocalCapsule<*> -> parent
        is LocalRay<*> -> parent
        is LocalComposite<*, *> -> parent
        else -> null
    }
    return when (converter) {
        is TargetCoordinateConverter -> converter.target.world
        is LocalCompositeCoordinateConverter -> converter.composite.boundWorld()
        else -> null
    }
}
