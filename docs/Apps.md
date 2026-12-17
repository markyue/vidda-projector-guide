# 可选播放软件：Happ、SmartTube 与聚合播放器

本项目只提供轻桌面、天气、开屏助手与轻直播。下面这些第三方软件**不随本项目打包或分发**；部署时由智能体问一次是否需要，有需求才装。**本项目不提供、不推荐、不验证任何节点、订阅、接口或直播源。**

## 推荐

| 软件 | 用途 | 官方来源 | 机主自备 |
| --- | --- | --- | --- |
| **Happ** | Android TV 上的代理工具（Proxy Utility），可扫码或 Web Import 导入订阅后连接节点 | <https://happ.su/> · [Android TV 说明](https://www.happ.su/main/zh/faq/android-tv) | 自己的订阅/节点 |
| **SmartTube** | 开源 YouTube 电视客户端：无广告、SponsorBlock、8K/60fps、不依赖 Google 服务 | [yuliskov/SmartTube Releases](https://github.com/yuliskov/SmartTube/releases) | 能访问 YouTube 的网络与账号 |
| **影视TV（FongMi/TV）** | 开源 Android TV 聚合播放器，可自行配置接口 | [FongMi/TV Releases](https://github.com/FongMi/TV/releases) | 自己的接口/配置 |
| **TVBox / 影视仓** | 同类聚合播放器（多为 TVBox 分支） | 各自官方发布页 | 自己的接口/配置 |
| **Kodi** | 开源媒体中心 | <https://kodi.tv/download/android> | 本地/局域网媒体，插件自选 |
| **Jellyfin** | 自建媒体服务器客户端 | <https://jellyfin.org/downloads/> | 自己的 Jellyfin 服务器 |
| **Nova Video Player** | 本地/局域网视频播放器 | [Nova Releases](https://github.com/nova-video-player/aos-AVP/releases) | 自己的媒体 |
| **VLC** | 本地/网络串流播放器 | <https://www.videolan.org/vlc/download-android.html> | 自己的媒体 |

## 边界

- **不提供节点。** Happ 的订阅/节点、聚合播放器的接口与订阅、直播源等要机主自己准备，并确认自己有权访问这些内容。本项目不提供、不推荐、不验证，也不代填。
- 只从官方发布页或机主自己提供的 APK 安装。不要装“内置源”“破解版”等来源不明的修改版。
- 这些是第三方应用，安装与使用遵循它们自己的许可和服务条款；安全、隐私与合规由机主自行判断。
- 不卸载或覆盖机主已有的同包名应用；包名相同但签名不同时停下，不要卸载旧版。

## 安装与卸载

部署或升级完成后，智能体按 [AGENTS.md 第 7.6 节](../AGENTS.md) 主动问一次要不要。有需求才从上面的官方来源取得 APK（或使用机主给的文件），逐个安装：

```sh
adb -s "$TARGET" install -r /absolute/path/to/app.apk
```

安装前用 `aapt2 dump badging` 或 `adb shell dumpsys package <包名>` 核对包名和版本；装完能从轻桌面的应用列表打开一次即通过。要卸载时先问机主：

```sh
adb -s "$TARGET" uninstall <包名>
```

常见包名（以实际 APK 为准）：SmartTube 稳定版 `org.smarttube.stable`、测试版 `org.smarttube.beta`；影视TV `com.fongmi.android.tv`；Kodi `org.xbmc.kodi`；Jellyfin `org.jellyfin.androidtv`；Nova `org.courville.nova`；VLC `org.videolan.vlc`。Happ 的包名与 TV 版界面以实际 APK 为准。
