# 战斗选择器与碰撞箱

## 从三个技能场景开始

下列 Kether 片段只选取目标。把返回的容器传给伤害、治疗或特效动作即可。带 `!@self` 的示例需要玩家作为脚本发送者。

**前方斩击**。从原点向前展开 100°，半径 6 格，高 2 格，中心抬高 1 格，选中可受伤的怪物。

```kether
container they "@fan 6 2 100 0 1 @monster @vulnerable"
```

**连锁攻击**。在 24 格内筛选敌方，每跳至多 6 格，最多选 4 个不同目标。

```kether
container they "@range 24 @enemy @vulnerable @chain 4 6"
```

**环形治疗**。选中环形墙内受伤的同队玩家，排除自己。

```kether
container they "@wallring 6 2 2 0 1 @player @ally @injured !@self"
```

## 攻击范围

选择器以脚本原点为基准。每行的必填参数后还可以依次加前移、上移两个距离，默认均为 0。距离单位为格，角度单位为度。选区与实体的轴对齐包围盒相交时命中，结果只收集有效且存活的 Bukkit 生物，可能包含施法者和盔甲架。

| 选取实体 | 创建同形状碰撞箱 | 必填参数与几何含义 |
| --- | --- | --- |
| `@box 3 2 5` | `hitbox box 3 2 5` | 宽、高、深，中心位于原点 |
| `@beam 0.4 8` | `hitbox beam 0.4 8` | 半径、轴长，从原点向前延伸，两端各有半球 |
| `@cross 5 1 2` | `hitbox cross 5 1 2` | 单臂长度、宽、高，沿局部 X 和 Z 轴展开 |
| `@wallring 5 1 2` | `hitbox ring 5 1 2` | 外半径、墙厚、高，中央留空 |
| `@arc 6 1 2 120` | `hitbox arc 6 1 2 120` | 外半径、厚度、高、完整开角 |
| `@fan 6 2 100` | `hitbox sector 6 2 100` | 半径、高、完整开角，从中心向前覆盖 |
| `@pillar 3 4` | `hitbox cylinder 3 4` | 半径、高，竖直且上下对称 |
| `@conehit 3 8` | `hitbox cone 3 8` | 底半径、长度，尖端在原点，向前扩大 |
| `@frustumhit 1 4 8` | `hitbox frustum 1 4 8` | 起点半径、终点半径、长度 |
| `@stair 3 0.5 1 6` | `hitbox stair 3 0.5 1 6` | 宽、每级高、每级深、级数，向前上方展开 |
| `@helix 3 0.4 5 2` | `hitbox helix 3 0.4 5 2` | 轨道半径、管半径、总高、圈数，沿竖轴上升 |

尺寸须为正且有限。开角最大 360°，环和弧的厚度不能超过外半径，阶梯支持 1 至 50 级，螺旋最多 4 圈。新选区查询的包围盒单轴半长上限为 512 格。无效的选区参数返回空结果，创建碰撞箱时无效的参数会使动作失败。

曲面由有限个定向盒或胶囊拼合，边缘可能有小幅偏差。射束直接使用胶囊，十字由两个盒组成。OrryxMod 沿用已有形状编号。脚本可用 `colliderShow` 检查实际参与判定的形状，参见[客户端对接说明](Plugin-Integration.md)。

## 组合和复用

```kether
set area to hitbox composite they "@origin"
set blade to hitbox box 3 2 5 they "@origin" offset vector 0 1 2.5
set tip to hitbox sphere 1 they "@origin" offset vector 0 1 5
set first to hitbox add &area &blade
set second to hitbox add &area &tip
set overlap to hitbox test &blade &tip
set allHits to hitbox targets &area
container they "@hitbox area @living"
```

