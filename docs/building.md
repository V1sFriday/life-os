# 构建与运行

仓库根目录就是 Android Studio 工程。应用最低 API 26，当前 compileSdk / targetSdk 为 37。

## 已验证工具链

| 组件 | 版本 |
| --- | --- |
| JDK | Android Studio 自带 JBR 25 |
| Android SDK | Platform 37、Build Tools 36.0.0 |
| Android Gradle Plugin | 9.5.1 |
| Gradle Wrapper | 9.6.0 |
| Kotlin / Compose 插件 | 2.2.10 |
| KSP | 2.2.10-2.0.2 |
| Compose BOM | 2025.08.01 |
| Lifecycle | 2.9.2 |
| Room | 2.8.4 |

请在 Android Studio 的 SDK Manager 安装所需平台，并将 Gradle JDK 设为匹配的 JDK。命令行设置 `JAVA_HOME` 和 `ANDROID_HOME`，或让 Android Studio 创建本机 `local.properties`；这些配置不提交到 Git。

## 独立预览版

```powershell
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug '-Plifeos.preview=true'
```

产物为 `app/build/outputs/apk/debug/app-debug.apk`，包名 `cn.lifeos.app.preview`。它与正式版共存、数据隔离，并停用在线更新。依赖已缓存时可加 `--offline`。

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

不传 preview 参数的 debug 使用正式包名及开发签名，不能覆盖原签名的正式版。日常验证优先使用独立预览版。

## 设备端测试

```powershell
./gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest '-Plifeos.preview=true'
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class cn.lifeos.app.RepositoryTest cn.lifeos.app.preview.test/androidx.test.runner.AndroidJUnitRunner
```

上述命令在独立预览包中运行数据库与计时仓储测试。更新流程测试需要在干净的专用模拟器中使用标准 debug 或 release 构建，预览版主动禁用联网更新；不要为此卸载实际使用中的正式版。

涉及真实 APK 签名验证的测试还需通过 `-Plifeos.updateFixtures=本机目录` 提供 `same-key.apk`、`different-key.apk`。测试目标版本应为当前 `versionCode + 1`，版本名为 `当前版本名-test`；未提供安装包时相关用例会跳过，应检查原始结果。详细历史范围见 [test-record.md](test-record.md)。

## 正式构建

正式更新必须由维护者使用原签名密钥构建。仓库中的 `signing.properties.example` 仅说明配置格式，私钥和真实密码由维护者私下保存。

```powershell
./gradlew.bat :app:testDebugUnitTest :app:assembleRelease :app:lintDebug
```

无私有签名配置时，正式打包会拒绝继续；debug 预览和单元测试不需要正式密钥。不要新建密钥覆盖已安装的 LIFE OS。发布步骤见 [releasing.md](releasing.md)。

## 下载站

`website/` 为纯静态下载页，Python 工具从正式 APK、版本信息及原生字体生成公开目录。它独立于 Android 的本地数据，构建方式见 [website/README.md](../website/README.md)。
