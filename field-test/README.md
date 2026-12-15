# 广东路测工具

这是独立的 Alpha800 路测 APK，包名为 `com.xcadey.sdk.fieldtest`。构建任务为
`./gradlew :field-test:assembleDebug`。宿主需要支持 XCADEY SDK 协议 1.59 的离线图层和 GPX 导入能力。

在码表的「扩展 → 骑行扩展」启用广东路测工具，并授予「安装离线地图图层」和「请求保存 GPX 路线」。
授予「骑行快捷动作」后，可从骑行中的扩展快捷动作直接安装 A、替换 B 或移除图层。

- **青色实线 A** 与 **紫色虚线 B** 使用同一个图层 ID。替换时两套样式不会叠加。地图和主题与 [Alpha800 综合示例](../sample/src/alpha800/assets/offline-overlay)共用。
- 内置图层为透明的人工 QA 网格，覆盖深圳南山（22.56227, 113.93650）及广州越秀（23.1305, 113.2624）各约两公里。缩放到 13 级及以上可以看到。网格只用于辨认渲染变化。深圳网格已向西北移动，以覆盖「路径 12-15」，广州网格和内置 GPX 样例位置保持原样。
- 「导入本机 GPX」使用 Android 文件选择器读取单个文件。没有文件选择器的 Alpha800 会在征得读取权限后仅列出 Download 和 Routes 里的 GPX。「导入深圳示例 GPX」和「导入广州示例 GPX」不依赖文件选择器，均可用于验证确认保存和路线预览。示例线条为人工几何，实际骑行请选择熟悉的路线。
- 底图、可导航路线和 BRouter 路网继续由码表提供。离线图层文件不会写入底图或路网。

使用带 Mapsforge Map Writer 插件的 Osmosis 运行 `python3 field-test/fixtures/generate.py --osmosis osmosis`
可重新生成 Map v3 和两个合成 GPX 样例。APK 已内置这些文件。
