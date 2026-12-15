# XCADEY SDK 0.1.0-rc.3 发布说明

**发布候选 · 2026 年 12 月 15 日** · [English](RELEASE_NOTES.md)

| 项目 | 值 |
| --- | --- |
| Maven 坐标 | `com.xcadey:xcadey-sdk:0.1.0-rc.3` |
| 宿主协议 | 1.60 |
| 扩展最低 Android 版本 | Android 8.1（API 27） |
| 构建环境 | JDK 17 或更高版本、Android SDK Platform 36、Gradle 8.14、Android Gradle Plugin 8.11.1 |
| 开发者包 | `xcadey-sdk-0.1.0-rc.3.zip` 及同名 `.sha256` 校验文件 |

## 扩展权限

- 扩展可在 `extension_info.xml` 声明所需权限。「骑行扩展」只显示声明且受支持的开关。启用扩展后，骑手可逐项授权或选择「全部允许」。
- 未声明权限的旧扩展保留原有设置和授权。宿主发现扩展移除某项声明时会撤销授权，重新声明时需骑手再次同意。
- `XcadeySystem.getPermissionStates()` 可读取自身的启用状态和各权限开关，扩展尚未启用时也能查询。`createPermissionSettingsIntent()` 可直接打开此扩展的设置页。旧宿主继续使用原有权限界面，查询返回 `UNSUPPORTED`。
- 综合示例可显示全部开关的状态。独立模板仅声明 FIT 权限，在读取授权后决定是否启用 FIT 标记按钮。 [权限接入说明](doc/扩展开发与分发.md#声明和查询权限)

## 开发者包和验证

ZIP 提供本地 Maven 仓库、可构建的示例、独立模板和四个调试签名演示 APK。已有集成可将 Gradle 仓库指向解压后的 `maven/`，并将依赖版本改为 `0.1.0-rc.3`。

权限流程和协议 1.59 的降级行为已在 Alpha800 真机验证。测试固件为 `cm001_02_0.0.38_261211`，测试宿主使用应用版本 3.2.12（261217）。新设置和 API 需要启用协议 1.60 的宿主。 [真机验证记录](doc/Alpha800真机验证记录.md) · [验收清单](RELEASE_CHECKLIST.zh-CN.md)
