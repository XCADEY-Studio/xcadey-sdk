# Alpha800 SDK 例程

| 例程 | 练习内容 | 运行环境 |
| --- | --- | --- |
| 独立模板 | 首次接入、骑行状态、数值字段、FIT 标记 | 启用 SDK 的 Alpha800 |
| 综合示例 | 图形及数值字段、实时指标、跨扩展数据流、配置、骑行控制、地图、提醒、HTTP 和 FIT 写入服务 | 启用 SDK 的 Alpha800 |
| 仪表盘 | 两套静态整页布局、逐格样式、替换宿主字段 | 支持扩展布局的 Alpha800 |
| 模拟宿主 | 无码表时检查授权、状态流、手动发布指标及图形预览 | Android 8.1 或更高版本的设备或模拟器 |

在支持协议 1.60 的宿主上，可在 SDK ride state sample 点 **Read permissions** 查看宿主返回的全部开关状态，点 **Open permissions** 跳到示例的详情页。先在未启用时查询一次，再启用扩展并授权后重新查询，确认所选的开关显示为 `GRANTED`。 [示例 Activity](../sample/src/main/java/com/xcadey/sdk/sample/SampleActivity.java)

## 构建和选择 APK

在发布候选包（`0.1.0-rc.2`）或 SDK 源码根目录运行。构建环境为 JDK 17 或更新版本及 Android SDK Platform 36，Windows 将 `./gradlew` 换成 `gradlew.bat`。

```sh
./gradlew :sample:assembleAlpha800Debug :sample:assembleDevelopmentDebug :dashboard-sample:assembleDebug
```

| APK | 解压包中的路径 | 自行构建后的路径 |
| --- | --- | --- |
| Alpha800 综合示例 | `samples/sample-alpha800-debug.apk` | `sample/build/outputs/apk/alpha800/debug/sample-alpha800-debug.apk` |
| Android 模拟综合示例 | `samples/sample-development-debug.apk` | `sample/build/outputs/apk/development/debug/sample-development-debug.apk` |
| 仪表盘 | `samples/dashboard-sample-debug.apk` | `dashboard-sample/build/outputs/apk/debug/dashboard-sample-debug.apk` |
| Android 模拟宿主 | `samples/development-host-debug.apk` | 源码工程执行 `./gradlew :development-host:assembleDebug` 后生成于 `development-host/build/outputs/apk/debug/` |

多台设备连接时，用 `adb -s <设备序列号> install -r <APK路径>` 指定目标设备。如果已有同包名且由另一把调试密钥签名的版本，请用相同密钥构建后覆盖安装，或改用干净的测试设备。

## 例程一 · 骑行计时和 FIT 标记

在发布候选包的 `template` 目录运行 `./gradlew assembleDebug`，通过 ADB 安装 `build/outputs/apk/debug/xcadey-extension-debug.apk`。若使用 SDK 源码，在根目录先发布本地 Maven 工件。 [模板构建命令](../template/README.md)

1. 在 Alpha800「扩展 → 骑行扩展」启用 **XCADEY Ride Extension**。启用开关同时允许读取骑行状态及字段所需数据。打开模板应用，预期看到连接为 `READY`，骑行为 `IDLE`。
2. 在「活动模式 → 数据页面」打开使用内置布局的数据页，点选一个格子，再从「扩展字段」选入 **Starter ride seconds**。编辑器预览为 42，开始记录后显示当前骑行秒数。字段只请求 `elapsedSeconds`。例程七的整页扩展布局使用宿主内置字段。
3. 打开 FIT 写入授权。在记录中打开模板，点 **Add FIT marker**，预期返回 `OK`。保存骑行并从历史记录导出，检查 FIT 的 Event 开发者字段 `ride_note=extension_button`。
4. 收回 FIT 写入授权后重复一次，预期操作返回 `DENIED`。模板仍可接收已授权的骑行状态。结束骑行后按钮禁用。

字段的核心方法来自可编译的服务类。预览与实骑使用同一个字段 ID，拿不到真实输入时返回空值。

