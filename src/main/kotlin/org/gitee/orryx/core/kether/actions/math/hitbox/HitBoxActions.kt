package org.gitee.orryx.core.kether.actions.math.hitbox

import org.gitee.orryx.api.adapters.IVector
import org.gitee.orryx.api.adapters.vector.AbstractVector
import org.gitee.orryx.api.collider.*
import org.gitee.orryx.api.collider.local.ILocalCollider
import org.gitee.orryx.core.kether.actions.math.hitbox.collider.local.*
import org.gitee.orryx.core.targets.ITargetLocation
import org.gitee.orryx.module.wiki.Action
import org.gitee.orryx.module.wiki.Property
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.*
import org.joml.Quaterniond
import org.joml.Vector3d
import org.joml.Vector3dc
import taboolib.common.OpenResult
import org.gitee.orryx.core.collider.*
import org.gitee.orryx.core.container.Container
import org.gitee.orryx.module.wiki.ExecutionThread
import java.util.concurrent.CompletableFuture
import taboolib.common5.cbool
import taboolib.library.kether.QuestReader
import taboolib.module.kether.*

object HitBoxActions {

    init {
        registerProperty(
            colliderProperty(),
            Property.new("Hitbox碰撞箱", "ICollider", "orryx.collider.operator")
                .description("碰撞箱基础接口")
                .addEntry("type", Type.STRING, "碰撞箱类型")
                .addEntry("disable", Type.BOOLEAN, "是否禁用", true),
            ICollider::class.java
        )
        registerProperty(
            sphereProperty(),
            Property.new("Hitbox碰撞箱", "ISphere", "orryx.sphere.operator")
                .description("球体碰撞箱")
                .addEntry("radius", Type.DOUBLE, "半径", true)
                .addEntry("center", Type.VECTOR, "中心点", true),
            ISphere::class.java
        )
        registerProperty(
            aabbProperty(),
            Property.new("Hitbox碰撞箱", "IAABB", "orryx.aabb.operator")
                .description("AABB 碰撞箱")
                .addEntry("halfExtents", Type.VECTOR, "轴半长", true)
                .addEntry("center", Type.VECTOR, "中心点", true)
                .addEntry("min", Type.VECTOR, "最小点")
                .addEntry("max", Type.VECTOR, "最大点"),
            IAABB::class.java
        )
        registerProperty(
            obbProperty(),
            Property.new("Hitbox碰撞箱", "IOBB", "orryx.obb.operator")
                .description("OBB 碰撞箱")
                .addEntry("halfExtents", Type.VECTOR, "轴半长", true)
                .addEntry("center", Type.VECTOR, "中心点", true)
                .addEntry("rotation", Type.QUATERNION, "旋转四元数", true),
            IOBB::class.java
        )
        registerProperty(
            capsuleProperty(),
            Property.new("Hitbox碰撞箱", "ICapsule", "orryx.capsule.operator")
                .description("胶囊体碰撞箱")
                .addEntry("height", Type.DOUBLE, "高度", true)
                .addEntry("radius", Type.DOUBLE, "半径", true)
                .addEntry("center", Type.VECTOR, "中心点", true)
                .addEntry("rotation", Type.QUATERNION, "旋转四元数", true)
                .addEntry("direction", Type.VECTOR, "方向向量"),
            ICapsule::class.java
        )
        registerProperty(
            rayProperty(),
            Property.new("Hitbox碰撞箱", "IRay", "orryx.ray.operator")
                .description("射线碰撞箱")
                .addEntry("length", Type.DOUBLE, "长度", true)
                .addEntry("direction", Type.VECTOR, "方向", true)
                .addEntry("origin", Type.VECTOR, "起点")
                .addEntry("end", Type.VECTOR, "终点"),
            IRay::class.java
        )
        registerProperty(
            compositeProperty(),
            Property.new("Hitbox碰撞箱", "IComposite", "orryx.composite.operator")
                .description("复合碰撞箱")
                .addEntry("count", Type.INT, "子碰撞箱数量"),
            IComposite::class.java
        )
    }

