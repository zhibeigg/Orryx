package org.gitee.orryx.core.kether.actions.game.projectile

import org.gitee.orryx.core.kether.ScriptManager.addOrryxCloseable
import org.gitee.orryx.api.collider.local.ILocalCollider
import org.gitee.orryx.core.targets.ITargetLocation
import taboolib.common5.cbool
import taboolib.common5.clong
import java.util.concurrent.CompletableFuture
import org.gitee.orryx.module.wiki.Action
import org.gitee.orryx.module.wiki.Type
import org.gitee.orryx.utils.*
import taboolib.module.kether.*

object ProjectileAction {

    @KetherParser(["projectile"], namespace = ORRYX_NAMESPACE, shared = true)
    private fun actionLookAt() = scriptParser(
        Action.new("Projectile抛射物", "生成投射物", "projectile", true)
            .description("生成投射物，命中时提供 @hitType、@hitLocation、@hitBlock 或 @hitEntity")
            .addEntry("抛射物类型", Type.SYMBOL, head = "none/entity/ady/bukkit")
            .addEntry("下一Tick前进的方向", Type.VECTOR, false)
            .addEntry("碰撞箱", Type.HITBOX, false)
            .addEntry("碰撞时执行", Type.ANY, true, head = "onHit")
            .addEntry("每周期执行", Type.ANY, true, head = "onPeriod")
            .addEntry("周期", Type.LONG, true, "1", head = "period/p")
            .addEntry("存活时间", Type.LONG, true, "0", head = "timeout/t")
            .addEntry("是否与实体碰撞", Type.BOOLEAN, true, "true", head = "hitEntity/he")
            .addEntry("是否与方块碰撞", Type.BOOLEAN, true, "false", head = "hitBlock/hb")
            .addEntry("是否可以穿透方块", Type.BOOLEAN, true, "false", head = "through/th")
            .addEntry("向附近玩家同步碰撞箱", Type.BOOLEAN, true, "false", head = "syncClient/sync")
            .addContainerEntry("生成位置", optional = true, default = "@self")
            .result("抛射物", Type.TARGET)
    ) {
        val type = Projectile.ProjectileType.parseIgnoreCase(it.nextToken())
        val vector = it.nextParsedAction()
        val hitbox = it.nextParsedAction()
        val onHit = it.nextHeadActionOrNull("onHit")
        val onPeriod = it.nextHeadActionOrNull("onPeriod")
        val period = it.nextHeadAction("period", "p", def = 1)
        val timeout = it.nextHeadAction("timeout", "t", def = 0)
        val hitEntity = it.nextHeadAction("hitEntity", "he", def = true)
        val hitBlock = it.nextHeadAction("hitBlock", "hb", def = false)
        val through = it.nextHeadAction("through", "th", def = false)
        val sync = it.nextHeadAction("syncClient", "sync", def = false)
        val they = it.nextTheyContainerOrNull()

        actionFuture { future ->
            val options = listOf(period, timeout, hitEntity, hitBlock, through, sync)
            val values = arrayOfNulls<Any>(options.size)
            run(hitbox).thenCompose { raw ->
                val shape = raw as? ILocalCollider<*> ?: error("projectile 需要局部碰撞箱")
                var chain = CompletableFuture.completedFuture(Unit)
                options.forEachIndexed { index, action ->
                    chain = chain.thenCompose { run(action).thenApply { values[index] = it } }
                }
                chain.thenComposeMain {
                    containerOrSelf(they) { it.firstInstance<ITargetLocation<*>>() }
                }.thenApplyMain { target ->
                    val projectile = Projectile(
                        type = type,
                        period = values[0].clong,
                        timeout = values[1].clong,
                        parent = target,
                        hitbox = shape,
                        vector = vector,
                        onHit = onHit,
                        onPeriod = onPeriod,
                        hitEntity = values[2].cbool,
                        hitBlock = values[3].cbool,
                        through = values[4].cbool,
                    )
                    projectile.isSyncClient = values[5].cbool
                    addOrryxCloseable(projectile.removed) { runOnMainThread { projectile.remove() } }
                    projectile.start(this)
                    projectile
                }
            }.completeInto(future)
        }
    }
}