```java
@Override
protected FieldValue evaluateField(String fieldId, RideMetrics metrics, FieldViewConfig config) {
    if (!"ride-seconds".equals(fieldId)) return null;
    if (config.isPreview()) return FieldValue.number(42);
    Double seconds = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
    return seconds == null ? null : FieldValue.number(seconds);
}
```

[字段 XML](../template/src/main/res/xml/extension_info.xml) · [字段服务](../template/src/main/java/com/xcadey/template/RideExtension.java) · [连接与 FIT 标记](../template/src/main/java/com/xcadey/template/ExtensionActivity.java)

## 例程二 · 验证连接、授权和图形预览

1. 在 Android 测试设备安装 `development-host-debug.apk` 和 `sample-development-debug.apk`，打开 **XCADEY SDK Test Host → Manage extensions**。启用 **SDK ride state sample**，按需打开实时骑行和字段授权。
2. 打开 **XCADEY SDK Sample**，预期出现 `Connection: READY` 和当前骑行状态。如果首次授权前已打开示例，点 **Connect** 重新连接。
3. 回到模拟宿主，点 **RECORDING** 和 **Publish sample data and lap**。切回示例，检查 42 秒、手动触发的第 1 圈和当前页。也可点 **Record in 5 seconds** 后立即切回示例，观察状态变化。
4. 在模拟宿主点 **Preview sample graphic**，预期出现图形计时字段。撤回实时骑行授权后，检查示例停止显示旧圈和旧数据，并观察基础骑行状态仍可更新。
5. 使用 Alpha800 验证原生地图、真实传感器、活动保存和 FIT 导出。模拟宿主提供手动注入的演示数据。

## 例程三 · 实时数据、训练与 GPS

