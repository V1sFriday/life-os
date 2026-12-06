# LIFE OS

一个轻量的原生 Android 时间与生活管理工具。记录时间的去向，安排事情的轻重，为眼前的事留一段专注。

**当前版本：0.1.6 · Android 8.0（API 26）及以上**

[下载安装](https://life-os-daily.pages.dev/) · [更新日志](CHANGELOG.md) · [构建说明](docs/building.md) · [测试记录](docs/test-record.md)

## 功能

- **时间记录**：白天每两小时回顾，滚轮选择起止日期和时间，支持跨日补记、备注、修改和删除；重叠区间会被拒绝。
- **四象限待办**：按重要与紧急程度安排事项，支持计划时间、预计耗时与提醒。
- **专注计时**：直接填写活动名称，选择自由计时或目标时长，支持暂停、继续和保存。按有效时间戳计算投入，进程重启后先确认未完成计时。
- **时间统计**：按日、按周查看总量、专注用时和分类饼图。计时记录与学习、学习提升、科研、创业项目分类的补记合并计算，同一条记录只计一次。
- **本地数据**：Room 数据库离线保存，JSON 导出与恢复，覆盖升级保留原分类和记录。
- **在线更新**：从公开 HTTPS 版本文件检查更新，校验大小、摘要、包名、版本与签名，再交给 Android 系统确认安装。

界面采用中文宋体、淡蓝底色与磨砂半透明按钮。启动展示自动进入，后台返回与计时恢复不重复播放。

## 界面

<img src="docs/images/today.png" width="270" alt="LIFE OS 今天页面" /> <img src="docs/images/startup.png" width="270" alt="LIFE OS 自动进入的启动页面" />

以上为 Android 模拟器中的实际界面，使用测试环境数据。

## 打开与运行

用 Android Studio **直接打开仓库根目录**。当前工程使用 SDK 37、Build Tools 36.0.0、JDK 25、Gradle 9.6.0 和 Android Gradle Plugin 9.5.1。完整版本列表见[构建说明](docs/building.md)。

Windows PowerShell：

```powershell
./gradlew.bat :app:assembleDebug '-Plifeos.preview=true'
./gradlew.bat :app:testDebugUnitTest :app:lintDebug '-Plifeos.preview=true'
```

macOS / Linux：

```sh
./gradlew :app:assembleDebug -Plifeos.preview=true
./gradlew :app:testDebugUnitTest :app:lintDebug -Plifeos.preview=true
```

独立预览包使用 `cn.lifeos.app.preview`，可与正式版共存。首次构建需要下载依赖；应用的记录、待办和统计离线可用。正式签名密钥与本机 SDK 配置不在仓库中。

## 目录

```text
app/                   Android 源码、测试、资源和 Room schema
gradle/                Gradle Wrapper
docs/                  构建、架构、设计、发布与测试说明
  images/              原生界面截图
  verification/        已脱敏的公开验证摘要
website/               Cloudflare 下载站源码与打包工具
release-notes/         各版本用于更新提示的纯文本说明
releases/manifests/    已发布版本的更新文件快照
tools/                 APK 与更新文件准备工具
CHANGELOG.md           版本历史与本次仓库整理说明
```

## 技术与数据

Kotlin、Jetpack Compose、Material 3、Lifecycle/ViewModel、Room、Coroutines/Flow；本机外观与更新偏好使用 SharedPreferences。提醒使用 AlarmManager，备份使用系统文件选择器。Android 13+ 等高线使用 RuntimeShader，旧系统使用 Canvas 降级。

所有生活记录保存在应用私有目录。手动检查或下载更新时联网；自动检查默认关闭。卸载或清除应用数据会删除本机记录，换机前请导出 JSON 备份。详见[数据库与架构](docs/architecture.md)和[隐私说明](https://life-os-daily.pages.dev/privacy.html)。

## 验证与发布

0.1.6 已通过 32 项 JVM 测试与 12 项数据库设备测试，并在 API 37 模拟器中验证单一品牌启动画面、后台与计时恢复、半透明活动卡，以及从 0.1.5 的真实在线覆盖升级；升级前后的分类、待办、记录与提醒设置一致。设备边界和原始验证范围见[测试记录](docs/test-record.md)。

下载站与正式更新使用原签名。每次应用更新先完成本地实现、测试及真实预览，经维护者确认后再发布。推送源码不会自动发布 APK、修改在线更新文件或部署网站。详见[发布说明](docs/releasing.md)。

## 反馈与许可

欢迎通过 [Issues](https://github.com/V1sFriday/life-os/issues) 反馈问题或建议，请避免提交私人生活备份和签名文件。

项目自有代码暂未指定开源许可证。字体与第三方依赖的许可说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
