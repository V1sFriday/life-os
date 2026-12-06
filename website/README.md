# LIFE OS 下载站

Cloudflare Pages 静态下载页，提供当前 APK、安装与更新说明、版本日志、隐私和字体许可。页面使用与 Android 一致的宋体、淡蓝磨砂按钮及等高线。

## 目录

- `site/`：HTML 模板、CSS、Canvas 动态及 Cloudflare 响应头。
- `build.py`：读取正式 APK 和 AGP 元数据，生成下载页面、更新 JSON、校验文件、字体子集及统一 Logo。
- `dist/`：本机生成的公开站点目录，已被 Git 忽略。

Logo 自动从 `app/src/main/res/drawable/ic_life.xml` 导出，避免网站与原生标记不一致。

## 构建

已验证的 Python 依赖版本列于 `requirements.txt`，当前本机使用 Python 3.9.13。

```powershell
python -m pip install -r website/requirements.txt
python website/build.py --date 2026-12-06
python -m http.server 8765 --bind 127.0.0.1 --directory website/dist
```

默认读取仓库根目录的 `app/build/outputs/apk/release/`。如果正式 APK 与 `output-metadata.json` 位于其他位置，可传入 `--apk` 和 `--metadata`。构建本身不读取签名密码，不要求把私钥放进网站目录。

打开 `http://127.0.0.1:8765/` 预览。Cloudflare 的 `_headers` 只在部署后生效。

## 发布

本地工具生成 `website/dist/` 和 `artifacts/LIFE-OS-cloudflare-版本.zip`。获得本次预览确认后，在已有 Cloudflare 项目 `life-os-daily` 创建 Production 部署，上传公开 ZIP。工具拒绝覆盖同版本但不同摘要的 APK 路径，并保留 dist 中已有的旧版 APK。

当前每个正式 APK 约 22 MiB，低于 Pages 25 MiB 单文件限制。首次在新 clone 构建时，只含本机提供的版本；需保留旧下载路径时，先把已发布原 APK 放回 `dist/releases/对应版本/` 再打包，并核对摘要。

当前站点与快照：[官网](https://life-os-daily.pages.dev/) · [公开核验记录](../docs/verification/public-0.1.5.json)。