    @KetherParser(["hitbox"], namespace = ORRYX_NAMESPACE, shared = true)
    private fun actionHitbox() = scriptParser(
        Action.new("Hitbox碰撞箱", "创建AABB碰撞箱", "hitbox", true)
            .description("创建AABB碰撞箱")
            .addEntry("aabb标识符", Type.SYMBOL, false, head = "aabb")
            .addEntry("宽度", Type.DOUBLE, false)
            .addEntry("高度", Type.DOUBLE, false)
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "创建胶囊体碰撞箱", "hitbox", true)
            .description("创建胶囊体碰撞箱")
            .addEntry("capsule标识符", Type.SYMBOL, false, head = "capsule")
            .addEntry("半径", Type.DOUBLE, false)
            .addEntry("高度", Type.DOUBLE, false)
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .addEntry("旋转", Type.QUATERNION, true, default = "null", head = "rotate")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "创建OBB碰撞箱", "hitbox", true)
            .description("创建OBB碰撞箱")
            .addEntry("obb标识符", Type.SYMBOL, false, head = "obb")
            .addEntry("宽度", Type.DOUBLE, false)
            .addEntry("长度", Type.DOUBLE, false)
            .addEntry("高度", Type.DOUBLE, false)
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .addEntry("旋转", Type.QUATERNION, true, default = "null", head = "rotate")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "创建射线碰撞箱", "hitbox", true)
            .description("创建射线碰撞箱")
            .addEntry("射线标识符", Type.SYMBOL, false, head = "ray")
            .addEntry("长度", Type.DOUBLE, false)
            .addEntry("方向向量", Type.VECTOR, false, head = "direction")
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "创建球体碰撞箱", "hitbox", true)
            .description("创建球体碰撞箱")
            .addEntry("球体标识符", Type.SYMBOL, false, head = "sphere")
            .addEntry("半径", Type.DOUBLE, false)
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "创建复合体碰撞箱", "hitbox", true)
            .description("创建复合体碰撞箱")
            .addEntry("复合体标识符", Type.SYMBOL, false, head = "composite")
            .addContainerEntry("绑定的目标", true, default = "@self")
            .addEntry("偏移", Type.VECTOR, true, default = "null", head = "offset")
            .addEntry("旋转", Type.QUATERNION, true, default = "null", head = "rotate")
            .result("创建的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "更新碰撞箱", "hitbox", true)
            .description("更新碰撞箱")
            .addEntry("更新标识符", Type.SYMBOL, false, head = "update")
            .addEntry("更新的碰撞箱", Type.HITBOX),
        Action.new("Hitbox碰撞箱", "添加复合体中的碰撞箱", "hitbox", true)
            .description("添加复合体中的碰撞箱")
            .addEntry("添加标识符", Type.SYMBOL, false, head = "add")
            .addEntry("复合体碰撞箱", Type.HITBOX)
            .addEntry("创建碰撞箱", Type.HITBOX)
            .result("添加的碰撞箱索引", Type.INT),
        Action.new("Hitbox碰撞箱", "移除复合体中的碰撞箱", "hitbox", true)
            .description("移除复合体中的碰撞箱")
            .addEntry("移除标识符", Type.SYMBOL, false, head = "remove")
            .addEntry("复合体碰撞箱", Type.HITBOX)
            .addEntry("移除位置的索引", Type.INT)
            .result("是否已删除", Type.BOOLEAN),
        operation("get", "读取从零开始的子碰撞箱", Type.HITBOX)
            .addEntry("索引", Type.INT),
        operation("test", "检测两个碰撞箱是否相交", Type.BOOLEAN)
            .addEntry("另一个碰撞箱", Type.HITBOX),
        operation("targets", "获取命中且存活的实体容器", Type.CONTAINER),
        operation("clear", "清空复合碰撞箱并返回删除数量", Type.INT),
        *CombatShape.entries.map { shape ->
            Action.new("Hitbox碰撞箱", "创建${shape.label}", "hitbox", true)
                .description("创建${shape.label}，局部坐标 +Z 为前方，曲面由子碰撞箱拼合")
                .addEntry("形状", Type.SYMBOL, head = shape.key)
                .apply { shape.dimensions.forEach { addEntry(it, Type.DOUBLE) } }
                .addContainerEntry("绑定目标", true, "@self")
                .addEntry("局部偏移", Type.VECTOR, true, "0,0,0", "offset")
                .addEntry("局部旋转", Type.QUATERNION, true, "null", "rotate")
                .execution(ExecutionThread.MAIN)
                .example("hitbox ${shape.key} ${shape.example}")
                .result("碰撞箱", Type.HITBOX)
        }.toTypedArray()
    ) { reader ->
        reader.switch {
            case("aabb") { create(reader, "aabb", 2) }
            case("capsule") { create(reader, "capsule", 2) }
            case("obb") { create(reader, "obb", 3) }
            case("ray") { create(reader, "ray", 1) }
            case("sphere") { create(reader, "sphere", 1) }
            case("composite") { create(reader, "composite", 0) }
            for (shape in CombatShape.entries) {
                case(shape.key) { create(reader, shape.key, shape.dimensions.size, shape) }
            }
            case("update") { edit(reader, "update") }
            case("add") { edit(reader, "add") }
            case("remove") { edit(reader, "remove") }
            case("get") { edit(reader, "get") }
            case("test") { edit(reader, "test") }
            case("targets") { edit(reader, "targets") }
            case("clear") { edit(reader, "clear") }
        }
    }

    private fun operation(key: String, label: String, result: Type): Action =
        Action.new("Hitbox碰撞箱", label, "hitbox", true)
            .description(label)
            .addEntry("操作", Type.SYMBOL, head = key)
            .addEntry("碰撞箱", Type.HITBOX)
            .execution(ExecutionThread.MAIN)
            .result(label, result)

    private fun create(reader: QuestReader, key: String, count: Int, shape: CombatShape? = null): ScriptAction<Any?> {
        val dimensions = List(count) { reader.nextParsedAction() }
        val direction = if (key == "ray") reader.nextHeadActionOrNull("direction") ?: reader.nextParsedAction() else null
        val they = reader.nextTheyContainerOrNull()
        val offset = reader.nextHeadActionOrNull("offset")
        val rotate = reader.nextHeadActionOrNull("rotate")
        return actionFuture { future ->
            val values = ArrayList<Double>(count)
            var chain = CompletableFuture.completedFuture(Unit)
            for (argument in dimensions) {
                chain = chain.thenCompose {
                    run(argument).thenApply { value ->
                        val number = value.toString().toDoubleOrNull()
                        require(number != null && number.isFinite() && number >= 0) { "hitbox $key 尺寸不合法，收到 $value" }
                        values.add(number)
                        Unit
                    }
                }
            }
            val args = arrayOfNulls<Any>(3)
            listOf(direction, offset, rotate).forEachIndexed { index, argument ->
                if (argument != null) chain = chain.thenCompose {
                    run(argument).thenApply { args[index] = it }
                }
            }
            chain.thenComposeMain {
                containerOrSelf(they) { it.firstInstanceOrNull<ITargetLocation<*>>() }
            }.thenApplyMain { target ->
                val parent = requireNotNull(target) { "hitbox $key 缺少绑定目标" }.coordinateConverter()
                val shift = if (offset == null) Vector3d() else requireNotNull(valueToVector3d(args[1])) { "offset 需要向量" }
                require(shift.isFinite) { "偏移必须有限" }
                val rotation = if (rotate == null) Quaterniond() else Quaterniond(args[2] as? Quaterniond ?: error("rotate 需要四元数"))
                require(rotation.lengthSquared().let { it.isFinite() && it > 1e-12 }) { "旋转四元数无效" }
                rotation.normalize()
                when (key) {
                    "aabb" -> LocalAABB<ITargetLocation<*>>(shift, Vector3d(values[0], values[1], values[0]).mul(0.5), parent)
                    "capsule" -> LocalCapsule<ITargetLocation<*>>(values[1], values[0], shift, rotation, parent)
                    "obb" -> LocalOBB<ITargetLocation<*>>(Vector3d(values[1], values[2], values[0]).mul(0.5), shift, rotation, parent)
                    "sphere" -> LocalSphere<ITargetLocation<*>>(shift, values[0], parent)
                    "ray" -> {
                        val axis = requireNotNull(valueToVector3d(args[0])) { "direction 需要向量" }
                        require(axis.lengthSquared().let { it.isFinite() && it > 1e-12 }) { "射线方向不能为空" }
                        LocalRay<ITargetLocation<*>>(shift, axis.normalize(), values[0], parent)
                    }
                    "composite" -> ShapeGroup(shift, rotation, parent)
                    else -> checkNotNull(shape).create(parent, shift, rotation, values)
                }
            }.completeInto(future)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun edit(reader: QuestReader, operation: String): ScriptAction<Any?> {
        val first = reader.nextParsedAction()
        val second = if (operation in listOf("add", "test", "get", "remove")) reader.nextParsedAction() else null
        return actionFuture { future ->
            run(first).thenCompose { a ->
                val box = a as? ILocalCollider<*> ?: error("hitbox $operation 需要碰撞箱")
                val next = if (second == null) CompletableFuture.completedFuture(null) else run(second)
                next.thenApplyMain { b ->
                    when (operation) {
                        "update" -> box.update()
                        "targets" -> {
                            val world = box.boundWorld() ?: script().getParameter().origin?.world
                            Container().apply { if (world != null) addAll(box.livingTargets(world)) }
                        }
                        "test" -> {
                            val other = b as? ICollider<*> ?: error("hitbox test 缺少第二个碰撞箱")
                            val world = box.boundWorld()
                            val otherWorld = other.boundWorld()
                            (world == null || otherWorld == null || world == otherWorld) && colliding(box, other)
                        }
                        else -> {
                            val group = box as? ShapeGroup ?: error("hitbox $operation 需要复合碰撞箱")
                            when (operation) {
                                "add" -> {
                                    val child = b as? ILocalCollider<*> ?: error("hitbox add 需要子碰撞箱")
                                    group.appendCopy(child)
                                }
                                "clear" -> group.collidersCount.also { count ->
                                    for (i in count - 1 downTo 0) group.removeCollider(i)
                                }
                                else -> {
                                    val index = b.toString().toIntOrNull() ?: error("索引必须为整数")
                                    val exists = index in 0 until group.collidersCount
                                    if (operation == "get") {
                                        if (exists) group.getCollider(index) else null
                                    } else {
                                        if (exists) group.removeCollider(index)
                                        exists
                                    }
                                }
                            }
                        }
                    }
                }
            }.completeInto(future)
        }
    }

    private fun valueToVector3d(value: Any?): Vector3d? {
        return when (value) {
            is IVector -> Vector3d(value.joml)
            is Vector3dc -> Vector3d(value)
            is org.bukkit.util.Vector -> Vector3d(value.x, value.y, value.z)
            is ITargetLocation<*> -> value.location.let { Vector3d(it.x, it.y, it.z) }
            is String -> value.parseVector()?.joml?.let { Vector3d(it) }
            else -> null
        }
    }

    private fun Vector3d.toAbstract() = AbstractVector(x, y, z)

    private fun colliderProperty() = object : ScriptProperty<ICollider<*>>("orryx.collider.operator") {

        override fun read(instance: ICollider<*>, key: String): OpenResult {
            return when (key) {
                "type" -> OpenResult.successful(instance.type.name)
                "disable" -> OpenResult.successful(instance.disable())
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: ICollider<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "disable" -> {
                    instance.setDisable(value.cbool)
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun sphereProperty() = object : ScriptProperty<ISphere<*>>("orryx.sphere.operator") {

        override fun read(instance: ISphere<*>, key: String): OpenResult {
            return when (key) {
                "radius" -> OpenResult.successful(instance.radius)
                "center" -> OpenResult.successful(instance.center.toAbstract())
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: ISphere<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "radius" -> {
                    instance.radius = value.toString().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                        ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "center" -> {
                    instance.center = valueToVector3d(value)?.takeIf { it.isFinite } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun aabbProperty() = object : ScriptProperty<IAABB<*>>("orryx.aabb.operator") {

        override fun read(instance: IAABB<*>, key: String): OpenResult {
            return when (key) {
                "halfExtents" -> OpenResult.successful(instance.halfExtents.toAbstract())
                "center" -> OpenResult.successful(instance.center.toAbstract())
                "min" -> OpenResult.successful(instance.min.toAbstract())
                "max" -> OpenResult.successful(instance.max.toAbstract())
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: IAABB<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "halfExtents" -> {
                    instance.halfExtents = valueToVector3d(value)?.takeIf {
                        it.isFinite && it.x >= 0 && it.y >= 0 && it.z >= 0
                    } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "center" -> {
                    instance.center = valueToVector3d(value)?.takeIf { it.isFinite } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun obbProperty() = object : ScriptProperty<IOBB<*>>("orryx.obb.operator") {

        override fun read(instance: IOBB<*>, key: String): OpenResult {
            return when (key) {
                "halfExtents" -> OpenResult.successful(instance.halfExtents.toAbstract())
                "center" -> OpenResult.successful(instance.center.toAbstract())
                "rotation" -> OpenResult.successful(instance.rotation)
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: IOBB<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "halfExtents" -> {
                    instance.halfExtents = valueToVector3d(value)?.takeIf {
                        it.isFinite && it.x >= 0 && it.y >= 0 && it.z >= 0
                    } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "center" -> {
                    instance.center = valueToVector3d(value)?.takeIf { it.isFinite } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "rotation" -> {
                    if (value !is Quaterniond || value.lengthSquared() !in 1e-12..Double.MAX_VALUE) return OpenResult.failed()
                    instance.rotation = Quaterniond(value).normalize()
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun capsuleProperty() = object : ScriptProperty<ICapsule<*>>("orryx.capsule.operator") {

        override fun read(instance: ICapsule<*>, key: String): OpenResult {
            return when (key) {
                "height" -> OpenResult.successful(instance.height)
                "radius" -> OpenResult.successful(instance.radius)
                "center" -> OpenResult.successful(instance.center.toAbstract())
                "rotation" -> OpenResult.successful(instance.rotation)
                "direction" -> OpenResult.successful(instance.direction.toAbstract())
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: ICapsule<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "height" -> {
                    instance.height = value.toString().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                        ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "radius" -> {
                    instance.radius = value.toString().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                        ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "center" -> {
                    instance.center = valueToVector3d(value)?.takeIf { it.isFinite } ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "rotation" -> {
                    if (value !is Quaterniond || value.lengthSquared() !in 1e-12..Double.MAX_VALUE) return OpenResult.failed()
                    instance.rotation = Quaterniond(value).normalize()
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun rayProperty() = object : ScriptProperty<IRay<*>>("orryx.ray.operator") {

        override fun read(instance: IRay<*>, key: String): OpenResult {
            return when (key) {
                "length" -> OpenResult.successful(instance.length)
                "direction" -> OpenResult.successful(instance.direction.toAbstract())
                "origin" -> OpenResult.successful(instance.origin.toAbstract())
                "end" -> OpenResult.successful(instance.end.toAbstract())
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: IRay<*>, key: String, value: Any?): OpenResult {
            return when (key) {
                "length" -> {
                    instance.length = value.toString().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                        ?: return OpenResult.failed()
                    OpenResult.successful()
                }
                "direction" -> {
                    val direction = valueToVector3d(value) ?: return OpenResult.failed()
                    if (direction.lengthSquared() !in 1e-12..Double.MAX_VALUE) return OpenResult.failed()
                    instance.direction = direction.normalize()
                    OpenResult.successful()
                }
                else -> OpenResult.failed()
            }
        }
    }

    private fun compositeProperty() = object : ScriptProperty<IComposite<*, *>>("orryx.composite.operator") {

        override fun read(instance: IComposite<*, *>, key: String): OpenResult {
            return when (key) {
                "count" -> OpenResult.successful(instance.collidersCount)
                else -> OpenResult.failed()
            }
        }

        override fun write(instance: IComposite<*, *>, key: String, value: Any?): OpenResult {
            return OpenResult.failed()
        }
    }
}
