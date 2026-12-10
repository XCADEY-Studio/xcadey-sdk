# 自定义骑行仪表盘

这是独立的 Alpha800 SDK 示例。同一个 APK 提供两套整页布局：「自定义骑行仪表盘」和「大字速度页」。骑行菜单、切页、记录、暂停和保存由宿主管理。

```sh
./gradlew :dashboard-sample:assembleDebug
adb install -r dashboard-sample/build/outputs/apk/debug/dashboard-sample-debug.apk
```

1. 安装 APK 后，在活动模式中打开「数据页面 → 布局 → 扩展布局」，点缩略图选择一套布局。
2. 点「大字速度页」顶格，将「速度」换成「距离」。绿色描边、深色圆角、左对齐标签和右对齐大数字都随格子保留。浅紫色下格关闭描边，标签靠右，数值靠左。
3. 开始骑行并切到这一页，查看码表显示的实时数据。页签缩略图展示布局结构和示例值。

`extension_info.xml` 里的 `<ride-layout>` 定义几何结构、默认字段和位图缩略图。内嵌的 `<cell index="...">` 定义每个格子的背景、描边、圆角、阴影、标签字号、数值字号和对齐。`rows="3:1;1:1"` 表示两行各占一整列，两行高度比例为 3:1。`defaults="speed,time"` 提供第一次选用时的字段。缩略图引用 `drawable-nodpi` 里的 PNG，推荐约 240 × 390 像素。 [逐格样式参数](../doc/扩展开发与分发.md#作为整页布局发布)

布局 APK 随既有 Store 流程分发。码表从 APK 读取静态布局，绑定并渲染用户选中的宿主字段。布局和字段选择保存到活动模式中。
