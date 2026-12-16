# Create: Electronic Revolution

Create 附属模组，以电子与电气工程为主题。

- Minecraft 1.20.1 / Forge 47.4.0
- mod id: `create_electronic_revolution`
- 主包: `com.minecart.create_electronic_revolution`

## 依赖

| 模组 | 版本 | 类型 |
|---|---|---|
| Create（机械动力） | 6.0.8 | 必需 |
| JEI | 15.20.0.134 | 编译期 API / 运行时完整包 |
| Create Crafts & Additions（创想附加） | 1.3.3 | 可选，`AFTER` |
| GeckoLib | 4.8.6 | 可选，`AFTER` |
| JourneyMap（旅行地图） | 1.20.1-6.0.9 | 可选，仅客户端 |

## 构建

```bash
./gradlew build          # 产物在 build/libs/
./gradlew runClient      # 启动开发客户端
./gradlew runData        # 运行数据生成
```

## 目录结构

```
src/main/java/com/minecart/create_electronic_revolution/
├── CreateElectronicRevolution.java   主入口（@Mod）
├── Config.java                        配置项
├── ModDataGenerator.java              数据生成入口
├── client/ClientSetup.java            客户端初始化
├── compat/jei/ModJeiPlugin.java       JEI 插件
├── datagen/                           各类数据生成 provider
├── init/                              注册表（物品/方块/方块实体/菜单/粒子/实体/音效/效果/配方）
├── mixin/MixinPlaceholder.java        Mixin 占位
└── network/ModMessages.java           网络封包通道
```

## 关于 Gradle 代理

`gradle.properties` 里已配置 `127.0.0.1:7890` 的代理。Gradle **不会**自动读取 Windows 系统代理，
必须显式写在 `systemProp.*` 里；关闭加速器时把那 4 行 proxy 配置注释掉即可。

Mojang 资源 CDN 已通过 `nonProxyHosts` 排除在代理之外（国内直连更快）。

## 关于 Mixin

当前 `create_electronic_revolution.mixins.json` **没有** `refmap` 字段。
因为没有实际 mixin 时注解处理器不会生成 refmap 文件，若提前写上该字段，
启动会因「resource invalid or could not be read」直接崩溃。
等加入真实 mixin 后再把它加回来。
