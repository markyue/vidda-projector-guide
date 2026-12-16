# 在另一台 Vidda C3S 上部署

本文件给收到仓库链接的智能体使用。目标是让用户用遥控器稳定回到同一桌面，能打开原有视频应用，按需启用天气和开屏助手，按自己的授权清单看直播。设备配置和凭据由该用户自己持有。

**版本 v1.0.2** · [调试权限与遥控器](docs/Debugging.md) · [安装和恢复](docs/Install.md) · [直播导入](docs/Live.md) · [可逆精简](tools/README.md) · [源代码构建](docs/Build.md)

## 桌面与厂商组件说明

本项目的目标就是用自制的轻桌面替换厂家桌面：把轻桌面（`tv.c3s.guide.home`）设为默认主屏，并按需冻结厂家预装的冗余组件。设置默认主屏和冻结厂家冗余组件都属于本项目范围。

- **默认主屏是自制轻桌面。** 在样机上，HOME 角色的持有者是轻桌面；这套固件的 `persist.vt.use_home_pkg` 也指向轻桌面。按主页键回到的是轻桌面。
- **厂家冗余组件可以冻结。** 样机上已冻结约 30 个厂家预装包，类别包括其他厂家桌面（当贝桌面）、应用市场、海信的广告、演示、语音、消息推送、上报等服务，以及系统“设置”应用。
- **海信 Vidda 上的“原厂桌面”就是聚好看自带的桌面。** 它是 `com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity`，和电影、电视剧、综艺等插件页面在同一个 APK 里（聚好看是这些插件的 RePlugin 宿主）。冻结其他组件后，系统里仍能作为主屏的只剩它和开机向导 `com.android.provision`。它不是默认主屏；它需要保持启用，只是因为禁用聚好看会让视频播放不可用。不要修改或重新签名聚好看 APK。
- **恢复方法（操作说明）。** 重新启用被冻结的包：`adb -s "$TARGET" shell pm enable --user 0 <包名>`；如果该包是为当前用户卸载的，改用 `adb -s "$TARGET" shell pm install-existing --user 0 <包名>`。把默认主屏切回之前的主屏：`adb -s "$TARGET" shell cmd package set-home-activity --user 0 <之前的主屏组件>`，或用部署记录执行 `python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply`。

## 1. 取得工具与检查目标

