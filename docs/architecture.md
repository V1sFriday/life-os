# 数据库与架构

## 当前结构（0.1.5）

界面采用 Compose，LifeViewModel 订阅 Room Flow，所有生活数据写入集中经过 Repository。外观与更新偏好由 AppOptions 保存到本机 SharedPreferences，发布版本文件和下载操作独立于生活数据库。

StartupGate 仅保存进程内的一次性展示状态，不写数据库。普通冷启动在数据就绪后短暂显示启动界面，后台返回、Activity 恢复、通知直达和未结束计时均跳过自定义展示。

StatisticsData 将所有计时记录与学习、学习提升、科研、创业项目分类的补记合并为专注用时，按有效区间裁剪且不重复统计。四象限保持为待办安排，历史关联字段继续保留以兼容旧备份。

下文保留数据库结构、持久化约定与各次兼容性调整的说明。

## 0.1.4 通用默认分类与升级保留规则

新数据库的七项分类为学习提升、工作事务、通勤出行、运动健康、日常生活、休息娱乐、其他。Repository.initialize() 只在分类表为空时写入预设，安装更新不会对已有分类执行预设 upsert，也不会根据固定 id 改名或补齐分类。旧分类、用户自定义分类、颜色、归档状态及关联记录保持原样，数据库 schema 仍为 1。

下载版本文件或 APK 不写生活数据库；安装新版后也继续读取原数据库。恢复备份采用备份中的分类，再次初始化时不会替换为新预设。用户可以通过分类管理主动改名、改色、新增或归档。

## 0.1.3 正式下载与更新来源

下载站为 https://life-os-daily.pages.dev，默认版本接口为 `/updates/stable.json`，APK 使用包含版本号的固定路径。应用预设该 HTTPS 来源；旧版保存的空地址与用户清空自定义来源时，均回退到默认来源。自动检查仍默认关闭，启用后在前台每 24 小时至多检查一次，有未结束计时则暂缓。

网站由 Cloudflare Pages 托管，提供下载、安装说明、版本说明和隐私说明。静态版本 JSON 禁用缓存，包含真实 APK 字节数和 SHA-256；APK 路径不可复用为不同内容。发布工具仅打包公开文件，签名私钥、生活数据和本机配置不上传。

更新通过用户确认的 Android 系统安装器覆盖原应用，沿用包名和原签名，不卸载应用。数据库仍为 schema 1。电脑或设备时间错误会使 TLS 校验失败，应先同步系统时间；客户端保持正常证书验证。

## 0.1.2 动态背景与在线更新

生活数据的 Room schema 继续为 1。AppOptions 使用私有 SharedPreferences 保存动态背景开关、更新来源、自动检查开关和最近检查时刻，不影响旧 JSON 备份格式。

ContourBackdrop 在 Android 13+ 通过 RuntimeShader / ShaderBrush 绘制原创噪声等高线，Android 8–12 使用 Marching Squares 的 Canvas 实现。24 帧上限，仅 RESUMED 生命周期更新；尊重 ValueAnimator.areAnimatorsEnabled，专注页正在计时时冻结纹理。帧状态只在 draw 阶段读取，不触发整个页面每帧重组。动画开关独立保存。

UpdateController 使用独立协程管理 checking / current / available / downloading / verifying / ready / error。更新操作不写入生活数据库。UpdateHttp 基于系统 HTTPS 连接，正常校验证书；拒绝明文 HTTP、认证信息 URL、不安全重定向、超过 5 次跳转，以及过大的版本文件和安装包。通过流式计数、大小校验和 SHA-256 校验后才生成缓存 APK。

ApkVerifier 再检查真实 APK 的包名、版本、最低系统要求和签名证书；安装前重新校验，要求无未结束计时，防止升级中断专注。UpdateFileProvider 仅授予 updates/ 缓存下单个 APK 的临时读取权限，系统安装器由用户确认。未授予安装来源权限时打开对应授权页。未配置来源和默认关闭自动检查时不发更新请求。

公开静态接口约定、发布工具和托管步骤见 releasing.md。0.1.2 可手动配置来源，0.1.3 已预设正式来源。应用未接入账号、同步、广告或分析 SDK。

