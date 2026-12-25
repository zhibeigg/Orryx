package org.gitee.orryx.module.wiki

/** 在平台注册期间收集元数据。文档生成器与脚本执行器共享注册结果，互不管理生命周期。 */
internal object ScriptMetadata {
    val actions = mutableListOf<Action>()
    val selectors = mutableListOf<Selector>()
    val triggers = mutableListOf<Trigger>()
    val properties = mutableListOf<Property>()
}
