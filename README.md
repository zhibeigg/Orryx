<p align="center">
  <img src="assets/readme/workflow.svg" width="100%" alt="Orryx · Minecraft RPG 技能插件。扇形横扫命中前方两只怪物，范围外的第三只未被选中。">
</p>

<p align="center">
  <strong><a href="https://github.com/zhibeigg/Orryx/releases">下载</a></strong> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#战斗示例">战斗示例</a> ·
  <a href="https://zhibeigg.github.io/Orryx/">Kether 文档</a> ·
  <a href="docs/API.md">API</a>
</p>

**Orryx** 是 Minecraft RPG 服务器的技能与职业插件。用 YAML 定义技能等级、冷却和消耗，用 Kether 控制谁能施法、打中哪些目标，以及命中后触发什么效果。

## 快速开始

**1. 安装插件**　从 [Releases](https://github.com/zhibeigg/Orryx/releases) 下载 `Orryx-<版本>.jar`，放入服务端的 `plugins/` 目录并重启。带 `-api.jar` 后缀的是开发依赖。插件已集成 TabooLib，默认使用 Bukkit 界面和 SQLite。

**2. 创建技能**　首次启动后，新建 `plugins/Orryx/skills/hello.yml`。

```yaml
Options:
  Type: DIRECT
  Name: "初次施法"
Actions: |-
  tell "Hello Orryx"
```

**3. 验证施法**　用管理员账号在游戏中执行以下命令，把 `<玩家名>` 换成在线玩家的名字。

```text
/or reload
/or skill cast <玩家名> hello 1 false
```

玩家收到 **Hello Orryx** 就说明技能已加载并执行。命令中的 `hello` 来自文件名，`1` 是技能等级，`false` 会跳过冷却和法力等检查，适合调试。

<details>
<summary><strong>下一步 · 把技能加入职业，打开技能界面</strong></summary>

打开 `plugins/Orryx/jobs/example.yml`，参照[职业模板](src/main/resources/jobs/example.yml)在 `Options.Skills` 列表中追加 `- "hello"`。保存后执行以下命令，将测试角色切换到示例职业并打开技能界面。

```text
/or reload
/or job change <玩家名> example
/or ui openUI <玩家名> <玩家名>
```

`openUI` 的两个参数依次是技能所属玩家和查看界面的玩家。技能等级、技能点、法力与精力的配置见[技能与职业](docs/Features.md#技能与职业)。

</details>

## 战斗示例

### 让横扫只打中前方的怪物

要实现首页图中的横扫，把 `hello.yml` 的 `Actions` 替换为以下内容，重载后面向怪物再次施法。示例使用当前源码中的选择器，使用发行版时请先确认该版本支持 `@fan` 和 `@monster`。

```yaml
Actions: >-
  damage 8 false
  they "@fan 6 2 100 0 1 @monster"
```

- **范围**　`@fan 6 2 100` 选择前方半径 6 格、高 2 格、开角 100° 的扇形。后面的 `0 1` 表示向前偏移 0 格、向上偏移 1 格。
- **目标**　`@monster` 只保留 Bukkit 的 Monster 类怪物。图中两只怪物在扇形内，最右侧的一只超出了攻击距离。
- **伤害**　`damage 8 false` 造成 8 点基础伤害。这里的 `false` 表示使用默认伤害处理，跳过第三方属性计算。

想改成连锁攻击？把引号内的整段选择器换成 `@range 24 @monster @chain 4 6`。技能会在 24 格内逐跳选择最近的怪物，每跳最多 6 格，最多选 4 个不同目标。

### 按攻击形状选择目标

<p align="center">
  <img src="assets/readme/shapes.svg" width="100%" alt="选区示意。从左到右为十字攻击 @cross、中心留空的环墙 @wallring 和绕竖轴上升的螺旋 @helix。">
</p>

| 选择器 | 适用场景 |
| --- | --- |
| `@cross 5 1 2` | 十字地刺，沿四个方向各延伸 5 格 |
| `@wallring 5 1 2` | 环形冲击波，外半径 5 格，厚 1 格，中央留空 |
| `@helix 3 0.4 5 2` | 螺旋攻击，绕半径 3 格的轨道上升 5 格，共 2 圈 |

`@ring` 沿圆周生成落点，`@wallring` 选中环形区域内的生物。曲面碰撞箱由多个基础碰撞体拼合，边缘会有少量偏差。

[选区参数](docs/Combat-Selectors.md) · [组合碰撞箱](docs/Combat-Selectors.md#组合和复用) · [投射物](docs/Combat-Selectors.md#投射物) · [选择器预设](src/main/resources/selectors.yml)

### 从现成技能改起

| 玩法 | 可以参考的配置 |
| --- | --- |
| 冲刺途中多次造成伤害 | [裂焱冲击](src/main/resources/skills/裂焱冲击-AI生成案例.yml) 每隔 2 刻重新选取目标，共检测 5 次 |
| 受击后延迟恢复护盾 | [无畏护盾](src/main/resources/skills/无畏护盾-AI生成案例.yml) 配合事件中转站处理[初始化](src/main/resources/stations/无畏护盾初始化-AI生成案例.yml)、[受击](src/main/resources/stations/无畏护盾受击-AI生成案例.yml)和[恢复](src/main/resources/stations/无畏护盾恢复-AI生成案例.yml) |
| 在指定位置牵引敌人 | [无尽深渊](src/main/resources/skills/无尽深渊-AI生成案例.yml) 结合指向施法、持续牵引和范围伤害 |

完整案例会用到可选插件。例如 `!@team` 需要 DungeonPlus，`entity ady` 需要 Adyeshach。复制前请核对[插件集成](docs/Features.md)和[客户端要求](docs/Plugin-Integration.md)。

## 接入你的服务器

| 需求 | 配置与文档 |
| --- | --- |
| 职业成长 | [职业](src/main/resources/jobs) · [经验算法](src/main/resources/experiences) · [按键绑定](src/main/resources/keys.yml) |
| 战斗事件 | [中转站](src/main/resources/stations) · [战斗状态](src/main/resources/state.yml) · [控制器](src/main/resources/controllers) |
| 属性伤害 | [AttributePlus、Nodens、AstraXHero](docs/Features.md#属性系统) |
| 怪物副本 | [MythicMobs、DungeonPlus、Adyeshach](docs/Features.md#怪物副本与虚拟实体) |
| 界面动画 | [DragonCore、GermPlugin、ArcartX、CloudPick](docs/Client-Engine-Integration.md) · [UI 模板](src/main/resources/ui) |
| 碰撞调试 | 在 Minecraft 1.12.2 客户端安装 [OrryxMod](docs/Plugin-Integration.md) 后，用 `colliderShow` 查看碰撞线框 |
| 数据存储 | [SQLite、MySQL、H2 与 RedisChannel](docs/Features.md#存储与缓存) |

<details>
<summary><strong>配置目录、可选插件与重载</strong></summary>

在 `plugins/Orryx/` 下编辑配置。默认值见 [config.yml](src/main/resources/config.yml)，完整目录见[资源模板](src/main/resources)。

- `skills/`、`jobs/`、`experiences/` 定义技能、职业和升级曲线。
- `stations/`、`controllers/`、`status/` 定义事件响应和状态变化。
- `selectors.yml` 保存可复用选区，`keys.yml` 配置按键组合，`ui/` 存放界面。
- `placeholders/` 和 `lang/` 管理占位符与语言文本。`bloom.yml`、`buffs.yml`、`npc.yml` 分别配置泛光、Buff 与 NPC。

改完技能后执行 `/or reload`。若重载失败，请按提示检查文件名和脚本，详见[重载与故障排查](docs/Runtime-Optimization.md)。切换数据库、UI 引擎或跨服缓存模式后需要重启。

占位符、HUD 与协议支持见 [PlaceholderAPI、GDDTitle、PacketEvents 和 ProtocolLib 集成说明](docs/Features.md#数据包与其他集成)。

</details>

<details>
<summary><strong>在线编辑器与 AI 辅助创作</strong></summary>

在 `config.yml` 设置 `Editor.License` 后，拥有 `Orryx.Command.Editor` 权限的玩家可执行 `/orryx edit`。控制台执行 `or edit` 会输出完整网址。入口仅可使用一次，5 分钟内有效，请勿转发。身份校验和连接要求见[在线编辑器文档](docs/Editor.md)。

[Orryx Creation Suite](agent-skills/orryx-creation-suite/README.md) 支持在 Codex、Claude Code 和 Copilot 中生成并校验技能、职业、中转站、状态机和 UI。按[安装说明](agent-skills/orryx-creation-suite/README.md#安装)配置后，可在对应 AI 工具中输入以下指令。

```text
/orryx-ability-authoring-skill 写蓄力技能
/orryx-workflow-orchestrator-skill 建职业
```

</details>

## 开发与构建

通过 [Kotlin / Java API](docs/API.md) 访问技能、职业、档案和事件。正常施法使用 `tryCastSkill`，它会检查玩家是否拥有技能、冷却是否结束、资源是否充足。

```kotlin
import org.gitee.orryx.api.Orryx

val skills = Orryx.api().skillAPI
skills.tryCastSkill(player, "hello")
```

玩家未获得技能时，返回的 Future 会以空结果完成。调试时可用 `skills.castSkill(player, "hello", 1)` 直接释放指定等级的技能，跳过冷却和法力等检查。

<details>
<summary><strong>Gradle Kotlin DSL 依赖</strong></summary>

在使用方的 `gradle.properties` 中设置 `orryxVersion`，选择与服务器匹配的[已发布版本](https://maven.mcwar.cn/releases/org/gitee/orryx/orryx/maven-metadata.xml)。在 `build.gradle.kts` 中添加以下配置。

```kotlin
repositories {
    maven(
        "https://maven.mcwar.cn/releases"
    )
}

val orryxVersion: String by project
val orryx = "org.gitee.orryx:orryx"

dependencies {
    compileOnly(
        "$orryx:$orryxVersion:api"
    )
}
```

</details>

<details>
<summary><strong>构建插件、API 包和文档</strong></summary>

与 [CI](.github/workflows/build.yml) 一致，使用 JDK 21 运行 Gradle，并提供 JDK 8 编译工具链。项目使用 [Kotlin](https://kotlinlang.org/) 2.1.20 和 [libs/](libs) 中的本地依赖。构建检查需要 Python 3.10+，Windows 使用 `py -3`，其他系统使用 `python3`。

```bash
# 构建发行包到 build/
./gradlew build -Pbuild=./build

# 生成 API 包
./gradlew taboolibBuildApi \
    -PDeleteCode -Pbuild=./build

# 生成 API 文档
./gradlew dokkaHtml

# 用临时 Paper 1.21.1 校验 Kether 文档
./gradlew validateKetherDocs
```

在 Windows PowerShell 中将 `./gradlew` 换为 `.\gradlew.bat`，移除行尾的 `\` 并将两行合为一行。仅生成 Kether 文档可用 `./gradlew generateKetherDocs`。发布流程见 [Kether 文档发布协议](docs/Kether-Docs-Publishing.md)。

源码入口 · [API 与事件](src/main/kotlin/org/gitee/orryx/api) · [核心逻辑](src/main/kotlin/org/gitee/orryx/core) · [功能模块](src/main/kotlin/org/gitee/orryx/module) · [插件桥接](src/main/kotlin/org/gitee/orryx/compat)

版本号 `A.B.C` 的三个数字依次表示不兼容的 API 变动、功能更新和修复。

</details>

## 文档导航

- **服主与技能作者**　[使用指南](https://o0vvjwgpeju.feishu.cn/wiki/Syzzw7aQwixJ4YkXoOAcyYkfnOg) · [功能参考](docs/Features.md) · [Kether 在线文档](https://zhibeigg.github.io/Orryx/) · [Markdown 版](https://zhibeigg.github.io/Orryx/kether/latest.md)
- **插件开发者**　[API 文档](docs/API.md) · [实体字段](docs/EntityField.md) · [客户端协议](docs/Plugin-Integration.md) · [DeepWiki](https://deepwiki.com/zhibeigg/Orryx) · [ZRead](https://zread.ai/zhibeigg/Orryx)
- **工具开发者**　[Registry v4](https://zhibeigg.github.io/Orryx/kether/kether-registry.json) · [Schema v3](https://zhibeigg.github.io/Orryx/kether/actions-schema.json) · [Manifest](https://zhibeigg.github.io/Orryx/kether/manifest.json)

## 特别鸣谢

<a href="https://www.poke2api.com"><img src="docs/assets/pokeapi-promo.png" width="200" alt="Poke API 开发者平台"></a>

感谢 [Poke API](https://www.poke2api.com) 对 Orryx 的支持。Poke API 提供 AI API 中继服务，支持 Claude、GPT、Claude Code、Codex 和 Gemini 等模型与开发工具。

<details>
<summary>使用统计</summary>

[![Orryx 在 bStats 上的使用统计](https://bstats.org/signatures/bukkit/Orryx.svg)](https://bstats.org/plugin/bukkit/Orryx/24289/)

</details>

---

基于 [TabooLib](https://github.com/TabooLib/taboolib) 构建 · [CC0 1.0 Universal](LICENSE) · Orryx © 2024–2026
