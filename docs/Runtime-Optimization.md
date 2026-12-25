# Orryx 运行时优化与升级检查

## 升级前检查

沿用现有 YAML 目录、技能 ID、命令和公开 API。原有配置文件不会自动改写。更新插件前建议在测试服复制现有配置，执行一次 `/or reload`，重点检查同一配置目录下重名的文件、职业引用的技能和经验配置，以及预设里的 Kether 语法。

| 场景 | 行为 |
| --- | --- |
| 启动时某个技能文件无法加载 | 输出文件和原因，跳过该文件，继续加载其他有效条目。职业引用缺失时也会给出警告 |
| 在线重载被插件事件或技能事件取消 | 命令报告取消，保留当前运行数据 |
| 加载技能、职业、经验、按键、选择器预设、状态、控制器或中转站失败 | 拒绝切换核心配置，保留上一版运行数据和中转站监听器 |
| 中转站所需的可选触发器未注册 | 输出警告并跳过对应监听器，允许多台服务器共用配置 |
| 核心配置切换后的扩展回调失败 | 报告出错的回调。已经生效的核心配置和外部插件的副作用可能保留 |

核心重载通过主线程执行。新配置在独立索引中构建，技能主脚本、扩展脚本、中转站和选择器预设在加载时编译。脚本中的动态变量和运行条件仍需要在实际施法时检查。注入的配置对象继续保留原引用，回调失败时按相反顺序尝试恢复内容。第三方注册钩子、UI、AI 和外部服务不在统一回滚范围内。

配置重载后，等待中的施法可能被取消。已经扣费但未能启动脚本的请求会进入补偿流程。调用方应使用 `castAsync` 或 `tryCastSkill` 获取结果，并处理异常完成。玩家未获得技能时，`tryCastSkill` 正常返回空结果。脚本成功启动后，脚本后续的运行错误仍由脚本系统处理。

## 选择器

在 `plugins/Orryx/selectors.yml` 中可以加入以下预设。

```yaml
nearby:
  Actions: |-
    container they "@range 5 !@self !@type ARMOR_STAND @sort near @amount 3 take"
```

玩家脚本可以使用 `selector preset "nearby"` 取得容器。反选推荐使用 `!@type`，同时兼容旧示例中的 `@!type`。如果旧示例含有未注册的 `@their` 并且希望排除施法者，请改用 `!@self`。队伍过滤 `!@team` 依赖 DungeonPlus。

- 表达式缓存最多保留 1,024 条，访问后 10 分钟过期。长度超过 2,048 的表达式仍能解析，直接跳过缓存。每次执行都会重新读取实体和脚本上下文。
- `@nearest` 按原点到实体位置的距离选取，等距时保留遍历顺序。`@range` 按球体与实体包围盒是否相交判定。两者的粒子预览都使用实际查询原点。
- `@distance` 将跨世界目标视为范围外。正向过滤移除这些目标，反向过滤保留它们。
- `@amount N take` 保留前 N 个，`@amount N drop` 保留后 N 个。负数按零处理。

## 验证

在 Windows PowerShell 中从项目根目录运行以下命令。最后一条使用项目配置启动临时 Paper 服务端并生成文档。

```powershell
.\gradlew.bat '-Pbuild=./build' test --tests '*RuntimeReloadTest' --tests '*SelectorExecutionTest' --tests '*NullableFutureTest' --tests '*SkillCastCoordinatorTest' --tests '*StringParserTest'
.\gradlew.bat '-Pbuild=./build' build
.\gradlew.bat '-Pbuild=./build' validateKetherDocs
```

在 IDE 中运行 [SelectorBenchmark.main](../src/test/kotlin/org/gitee/orryx/core/selector/SelectorBenchmark.kt) 可复核解析和最近目标筛选。基准先检查两种算法的结果，再交替运行，预热 5 轮后取 9 轮中位数。解析使用重复出现的 64 条表达式，最近目标测试从 256 个预先计算好的距离中筛选 3 个。结果不包含 Bukkit 世界查询、玩家输入、网络或数据库开销。

在隔离测试服中，可以先加载一个正常技能，再把该技能的 `Options.Type` 改为未知值并执行 `/or reload`。应当看到出错文件和失败原因，旧技能仍可查询。恢复文件后重载应当成功。测试预设时移动目标并重复执行同一条表达式，确认容器内容随目标位置变化。
