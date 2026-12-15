# XCADEY SDK 0.1.0-rc.3 验收清单

[English](RELEASE_CHECKLIST.md) · [中文发布说明](RELEASE_NOTES.zh-CN.md)

## 工件和版本

- [ ] 核对 ZIP、校验文件和解压根目录均使用 `xcadey-sdk-0.1.0-rc.3`。
- [ ] 核对 Maven 路径、POM 和 Gradle 模块元数据使用 `com.xcadey:xcadey-sdk:0.1.0-rc.3`。确认 AAR、源码 JAR、POM 和模块元数据完整。
- [ ] 核对根目录和 `template/` 的 `xcadeySdkVersion`、模板 APK 的版本名、两份发布说明和接入文档均为 `0.1.0-rc.3`。检查 AAR 的宿主协议为 1.60，最低 Android 版本为 API 27。
- [ ] 用 Android SDK Build Tools 的 `apksigner verify <APK>` 分别检查 `samples/` 中四个调试 APK。检查两套语言的发布说明和验收清单均可读，包内 Markdown 链接可打开。

从 ZIP 所在目录执行：

```sh
shasum -a 256 -c xcadey-sdk-0.1.0-rc.3.zip.sha256
unzip -t xcadey-sdk-0.1.0-rc.3.zip
```

## 解压后完整构建

- [ ] 将 ZIP 解压到空目录。从解压根目录构建综合示例的 Alpha800、development 两种变体，以及仪表盘示例，检查各自的 debug 和 release APK。
- [ ] 从解压包的 `template/` 单独使用其 Gradle Wrapper 构建 debug 和 release APK。确保旁边的 `maven/` 可读。
- [ ] 用 `dependencyInsight` 核对综合示例两种变体、仪表盘和模板均解析到候选 Maven 工件。发布构建可生成未签名 APK，随包的可安装演示使用调试签名。

在解压根目录执行：

```sh
./gradlew --no-build-cache :sample:assemble :dashboard-sample:assemble
./gradlew :sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration alpha800ReleaseRuntimeClasspath
./gradlew :sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration developmentReleaseRuntimeClasspath
./gradlew :dashboard-sample:dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration releaseRuntimeClasspath
```

在解压包的 `template/` 中执行：

```sh
./gradlew --no-build-cache assemble
./gradlew dependencyInsight --dependency com.xcadey:xcadey-sdk --configuration releaseRuntimeClasspath
```

Windows 使用 `gradlew.bat`。如果本机已缓存 Gradle 与 Android 构建依赖，可加 `--offline`。

## 回归与真机依据

- [ ] 在 SDK 源码目录运行 `./gradlew :sdk:assembleRelease :host:assembleRelease :host:testDebugUnitTest`，记录通过的单测数。
- [ ] 比较候选与已发布 `rc.2` 的解包 AAR 和 SDK 源码 JAR，核对协议 1.60 的新增接口和已有接口的签名。ZIP 和 JAR 的容器时间戳可独立变化。
- [ ] 在 Alpha800 上核对声明权限与旧权限列表、单项和批量授权、SDK 查询、设置跳转及移除声明后的权限撤销。确认 1.59 宿主的查询返回 `UNSUPPORTED`。
- [ ] 对照真机记录确认七个例程，以及受控 GPS 回放和实际手机中继的补测范围。记录候选构建结果和所引用的真机基线版本。 [Alpha800 真机验证记录](doc/Alpha800真机验证记录.md)

## 正式渠道核对

2026-12-09 只读核对。以下组件按各渠道的实际制品和部署状态验收。

| 组件 | 正式渠道证据 | 放行条件 |
| --- | --- | --- |
| 国内及海外 XCADEY Store | 两地线上管理脚本的 SHA-256 均与加入 `release_notes` 前的脚本逐字节一致。两地签名目录均无 `releaseNotes`。已确认线上后台暂不能填写 APK 版本更新说明，API 和发布器的具体版本未能从公开端点独立核实。 | 如首批扩展需要展示版本说明，两地分别更新管理后台、含数据库迁移的 Store API 和签名发布器。分别核对写入、签名目录和码表展示。 |
| Android Connect · Google Play | 正式轨道为 `3.1.2 (261204)`。Play Console 下载的原始 AAB 中，三个架构的 `libapp.so` 均与接入中继前的 APK 一致，均缺少 `http.relay.v1` 和 `httpRelay.ready`。已验收的本地中继 APK 也叫 `3.1.2 (261204)`，其运行库含中继实现。 | Android 开放中继前，用含中继实现、`versionCode` 高于 `261204` 的 Android 包走正式渠道。以 Google Play 实际安装的包完成真机复验。 |
| iOS Connect · App Store | Apple 美国区公开版本为 `3.1.0`。中国区公开查询未返回该 App。当前证据未覆盖 App Store 制品里的中继实现及 iPhone 真机结果。 | 若首发覆盖 iOS，先用正式渠道制品在 iPhone 上验证。若当前制品缺中继能力，先更新 iOS 版并完成真机复验。 |
| Alpha800 宿主 | 协议 1.58 的真机基线为 `3.2.12 (261208)`。协议 1.59 的图层和 GPX 功能在 `3.2.12 (261214)` 上完成真机验收。 | 面向骑手开放扩展前，用实际交付的宿主核对扩展发现、授权及首批扩展所需协议。使用版本更新说明的批次还要核对码表端展示。 |

[国内 Store 管理台](https://store-cn.xcadey.com:28586/store/) · [海外 Store 管理台](https://bkserver.xcadey.com/store/) · [Google Play](https://play.google.com/store/apps/details?id=com.xcadey.xcadey_connect) · [美国区 App Store](https://apps.apple.com/us/app/xcadey-connect/id6821865677)

## 组件更新与发布顺序

以下步骤供另行确认对外发布后执行。SDK 开发者交付及 Wi-Fi 路径可独立推进。

1. [ ] 确定首批扩展、目标 Store 地区和中继支持平台。锁定各渠道的宿主和 Connect 构建号，记录制品哈希或发布轨道。按实际需要并行准备宿主、两地 Store 及 Connect。
2. [ ] 优先交付集成 SDK 的 Alpha800 宿主，验收扩展发现、授权和协议兼容。需要版本说明的 Store 批次，在上架前分别完成对应地区的后台、API 和发布器升级，验证既有目录、应用版本和签名信任，并核对一条版本说明从上传、审核、签名目录到码表显示的链路。
3. [ ] 为支持中继的渠道先交付兼容 Connect。Android 需要替换当前 Google Play 正式构建；iOS 根据正式制品实测决定是否更新。分别使用实际渠道安装包配对 Alpha800，关闭码表 Wi-Fi，验证 HTTPS 成功且回调传输路径为 `PHONE`。
4. [ ] 上述条件按功能满足后，上架相应签名扩展，再公布对应地区的版本说明和已验收平台的中继支持范围。仅使用 Wi-Fi 的扩展按自身宿主和 Store 条件验收。

## 交付

- [ ] 保存最终 ZIP、SHA-256 文件与验证结果，用于本地评审。填写验收人和结论。
- [ ] 对外发布前取得单独确认。
