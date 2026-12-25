package org.gitee.orryx.core.job

import org.gitee.orryx.core.reload.RuntimeLoader

object JobLoaderManager {
    internal fun getJobLoader(job: String): IJob? = RuntimeLoader.current.jobs[job]

    internal fun getAllJobLoaders(): Map<String, IJob> = RuntimeLoader.current.jobs
}
