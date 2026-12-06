# 启动体验

## 本次修复：只保留一个品牌启动页

0.1.5 同时绘制了两套品牌内容：系统启动层使用 `ic_launch` 与底部 `launch_brand`，Compose 的 `LaunchScreen` 又绘制 Logo 与标题。系统层退出时额外以 160ms 透明度动画覆盖在 Compose 上，形成两个页面和转场叠影。

- Android 12+ 的系统 starting surface 只保留同底色过渡，明确提供完全透明的 `launch_placeholder`，去除系统 Logo 和底部品牌图。没有将图标设为 `@null`，以免系统回退到应用图标。
- Android 8–11 的 `launch_background` 也只保留底色。
- 数据就绪、首帧可以绘制后，直接移除系统层，不再叠加 160ms 淡出。带品牌的页面只由 Compose 绘制。
- 删除不再使用的 `ic_launch`、`launch_brand`。原始 `ic_life.xml` 未改，继续供应用图标、Compose 启动页及网站使用。

`StartupGate`、650ms 自动进入及生命周期规则保持原实现：后台返回、Activity 恢复、通知直达和未结束计时恢复跳过展示。未修改数据库、用户配置或计时逻辑。

Android 12+ 的系统进程启动窗口由操作系统管理，不能承诺完全取消厂商启动动画。本次去掉的是其多余的可见品牌内容，使其成为短暂同色过渡，用户仅看到第二个完整启动页。

本次已在 API 37 独立预览包的冷启动录屏逐帧确认：不再出现系统 Logo、底部品牌和两套内容的叠影；后台返回、专注返回及计时进程恢复录屏均未重播自定义展示。现有 `StartupGateTest` 继续覆盖每进程一次、Activity 恢复、通知直达和新进程；32 项 JVM 测试全部通过。验证摘要见 [startup-color-preview.json](verification/startup-color-preview.json)。资源与退出动画的行为以模拟器录屏为证，不代表实体手机时序。

官方行为依据：[Android 启动画面](https://developer.android.com/develop/ui/views/launch/splash-screen)、[系统图标回退实现](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/libs/WindowManager/Shell/src/com/android/wm/shell/startingsurface/SplashscreenContentDrawer.java)。

## 0.1.5 的历史验证

用户要求删除进入按钮、短暂停留自动进入、后台和专注返回不播放，并统一圆角方形标记。

实现：Application 中一次性启动门控，不写入用户数据库；普通冷启动在数据就绪后展示约 650ms。Activity 恢复、通知直达、已有未结束计时均跳过自定义展示；ON_STOP 同时结束正常展示和预览。Android 12+ 使用系统预绘制门控避免数据未就绪时闪出空白内容，系统启动标记是 OS 管理的独立阶段。

启动界面没有「进入今天」或底部说明。原生与网站使用同一份 ic_life.xml，网站 SVG 自动导出。Android 系统的图标裁切通过安全区留白处理，不改变主标记。

验证：32 项 JVM 测试，0 失败、0 错误、0 跳过；debug 构建与 lint 通过。Android 17/API 37 软件模拟器的冷启动录屏检测到自定义启动页并自动进入首页；普通后台返回、专注后台返回、计时进程恢复录屏均未检测到自定义启动页。计时恢复确认直接展示。测试只操作独立预览包，结束后恢复预览数据库，原有 7 个分类与 6 条记录一致。

记录位于 verification/startup-refinement/report.json。最终系统标记安全区留白使用百分比 inset，API 37 冷启动录屏已确认方形底完整显示。软件模拟器的编码帧率与可见帧间隔不代表真机启动时间或触摸性能。0.1.5 已通过侧边浏览器发布，线上文件大小与摘要核验通过。
