# Vidda 投影轻桌面与轻直播

**把 Vidda C3S 的主页，换成一张干净、顺手、可回退的极光桌面。**

**新版已实装聚合搜索：一个搜索框，直达腾讯、优酷、爱奇艺/华数与芒果。**

**当前公开发行包 v1.3.5**　参考机型 Vidda C3S（Android 14）　MIT 开源　默认无需 root　独立社区项目

![轻桌面渲染示例，使用演示应用和模拟天气](docs/home.png)

*测试环境生成的示意图。预览中的应用图案为原创示例。安装后使用电视上各应用提供的横幅或图标，首次查看天气时自行选择城市。*

**为什么值得试**

- **一个搜索框，直达四家（新版已实装）**　暗色 tvOS / HIG 风格搜索页，带热搜与「猜你想搜」联想词、3×12 屏幕键盘和 2:3 海报卡片结果。搜到就能去对应的正版客户端：腾讯 → 云视听极光详情，优酷 → 酷喵详情，爱奇艺/华数 → 聚好看原厂详情（简介、选集），芒果 → 聚好看内置播放器（带选集）。桌面中央还有「搜索电影、电视剧、综艺」玻璃胶囊快捷条；收藏应用按一次上即到，遥控器搜索键/爱心键可直接呼出。运行时只需普通应用权限，**不依赖 root**。需要自备有效的聚好看登录会话（不随仓库或安装包分发；未配置时搜索条与快捷键自动隐藏），实际内容与播放权益以各平台为准。详见[聚合搜索说明](docs/Search.md)。
- **更顺手的轻桌面**　首排最多六个常用应用，只留图标；按下平滑展开其他应用，长按确定可以整理顺序。时钟和天气支持五档字号、五档字重。首排或顶栏按一次返回，整片原创极光、雪山与湖面就是全屏动态屏保。也可以按需导入与 Mac 同款的洛杉矶夜景 4K 航拍。
- **4K 面板上的 4K 图形层**　在 C3S 上，轻桌面、影视直达、开屏助手、选城页和轻直播界面自动按 3840×2160 重新绘制；窗口、布局与遥控仍是 1920×1080，未改全局分辨率。系统设置及其它 App 不在这一层内。
- **RAYN 天气与极简离线日常**　v1.3.5 随包附带 RAYN 天气改版；首页天气组件跟随 RAYN 里选定的城市，数据来自免费的 Open-Meteo。桌面平时不联网，只有「传安装包」页面临时开启局域网端口；日常使用无需电脑常开。
- **轻直播，不内置任何源**　导入自己有权使用的 M3U、TXT 或可选 HTTPS 订阅。支持分组、收藏、返回上一台、同频道多线路切换，还能查看分辨率、实际渲染帧率、声道、估算码率与缓冲。新安装的频道列表为空。
- **先试开，再切换**　四个同签名的社区 APK 附带发布证书、SHA-256 与离线部署包。可把仓库交给本机智能体，按手册核对机型、预演安装、试开验收；切换默认主屏前保留原主屏与开机记录，覆盖升级保留应用数据，按记录恢复。原厂影视和系统设置保留。

