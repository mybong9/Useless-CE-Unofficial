# 无用之物 · Minecraft 1.12.2

这个分支提供荒辰移晷之杖、七种维度传送方块，以及维度平台使用的塑料方块。客户端和服务端使用同一个 `useless_mod` JAR。

## 安装

- Forge 1.12.2 使用 Forge 14.23.5.2860 和 Java 8。
- Cleanroom 使用 Minecraft 1.12.2 对应的加载器版本及其要求的 Java。本项目使用 Cleanroom 0.7.16-alpha 和 Java 25 进行验证。测试实例另装了 Fugue 和 Scalar 来加载旧版 AE2。
- 随整合包选择 `ae2uel` 或 `ae2es` 后缀的 JAR，每个实例只安装其中一份。AE2 Supergiant 使用 Cleanroom 和 Java 25。普通方块实体加速使用 Forge 1.12.2 的 `ITickable`。

## 荒辰移晷之杖

物品 ID 为 `useless_mod:wondrous_staff`。合成需要时钟、钻石镐、下界之星和烈焰棒。破坏树叶也有小概率获得一次性奖励。

- **X** 打开加速设置。开启时间加速后，潜行右键机器、实体或瞄准的日月。潜行滚轮切换倍率，用 ×0 对已有目标操作可撤销加速。
- **P** 暂停当前维度的世界更新 12 秒。手持荒辰移晷之杖的玩家可以在暂停期间操作。
- **G** 打开工具设置。默认左列为 Tools、Combat、Auxiliary，右列为 Vanilla、Mining。范围伤害和连锁的设置入口使用齿轮。编辑模式支持添加或重命名页面和分组、拖动模块，以及导入或导出布局。
- 安装血魔法后，Combat 显示「恶魔意志掉落」，默认关闭。开启后手杖使用血魔法的基础感知之剑掉落规则。
- 安装星辉魔法后，在 Auxiliary 点击「选定当前星座」打开星座列表。选定后返回工具面板，点击「应用」将所选星座加入当前维度当天的活跃星座，到下一游戏日自动恢复。
- X 和 G 面板均可切换玻璃风格和 AE 风格，支持拖动、调整大小和保存窗口位置。
- 范围模式使用潜行右键设置范围，右键标记单个方块，Ctrl+右键标记同类方块。范围记录可在 X 界面查看和移除。
- 自由穿墙设置按手杖保存。可在 Minecraft 的按键设置里为穿墙分配快捷键。
- 召唤和战利品刷新默认关闭，可在世界的 `serverconfig/useless_stretcher-server.toml` 内分别开启 `summoning.enable` 和 `loot_refresh.enable`。战利品箱刷新使用保存下来的原版战利品表。
- **AE 存储优先**和**AE 连接模式**随 AE2 加载。在相应模式开启时，潜行右键 ME 无线访问点绑定网络。存储优先先把掉落物尝试送入该网络。连接模式下右键 ME 设备可接入或断开绑定网络。
- **无线物流模式**下，潜行右键容器切换绑定，潜行右键空气打开线路面板。1.12.2 的搬运类型为物品、流体和 Forge Energy。加载 AE2 后可使用无线访问点的 ME 物品和流体库存。
- Botania 盖亚守护者和 ExtraBotany 的盖亚 III、空之律者使用各自的死亡和战利品结算。手杖的强制击杀将击杀玩家计入参战记录。

1.12.2 的动物计时器覆盖幼年和繁殖年龄、鸡产蛋、羊毛与村民补货。附魔台使用该版本的附魔等级加成。源码和资源来源为本工作区的 Useless Core、Useless Mod、Useless Stretcher，署名和许可证随 JAR 附带。

## 维度方块

普通右键传送。首次进入时可设置平台，之后潜行右键可编辑配置。配置预设支持复制和粘贴，方块材料可使用 `命名空间:方块名@元数据`。修改设置会影响后续生成的区块。

| 方块 | 注册 ID |
| --- | --- |
| 奇数维度传送方块 | `useless_mod:teleport_block` |
| 偶数维度传送方块 | `useless_mod:teleport_block_2` |
| 三维度传送方块 | `useless_mod:teleport_block_3` |
| 四联区块维度传送方块 | `useless_mod:quad_chunk_dimension_block` |
| 四联区块·奇数中心维度传送方块 | `useless_mod:quad_chunk_odd_dimension_block` |
| 九联区块维度传送方块 | `useless_mod:nine_chunk_dimension_block` |
| 九联区块·奇数中心维度传送方块 | `useless_mod:nine_chunk_odd_dimension_block` |

七个维度默认使用数字 ID 17840–17846，可在建档前通过 `config/useless_mod-common.toml` 调整。维度保存到各自的 `DIM<数字 ID>` 目录，建档后应保留相同的 ID。

安装沉浸工程后，无用维度按沉浸工程原有规则生成虚拟矿脉。明确允许主世界生成的矿脉也可在无用维度采样和开采，维度黑名单继续生效。

## 模组配置

从 Forge 或 Cleanroom 的 Mods 列表选择 Useless Mod，打开 Config。通用与客户端配置随客户端实例保存，服务端选项在单人世界内可修改。

| 路径 | 内容 |
| --- | --- |
| `config/useless_mod-common.toml` | 1.12.2 的维度数字 ID |
| `config/useless_mod-client.toml` | 自动点击速度 |
| `<世界>/serverconfig/useless_mod-server.toml` | 手杖基础工具和维度平台方块规则 |
| `<世界>/serverconfig/useless_stretcher-server.toml` | 时间、范围、实体、召唤、战利品刷新和树叶彩蛋 |
| `config/useless_stretcher-windows.json` | 窗口位置、皮肤和工具布局 |

可在实例的 `defaultconfigs` 目录放入服务端 TOML，供新世界首次复制。1.12.2 的地板材料规则接受注册 ID 和 `*` 通配符。

## 构建

用 JDK 17 启动 Gradle，并将 `USELESS_JDK8` 指向 JDK 8 的安装目录。Gradle 使用 JDK 8 编译模组和构建 Forge 的映射依赖。

```powershell
.\gradlew.bat build
```

默认构建 AE2UEL 版，重映射 JAR 输出到 `build/libs`。构建 AE2ES 版时设置 `USELESS_JDK25`，并运行 `.\gradlew.bat build -PaeVariant=ae2es`，产物位于 `build/ae2es/libs`。
