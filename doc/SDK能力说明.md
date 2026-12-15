# Alpha800 SDK 能力说明

XCADEY SDK 用于为 Alpha800 开发独立安装的 Android 扩展。扩展可以提供骑行数据字段或布局，订阅码表数据，调用经骑手授权的功能，并把扩展产生的数据写入当前骑行的 FIT 文件。宿主负责扩展发现、权限管理、原生骑行界面和活动保存。

本次发布候选的 Maven 坐标为 `com.xcadey:xcadey-sdk:0.1.0-rc.2`，发布候选的宿主协议基线为 **1.59**，当前源码新增 **1.60** 的权限声明与管理接口。Android 8.1（API 27）是扩展最低运行版本。扩展可使用 Java 或 Kotlin。实际可用性还取决于码表固件所集成的宿主、骑手逐项授权、当前骑行状态和数据源。

## 能力与入口

表中的权限名称描述授权用途，码表界面的名称随语言和版本变化。详细参数和完整代码见 [扩展开发与分发](扩展开发与分发.md) 和 [SDK 例程](SDK例程.md)。

| 能力 | SDK 入口或 XML 声明 | 授权与运行条件 |
| --- | --- | --- |
| 读取骑行状态 | `XcadeySystem.connect`，`onRideState` | 启用扩展。连接后收到当前状态，随后接收待机、记录、手动暂停和自动暂停的变化。 |
| 读取实时骑行数据 | `LiveRideListener` 的 `METRICS`、`LAP`、`PAGE`，或 `subscribeRideMetric` | 实时骑行授权。快照包含可用数值、采样时间和来源。圈事件从订阅后开始接收。单项订阅从 1.49 起提供，新增指标各有最低版本。 |
| 提供普通数值字段 | `data-field`，`evaluateField`，`FieldValue.number` | 字段授权。宿主只传入 XML 的 `inputs` 所声明的指标。支持默认预览、单位、精度、标题和边框，1.24 起可运行时修改格式或显示状态。 |
| 提供图形字段 | `data-field graphical="true"`，`FieldViewConfig`，`FieldValue.graphic` | 字段授权。通过 `RemoteViews` 提供预览及骑行内容。宿主提供实际格尺寸，1.23 起可读取逻辑尺寸，并更新宿主标题和数值层。 |
| 发布整页布局 | `ride-layout`，`cell` | 安装 APK 后可在数据页布局选择器预览。宿主字段由骑手逐格选配，几何和样式随活动模式保存，布局本身无需实时读取授权。 |
| 跨扩展共享单值 | `shareable="true"`，`subscribeFieldStream` | 1.22 起。来源共享和订阅方读取分别授权，沿用来源声明的单位。 |
| 跨扩展共享多值 | `field-stream`，`startFieldValues`，`subscribeFieldValues` | 1.25 起。发布和读取分别授权。每帧包含所有已声明的数值，骑行中由有效订阅驱动发布端生命周期。 |
| 读取骑手与车辆配置 | `connectConfiguration` 的 `RIDER_PROFILE`、`BIKES`、`SAVED_SENSORS` | 按作用域授权。可读取骑手资料、车辆配置、已保存传感器及可用的设备详情，已保存列表可包含离线设备。 |
| 读取设备与活动模式 | `DEVICE_INFO`、`DEVICE_SERIAL`、`ACTIVE_RIDE_PROFILE` | 分别授权。设备信息包括型号与固件版本，序列号受宿主系统可读性限制。活动模式包括页面布局、设置及可用的路线偏好。 |
| 读取骑行定位、路线与导航 | `RIDING_LOCATION`、`RIDE_ROUTE`、`RIDE_NAVIGATION`、`MAP_ZOOM`、`SAVED_POIS` | 分别请求所需作用域。路线快照可出现在骑行准备阶段，导航状态可在骑行中变化。定位需要新鲜有效的 GPS 样本，缩放回调只在骑行地图可见时发出。 |
| 读取结构化训练 | `RIDE_WORKOUT`，`onRideWorkout` | 1.52 起，训练读取授权。包含训练状态、当前步骤、剩余时间或距离和可用的训练目标。当前骑行没有结构化训练时返回空快照。 |
| 控制骑行或界面 | `perform(RideAction, …)` | 计圈、暂停、恢复及亮灭屏受骑行控制授权约束。切页、打开快捷设置和骑行快捷动作需要独立的骑行界面授权。支持哪些操作取决于当前页面和骑行状态。 |
| 提供骑行快捷动作 | `bonus-action`，`onBonusAction` | 1.16 起，需快捷动作授权。骑手将扩展动作添加到骑行快捷菜单后主动触发。 |
| 提醒、通知和声音 | `showRideAlert`、`clearRideAlert`、`postNotification`、`clearNotification`、`playBeepPattern` | 提醒授权。骑行内提醒可限时或持续显示，通知位于消息面板，可添加打开本扩展页面的按钮。声音按宿主和骑手音频设置播放。 |
| 首页壁纸与声音偏好 | `applyLauncherBackground`，`AUDIO_ALERT_SETTINGS` | 1.13 起，两项独立授权。可设置或清除首页壁纸，或观察提醒设置及蓝牙音频连接。 |
| 地图操作及覆盖物 | `showMapPage`、`zoomMap`、`setMapSymbol`、`setMapIcon`、`setMapPolyline`、`setMapPoi`、`updateMapOverlays`、`startMap` | 地图控制授权。使用当前骑行中配置的地图页。覆盖物 ID 按扩展隔离。图层服务跟随前台骑行地图生命周期，结束时停止更新并释放资源。 |
| 地图落针与收藏 | `launchPinDrop`，`SAVED_POIS` | 地图操作授权用于打开落针界面，由骑手确认保存。收藏列表需要独立读取授权。1.47 起可建议收藏分类。 |
| 离线地图覆盖文件 | `setMapOverlayFile`、`removeMapOverlayFile`、`listMapOverlayFiles` | 1.59 起，独立离线图层授权。宿主复制 Mapsforge 地图（3–5 版）及其渲染主题，离线时或扩展未运行时仍以独立透明图层显示在底图之上。同一 ID 会替换原覆盖。撤回授权或卸载扩展时删除。 |
| 导入路线 | `importCourse` | 1.59 起，独立路线导入授权，仅在未骑行时可用。GPX 上限为 5 MiB。宿主显示 GPX 的名称、距离和爬升，骑手保存后返回 `OK`，拒绝时返回 `CANCELLED`。 |
| HTTP 请求 | `makeHttpRequest` | 网络授权。宿主可通过 Wi-Fi 或兼容的手机中继发送请求。应用分别判断传输结果和 HTTP 状态码，并按需取消请求。 |
| 请求共享无线电 | `requestRadio`、`releaseRadio` | 无线电授权。蓝牙和 ANT 的可用性由宿主和设备决定。释放时使用申请时相同的资源 ID，连接结束也会释放该连接持有的资源。 |
| 提供逻辑传感器 | `startScan`、`connectDevice`、`ExtensionSensors` | 接口已实现，Alpha800 首版配置关闭扩展传感器输入。启用该能力的宿主才可发现并使用扩展提供的心率、速度、踏频或功率数据，且仍需授权。读取已保存传感器是独立能力。 |
| 写入 FIT | `writeFitRecord`、`writeFitSession`、`writeFitEvent`、各标准字段写入方法、`startFit` | FIT 写入授权。Record 附加到近期原生采样，Session 保留本次活动的最终值，Event 追加宿主时间戳标记。1.46 起可声明 `fitFile="true"`，由宿主在骑行期间启动写入服务。 |

