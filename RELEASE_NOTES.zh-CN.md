# XCADEY SDK 0.1.0-rc.1 发布说明

**本地发布候选 · 2026-12-09** · [English](RELEASE_NOTES.md)

| 项目 | 值 |
| --- | --- |
| Maven 坐标 | `com.xcadey:xcadey-sdk:0.1.0-rc.1` |
| 宿主协议 | 1.58 |
| 扩展最低系统版本 | Android 8.1（API 27） |
| 随包项目构建环境 | JDK 17 或更新版本、Android SDK Platform 36、Gradle Wrapper 8.14、Android Gradle Plugin 8.11.1 |
| 本地分发文件 | `xcadey-sdk-0.1.0-rc.1.zip` 及同名 `.sha256` 校验文件 |

## 候选内容

- 候选以已验收的 `0.1.0-dev.58` 为运行时基线。开发者可使用 Java 或 Kotlin 开发 Alpha800 扩展，提供骑行字段和整页布局，订阅实时指标、活动模式、导航与训练，调用授权的骑行、地图、提醒和网络操作，以及向 FIT 写入扩展数据。
- ZIP 根目录包含可构建的综合示例和仪表盘示例。独立模板位于 `template/`，通过同级的 `maven/` 解析候选 SDK。Maven 工件包括 AAR、POM、Gradle 模块元数据和源码 JAR。
- `samples/` 提供四个调试 APK，分别是 Alpha800 版综合示例、development 版综合示例、仪表盘和模拟宿主。development 版综合示例与模拟宿主配套，可练习状态、授权和图形字段预览。 [例程操作说明](doc/SDK例程.md)

## 接入和兼容

- 已接入预览版的项目，将 Maven 仓库指向候选包的 `maven/`，并将依赖版本改为 `0.1.0-rc.1`。新项目可直接构建 `template/`，其 SDK 依赖与示例 APK 版本名均为候选版本。
- Alpha800 需运行集成 XCADEY SDK 的宿主。各项能力受最低宿主协议、骑手授权和当前骑行状态约束。扩展应处理 `UNAVAILABLE`、`DENIED` 和缺测值。Alpha800 首版关闭外部扩展传感器输入，读取宿主已采集或配对的传感器数据使用相应授权。 [SDK 能力说明](doc/SDK能力说明.md)
- 单项指标订阅和整组实时事件监听共用同一扩展的四个监听名额。综合示例提供分开的日出日落与心率储备模式。普通模式打印 GPS 定位采样时间、骑行均速及路线到达状态，便于核对有效航向、椭球高和预计到达。
- 手机中继需要已配对并连接的兼容版 XCADEY Connect 和可用的手机网络。验证中继时查看 HTTP 回调的 `PHONE` 路径。 [扩展开发与分发](doc/扩展开发与分发.md)

## 验证依据

`dev.58` 已在 Alpha800 3.2.12（261208）上验证七个例程，包含 FIT 导出解码和仪表盘同签名更新。补测在同一台 Alpha800 上通过受控 GPS 回放验证航向、椭球高和预计到达，并使用实际配对的 Android 手机验证中继。验收范围和测量结果见真机记录。 [Alpha800 真机验证记录](doc/Alpha800真机验证记录.md)

候选构建与交付检查使用独立的中英文验收清单。当前交付阶段为本地验收，对外发布需单独确认。 [中文验收清单](RELEASE_CHECKLIST.zh-CN.md) · [English checklist](RELEASE_CHECKLIST.md)
