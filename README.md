# Le Tripode 0.5.3

本仓库从 `tripode-neoforge-1.21.1-0.5.3.jar` 恢复了 Minecraft 1.21.1 的 NeoForge Mod 工程。使用 Vineflower 1.11.1 反编译，并修复了泛型推断、局部变量作用域和反射返回值转换等问题。原有注释、部分局部变量名和作者的构建配置无法从字节码完整恢复。

## 构建

安装 JDK 21，在仓库根目录运行以下命令。首次构建需要联网下载 Gradle、NeoForge 和 Minecraft 依赖。

```sh
./gradlew clean build
```

Windows 使用 `gradlew.bat clean build`。工程使用 Gradle 8.12.1、ModDevGradle 2.0.151 和 NeoForge 21.1.268。输出文件为 `build/libs/tripode-neoforge-1.21.1-0.5.3.jar`。安装时只保留一个版本的 `tripode`，避免与原 JAR 重复加载。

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
