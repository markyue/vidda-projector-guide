# 从公开源码构建

[首页](../README.md) · [安装发布版](Install.md) · [第三方说明](../NOTICE.md)

## 工具

构建验证使用 JDK 17、Gradle 8.7、Android Gradle Plugin 8.5.2、Android SDK Platform 34 和 Build-Tools 34.0.0。请把已安装的 `gradle`、`java` 和 SDK 工具加入 PATH，设置 `ANDROID_HOME`。首次构建时 Gradle 需要从 Google Maven 和 Maven Central 下载依赖。项目使用系统安装的 Gradle，不含 Gradle Wrapper 或开发者密钥。部署脚本仅需 Python 3.9+ 标准库及 adb。完整的壁纸测试需要 POSIX 环境、FFmpeg（含 libx264）和 ffprobe。缺少相应条件时查看测试报告中的跳过项。

```sh
gradle --version
gradle --max-workers=3 testDebugUnitTest lintRelease assembleRelease
python3 -B -m unittest discover -s tests -v
```

如果所有依赖均已在本地缓存，可以给 Gradle 加 `--offline`。Robolectric 4.14.1 还需要 API 34 测试运行库，其依赖下载独立于 Gradle。离线部署 ZIP 提供已签名 APK 和源码，不随附 SDK、构建工具链或 Maven 依赖。单测无需连接投影仪或真实订阅服务。

| 模块 | 位置 | 输出 APK |
| --- | --- | --- |
| `:weather` | [weather](../weather) | `weather/build/outputs/apk/release/weather-release-unsigned.apk` |
| `:live` | [live/app](../live/app) | `live/app/build/outputs/apk/release/live-release-unsigned.apk` |
| `:home` | [home](../home) | `home/build/outputs/apk/release/home-release-unsigned.apk` |

桌面和天气共用 [数据协议](../shared/tv/c3s/guide/forecast) 和 [城市表](../shared-assets)。轻直播使用 Media3 1.4.1。直播目录由本机导入，构建时不需要播放地址、密码、订阅或样机文件。

## 单独运行 Java 检查

[ChecksTest](../home/src/test/java/tv/c3s/guide/home/ChecksTest.java) 已将 [17 个独立检查](../home/checks)纳入 Gradle 测试，统计总数时只算一次。若只想在 JDK 17 复测分类返回、提示识别、城市表等纯 Java 规则，可在源码根目录执行以下 POSIX 命令。此处不需要 Android SDK。

```sh
(
    set -eu
    CHECKS="$(mktemp -d)"
    javac -encoding UTF-8 -d "$CHECKS" -sourcepath home/src/main/java:shared home/checks/*.java
    for file in home/checks/*.java; do
        name="$(basename "$file" .java)"
        case "$name" in
            CityTest) java -cp "$CHECKS" tv.c3s.guide.forecast.CityTest shared-assets/cities.tsv ;;
            SkyTest) java -cp "$CHECKS" tv.c3s.guide.forecast.SkyTest ;;
            *) java -cp "$CHECKS" "tv.c3s.guide.home.$name" ;;
        esac
    done
)
```

## 可选的画面生成

- **示意图**　测试只绘制合成应用和演示数据。先建空目录，再执行 `gradle -Dshots=/absolute/output/directory testDebugUnitTest --rerun-tasks`，把占位目录替换为本机绝对路径。发布前逐张确认内容。
- **内置动态壁纸**　源码已附带静帧和 20 秒无声循环。要重新生成，准备 C++17 编译器、Bash、含 libx264 的 FFmpeg 和 ffprobe，在独立测试目录中运行 `bash tools/make_ambient.sh`。该脚本使用[程序生成的风景](../tools/make_ambient.cpp)，会覆盖 `home/src/main/assets/` 下的 `aerial-still.jpg` 和 `aerial-flight.mp4`。完整视频应为 1920×1080、24 帧每秒、480 帧。给已安装的桌面换视频请用[本地导入工具](Wallpaper.md)，无需重编译。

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

## 核验 v1.3.5

以下命令以从本仓库可信版本取得的摘要为准。用 `apksigner` 逐个比对签名证书 SHA-256。Android 安装时也会核验签名。

```sh
python3 tools/deploy.py fetch
DIR="$HOME/.cache/vidda-projector-guide/1.3.5"
if [ -d apks ]; then DIR=apks; fi
for app in Weather Live Home; do
    apksigner verify --verbose --print-certs "$DIR/C3S-$app-1.3.5.apk" || exit 1
done
```

发布证书 SHA-256 为 `878c72e9aca3b2960f1d22564655f6fcdbd3dd532ea70d3c38da21dadeedd40b`。每个文件的名称、字节数、包名和哈希见 [manifest.json](../release/1.3.5/manifest.json)。自行构建的签名、构建元数据等可能不同，不要求大家重签后得到相同哈希。

## 验证范围

本次发布在 JDK 17 和 Android SDK 34 上构建三份 Release APK。Android JVM 测试 152 项通过，含轻桌面 134、轻直播 16、天气 2。17 组独立 Java 检查也已单独执行。Python 测试 100 项通过，覆盖 FFmpeg 实际转码、模拟设备升级、开机标记补齐与恢复、同款素材校验和无网络预演。Release Lint 报告零错误，17 个警告（home 12、weather 2、live 3），涉及横屏声明、矢量图、视图构造、多语言布局和旧系统备份配置。

- Android JVM 测试覆盖遥控移焦、首排排序、空应用列表、启动过渡、时钟、选城、屏保输入、分类返回、提示规则、空直播清单、导入回退、HTTPS 订阅和换台策略。4K 图形层的 6 项 UhdStageTest 覆盖 vendor.display-size 解析、自动/强制/清除和 1080/4K 静帧取值。可在各模块的 `build/reports/tests/testDebugUnitTest/` 查看结果。
- Python 测试覆盖发行清单、权限边界、只读预演、历史包升级、离线包校验、断线、开机属性和主屏恢复、单机遥控、频道暂存及壁纸、图标导入恢复。模拟 ADB 和模拟 HTTP 响应用于核对命令、状态和失败处理。
- 社区包没有在同型号设备上单独验收。模拟测试不能证明厂商允许侧载、HOME 生效、首帧顺序、解码表现或实际直播性能。真机历史样本单列在[测试与限制](Results.md)。

## English build summary

Use JDK 17, Gradle 8.7, Android SDK 34 and Build-Tools 34.0.0. Run the first command block in the repository root. `assembleRelease` produces unsigned APKs. Sign all three with your own key and test on a separate device. The release installer accepts only the pinned upstream artifacts. No user data or stream configuration is required for building or running tests.