## 数据表

Room 数据库文件为 life-os.db，schema 版本为 1，结构导出到 app/schemas。首次启动仅创建分类和偏好，不创建示例活动。

| 表 | 字段与用途 |
| --- | --- |
| Category | UUID/固定初始 id、名称、ARGB 颜色、归档状态。历史分类通过归档保留 |
| Todo | id、标题、categoryId、四象限 0–3、可空计划时刻、预计分钟、备注、完成状态、提醒开关 |
| Entry | id、标题、categoryId、可空 todoId、象限快照、模式 manual/free/countdown、目标毫秒、有效区间数组、备注 |
| ActiveTimer | 固定主键 1、活动与关联快照、目标时长、已关闭区间、运行起点墙钟与单调时钟、最近确认点、启动计数、进程标识 |
| Preferences | 固定主键 1、白天起止小时、回顾提醒开关 |

Entry 的 spans 通过 Room TypeConverter 存为 JSON 数组，每个元素含 start/end 的 Unix 毫秒值。暂停会结束当前有效区间，继续创建新起点。每条记录时长是所有有效区间之和，统计按日期范围裁剪区间后相加。区间采用左闭右开规则，相邻区间允许共用边界，实际重叠拒绝写入。

Category–Todo、Category–Entry、Todo–Entry 是业务引用。分类只能归档，待办可删除，已有 Entry 保留标题和象限快照。导入验证分类引用，允许已删除待办的历史关联。应用内写操作集中经过 Repository。

## 状态与事务

Compose → LifeViewModel → Repository → Room DAO。

ViewModel 订阅五类 Room Flow，状态随持久化变更更新。Repository 以 Mutex 串行化开始、暂停、恢复、保存和备份恢复等写操作。结束计时在同一事务中写入 Entry 并移除 ActiveTimer，重试不会重复生成记录。备份替换同样使用数据库事务，没有 destructive migration 回退。

0.1.1 的日期和时分选择由 Compose 承载原生 NumberPicker 滚轮，选定值只在确认后返回表单。月份和年份变化会调整到有效日期，数据库写入仍经过原有 Repository 校验。统计饼图使用有效区间裁剪后的分类耗时，Canvas 绘制扇区，图例显示对应百分比和时长；空记录不生成占比。此次更新没有改变数据库结构。

空闲 → 运行 → 暂停 → 继续 → 保存或放弃。ActiveTimer 固定主键保证一条未完成计时。锁屏不影响经过时长计算。进程标识变化、启动计数变化或墙钟与单调时钟偏差超过两分钟，转入待确认状态。待确认区间不自动加入正式统计。

自由计时恢复从最近确认点截止旧区间，从当前时间开新段。倒计时到点由 AlarmManager 或前台 tick 完成，时长截到目标。重启后没有可靠的单调时钟对应关系，保留恢复入口由用户确认。

## 提醒与文件

AlarmManager 每次安排下一次回顾、最近一次日程及当前倒计时。系统重启、改时区、改时钟、应用覆盖升级及授权准时提醒后重建。广播异步处理完成后 finish。通知通过 Activity PendingIntent 打开对应页面，没有通知 trampoline。

获得 SCHEDULE_EXACT_ALARM 后使用精确闹钟，否则使用系统允许的非精确闹钟，设置页展示差别。POST_NOTIFICATIONS 在用户操作设置时申请。RECEIVE_BOOT_COMPLETED 用于重建。0.1.2 新增 INTERNET 用于更新，REQUEST_INSTALL_PACKAGES 用于用户选择安装更新；应用无位置、通讯录或全盘存储权限。

JSON 采用 format=life-os、version=1，并保存导出时间、分类、待办、记录和偏好。活动计时结束后可导出。导入先做内存大小上限和结构验证，再展示数量并确认事务替换。SAF 允许用户将备份保存在应用私有目录之外。

后续增加字段时需提升 schema 版本、添加显式 Room Migration，并使用现有数据库测试迁移，保留旧 Entry 的时间区间与快照。