在碰撞箱动作中，参数按尺寸、`they`、`offset`、`rotate` 的顺序填写。省略 `they` 默认绑定玩家本人，显式绑定时使用容器内第一个带位置的目标。`@origin` 取得原点位置，`@origin e` 取得眼睛位置。绑定实体时形状会跟随目标移动和水平转向。局部 +Z 为前方，+Y 为上方，默认不跟随俯仰。局部旋转使用四元数。

| 写法 | 结果 |
| --- | --- |
| `hitbox add &area &blade` | 复制子形状的局部参数并重新绑定，返回从 0 开始的索引。后续修改原件不会改变副本 |
| `hitbox get &area 0` | 返回组内的子形状，越界返回空 |
| `hitbox remove &area 0` | 返回是否删除成功，后面的索引依次前移 |
| `hitbox clear &area` | 删除所有子形状，返回删除数量 |
| `hitbox update &area` | 刷新坐标变换 |
| `hitbox test &area &tip` | 返回是否相交。禁用形状、空组合、不同世界均不命中 |
| `hitbox targets &area` | 从绑定世界查询命中的存活生物，返回容器 |
| `@hitbox area` 或 `@collider area` | 按变量名读取碰撞箱并查询世界，可继续串接筛选器 |
| `@range 12 @inside area` | 在已有容器内筛选。实体按包围盒、坐标按点检测 |

脚本组合最多嵌套 3 层，每组最多 50 个直接子节点，整棵树最多 200 个节点。插入前检查循环引用及上限。线框同步另有尺寸限制，包括最小尺寸 0.01 格、半径或半轴至多 100 格、射线长至多 200 格。

基础形状仍支持 `hitbox aabb 2 3`（宽、高）、`hitbox obb 2 5 3`（旧顺序为宽、长、高，对应 Z、X、Y）、`hitbox sphere 2`、`hitbox capsule 0.5 3`（半径、轴长）和 `hitbox ray 5 direction vector 1 0 0`。射线是有限线段，方向向量会归一化。

## 目标过滤

把过滤器放在产生候选集的选择器后面。用 `!@` 取当前集合中的补集，例如 `@range 12 !@tag immune`。多值参数以半角逗号分隔，任意一个匹配即可。

| 类别 | 选择器与规则 |
| --- | --- |
| 实体类别 | `@player` 玩家，`@living` 生物类型，`@monster` Bukkit Monster，`@animal` 动物，`@mob` 非玩家生物且排除盔甲架 |
| 动作状态 | `@grounded` 着地，`@burning` 燃烧，`@riding` 乘坐载具，`@sneaking` 潜行，`@sprinting` 疾跑，`@blocking` 格挡，`@flying` 飞行或滑翔 |
| 战斗状态 | `@injured` 存活且未满血，`@vulnerable` 排除死亡、无效、原版无敌、创造和旁观目标，仍需按游戏规则检查 PVP 权限 |
| 身份 | `@tag boss,elite` 匹配计分板标签，`@name 守卫` 精确匹配名称或自定义名称，均区分大小写 |
| 模式与效果 | `@gamemode survival,adventure`、`@potion speed,poison` 按 Bukkit 名称匹配，忽略大小写。药水名称随服务端版本变化 |
| 权限 | `@permission orryx.heal` 保留有任一指定权限的玩家 |
| 队伍 | `@ally` 自己或主计分板同队生物，`@enemy` 其他生物，均排除盔甲架。无队伍时仅自己为友方。DungeonPlus 队伍继续使用 `@team`、`@teammate` |
| 方位 | `@front 120`、`@behind 120` 为水平前后完整开角，默认 180°。`@elevation -1 3` 按与原点脚底的高度差筛选，包含两端 |
| 范围 | `@inside area` 按已有碰撞箱过滤同世界实体或位置 |
| 连锁 | `@chain 4 6` 或 `@bounce 4 6` 从原点开始逐跳选取最近的不同目标，首跳也受距离限制。等距沿用容器顺序，最多 128 跳，`!@chain` 移除选中的整条路径 |

## 坐标生成

点阵保留原点的世界和朝向，单次最多生成 512 个点，超限返回空。容器会去除重合的目标。

