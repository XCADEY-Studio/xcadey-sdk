# Contributing to the XCADEY SDK

[简体中文](#参与-xcadey-sdk-开发)

Help make the Alpha800 easier to build for. Extension ideas, bug reports, documentation fixes, sample apps, and code changes are all welcome. An idea from a ride or a rough prototype is a good place to start.

## Share an idea or report a bug

Check [existing issues](https://github.com/XCADEY-Studio/xcadey-sdk/issues) and add your experience if there is already a relevant thread. You can also [open a new issue](https://github.com/XCADEY-Studio/xcadey-sdk/issues/new).

- **Ideas.** Describe what you want riders or extension developers to be able to do. A sketch, GPX example, or short demo can help explain the use case.
- **Bugs.** Include the SDK version, Alpha800 app version or development host build, and the steps to reproduce. Describe what you expected and what you observed. Remove personal routes, account details, and credentials from anything you attach.
- **Examples and docs.** Share an extension you built, a sample you wish existed, or a step in the docs that was hard to follow.

## Build and test a change

From a source checkout, use JDK 17 or newer and Android SDK Platform 36. On Windows, use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :sdk:assembleRelease :host:testDebugUnitTest
./gradlew :development-host:assembleDebug :sample:assembleDevelopmentDebug
```

The development host and sample let you try connection, permissions, and simulated ride state on an Android device or emulator. See [Run the sample](README.md#run-the-sample) for setup. To build your own extension, start with the [extension template](template/README.md) or the [offline overlay and GPX examples](doc/file-api-examples.md).

## Open a pull request

Fork the repository, make your change on a branch, and open a pull request against `main`. A draft is welcome for early feedback.

- Explain the use case, link any related issues or pull requests, and list what you tested. For device-specific behavior, include the Alpha800 app version and say which cases you verified on hardware.
- For SDK or host behavior changes, update the relevant examples or documentation. Call out any effect on extension permissions or compatibility with older hosts.
- If your change builds on someone else's work, link to their original contribution. Use `Co-authored-by` in commits where another developer contributed to the change.

## 参与 XCADEY SDK 开发

欢迎分享 Alpha800 扩展想法、报告问题、改进文档、提交示例或代码。即使只有一个骑行场景或初步原型，也欢迎交流。

1. **分享想法或报告问题。** 先看看[现有 Issues](https://github.com/XCADEY-Studio/xcadey-sdk/issues)，欢迎在相关帖子里补充经验，也可以[新建 Issue](https://github.com/XCADEY-Studio/xcadey-sdk/issues/new)。功能建议可以从骑手或开发者想完成的操作说起。报告问题时请附上 SDK 和 Alpha800 应用版本或开发宿主版本、复现步骤、预期和实际结果，并从附件中移除个人路线和账户信息。
2. **构建和验证。** 使用 JDK 17 或更新版本和 Android SDK Platform 36，运行上方的 Gradle 命令。没有 Alpha800 也可以用开发宿主在 Android 设备或模拟器上验证连接、授权和模拟骑行状态。示例安装和运行步骤见 [SDK 例程](doc/SDK例程.md)。想开发自己的扩展，可以从[扩展模板](template/README.md)或[离线图层和 GPX 导入示例](doc/文件接口示例.md)开始。
3. **提交 PR。** Fork 仓库，在分支上完成修改并向 `main` 提交 PR。欢迎先发 Draft 征求反馈。请说明使用场景、关联问题和验证结果，注明哪些行为经过 Alpha800 真机验证。涉及 SDK 或宿主行为变化时，请更新相关示例或文档，并说明权限和旧版宿主兼容性的影响。如果修改参考了其他开发者的工作，请链接原始贡献，并在相关提交中使用 `Co-authored-by` 保留共同作者署名。