- 取得 [v1.0.2 源码包](https://github.com/markyue/vidda-c3s-guide/archive/refs/tags/v1.0.2.zip)，解压并进入含本文件的根目录。使用 Python 3.9+ 和可信的 Android SDK Platform-Tools。安装发行包不需要 Java、Gradle、开发者私钥或 GitHub 登录。
- **还没有 ADB 连接？** 先按 [调试权限与遥控器](docs/Debugging.md) 一步步打开开发者模式、ADB 调试并完成授权；那里也列了遥控器键码、`am start`、`dumpsys`、截图的用法。
- 确认用户拥有或管理设备，操作在当前授权范围内。只使用用户指定的目标。通过网络调试时，按本机屏幕显示的配对端口和调试端口操作，由机主核对指纹。禁止扫描局域网、猜 IP、自动接受配对、复制别人的调试密钥。
- 让机主选择空闲时段，确认没有正在播放、升级、切换用户或正在进行的安装。先确认当前主屏可用，并阅读上面的[桌面与厂商组件说明](#桌面与厂商组件说明)。设备端提示、无障碍或受限设置由本人判断和确认。
- 命令示例使用 POSIX shell。Windows 使用 `py -3`，将变量换成本机参数。`TARGET` 是这次已授权连接的精确序列号。`PRIVATE` 是仓库外、不会同步到云端的本机私有目录，每轮使用新文件名。不要发送真实终端输出。

```sh
umask 077
TARGET='REPLACE_WITH_ONE_AUTHORIZED_ADB_TARGET'
PRIVATE="$HOME/.local/state/c3s-guide/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$PRIVATE"
STATE="$PRIVATE/install.json"
python3 tools/deploy.py -s "$TARGET" inspect
python3 tools/vidda_lite.py -s "$TARGET" inspect
```

安装工具核对 `Hisense / VL7R-S / VIDAA_TV / Android 14 / SDK 34 / 用户 0`。不匹配就停止设备写入，只报告兼容性。安装应用和停用系统包分开处理。后者还要严格匹配系统软件、增量版本及目标包身份。不要把设备标识、旧主屏、位置、清单、账号或原始日志放入仓库、群聊和 Issue。

## 2. 校验并安装三个应用

```sh
python3 tools/deploy.py fetch
python3 tools/deploy.py -s "$TARGET" install
```

`fetch` 只下载固定发行版并按仓库中的 [manifest.json](release/1.0.2/manifest.json) 校验 SHA-256。预演会列出 `KEEP` 和 `INSTALL`。出现冲突、未知原主屏或任何非零退出码就停在当前步骤。不要以卸载旧应用、强行覆盖或降级绕过失败。

已获安装授权且预演通过后运行以下命令，每条成功后再运行下一条。

```sh
python3 tools/deploy.py -s "$TARGET" install --state "$STATE" --apply
python3 tools/deploy.py -s "$TARGET" preview --state "$STATE" --apply
```

脚本记录原主屏和本次新增包，按天气、直播、桌面顺序安装并复查设备上的 APK 摘要。试开不会设置默认桌面。用遥控器移动焦点、上下翻页、进入系统设置再返回，实际点开一个已安装的视频应用，确认能出画、有声音、能返回。回到轻桌面前台再继续，必要时重新执行 `preview`。没有遥控器或真机观察时，明确写“未验证”。

## 3. 切换主页并按需启用功能

已获切换主屏授权且试开通过后再运行。本步骤把轻桌面设为默认主屏，并把开机主屏属性 `persist.vt.use_home_pkg` 设为 `tv.c3s.guide.home`（缺了这一项，重启后会先出现原厂桌面）。若命令方式未生效而系统提供“默认应用”界面，可以在其中选择轻桌面，再按 [开机直接进轻桌面](docs/Install.md#开机直接进轻桌面) 补设属性。

从 v1.0.1 升级的设备：同证书，按天气、直播、桌面顺序 `adb install -r` 覆盖三个 1.0.2 APK，再按 [开机直接进轻桌面](docs/Install.md#开机直接进轻桌面) 记下原值并设置属性。v1.0.1 的部署记录格式不同，回退仍用 v1.0.1 源码包里的工具和当时的记录文件，属性按记下的原值手动写回。

```sh
python3 tools/deploy.py -s "$TARGET" home --state "$STATE" --apply
python3 tools/deploy.py -s "$TARGET" verify --state "$STATE"
```

1. 主屏键、应用内退出和系统返回各试至少两次。观察是否回到同一桌面，有无闪回厂商界面。核对 [桌面处理边界](docs/Launcher.md)。原生影视入口只使用可解析的官方组件，保留会员校验。
2. 天气默认等待选择。从首个卡片向上按确定。让用户在电视上选择城市、网络估算或关闭。天气组件没有独立入口。不把城市写入代码或分享记录。
3. 点击桌面右上角的开屏助手。说明无障碍可以读取窗口文字、截取窗口图像并可能接收按键。只在用户愿意时由其在系统设置启用。自动确认退出另有开关。不得用命令强授、替换其他无障碍服务或远程点击同意。测试明确可关闭的提示、正常播放、主动返回、未知弹窗和暂停服务。没有出现广告只能记作“未触发”。
4. 轻直播首次应展示“添加频道”。无清单即完成空配置验收。**不自行找源、不抄样机线路、不把用户地址写入源码、APK、命令历史或公开文档。** 用户有合法清单时按[直播导入](docs/Live.md)操作，验证两台切换、返回、收藏、播放信息和退出。订阅由用户单独选择，电视端确认后才生效。

## 4. 系统精简单独实施

先读[范围与风险](tools/README.md#scope)和[系统检查](docs/Optimize.md)。每次只预演一档。`ads` 可能影响投屏，`voice` 会影响语音，`optional` 涉及多项厂商功能。用户只要求装应用时跳过本节。不要以达到固定停包数量为目标。

```sh
python3 tools/vidda_lite.py -s "$TARGET" plan --profile ads
```

明确授权并接受该档功能损失，且预演包含可改项目时，再应用并验证。其他档使用各自的全新记录文件。

```sh
python3 tools/vidda_lite.py -s "$TARGET" plan --profile ads --apply --backup "$PRIVATE/ads.json"
python3 tools/vidda_lite.py -s "$TARGET" verify --backup "$PRIVATE/ads.json"
```

无合格项时不会创建备份，跳过对应验证。不要自动重启、刷机、提权、锁频、改温控、改 DRM 或替换视频客户端。聚好看保持启用，原因见[桌面与厂商组件说明](#桌面与厂商组件说明)。出现功能回归立即回退。获准重启时，启动后和约三分钟后分别复查主屏、授权、播放和后台状态。

## 5. 回退和交付

按变更逆序回退。用真实存在的原记录替换示例路径。先预演，确认目标一致，再应用。若只做了应用部署，跳过第一组。回退前先在设置里关闭本次开启的助手。

```sh
python3 tools/vidda_lite.py -s "$TARGET" restore --backup "$PRIVATE/ads.json"
python3 tools/vidda_lite.py -s "$TARGET" restore --backup "$PRIVATE/ads.json" --apply
```

```sh
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE"
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply
```

默认只恢复原主屏并保留应用。只有在原主屏已恢复可用、机主明确同意删除本次新增应用及其数据后，才可使用 [卸载步骤](docs/Install.md#删除本次新增的应用)。断线后先查设备和原记录，不能反复重放写命令。

交付时说明应用版本、真实完成项、跳过项、未验证项、回退记录的本机位置和具体命令。用 [实测模板](docs/Results.md) 记录本机数据。对外分享只留脱敏汇总，结束后按需关闭网络调试。

## English handoff

Use the pinned source archive and release together. Review the commands above in order. `fetch` is host-only. `inspect` and `verify` are read-only. Other device commands need `--apply` for writes. Never enroll accessibility, add streaming endpoints or tune system packages by default. Setting the light launcher as the default HOME and freezing vendor bloat are in scope; see "Launcher and vendor components" below. Protect private journals, and distinguish tests on this target from reference measurements. No ADB connection yet? Follow [docs/Debugging.md](docs/Debugging.md) (developer mode, wireless debugging, pairing, remote keycodes, `am start`, `dumpsys`, screenshots). `home --apply` also sets `persist.vt.use_home_pkg` so Home starts first after reboot; `restore --apply` puts the recorded value back.

## Launcher and vendor components

The goal of this project is to replace the vendor launcher with the community light launcher: set the light launcher (`tv.c3s.guide.home`) as the default HOME, and optionally freeze redundant vendor packages. Setting the default HOME and freezing vendor bloat are both in scope.

- **The default HOME is the light launcher.** On the reference device the HOME role holder is the light launcher, and this firmware's `persist.vt.use_home_pkg` also points to it. The HOME key returns to the light launcher.
- **Vendor bloat can be frozen.** About 30 vendor packages are frozen on the reference device: another vendor launcher (Dangbei launcher), an app market, Hisense ad, demo, voice, message-push and reporting services, and the system Settings app.
- **On Hisense Vidda, the "original launcher" is the launcher built into the 聚好看 video app.** It is `com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity`, in the same APK as the movie, series and variety plugin pages (聚好看 is the RePlugin host for those plugins). After the other packages are frozen, the only remaining HOME-capable activities are this one and the setup wizard `com.android.provision`. It is not the default HOME; it stays enabled only because disabling 聚好看 would break video playback. Do not modify or re-sign the 聚好看 APK.
- **Recovery (how-to).** Re-enable a frozen package with `adb -s "$TARGET" shell pm enable --user 0 <package>`, or `adb -s "$TARGET" shell pm install-existing --user 0 <package>` if it was uninstalled for the user. Switch the default HOME back with `adb -s "$TARGET" shell cmd package set-home-activity --user 0 <previous HOME component>`, or run `python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply` with the deployment journal.
