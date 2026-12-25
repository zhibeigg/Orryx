package org.gitee.orryx.core.kether

import org.gitee.orryx.api.OrryxAPI
import org.gitee.orryx.utils.getBytes
import org.gitee.orryx.utils.orryxEnvironmentNamespaces
import taboolib.module.kether.Script
import taboolib.module.kether.ScriptService

/** 配置里的脚本必须编译成功才能进入运行版本。 */
internal fun compileScript(id: String, action: String): Script {
    return try {
        OrryxAPI.ketherScriptLoader.load(ScriptService, id, getBytes(action), orryxEnvironmentNamespaces)
    } catch (failure: Exception) {
        throw IllegalArgumentException("Kether 脚本 $id 编译失败，${failure.message}", failure)
    }
}
