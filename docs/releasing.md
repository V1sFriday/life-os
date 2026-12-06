# 发布与在线更新

正式站点：[life-os-daily.pages.dev](https://life-os-daily.pages.dev/)。更新文件固定为 `https://life-os-daily.pages.dev/updates/stable.json`。

## 发布约定

每次更新先实现、编译、测试并给出实际预览。获得对本次版本的明确确认后，才构建分发 APK、更新网站或 stable.json、创建分发版本。推送源码不触发自动发布。

1. 修改代码和必要的 Room Migration，增加单元测试及设备检查，提供独立包名预览。
2. 确认后递增 `versionCode` / `versionName`，填写 `release-notes/版本.txt` 和 `CHANGELOG.md`。
3. 在本机放置原始私有密钥与 `signing.properties`，构建并验证正式 APK。不得把密钥、密码加入提交或公开附件。
4. 准备真实大小、SHA-256 和 HTTPS 下载地址，先确认 APK 可下载，再发布版本文件。
5. 核对官网、版本 JSON、完整下载摘要、签名和覆盖升级的数据保留。

## 本地准备

```powershell
./gradlew.bat :app:testDebugUnitTest :app:assembleRelease :app:lintDebug
python tools/prepare_release.py --apk-url 'https://life-os-daily.pages.dev/releases/0.1.5/LIFE-OS-0.1.5.apk' --notes-file release-notes/0.1.5.txt
```

示例展示当前版本的路径格式。未来修复使用更高版本号，不得向已发布的 `0.1.5` 路径写入不同 APK。工具只生成本机 `release-output/`，不上传文件。

Cloudflare Pages 使用项目 `life-os-daily` 的 Direct Upload。`website/build.py` 生成单独 `website/dist/` 与 `artifacts/` 下公开 ZIP，严格限制其中的文件种类。只上传这个公开目录或 ZIP。

## 版本文件

已发布快照位于 [releases/manifests/0.1.5.json](../releases/manifests/0.1.5.json)。字段包括格式版本、包名、版本号、最低 API、APK URL、字节数、SHA-256 和更新说明。

`stable.json` 使用 `no-store`；带版本号的 APK 使用长期缓存。客户端保留标准 TLS 验证，限制响应大小与重定向次数，下载后核对包名、版本、摘要和原签名。安装仍由 Android 系统确认，正在专注时需先结束并保存。

## 数据兼容

覆盖安装保留私有数据库；卸载或清除应用数据会删除本机记录。当前 Room schema 为 1。新增默认分类仅初始化空数据库，不能覆盖已有名称、颜色、归档状态或备份分类。结构变更必须提供显式 Migration 和旧数据回归验证。

## 源码公开范围

Git 中保存应用与站点源码、字体许可、更新日志和脱敏验证摘要。APK、构建缓存、签名材料、本机 SDK 配置、原始数据库、JSON 生活备份和设备测试临时文件均不提交。提交前运行 `python tools/check_public_source.py`。
