package org.gitee.orryx.dao.cache

import org.gitee.orryx.dao.pojo.PlayerJobPO
import org.gitee.orryx.dao.pojo.PlayerKeySettingPO
import org.gitee.orryx.dao.pojo.PlayerProfilePO
import org.gitee.orryx.dao.pojo.PlayerSkillPO
import java.util.UUID
import java.util.concurrent.CompletableFuture

/** 依赖共享存储。读请求直接回源，持久化完成后只广播缓存失效消息。 */
internal class BrokerManager(private val broker: InvalidationBroker) : ISyncCacheManager by DisableManager() {
    override fun closeAsync() = broker.closeAsync()

    override fun savePlayerProfileAsync(player: UUID, playerProfilePO: PlayerProfilePO) = broker.publish(player)
    override fun savePlayerJobAsync(player: UUID, playerJobPO: PlayerJobPO) = broker.publish(player)
    override fun savePlayerSkillAsync(player: UUID, playerSkillPO: PlayerSkillPO) = broker.publish(player)
    override fun savePlayerKeySettingAsync(player: UUID, playerKeySettingPO: PlayerKeySettingPO) = broker.publish(player)
    override fun removePlayerProfileAsync(player: UUID) = broker.publish(player)
    override fun removePlayerJobAsync(player: UUID, id: Int, job: String) = broker.publish(player)
    override fun removePlayerSkillAsync(player: UUID, id: Int, job: String, skill: String) = broker.publish(player)
    override fun removePlayerKeySettingAsync(player: UUID) = broker.publish(player)

    override fun savePlayerProfile(player: UUID, playerProfilePO: PlayerProfilePO) = notifyChange(player)
    override fun savePlayerJob(player: UUID, playerJobPO: PlayerJobPO) = notifyChange(player)
    override fun savePlayerSkill(player: UUID, playerSkillPO: PlayerSkillPO) = notifyChange(player)
    override fun savePlayerKeySetting(player: UUID, playerKeySettingPO: PlayerKeySettingPO) = notifyChange(player)
    override fun removePlayerProfile(player: UUID) = notifyChange(player)
    override fun removePlayerJob(player: UUID, id: Int, job: String) = notifyChange(player)
    override fun removePlayerSkill(player: UUID, id: Int, job: String, skill: String) = notifyChange(player)
    override fun removePlayerKeySetting(player: UUID) = notifyChange(player)

    private fun notifyChange(player: UUID) {
        broker.publish(player).whenComplete { _, failure -> failure?.printStackTrace() }
    }
}

internal interface InvalidationBroker {
    fun publish(player: UUID): CompletableFuture<Unit>
    fun closeAsync(): CompletableFuture<Unit>
}

internal class InvalidationMessages(private val source: UUID = UUID.randomUUID()) {
    fun encode(player: UUID): String = "$source:$player"

    fun fromPeer(message: String): UUID? {
        if (message.length != 73 || message[36] != ':') return null
        val sender = parse(message.substring(0, 36)) ?: return null
        if (sender == source) return null
        return parse(message.substring(37))
    }

    private fun parse(value: String): UUID? = try {
        UUID.fromString(value).takeIf { it.toString() == value }
    } catch (_: IllegalArgumentException) {
        null
    }
}
