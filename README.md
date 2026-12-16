# Vidda C3S 轻桌面与轻直播

一套为海信 Vidda C3S、Android 14 做的遥控器桌面、可选天气和直播播放器。主页最多五个常用入口，向下展开全部应用。可以只装应用，也可以单独检查系统自启与后台服务。

**[下载三个 APK](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.0.1) · [给智能体的部署流程](AGENTS.md) · [安装与回退](docs/Install.md) · [实测与限制](docs/Results.md) · [English](#english)**

![轻桌面渲染示例，含五个演示应用和模拟天气](docs/home.png)

*图由界面测试生成，应用卡片、时间和天气均为演示数据。安装后根据本机应用排列，首次使用自行选城。*

## 把这句话发给智能体

> 请读取 https://github.com/markyue/vidda-c3s-guide 的 AGENTS.md，按 v1.0.1 给我的 Vidda C3S 部署三个应用。先核对设备和安装包，记录原桌面，试开通过后再切换主页。帮我设置天气，说明开屏助手权限。直播只用我自己提供的清单，没有就留空。先预演精简，保留原厂桌面和 DRM，最后验收并告诉我怎么恢复。

## 直接安装

从同一版本下载，按下表顺序安装。三个 APK 使用同一项目发布证书。下载后可核对 [SHA-256](release/1.0.1/SHA256SUMS) 与 [签名信息](release/1.0.1/manifest.json)。不要把自编译包与发行包混装。

| 下载 | 功能 | 系统要求 |
| --- | --- | --- |
| [轻桌面天气](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.1/C3S-Weather-1.0.1.apk) | 供桌面按需调用，无独立图标。支持手动选城、按网络估算、关闭 | Android 14+ |
| [轻直播](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.1/C3S-Live-1.0.1.apk) | 选台、收藏、同频道多线路切换、查看码率与缓冲。可单独使用 | Android 8.0+ |
| [轻桌面](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.0.1/C3S-Home-1.0.1.apk) | 主屏、影视直达、可选开屏助手与退出确认。桌面无联网权限 | Android 14+ |

**直播初始为空。** 自备有权使用的 M3U、TXT 或 HTTPS 清单订阅。没有内置频道、线路、订阅地址或远程备用目录。无文件选择器的电视可以用配套工具传入清单。[导入与更新](docs/Live.md)

**先试开再设默认。** 保留原厂桌面。没有无障碍授权也能用桌面和直播。助手仅处理部分视频应用中可识别的关闭提示，不能保证跳过所有广告。自动确认退出需要另行开启。影视入口依赖设备上已有的官方客户端、账号及服务权限。

## 怎样复现和检查

- [安装、试开与恢复](docs/Install.md) 包括签名、遥控器检查、失败处理和卸载边界。
- [桌面与提示处理](docs/Launcher.md) 记录启动、返回、应用切换和避免误点的条件。
- [直播](docs/Live.md) 说明清单格式、换台策略、可选更新和如何定位卡顿。
- [系统精简工具](tools/README.md) 默认只读。仅在已核对的固件上按档停用，逐项记录原值。另见[手工检查方法](docs/Optimize.md)。
- [测试记录](docs/Results.md) 区分开发版真机实测和公开版离线测试。不同固件、信号和网络会改变结果。
- [从源码构建](docs/Build.md) 覆盖三个模块、测试和自行签名。项目代码采用 [MIT](LICENSE)，第三方数据和组件另见[许可说明](NOTICE.md)。

## English

A remote-first Android TV launcher, an optional weather service and a bring-your-own-playlist live TV player for the Hisense Vidda C3S. The UI is in Chinese. The complete deployment targets Android 14. The standalone player supports Android 8.0 and later.

Use [the release](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.0.1), verify the [hashes](release/1.0.1/SHA256SUMS) and install Weather, Live, then Home. Test Home before selecting it as default. Keep the original launcher enabled. Accessibility, weather, subscription refresh and system tuning are optional. **No channels, stream endpoints or default subscriptions are included.** Import your own authorized playlist.

Agents should read [AGENTS.md](AGENTS.md) first. The [tuning CLI](tools/README.md#en) supports dry runs and per-device rollback. [Build instructions](docs/Build.md) and [test results](docs/Results.md) distinguish reference-device observations from release checks. Independent community project, unaffiliated with device manufacturers or content providers.
