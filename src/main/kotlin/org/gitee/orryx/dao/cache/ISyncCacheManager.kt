package org.gitee.orryx.dao.cache

import com.gitee.redischannel.api.events.ClientStartEvent
import com.gitee.redischannel.api.events.ClientStopEvent
import org.gitee.orryx.compat.CompatGuard
import org.gitee.orryx.utils.RedisChannelPlugin
import org.gitee.orryx.utils.runOnMainThread
import taboolib.common.platform.function.warning
import org.gitee.orryx.api.Orryx
import org.gitee.orryx.core.reload.Reload
import org.gitee.orryx.dao.pojo.PlayerJobPO
import org.gitee.orryx.dao.pojo.PlayerKeySettingPO
import org.gitee.orryx.dao.pojo.PlayerProfilePO
import org.gitee.orryx.dao.pojo.PlayerSkillPO
import org.gitee.orryx.utils.consoleMessage
import org.gitee.orryx.utils.ioFuture
import taboolib.common.LifeCycle
import taboolib.common.platform.Awake
import taboolib.common.platform.Ghost
import taboolib.common.platform.event.SubscribeEvent
import taboolib.common.util.unsafeLazy
import taboolib.module.chat.colored
import java.util.*
import java.util.concurrent.CompletableFuture

/**
 * 同步缓存管理接口。
 *
 * 用于跨服缓存读取与回写玩家相关数据。
 */
interface ISyncCacheManager {

    companion object {

        private val type
            get() = Orryx.config.getString("CacheManager", "DISABLE")!!.uppercase()

        private val lazy by unsafeLazy { type }

        @Volatile
        internal lateinit var INSTANCE: ISyncCacheManager

        @Ghost
        @SubscribeEvent
        private fun loadCache(e: ClientStartEvent) {
            connect(e.cluster)
        }

        @Ghost
        @SubscribeEvent
        private fun stopCache(@Suppress("UNUSED_PARAMETER") e: ClientStopEvent) {
            if (lazy == "DISABLE" || !::INSTANCE.isInitialized) return
            val previous = INSTANCE
            INSTANCE = DisableManager()
            previous.closeAsync().whenComplete { _, error -> error?.printStackTrace() }
        }

        private fun connect(cluster: Boolean) {
            when (lazy) {
                "REDIS" -> {
                    INSTANCE = if (cluster) ClusterRedisManager() else RedisManager()
                    consoleMessage("&e┣&7已选择 Redis 缓存 &a√".colored())
                }
                "BROKER" -> {
                    if (::INSTANCE.isInitialized && INSTANCE is BrokerManager) return
                    val channel = Orryx.config.getString("BrokerChannel")?.trim()?.takeIf { it.isNotEmpty() }
                        ?: "orryx:cache:invalidate:v1"
                    val broker = RedisInvalidationBroker(channel, cluster)
                    val manager = BrokerManager(broker)
                    INSTANCE = manager
                    broker.subscribe().whenComplete { _, failure ->
                        runOnMainThread {
                            if (INSTANCE !== manager) return@runOnMainThread
                            if (failure == null) {
                                consoleMessage("&e┣&7已订阅 Broker 缓存失效通知 &a√".colored())
                            } else {
                                INSTANCE = DisableManager()
                                manager.closeAsync().whenComplete { _, error -> error?.printStackTrace() }
                                warning("Broker 订阅失败，已回退到本地缓存 ${failure.message}")
                            }
                        }
                    }
                }
            }
        }

        @Awake(LifeCycle.ENABLE)
        private fun enable() {
            if (::INSTANCE.isInitialized && INSTANCE !is DisableManager) return
            INSTANCE = DisableManager()
            when (lazy) {
                "REDIS", "BROKER" -> {
                    val cluster = if (RedisChannelPlugin.isEnabled) {
                        CompatGuard.linkageFallback("RedisChannel", { null }) { runningRedisClusterMode() }
                    } else null
                    if (cluster != null) connect(cluster)
                    else consoleMessage("&e┣&7RedisChannel 未就绪，临时使用本地缓存 &6*".colored())
                }
                "DISABLE" -> consoleMessage("&e┣&7已关闭跨服同步缓存 &a√".colored())
                else -> error("未知的缓存数据库类型: $lazy")
            }
        }

        @Reload(1)
        private fun load() {
            if (type != lazy) {
                consoleMessage(("&e┣&6请勿在运行时修改缓存选择 &4×").colored())
            }
        }
    }

    /**
     * 异步关闭当前缓存客户端持有的资源；外部托管客户端可直接完成。
     */
    fun closeAsync(): CompletableFuture<Unit> = CompletableFuture.completedFuture(Unit)