| 示例 | 生成方式 |
| --- | --- |
| `@grid 3 4 1.5` | 以原点为中心，3 列 4 行，间距 1.5 格 |
| `@path 8 1.5` | 向前生成 8 点，第一点距原点 1.5 格 |
| `@fanpoints 5 8 90` | 90° 弧线上均布 5 点，半径 8 格 |
| `@spiral 24 3 2 5` | 半径 3 格，旋转 2 圈，上升 5 格，生成 24 点 |
| `@spherepoints 32 4` | 半径 4 格的球面上分布 32 点 |

## 投射物

以下示例从原点眼睛位置沿世界 +Z 发射，每周期移动 8 格。碰到方块时把命中类型写入变量。脚本结束会回收投射物，持续飞行时请保留足够的脚本运行时间。

```kether
set b to hitbox sphere 0.2 they "@origin e"
projectile none vector 0 0 8 &b onHit { set lastHit to &@hitType } timeout 4 hitEntity false hitBlock true through false they "@origin e"
sleep 6
```

可选参数依次为 `onHit`、`onPeriod`、`period`、`timeout`、`hitEntity`、`hitBlock`、`through`、`syncClient`、`they`。周期默认 1 刻，超时默认 0，仅执行初始周期。实体碰撞默认开启，方块碰撞、穿墙和线框同步默认关闭。开启 `syncClient true` 后向同世界 64 格内的玩家同步，需要 OrryxMod 才能显示。

- `projectile none` 从生成位置创建虚拟目标并复制碰撞箱。也可以先用 `set v to entity none timeout 40 they "@origin"` 创建虚拟目标，通过 `they &v` 绑定或用 `entity remove they &v` 提前回收。实体型投射物会移动并回收已生成的实体，禁止使用玩家作为投射物实体。
- 每周期按本次朝向沿实际位移检测，先执行 `onPeriod`，再执行 `onHit`。通常只报告最早接触的目标，同时接触时方块优先。若先命中实体再撞上不可穿透的墙，同周期会依次报告两次命中并在墙前停止。实体命中本身不会终止飞行，同一目标可跨周期再次触发。
- 读取 `&@projectile`、`&@ticked`、`&@hitType`（`ENTITY` 或 `BLOCK`）、`&@hitLocation`（接触时投射物的锚点）、`&@hitEntity` 或 `&@hitBlock`。`&hitCount` 为累计命中次数，`&entityHitCount` 为当前实体的累计次数。下一周期开始时会清除上次命中详情。
- 按当前目标包围盒和本次朝向计算平移扫掠，未模拟周期内的连续旋转和目标自身轨迹。跳过液体和未加载区块。支持方块碰撞形状的版本使用实际形状，旧版如 1.12.2 将实心方块按整格处理。单次扫掠的单轴半长上限为 256 格，方块扫描上限为 32,768 格。超限会结束投射物并记录错误。

## 旧技能复核与验证

- 局部 +Z 已对齐 Bukkit 的水平朝向。向西时偏航为 +90°，前方对应世界 −X。旧技能若手动补偿过反向旋转，请复核 `offset` 和 `rotate`。
- `@ring` 仍生成圆周坐标。`@wallring` 选取环形墙中的生物。`@sector` 沿用半径、角度、高、Y 偏移的旧顺序，以眼睛高度为基准。`@fan` 依次使用半径、高、角度、前移、上移。
- `@lookat`、`@rayhit` 排除原点实体，最大距离 512 格。`@sector` 半径与半高最大 512 格。`@ring`、`@scatter` 的点数限制为 1 至 512。射线查询包含与包围盒相切的点。
- 在仓库根目录运行 `./gradlew test --tests '*CombatShapeTest' --tests '*FormationTest' --tests '*BrokerManagerTest'`，可检查几何、坐标、抽样和失效消息。运行 `./gradlew build` 执行完整测试和打包。
