package org.gitee.orryx.module.experience

import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerExpChangeEvent
import org.gitee.orryx.api.Orryx
import org.gitee.orryx.api.events.player.job.OrryxPlayerJobChangeEvents
import org.gitee.orryx.api.events.player.job.OrryxPlayerJobExperienceEvents
import org.gitee.orryx.core.job.IPlayerJob
import org.gitee.orryx.core.reload.RuntimeLoader
import org.gitee.orryx.utils.job
import taboolib.common.platform.event.EventPriority
import taboolib.common.platform.event.SubscribeEvent
import taboolib.common.platform.function.submit
import taboolib.common5.cfloat
import taboolib.module.configuration.util.ReloadAwareLazy

object ExperienceLoaderManager {

    private val syncExperience by ReloadAwareLazy(Orryx.config) { Orryx.config.getBoolean("SyncExperience", true) }

    internal fun getExperience(key: String): IExperience? {
        return RuntimeLoader.current.experiences[key]
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    private fun expChange(e: PlayerExpChangeEvent) {
        if (!syncExperience) return
        e.player.job {
            it.giveExperience(e.amount)
        }
    }

    @SubscribeEvent
    private fun orExpUp(e: OrryxPlayerJobExperienceEvents.Up.Post) {
        submit {
            sync(e.player, e.job)
        }
    }

    @SubscribeEvent
    private fun orExpDown(e: OrryxPlayerJobExperienceEvents.Down.Post) {
        submit {
            sync(e.player, e.job)
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR)
    private fun changeJob(e: OrryxPlayerJobChangeEvents.Post) {
        sync(e.player, e.job)
    }

    private fun sync(player: Player, job: IPlayerJob) {
        if (!syncExperience) return
        player.level = job.level
        if (job.maxExperienceOfLevel == 0) {
            player.exp = 0.0f
        } else {
            player.exp = (job.experienceOfLevel.cfloat / job.maxExperienceOfLevel.cfloat).coerceIn(0.0f, 1.0f)
        }
    }
}