## 数据语义与缺测

- `RideMetrics.Metric.id()` 是数据字段 XML 的输入键，`unit()` 是 API 的单位。速度通常使用 m/s，距离与海拔用米，功率用瓦，心率用 bpm。宿主显示格式可将原始数值换算为骑手偏好的单位。坡度和心率储备百分比采用百分数。
- `sampledAtMillis()` 是 UTC Epoch 毫秒。设备本地时钟、日出日落时刻和预计到达时刻使用设备本地午夜起的秒数。距日出和日落的秒差可为负值，表示事件已经发生。
- 数值缺测时使用接口的空值或状态。零速、零点时刻以及合法的负值应照常处理。实时快照可能合并更新，适合渲染最新状态。单项订阅只有在 `STREAMING` 时提供数值，`IDLE`、`SEARCHING`、`DENIED` 和 `UNAVAILABLE` 均应清除旧显示。
- Alpha800 每个扩展最多同时使用 4 个实时监听名额。每项单指标订阅和每组实时事件监听各占 1 个。超过上限的单项订阅返回 `UNAVAILABLE`。同时展示多项指标时可用一个 `METRICS` 快照监听。
- 配置订阅先报告作用域授权，再提供当前值及后续更新。授权被撤回时清理对应缓存。已授权的空列表表示没有已保存项目。忽略过期位置，按需申请精细位置和设备序列号。

## 协议 1.54–1.60 能力

| 最低宿主协议 | 能力 | 兼容处理 |
| --- | --- | --- |
| 1.54 | `SUNRISE_LOCAL_SECONDS`、`SUNSET_LOCAL_SECONDS`、`SECONDS_TO_SUNRISE`、`SECONDS_TO_SUNSET`。码表用骑行可用定位离线计算，来源为 `ESTIMATED`。 | 旧宿主的单项订阅为 `UNAVAILABLE`。定位或当日事件缺测时隐藏对应值。 |
| 1.55 | `RideNavigation` 的剩余爬升、到终点预计用时和预计到达时刻。预计用时以骑行均速为基础。 | 旧宿主、偏航重算中或已到达时，新字段为空。缺少海拔或均速时，对应估算为空。 |
| 1.56 | `RidingLocation.headingDegrees()` 返回相对真北顺时针的 GPS 地面航向，可从近期位移估算。 | 旧宿主、运动不足或定位过期时为空。0° 是有效的正北航向。 |
| 1.57 | 同一定位快照可包含 GPS 速度、WGS84 椭球高及垂直精度。 | 旧宿主或测量不可用时为空。GPS 速度用于描述定位样本，骑行融合速度通过 `RideMetrics` 获取。 |
| 1.58 | 当前、全程平均、当前圈平均心率储备百分比，使用活动数据与骑手的最大、静息心率设置。 | 旧宿主的单项订阅为 `UNAVAILABLE`。心率带断连后当前值清空，已有的平均值按记录样本保留。 |
| 1.59 | 离线地图覆盖文件（`setMapOverlayFile` 等）和 GPX 路线导入（`importCourse`）。文件通过 `ParcelFileDescriptor` 传递。 | 旧宿主返回 `UNAVAILABLE`。主题含 DOCTYPE 或引用外部文件时返回 `INVALID_REQUEST`，超过大小或数量上限时返回 `TOO_LARGE`。 |
| 1.60 | 扩展声明权限、设置页「全部允许」、`getPermissionStates` 和 `createPermissionSettingsIntent`。 | 兼容未声明权限的旧扩展，旧宿主的查询返回 `UNSUPPORTED`。 |

较旧宿主可以继续运行其支持的功能。按 `OperationResult.Status`、监听器授权状态、单项订阅状态以及字段视图的 `supports…` 方法决定是否展示对应功能。需要某项新能力时，以该能力行标注的宿主协议及实际返回为准。 [分版本兼容表](扩展开发与分发.md#版本和安装)
