# Le Tripode 0.5.3-control.2

本仓库从 `tripode-neoforge-1.21.1-0.5.3.jar` 恢复了 Minecraft 1.21.1 的 NeoForge Mod 工程。使用 Vineflower 1.11.1 反编译，并修复了泛型推断、局部变量作用域和反射返回值转换等问题。原有注释、部分局部变量名和作者的构建配置无法从字节码完整恢复。

## 第二期 · 个人三足机甲

[下载第二期 JAR](releases/tripode-neoforge-1.21.1-0.5.3-control.2.jar) · Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21。客户端和服务端均替换旧版，保留一个 `tripode` JAR。第一期 HUD 优化已包含在内。

SHA-256 为 `dcc0d521b1778ab68fd17464ba60f9ec3c8a7b463c287dedb36647c9b483530f`。

### 获取与操作

两个物品位于创造模式的工具与实用物品栏，暂时没有生存配方。也可用以下指令获取。

```mcfunction
/give @s tripode:standby_tripod_spawner
/give @s tripode:tripod_controller
```

1. **生成**。在开阔平地上用生成器右键方块顶面。周围 55 格的区块需已加载，三条腿要有地面支撑，机体上方要有足够空间。新机甲无主、待机，不占用入侵名额。
2. **绑定**。在机体中心下方 16 格半径内，手持控制器对空右键。收到提示后松开，在 5 秒内潜行右键确认永久绑定。确认只接受原申请人。确认超时可重新申请。自然生成和入侵机甲不可绑定。
3. **选择与驾驶**。新控制器在自己机体下方右键可重新选择。已选中且机甲待机时，再次右键登机。旧连接终端只能连接自己的待机机甲。潜行退出，机甲回到待机。第二期沿用原有驾驶位传送与返回原位置的方式，机械触手升降、四向移动及独立双臂射击留到第三期。
4. **控制 AI**。在驾驶外，持已选中的控制器潜行右键，切换待机与自主运行。仅允许绑定者在同维度、区块已加载且 64 格内操作。机身离地约 96 格，距离按玩家到脚底高度与机身中心之间的竖直中轴线段计算。多台机甲重叠时请先从单台机体下方明确选择。

控制器只保存所选机甲的 UUID。服务器保存机甲归属和模式，驾驶状态重新载入后回到待机。切换时取消旧攻击、释放已抓目标。个人机甲在待机时保持支撑和被动护盾，拦截的投射物不反弹。为避免伤害来源在地形变化后丢失，个人机甲不会踩出红根，热射线不留下地火，损毁时不生成地火或落下的金属碎块。保护按来源机甲生效，普通怪物、其他机甲和无关环境仍可造成伤害。

### 离线核验与待手测项

已核对打包文件、资源、语言文本和第一期客户端类。纯 Java 检查覆盖 34 项状态与权限断言。三足机甲 HUD 遮罩在仅合批、默认缓存两种配置下分别通过 96 组离屏对照。开发环境未启动 Minecraft，实际帧率、联机交互和伤害效果仍需在本地验证。

- [ ] 在平地生成，检查待机不移动、不索敌、不攻击。在狭窄地面、空间不足或区块未加载时应拒绝生成。核对自然生成和入侵机甲行为以及入侵名额。
- [ ] 两人同时申请绑定。测试确认超时、复制控制器、旧终端、新控制器重选、两机不同所有者。确认不能串机或转移所有权。
- [ ] 检查 64 格内外、跨维度、卸载以及驾驶中的操作限制。分别在充能、踩踏、抓取、投放期间暂停，确认动作取消、目标获释、恢复后不继续旧指令。
- [ ] 绑定者切换到生存模式，下机并恢复 AI。检查机甲、探测器、友机通报和爬行者不会锁定绑定者，其他合法目标仍可被攻击。
- [ ] 测试射线穿越、爆炸、踩踏、护盾反弹、胶囊孵化与自毁、机体损毁。检查生命值、点燃、击退、束缚和脚下支撑面。母机卸载时复测派生物，并用其他来源伤害作对照。
- [ ] 驾驶时断线、死亡、卸载区块和重启服务器。检查重力、位置、可见性、所有权和再次登机。复测下方第一期的两套 HUD 流程。

### 复现纯 Java 检查

使用 JDK 21 在仓库根目录执行，以下命令只读取成品内独立的 Java 类，不启动游戏。Windows 下类路径分隔符用分号。

