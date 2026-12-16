# 从公开源码构建

[首页](../README.md) · [安装发布版](Install.md) · [第三方说明](../NOTICE.md)

## 工具

构建验证使用 JDK 17、Gradle 8.7、Android Gradle Plugin 8.5.2、Android SDK Platform 34 和 Build-Tools 34.0.0。请把已安装的 `gradle`、`java` 和 SDK 工具加入 PATH，设置 `ANDROID_HOME`。首次构建时 Gradle 需要从 Google Maven 和 Maven Central 下载依赖。项目使用系统安装的 Gradle，不含 Gradle Wrapper 或开发者密钥。Python 工具仅需 Python 3.9+ 标准库。

```sh
gradle --version
gradle --max-workers=3 testDebugUnitTest lintRelease assembleRelease
python3 -B -m unittest discover -s tests -v
```

如果所有依赖均已在本地缓存，可以给 Gradle 加 `--offline`。Robolectric 还需要缓存的 API 34 测试运行库。已有本地依赖时无需连接电视或真实订阅服务。

| 模块 | 位置 | 输出 APK |
| --- | --- | --- |
| `:weather` | [weather](../weather) | `weather/build/outputs/apk/release/weather-release-unsigned.apk` |
| `:live` | [live/app](../live/app) | `live/app/build/outputs/apk/release/live-release-unsigned.apk` |
| `:home` | [home](../home) | `home/build/outputs/apk/release/home-release-unsigned.apk` |

桌面和天气共用 [数据协议](../shared/tv/c3s/guide/forecast) 和 [城市表](../shared-assets)。轻直播使用 Media3 1.4.1。直播目录由本机导入，构建时不需要播放地址、密码、订阅或样机文件。

## 自己签名

快速测试可运行 `gradle assembleDebug`。把三个 debug APK 装在独立测试设备上，不要将调试签名分发给用户。发布自己维护的版本时，用自己的 Android 发布密钥签名。不要把密钥、口令或系统生成的签名文件提交到仓库。建议先给分发的派生版本更换包名，并同步检查权限名、组件、跨进程服务和启动路由。

以下示例在 POSIX 终端运行。`KEYSTORE` 和 `KEY_ALIAS` 由构建者在自己的环境中设置，口令由签名工具交互读取。先运行上面的 `assembleRelease`。

```sh
set -eu
test -n "$KEYSTORE" && test -n "$KEY_ALIAS"
OUT="$(mktemp -d)"
sign_c3s_apk() {
    zipalign -f 4 "$1" "$OUT/$2-aligned.apk"
    apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --v4-signing-enabled false --out "$OUT/$2.apk" "$OUT/$2-aligned.apk"
    apksigner verify --verbose --print-certs "$OUT/$2.apk"
}
sign_c3s_apk weather/build/outputs/apk/release/weather-release-unsigned.apk Weather
sign_c3s_apk live/app/build/outputs/apk/release/live-release-unsigned.apk Live
sign_c3s_apk home/build/outputs/apk/release/home-release-unsigned.apk Home
printf '%s\n' "$OUT"
```

轻桌面与天气必须同签名。自编译版本不能直接覆盖不同签名的发行版。`deploy.py` 固定核验本仓库此次发布的原始字节，自编译包请在独立环境按[安装说明](Install.md)手工安装。勿为安装自编译版本自动卸载已有应用。

## 核验 v1.0.2

以下命令以从本仓库可信版本取得的摘要为准。用 `apksigner` 逐个比对签名证书 SHA-256。Android 安装时也会核验签名。

```sh
python3 tools/deploy.py fetch
DIR="$HOME/.cache/vidda-c3s-guide/1.0.2"
for f in "$DIR"/C3S-*.apk; do
    apksigner verify --verbose --print-certs "$f" || exit 1
done
```

发布证书 SHA-256 为 `878c72e9aca3b2960f1d22564655f6fcdbd3dd532ea70d3c38da21dadeedd40b`。每个文件的名称、字节数、包名和哈希见 [manifest.json](../release/1.0.2/manifest.json)。自行构建的签名、构建元数据等可能不同，不要求大家重签后得到相同哈希。

## 验证范围

- 发布前在独立源码目录完成构建、Release Lint 和 92 项 JVM 测试，其中桌面 74 项、天气 2 项、直播 16 项。测试覆盖方向键、空应用列表、提示规则、选城、授权边界、空直播清单、导入回退、HTTPS 订阅、换台策略和故障排序。
- 40 项 Python 测试涵盖发布包边界、摘要和权限检查。两个命令行工具使用模拟 ADB 验证安装、前台检查、默认主屏切换、断线、备份、恢复、包冲突及传送流程。可直接执行本页的 Python 测试命令复核。
- 演示画面由 Robolectric 测试绘制，无真实用户截图。需要本地重绘时先建空目录，再执行 `gradle -Dshots=/absolute/output/directory testDebugUnitTest --rerun-tasks`。
- 新包未另做同型号实机验收。真机历史测量单列在 [Results.md](Results.md)。JVM 和模拟 ADB 测试不能证明厂商允许安装、指定 HOME、无障碍正常运行或实际直播性能。

## English build summary

Use JDK 17, Gradle 8.7, Android SDK 34 and Build-Tools 34.0.0. Run the first command block in the repository root. `assembleRelease` produces unsigned APKs. Sign all three with your own key and test on a separate device. The release installer accepts only the pinned upstream artifacts. No user data or stream configuration is required for building or running tests.
