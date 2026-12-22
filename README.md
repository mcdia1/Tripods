# Le Tripode 0.5.3-hud.1

本仓库从 `tripode-neoforge-1.21.1-0.5.3.jar` 恢复了 Minecraft 1.21.1 的 NeoForge Mod 工程。使用 Vineflower 1.11.1 反编译，并修复了泛型推断、局部变量作用域和反射返回值转换等问题。原有注释、部分局部变量名和作者的构建配置无法从字节码完整恢复。

## 第一期 · 驾驶 HUD

[下载第一期 JAR](releases/tripode-neoforge-1.21.1-0.5.3-hud.1.jar)。将它放进本地实例的 `mods` 目录，移出旧版 JAR。请勿同时加载两个版本。

本期只调整三足机甲和普通机甲的客户端 HUD。两套界面共用绘制合批、矩形裁剪和圆弧顶点缓存。三足机甲在完全展开后复用遮罩，窗口、缩放或资源变化时重建。雷达更新频率、驾驶输入、服务端逻辑和网络协议保持原状。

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

Windows 使用 `gradlew.bat jar`。工程使用 Gradle 8.12.1、ModDevGradle 2.0.151 和 NeoForge 21.1.268。输出文件为 `build/libs/tripode-neoforge-1.21.1-0.5.3-hud.1.jar`。安装时只保留一个版本的 `tripode`，避免与原 JAR 重复加载。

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