```sh
jarfile=releases/tripode-neoforge-1.21.1-0.5.3-control.2.jar
javac --release 21 -cp "$jarfile" -d build/offline-checks src/test/java/com/dadjo/tripode/client/LidsCheck.java src/test/java/com/dadjo/tripode/entity/TripodControlCheck.java
java -cp "build/offline-checks:$jarfile" com.dadjo.tripode.entity.TripodControlCheck
java -cp "build/offline-checks:$jarfile" -Dtripode.hud.batchOnly=true com.dadjo.tripode.client.LidsCheck
java -cp "build/offline-checks:$jarfile" com.dadjo.tripode.client.LidsCheck
```

## 第一期 · 驾驶 HUD

[下载第一期 JAR](releases/tripode-neoforge-1.21.1-0.5.3-hud.1.jar)。仅供第一期回归对照，请勿同时加载两个版本。

第一期只调整三足机甲和普通机甲的客户端 HUD。两套界面共用绘制合批、矩形裁剪和圆弧顶点缓存。三足机甲在完全展开后复用遮罩，窗口、缩放或资源变化时重建。雷达更新频率、驾驶输入、服务端逻辑和网络协议保持原状。

### 本地手测

1. 分别驾驶两种机甲。固定视角、分辨率、GUI 缩放、光影和实体数量，分组对比原版 0.5.3、仅合批、本期默认配置、F1 隐藏。仅合批组使用本期 JAR，在启动器的 JVM 参数中添加 `-Dtripode.hud.batchOnly=true`。其余组移除该参数并重新启动本地游戏。
2. 每组预热后记录 60 秒的平均 FPS、1% 低帧、P95/P99 帧耗时与绘制提交数。实体密集时另测雷达。单独重复启动动画，检查是否仍有持续个位数帧率或明显卡顿。
3. 对照原版截图，检查启动开合、遮罩边缘与透明度、扫描线、雷达、文字、准星和受伤闪烁的层级。确认武器状态与雷达脉冲随时间变化。
4. 调整窗口、切换 GUI 缩放、按 F3+T 重载资源，再反复切换 F1 和上下机。确认无偏移、残影、重复叠加或持续掉帧，并确认隐藏 HUD 时仍能驾驶。

## 构建

安装 JDK 21，在仓库根目录运行以下命令。首次构建需要联网下载 Gradle、NeoForge 和 Minecraft 依赖。

```sh
./gradlew jar
```

Windows 使用 `gradlew.bat jar`。工程使用 Gradle 8.12.1、ModDevGradle 2.0.151 和 NeoForge 21.1.268。输出文件为 `build/libs/tripode-neoforge-1.21.1-0.5.3-control.2.jar`。安装时只保留一个版本的 `tripode`，避免与原 JAR 重复加载。

## 目录

| 路径 | 内容 |
| --- | --- |
| [src/main/java/com/dadjo/tripode](src/main/java/com/dadjo/tripode) | Mod 源码，包括实体、动画、渲染、网络与世界逻辑 |
| [src/main/resources/assets/tripode](src/main/resources/assets/tripode) | 模型、纹理、着色器、语言包与音效清单 |
| [sounds](src/main/resources/assets/tripode/sounds) | 39 个原始 OGG 音频文件 |
| [src/main/resources/data](src/main/resources/data) | 配方、结构、战利品表与伤害类型等数据 |
| [src/main/resources/META-INF](src/main/resources/META-INF) | Mod 元数据、访问转换配置与原始清单 |
| [src/lambentApi/java](src/lambentApi/java) | 根据原 JAR 调用签名重建的编译期接口，单独编译，不打入 Mod |

客户端可选安装 Lambent 0.5.0 或更高版本以启用对应光照功能。未安装时使用 Mod 自带的光照路径。编译期接口不提供 Lambent 的运行时实现。

## 来源与权利

原 JAR 的 SHA-256 为 `93007d59f201dc9fffb933878f2c557222186b70ffd34cc3d258ddbcc4ea683f`。

原 Mod 在 [neoforge.mods.toml](src/main/resources/META-INF/neoforge.mods.toml) 中声明 **All Rights Reserved**。仓库根目录原有的 LICENSE 不改变原 Mod 代码、资源和音频的权利归属。请在获得授权的范围内使用。