    /**
     * 从缓存获取玩家数据
     *
     * 如果数据不存在将自动从storage中调用并保存到缓存
     * @param player 玩家的UUID
     * @return 玩家数据
     * */
    fun getPlayerProfile(player: UUID): CompletableFuture<PlayerProfilePO>

    /**
     * 从缓存获取职业数据
     *
     * 如果数据不存在将自动从storage中调用并保存到缓存
     * @param player 玩家的UUID
     * @param id 玩家的ID
     * @param job 获取的职业
     * @return 职业数据
     * */
    fun getPlayerJob(player: UUID, id: Int, job: String): CompletableFuture<PlayerJobPO?>

    /**
     * 从缓存获取技能数据
     *
     * 如果数据不存在将自动从storage中调用并保存到缓存
     * @param player 玩家的UUID
     * @param id 玩家的ID
     * @param job 获取的职业
     * @param skill 获取的技能
     * @return 技能数据
     * */
    fun getPlayerSkill(player: UUID, id: Int, job: String, skill: String): CompletableFuture<PlayerSkillPO?>

    /**
     * 从缓存获取按键数据
     *
     * 如果数据不存在将自动从storage中调用并保存到缓存
     * @param player 玩家的UUID
     * @param id 玩家的ID
     * @return 按键数据
     * */
    fun getPlayerKeySetting(player: UUID, id: Int): CompletableFuture<PlayerKeySettingPO?>

    /**
     * 保存玩家数据到缓存
     * @param player 玩家的UUID
     * @param playerProfilePO 玩家数据
     * */
    fun savePlayerProfileAsync(player: UUID, playerProfilePO: PlayerProfilePO): CompletableFuture<Unit> = ioFuture {
        savePlayerProfile(player, playerProfilePO)
    }

    fun savePlayerProfile(player: UUID, playerProfilePO: PlayerProfilePO)

    /**
     * 保存职业数据到缓存
     * @param player 玩家的UUID
     * @param playerJobPO 职业数据
     * */
    fun savePlayerJobAsync(player: UUID, playerJobPO: PlayerJobPO): CompletableFuture<Unit> = ioFuture {
        savePlayerJob(player, playerJobPO)
    }

    fun savePlayerJob(player: UUID, playerJobPO: PlayerJobPO)

    /**
     * 保存技能数据到缓存
     * @param player 玩家的UUID
     * @param playerSkillPO 技能数据
     * */
    fun savePlayerSkillAsync(player: UUID, playerSkillPO: PlayerSkillPO): CompletableFuture<Unit> = ioFuture {
        savePlayerSkill(player, playerSkillPO)
    }

    fun savePlayerSkill(player: UUID, playerSkillPO: PlayerSkillPO)

    /**
     * 保存按键数据到缓存
     * @param player 玩家的UUID
     * @param playerKeySettingPO 按键数据
     * */
    fun savePlayerKeySettingAsync(player: UUID, playerKeySettingPO: PlayerKeySettingPO): CompletableFuture<Unit> = ioFuture {
        savePlayerKeySetting(player, playerKeySettingPO)
    }

    fun savePlayerKeySetting(player: UUID, playerKeySettingPO: PlayerKeySettingPO)

    /**
     * 删除缓存中的玩家数据
     * @param player 玩家的UUID
     * */
    fun removePlayerProfileAsync(player: UUID): CompletableFuture<Unit> = ioFuture {
        removePlayerProfile(player)
    }

    fun removePlayerProfile(player: UUID)

    /**
     * 删除缓存中的职业数据
     * @param player 玩家的UUID
     * @param job 职业键名
     * */
    fun removePlayerJobAsync(player: UUID, id: Int, job: String): CompletableFuture<Unit> = ioFuture {
        removePlayerJob(player, id, job)
    }

    fun removePlayerJob(player: UUID, id: Int, job: String)

    /**
     * 删除缓存中的技能数据
     * @param player 玩家的UUID
     * @param job 职业键名
     * @param skill 技能键名
     * */
    fun removePlayerSkillAsync(player: UUID, id: Int, job: String, skill: String): CompletableFuture<Unit> = ioFuture {
        removePlayerSkill(player, id, job, skill)
    }

    fun removePlayerSkill(player: UUID, id: Int, job: String, skill: String)

    /**
     * 删除缓存中的按键数据
     * @param player 玩家的UUID
     * */
    fun removePlayerKeySettingAsync(player: UUID): CompletableFuture<Unit> = ioFuture {
        removePlayerKeySetting(player)
    }

    fun removePlayerKeySetting(player: UUID)

}