**下载与文档**　[v1.3.5 离线部署包](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/c3s-guide-1.3.5-offline.zip) · [四个 APK](https://github.com/markyue/vidda-projector-guide/releases/tag/v1.3.5) · [聚合搜索说明](docs/Search.md) · [智能体部署手册](AGENTS.md) · [安装与恢复](docs/Install.md) · [English](#english)

**版本提示**　当前公开发行包为 v1.3.5。聚合搜索已进入[社区版主分支](https://github.com/markyue/vidda-projector-guide/tree/main/home)，已集成搜索页、中央快捷条、功能开关与遥控快捷键；[正式发行包](https://github.com/markyue/vidda-projector-guide/releases/latest)将在下一个版本中打包。会话与功能的配置方法见[聚合搜索说明](docs/Search.md)。

**v1.3.5 版本说明**　v1.3.5 随包附带 `C3S-Rayn-1.3.5.apk`，首页天气跟随 RAYN。轻桌面新增设置页，可将开机进入设为轻桌面或看电视直播；「传安装包」页面新增局域网地址二维码，手机扫码即可上传 APK。卡片菜单可卸载应用；可选播放软件按需安装，只给软件，**不提供节点、订阅、接口或直播源**。

**4K 桌面**　在 `vendor.display-size=3840x2160` 的 4K 面板上，轻桌面自动把全部自己的界面画进 3840×2160 的 4K 图形层（`is4kGraphicLayer=true`，Display Region 也切到 3840×2160）；没有这个层时仍是 1920×1080。系统设置和其它 App 不在这一层内。详见[桌面文档](docs/Launcher.md#4k-桌面图形层)。

**v1.3.5 新增 RAYN 天气**　首页天气组件改为**跟随 RAYN 天气**：随包附带 `C3S-Rayn-1.3.5.apk`；城市选择在 RAYN 里，首页组件的城市和数据（Open-Meteo，免费）自动同步；在首页天气上按确认或菜单键直接打开 RAYN，组件本身不再有独立的城市菜单。RAYN 也可单独安装（Android 14+，需系统 WebView 108+）。天气数据由 Open-Meteo 提供。

**遥控器菜单可卸载应用**　在首页或「更多应用」的卡片按菜单选「卸载应用」，经系统卸载确认后直接卸载。首页「设置」里的「传安装包」打开局域网传输页：页面显示上传地址和二维码，手机扫码即可打开上传页，上传 APK 后调起系统安装确认。不提供节点、订阅或接口。

**可选播放软件**　按需安装 Happ（代理工具）、SmartTube（YouTube 电视客户端）和聚合播放器（影视TV、TVBox、影视仓等）：部署时智能体会主动问一次，有需求才装。只给软件，**不提供节点、订阅、接口或直播源**。详见[可选播放软件](docs/Apps.md)。

## 新版已实装：聚合搜索

一个新的应用内搜索入口：顶部胶囊搜索框 + 热搜/联想词 + 屏幕键盘 + 海报卡片结果，一条搜索可直达腾讯（云视听极光）、优酷（酷喵）、爱奇艺/华数（聚好看原厂详情页，简介/选集）与芒果（聚好看直启播放）。桌面视觉中央新增搜索快捷条，遥控器搜索键/爱心键可直接呼出；设置里提供中央搜索框、热搜推荐、遥控器快捷键、电视直播优先、时钟与天气等开关。运行时为普通应用权限，**不依赖 root**；需要自备有效的聚好看登录会话（`jhk_session.json` 不入库；未配置时中央搜索条与遥控搜索快捷键自动隐藏，配置方法见 [聚合搜索说明](docs/Search.md)）。

聚合搜索已移植到社区版主分支 `home/`，界面与交互会在后续版本继续优化；**当前正式发行包仍为 v1.3.5，聚合搜索将在下个社区版本打包发布**。详细功能、会话配置与限制见 [聚合搜索说明](docs/Search.md)。

## 把仓库链接交给智能体

已安装社区版的用户可以直接发这一句。

> 请检查 https://github.com/markyue/vidda-projector-guide 的最新正式版，按仓库 AGENTS.md 给我已授权的 Vidda C3S 自动升级。空闲时校验并覆盖旧版，保留排序、天气、直播和自选壁纸。沿用已设置的默认主屏与开机标记，已是轻桌面且标记为空时补齐。升级后主动问我是否选用 Mac 同款的洛杉矶 4K 夜景。不要重启。

[自动升级流程](docs/Upgrade.md)会区分初装、旧版和已是最新版。开机风景时钟已内置，进入桌面后自动淡出，不用另装锁屏。已选自定义场景时会保留现状。

**[Mac 同款 4K 航拍](docs/Wallpaper.md#mac-la)**　选择后优先使用本机已有的同款文件。若需要联网，智能体先征得同意，再从 Apple 取约 560 MB 原片。项目不附带 Apple 视频。只导入你有权在目标设备使用的素材。

[应用图标和来源](docs/Icons.md#常用图标对照) · [时钟字号和字重](docs/Launcher.md#天气和时钟) · [自选视频](docs/Wallpaper.md#选择航拍素材) · [自备直播清单](docs/Live.md#选择频道来源) · [可选播放软件](docs/Apps.md)

## 选择安装方式

- **用智能体或电脑**　解压离线部署包，进入含 `AGENTS.md` 和 `apks/` 的目录，从[部署手册](AGENTS.md)开始。包含源码、手册、四包和校验清单。准备好 Python 3.9+ 和 Android SDK Platform-Tools 后，安装过程无需访问 GitHub。支持的固件可请求打开调试设置，机主在投影端开启调试、配对并确认授权。
- **用 U 盘**　若设备允许侧载，按下表顺序安装，再[试开与验收](docs/Install.md#不用电脑)。核对 [APK 的 SHA-256](release/1.3.5/SHA256SUMS) 和[社区签名证书](release/1.3.5/manifest.json)。四个应用使用同一发布证书。
- **从旧版升级**　部署工具可识别 v1.0.0、v1.0.1、v1.0.2、v1.1.0、v1.2.0、v1.3.0、v1.3.1 和 v1.3.2 的原始发行包。重新建立本轮记录，同时保留最早的主屏记录。覆盖升级保留应用数据，恢复本轮设置不会降级。遇到签名或摘要不一致时停止，保留原安装。

| 直接下载 | 功能 | 系统要求 |
| --- | --- | --- |
| [轻桌面天气](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/C3S-Weather-1.3.5.apk) | 由桌面按需调用。手动选城、按网络估算或关闭，无独立图标 | Android 14+ |
| [轻直播](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/C3S-Live-1.3.5.apk) | 选台、收藏、同频道多线路切换、查看码率与缓冲。可单独安装 | Android 8.0+ |
| [RAYN 天气](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/C3S-Rayn-1.3.5.apk) | 完整天气页；桌面天气组件的城市与数据跟随它。可单独安装 | Android 14+，系统 WebView 108+ |
| [轻桌面](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/C3S-Home-1.3.5.apk) | 主屏、时钟、动态屏保、影视直达、可选开屏助手与退出确认 | Android 14+ |

**给本机智能体的示例指令**

> 请按 markyue/vidda-projector-guide 的 v1.3.5 [部署手册](https://github.com/markyue/vidda-projector-guide/blob/v1.3.5/AGENTS.md)，给我指定的一台 Vidda C3S 部署四包。先核对设备、空闲状态和安装包，保存原主屏和开机属性。授权弹窗交给我。试开验证设置、播放和返回，通过后再切换默认主屏。帮我检查天气、排序、时钟、屏保和影视直达，主动问我是否选用 Mac 同款 4K 洛杉矶夜景。没有自备直播清单就留空。保留原厂影视和系统设置，暂不精简或重启。最后说明实测结果、未验证项和恢复方法。

需要自定义时可再附一句。

> 按图标指南核对我选中应用的实际包名，用我有权使用的图片逐个更换。每图保存独立记录，验证后用卡片菜单读取。按壁纸指南导入我选定的本地航拍，保留恢复记录。没有合适素材的项目沿用默认设置。

## 遥控器速查

| 想做什么 | 怎么按 |
| --- | --- |
| 排列应用 | 首排只显示应用图。按下展开下一排，按上回到原列。长按确定拿起，左右换位，确定保存或返回取消。按菜单管理首排 |
| 换图标 | 默认用已装应用的横幅或图标。[本地导入](docs/Icons.md#本机导入)后，在卡片按菜单选「读取自选图标」。选「恢复应用图标」立即切回，文件保留 |
| 选天气、调时钟 | 在首张卡片按上。确定查看预报，再按确定选城。天气聚焦时按左，上下切换字重与字号，左右预览五档，确定保存或返回取消 |
| 看风景 | 首排或顶栏短按返回进入全屏，按一次确定只唤醒。默认闲置约 45 秒开始动态背景，约 60 秒进入屏保。[切换航拍](docs/Wallpaper.md) |
| 搜电影、电视剧或综艺 | 桌面中央「搜索电影、电视剧、综艺」快捷条按确定进入；也可在收藏应用上按一次上到达。带搜索/收藏键的遥控器可直接呼出。需已配置有效的聚好看会话；相关入口可在设置中单独开关 |
| 找电影、电视剧或综艺 | 在顶栏选择「影视点播」，移到「影片分类」，上下选分类，按确定打开。实际入口取决于本机客户端 |
| 看直播 | 按顶栏的「看电视」直接进入轻直播。初始无频道、线路或默认订阅。请[导入自己有权使用的 M3U、TXT 或 HTTPS 订阅](docs/Live.md) |
| 改开机进入或其它入口 | 顶栏「设置」里切换开机进入轻桌面/看电视直播，或进入传安装包、开屏助手、系统设置 |

## 桌面与厂商组件说明

先试开轻桌面，再按需要把 `tv.c3s.guide.home` 设为默认 HOME。参考固件另有开机属性 `persist.vt.use_home_pkg`。部署工具分别记录和校验主屏与属性。开机信号源、固件启动顺序和解锁时机都可能影响最先看到的画面。[开机验收与恢复](docs/Install.md#开机直接进轻桌面)

在参考机型上，聚好看 `com.jamdeo.tv.vod` 同时提供厂商桌面和影视插件宿主。保留它和系统设置，勿拆包、重签或冻结相关入口。影视直达使用已有客户端的账号与播放权限。开屏助手须由机主在系统中开启无障碍服务，自动确认退出另有开关。关闭助手也可使用桌面、天气、壁纸和直播。

**已 root 设备的可选做法（非默认）**　仅面向已自行取得 root 的机主：[禁用聚好看 `LauncherActivity` 一个组件，让影视分类与原厂直启播放不再弹原厂桌面](docs/Rooted.md)。不改 APK、签名或默认 HOME，`pm enable` 可恢复；不需要过渡遮罩，也不需要常驻预热。同一文档还给出[可恢复的阻断系统更新（OTA）](docs/Rooted.md#可恢复地阻断系统更新ota)：把两个海信 `settings` 开关设为 1，并 `pm disable-user` 三个更新相关包（系统升级、USB 升级、播放器更新），附核对与恢复命令。**本仓库不提供 root 获取方法**，没有 root 的设备保持默认用法。

[系统精简](tools/README.md)单独预演，仅在机主要求且固件、包身份和版本匹配时逐档停用。恢复时按原记录逆序还原。不要用批量启用替代恢复。

[调试与授权](docs/Debugging.md) · [桌面与返回](docs/Launcher.md) · [系统检查](docs/Optimize.md) · [测试与限制](docs/Results.md) · [从源码构建](docs/Build.md) · [MIT 许可](LICENSE) · [第三方说明](NOTICE.md)

## English

A Chinese-language launcher for the Hisense Vidda C3S on Android 14. Pin up to six apps, set clock size and weight, open the original video client or use the included silent aurora screensaver. Weather uses RAYN and Open-Meteo. The launcher does not need a computer running; its own screens stay offline apart from a temporary LAN upload page while 传安装包 is open. The standalone live player supports Android 8.0 and up. **No channels, stream URLs, default subscriptions or login sessions are included.**

**New on the community main branch:** aggregated search with hot queries, suggestions, an on-screen keyboard and poster results. One query leads to Tencent / 云视听极光, Youku / 酷喵, iQIYI or Huashu through the original Juhaokan details, or Mango through the original player. A central search dock and remote shortcuts can be toggled in Settings. It runs with ordinary app permissions and does not require root, but needs an owner-supplied, valid Juhaokan session that is not bundled. Without it, the search dock and shortcuts stay hidden. Availability and playback rights depend on the providers as well as installed app versions. The source is ported to `main`; the **latest public release is still v1.3.5 without this feature**, and the next community release will package it. See [Search](docs/Search.md).

1. Get the [v1.3.5 offline deployment ZIP](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/c3s-guide-1.3.5-offline.zip) or the [four signed APKs](https://github.com/markyue/vidda-projector-guide/releases/tag/v1.3.5). Verify [SHA-256](release/1.3.5/SHA256SUMS) and [certificate](release/1.3.5/manifest.json). Install Weather, Live, RAYN, then Home. The [agent guide](AGENTS.md) covers a single owner-authorized target, backups, upgrades and recovery. The owner handles [pairing and permission prompts](docs/Debugging.md#english-summary) on the TV.
2. Try the launcher and check Settings, playback and Back before selecting it as HOME. Check the boot input, Android HOME role and firmware boot property separately. A Direct Boot landscape with a clock may appear before unlock. Firmware determines what appears first. Keep the stock video host and Settings enabled.
3. Hold OK to reorder apps. Move down to show more apps and up to return. On Weather, press Left to adjust the size and weight of the clock. Back on the home row or toolbar starts the full-screen video. Press OK once to wake without opening an app.

For [upgrades](docs/Upgrade.md), use the latest stable release on an authorized, idle projector. The startup clock is built in. Ask before selecting the optional [Los Angeles 4K aerial](docs/Wallpaper.md#mac-la). The installer checks for a matching local file first. A download from Apple requires separate permission. The release includes only the original aurora scene.

Accessibility, automatic exit confirmation and [system tuning](tools/README.md#en) are optional. Preserve the original deployment journal and create a new one for each upgrade. Restore keeps pre-existing apps and does not downgrade them. See [build instructions](docs/Build.md#english-build-summary), [test scope](docs/Results.md) and [third-party notices](NOTICE.md). Independent community project, unaffiliated with manufacturers or content providers.