1. 在 Alpha800 安装并启用 **SDK ride state sample**，打开实时骑行授权。在使用内置布局的骑行页逐格选入 **Ride timer card** 和 **Power per heartbeat**。图形字段随格子尺寸调整。功率与心率任一缺测时，比例字段为空。
2. 骑行期间查看综合示例的速度、距离、功率、心率和圈数据。点 **Lap** 验证圈更新，需额外开启骑行控制授权。模式详情、训练和路线可分别授权。启动结构化训练后查看 **Workout** 的当前步骤、剩余量和目标。
3. 在骑行准备页的「路线」选择一条已保存的路线，检查路线点和导航进度。开发时用 `onRideRoute` 读取所选路线，用 `onRideNavigation` 读取动态进度，用 `onRidingLocation` 读取新鲜定位。到达时间还需要匹配到路线且具备有效均速。预计用时和预计到达会在偏航重算及到达时清除。GPS 测量的速度、高度与骑行融合指标可分别读取。 [路线和定位 API](扩展开发与分发.md#路线与导航)
4. 分开验证日出日落和心率储备。Alpha800 的每个扩展最多同时使用 4 个实时监听名额，整组实时事件监听和每项单指标订阅各占 1 个。验证日出日落时给码表有效定位，验证心率储备时配对并佩戴心率带，确认骑手资料中已设置静息与最大心率。每次只启动一种模式，日志跟踪用 Ctrl+C 退出。

```sh
adb shell am start -S -n com.xcadey.sdk.sample/.SampleActivity \
    --ez com.xcadey.sdk.sample.SOLAR_METRICS_QA true
adb logcat -s XcadeySdkSample
```

```sh
adb shell am start -S -n com.xcadey.sdk.sample/.SampleActivity \
    --ez com.xcadey.sdk.sample.HEART_RATE_RESERVE_QA true
adb logcat -s XcadeySdkSample
```

日志使用 `metricQa=指标:状态:值:来源:采样时间`。待机时可见 `IDLE`，骑行中有样本时见 `STREAMING`。暂时缺测时见 `SEARCHING`。位置缺测或心率带断连时，检查相应当前值清空。取消实时授权时检查 `DENIED`。在 1.54–1.57 的宿主上，心率储备单项订阅返回 `UNAVAILABLE`，切换到日出日落模式仍可使用其支持的指标。恢复普通模式时退出或停止示例，再从桌面图标重新打开。

核对 GPS 和路线时使用普通模式。调试日志的 `fixTimeMs` 用于将航向、GPS 速度、椭球高和垂直精度关联到同一定位样本。有效的真北航向显示为 `0.0`。沿线有匹配且均速可用时，`destinationSeconds` 可用沿线剩余米数与 `averageSpeedMps` 核对，`arrivalLocalSeconds` 则是设备本地午夜后的秒数。检查 `arrived=true` 时两项估算均清空。

[综合示例 Activity](../sample/src/main/java/com/xcadey/sdk/sample/SampleActivity.java) · [字段实现](../sample/src/main/java/com/xcadey/sdk/sample/SampleExtension.java)

## 例程四 · 在同一个测试 APK 中验证发布与订阅

用同一个 Alpha800 综合示例 APK 演示两条流，无需另外安装发布端。启用扩展，并分别打开单值的发布和读取授权、多值的发布和读取授权。验证真实跨 APK 接入时，将订阅代码放到自己的 APK，保留来源键中的发布方包名。

```sh
adb shell am start -S -n com.xcadey.sdk.sample/.SampleActivity \
    --es com.xcadey.sdk.sample.FIELD_STREAM_KEY com.xcadey.sdk.sample/ride-state-sample/ride-seconds \
    --es com.xcadey.sdk.sample.FIELD_VALUES_KEY com.xcadey.sdk.sample/ride-state-sample/paired-sample
adb logcat -s XcadeySdkSample
```

1. 开始骑行。日志中 `fieldStream=STREAMING` 显示骑行秒数。两条 `namedReader` 日志 A、B 应得到同一发布服务的整帧值，每帧含 `sample-seconds` 和模拟功率 `sample-power`。
2. 验证命名流只启动一个生产任务，日志记录 `namedProducer=START`。结束骑行或断开最后一个订阅后检查 `namedProducer=STOP`。
3. 分别撤销来源共享授权和读取授权，检查 `SOURCE_UNAVAILABLE` 或 `DENIED`。处理这些状态时清除旧数据显示。 [流声明 XML](../sample/src/main/res/xml/extension_info.xml) · [多值流契约](扩展开发与分发.md#跨扩展订阅多值字段流)

骑行过程中可向正在运行的示例发出取消命令。取消 A 后，B 仍会收到完整帧。再取消 B，生产任务结束。这两条命令应沿用当前示例进程。

```sh
adb shell am start --activity-new-task --activity-single-top -n com.xcadey.sdk.sample/.SampleActivity \
    --es com.xcadey.sdk.sample.FIELD_VALUES_COMMAND cancel-a
adb shell am start --activity-new-task --activity-single-top -n com.xcadey.sdk.sample/.SampleActivity \
    --es com.xcadey.sdk.sample.FIELD_VALUES_COMMAND cancel-b
```

## 例程五 · 提醒、HTTP、地图与快捷动作

地图、切页和持续提醒示例会延迟几秒发出请求。点按钮后可用下面的命令把现有 Alpha800 骑行界面切到前台，让示例继续运行。按 Android 返回键退出示例会清掉待执行的延迟请求。

```sh
adb shell am start --activity-single-top -n com.xcadey.bike_computer/.MainActivity
```

| 功能 | 操作步骤 | 预期结果 |
| --- | --- | --- |
| 通知和提醒 | 开启提醒授权。点 **Notify**，回到码表宿主，下拉顶栏并翻到「消息」页，点 **Open notice page**。骑行中点 **Alert** 或 **Persistent alert**，立即返回骑行界面查看卡片。随后返回示例，点 **Clear ride alert** 清理持续提醒。 | 通知打开扩展声明的页面。限时提醒到期消失，持续提醒可由骑手关闭或由扩展按 ID 清除。 |
| HTTP | 开启网络授权。连接 Wi-Fi 或支持中继的手机。输入自己可访问的 HTTPS 测试地址，点 **GET**。 | 查看 SDK 传输状态、HTTP 状态码、响应大小和传输方式。慢请求可用 **Cancel**。 |
| 地图 | 开启地图控制授权，活动模式先配置地图数据页。记录期间点 **Map styles** 并立即返回骑行页。点 **Update styles** 或 **Clear styles** 后也立即返回地图页。示例图形使用源码中的固定演示坐标，平移到对应地图区域可目视核对。 | 日志记录打开地图，添加、更新和清除覆盖物的结果。**Update styles** 最后提交一个故意损坏的 PNG，应返回 `INVALID_REQUEST`。 |
| 快捷动作 | 开启快捷动作授权，将「记录补给」和「打开扩展设置」添加到骑行快捷菜单。在骑行中点击两项。 | 设置页显示本扩展记录的补给计数。 |
| 骑行界面 | 开启切页和面板授权，在至少含两页的模式中开始骑行。点 **Next page** 后尽快返回骑行界面。 | 满足前台记录条件时切换到下一页。留在扩展界面时可收到 `INVALID_STATE`。 |

[动作与网络实现](../sample/src/main/java/com/xcadey/sdk/sample/SampleActivity.java) · [地图图层和快捷动作回调](../sample/src/main/java/com/xcadey/sdk/sample/SampleExtension.java)

### 验证手机中继

1. 在手机上打开已登录、支持 HTTP 中继的 XCADEY Connect，连接 Alpha800。先在码表下拉面板「设备连接」确认手机已连接，再进行中继测试。手机继续保持联网。
2. 关闭 Alpha800 的 Wi-Fi，保持码表和手机的蓝牙开启。在综合示例中输入手机可访问的 HTTPS 地址，点 **GET**。
3. 响应中出现 `PHONE` 才表示走了手机中继。`WIFI` 表示由码表直接发出。等待模式超时时，先检查码表是否仍显示手机已连接，再重新请求。验证结束后恢复码表 Wi-Fi。

### 离线地图图层和 GPX 导入

Alpha800 版综合示例包含青色 A、紫色 B 和 **Course check**。按[文件接口示例](文件接口示例.md)启用独立授权，并一步步验证图层与路线。

## 例程六 · FIT 写入服务

1. Alpha800 启用综合示例和 FIT 写入授权。示例 XML 中的 `fitFile="true"` 让宿主自动启动 `startFit`。
2. 开始记录并持续几秒，使宿主产生原生采样。通过 `adb logcat -s XcadeySdkSample` 观察 `fitWriter=START`，以及 Record、Session 和 Event 的写入结果。暂停和恢复属于同一次写入服务。
3. 保存活动，导出 FIT。用支持开发者数据的 FIT 解码工具检查 Record 的 `fit_service_record=42`、Session 的 `fit_service_session=76` 与 `fit_service_mode=1`，以及 Event 的 `fit_service_event=fit service started`。若 Record 返回 `INVALID_STATE`，检查调用时是否仍在记录且已有近期原生采样。
4. 结束骑行或撤回 FIT 写入权限时，观察 `fitWriter=CLEANUP`。应用实现应在清理回调中停止后续写入。 [FIT 写入规则](扩展开发与分发.md#fit-开发者字段) · [完整服务代码](../sample/src/main/java/com/xcadey/sdk/sample/SampleExtension.java)

## 例程七 · 自定义仪表盘

1. 安装 `dashboard-sample-debug.apk`，从「数据页面 → 布局 → 扩展布局」选用「自定义骑行仪表盘」或「大字速度页」。
2. 在「大字速度页」把顶格从速度换成距离。预期绿色边框、圆角和左右对齐仍随格保留。开始骑行后，查看宿主更新选中的指标。
3. 改动例程 XML 中的 `rows`、`defaults` 或 `cell` 样式后重新构建。安装同签名版本，并在码表重新选用这套布局，检查样式和保留的兼容字段。

[仪表盘 README](../dashboard-sample/README.md) · [两套布局 XML](../dashboard-sample/src/main/res/xml/extension_info.xml) · [布局参数](扩展开发与分发.md#作为整页布局发布)

## 真机验证

[Alpha800 真机验证记录](Alpha800真机验证记录.md)
