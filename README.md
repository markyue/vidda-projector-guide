# Vidda C3S 轻桌面与轻直播

一套为海信 Vidda C3S、Android 14 做的遥控器桌面、可选天气和直播播放器。主页最多五个常用入口，向下展开全部应用。可以只装应用，也可以单独检查系统自启与后台服务。

**[下载三个 APK](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.0.2) · [给智能体的部署流程](AGENTS.md) · [安装与回退](docs/Install.md) · [实测与限制](docs/Results.md) · [English](#english)**

![轻桌面渲染示例，含五个演示应用和模拟天气](docs/home.png)

*图由界面测试生成，应用卡片、时间和天气均为演示数据。安装后根据本机应用排列，首次使用自行选城。*

## 把这句话发给智能体

> 请读取 https://github.com/markyue/vidda-c3s-guide 的 AGENTS.md，按 v1.0.2 给我的 Vidda C3S 部署三个应用。先核对设备和安装包，记录原桌面，试开通过后再切换主页。帮我设置天气，说明开屏助手权限。直播只用我自己提供的清单，没有就留空。把轻桌面设为默认主屏；先预演精简，可以冻结厂家冗余组件，保留 DRM，最后验收并告诉我怎么恢复。桌面和厂商组件的情况见“桌面与厂商组件说明”。

## 直接安装

从同一版本下载，按下表顺序安装。三个 APK 使用同一项目发布证书。下载后可核对 [SHA-256](release/1.0.2/SHA256SUMS) 与 [签名信息](release/1.0.2/manifest.json)。不要把自编译包与发行包混装。

| 下载 | 功能 | 系统要求 |
| --- | --- | --- |
| [轻桌面天气](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.2/C3S-Weather-1.0.2.apk) | 供桌面按需调用，无独立图标。支持手动选城、按网络估算、关闭 | Android 14+ |
| [轻直播](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.2/C3S-Live-1.0.2.apk) | 选台、收藏、同频道多线路切换、查看码率与缓冲。可单独使用 | Android 8.0+ |
| [轻桌面](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.2/C3S-Home-1.0.2.apk) | 主屏、影视直达、可选开屏助手与退出确认。桌面无联网权限 | Android 14+ |

**直播初始为空。** 自备有权使用的 M3U、TXT 或 HTTPS 清单订阅。没有内置频道、线路、订阅地址或远程备用目录。无文件选择器的电视可以用配套工具传入清单。[导入与更新](docs/Live.md)

**先试开再设默认。** 试开通过后把轻桌面设为默认主屏；桌面和厂商组件的情况见下面的[桌面与厂商组件说明](#桌面与厂商组件说明)。没有无障碍授权也能用桌面和直播。助手仅处理部分视频应用中可识别的关闭提示，不能保证跳过所有广告。自动确认退出需要另行开启。影视入口依赖设备上已有的官方客户端、账号及服务权限。

## 怎样复现和检查

- [安装、试开与恢复](docs/Install.md) 包括签名、遥控器检查、失败处理和卸载边界。
- [桌面与提示处理](docs/Launcher.md) 记录启动、返回、应用切换和避免误点的条件。
- [调试权限与遥控器](docs/Debugging.md) 一步步说明怎么打开开发者模式和 ADB 调试、连接授权，以及用命令代替遥控器（键码、`am start`、`dumpsys`、截图）。
- [直播](docs/Live.md) 说明清单格式、换台策略、可选更新和如何定位卡顿。
- [系统精简工具](tools/README.md) 默认只读。仅在已核对的固件上按档停用，逐项记录原值。另见[手工检查方法](docs/Optimize.md)。
- [测试记录](docs/Results.md) 区分开发版真机实测和公开版离线测试。不同固件、信号和网络会改变结果。

## 桌面与厂商组件说明

本项目的目标就是用自制的轻桌面替换厂家桌面：把轻桌面（`tv.c3s.guide.home`）设为默认主屏，并按需冻结厂家预装的冗余组件。设置默认主屏和冻结厂家冗余组件都属于本项目范围。

- **默认主屏是自制轻桌面。** 在样机上，HOME 角色的持有者是轻桌面；这套固件的 `persist.vt.use_home_pkg` 也指向轻桌面。按主页键回到的是轻桌面。
- **厂家冗余组件可以冻结。** 样机上已冻结约 30 个厂家预装包，类别包括其他厂家桌面（当贝桌面）、应用市场、海信的广告、演示、语音、消息推送、上报等服务，以及系统“设置”应用。
- **海信 Vidda 上的“原厂桌面”就是聚好看自带的桌面。** 它是 `com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity`，和电影、电视剧、综艺等插件页面在同一个 APK 里（聚好看是这些插件的 RePlugin 宿主）。冻结其他组件后，系统里仍能作为主屏的只剩它和开机向导 `com.android.provision`。它不是默认主屏；它需要保持启用，只是因为禁用聚好看会让视频播放不可用。不要修改或重新签名聚好看 APK。
- **恢复方法（操作说明）。** 重新启用被冻结的包：`adb -s "$TARGET" shell pm enable --user 0 <包名>`；如果该包是为当前用户卸载的，改用 `adb -s "$TARGET" shell pm install-existing --user 0 <包名>`。把默认主屏切回之前的主屏：`adb -s "$TARGET" shell cmd package set-home-activity --user 0 <之前的主屏组件>`，或用部署记录执行 `python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply`。

- [从源码构建](docs/Build.md) 覆盖三个模块、测试和自行签名。项目代码采用 [MIT](LICENSE)，第三方数据和组件另见[许可说明](NOTICE.md)。

## English

A remote-first Android TV launcher, an optional weather service and a bring-your-own-playlist live TV player for the Hisense Vidda C3S. The UI is in Chinese. The complete deployment targets Android 14. The standalone player supports Android 8.0 and later.

Use [the release](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.0.2), verify the [hashes](release/1.0.2/SHA256SUMS) and install Weather, Live, then Home. Test Home before selecting it as default, then set the light launcher as the default HOME; see [Launcher and vendor components](#launcher-and-vendor-components). Accessibility, weather, subscription refresh and system tuning are optional. **No channels, stream endpoints or default subscriptions are included.** Import your own authorized playlist.

Since v1.0.2 Home is Direct Boot aware and shows a boot screen (landscape, clock, date, "starting" dots) before the user is unlocked; `deploy.py home --apply` also sets the firmware boot property `persist.vt.use_home_pkg` to `tv.c3s.guide.home` (restored on rollback), so the vendor launcher no longer appears first after a reboot. Agents should read [AGENTS.md](AGENTS.md) first; if ADB is not set up yet, follow [Debugging and remote control](docs/Debugging.md). The [tuning CLI](tools/README.md#en) supports dry runs and per-device rollback. [Build instructions](docs/Build.md) and [test results](docs/Results.md) distinguish reference-device observations from release checks. Independent community project, unaffiliated with device manufacturers or content providers.

## Launcher and vendor components

The goal of this project is to replace the vendor launcher with the community light launcher: set the light launcher (`tv.c3s.guide.home`) as the default HOME, and optionally freeze redundant vendor packages. Setting the default HOME and freezing vendor bloat are both in scope.

- **The default HOME is the light launcher.** On the reference device the HOME role holder is the light launcher, and this firmware's `persist.vt.use_home_pkg` also points to it. The HOME key returns to the light launcher.
- **Vendor bloat can be frozen.** About 30 vendor packages are frozen on the reference device: another vendor launcher (Dangbei launcher), an app market, Hisense ad, demo, voice, message-push and reporting services, and the system Settings app.
- **On Hisense Vidda, the "original launcher" is the launcher built into the 聚好看 video app.** It is `com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity`, in the same APK as the movie, series and variety plugin pages (聚好看 is the RePlugin host for those plugins). After the other packages are frozen, the only remaining HOME-capable activities are this one and the setup wizard `com.android.provision`. It is not the default HOME; it stays enabled only because disabling 聚好看 would break video playback. Do not modify or re-sign the 聚好看 APK.
- **Recovery (how-to).** Re-enable a frozen package with `adb -s "$TARGET" shell pm enable --user 0 <package>`, or `adb -s "$TARGET" shell pm install-existing --user 0 <package>` if it was uninstalled for the user. Switch the default HOME back with `adb -s "$TARGET" shell cmd package set-home-activity --user 0 <previous HOME component>`, or run `python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply` with the deployment journal.
