# Vidda C3S 轻桌面与轻直播

**社区版 v1.1.0**　六列应用随焦点放大，时间与天气在左上角排成一行。用遥控器整理常用应用、查看预报、打开原厂影视或自己的直播清单。在主页短按返回，极光和雪山就会铺满屏幕。轻桌面本身没有联网权限，日常使用无需常开电脑。

**[下载离线部署包](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.1.0/c3s-guide-1.1.0-offline.zip) · [三个 APK](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.1.0) · [智能体部署手册](AGENTS.md) · [安装与恢复](docs/Install.md) · [English](#english)**

![轻桌面渲染示例，使用演示应用和模拟天气](docs/home.png)

*测试环境生成的示意图。预览中的应用图案为原创示例。安装后使用电视上各应用提供的横幅或图标，首次查看天气时自行选择城市。*

**想换图标或航拍？** [常用图标对照表](docs/Icons.md#常用图标对照)可直接查看腾讯视频、爱奇艺、芒果 TV、哔哩哔哩、优酷等应用的横向图标。也可[挑选航拍视频](docs/Wallpaper.md#选择航拍素材)、[调整时钟字重](docs/Launcher.md#天气和时钟)或[导入自己的直播清单](docs/Live.md#选择频道来源)。这些可选内容在[智能体手册](AGENTS.md)中都有配置步骤。第三方图标和外部航拍素材仅提供来源线索，使用前请核对许可。

## 选择安装方式

- **用智能体或电脑**　解压离线部署包，进入含 `AGENTS.md` 和 `apks/` 的目录，从[部署手册](AGENTS.md)开始。包含源码、手册、三包和校验清单。准备好 Python 3.9+ 和 Android SDK Platform-Tools 后，安装过程无需访问 GitHub。支持的固件可请求打开调试设置，机主在投影端开启调试、配对并确认授权。
- **用 U 盘**　若设备允许侧载，按下表顺序安装，再[试开与验收](docs/Install.md#不用电脑)。核对 [APK 的 SHA-256](release/1.1.0/SHA256SUMS) 和[社区签名证书](release/1.1.0/manifest.json)。三个应用使用同一发布证书。
- **从旧版升级**　部署工具可识别 v1.0.0、v1.0.1 和 v1.0.2 的原始发行包。重新建立本轮记录，同时保留最早的主屏记录。覆盖升级保留应用数据，恢复本轮设置不会降级。遇到签名或摘要不一致时停止，保留原安装。

| 直接下载 | 功能 | 系统要求 |
| --- | --- | --- |
| [轻桌面天气](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.1.0/C3S-Weather-1.1.0.apk) | 由桌面按需调用。手动选城、按网络估算或关闭，无独立图标 | Android 14+ |
| [轻直播](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.1.0/C3S-Live-1.1.0.apk) | 选台、收藏、同频道多线路切换、查看码率与缓冲。可单独安装 | Android 8.0+ |
| [轻桌面](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.1.0/C3S-Home-1.1.0.apk) | 主屏、时钟、动态屏保、影视直达、可选开屏助手与退出确认 | Android 14+ |

**给本机智能体的示例指令**

> 请按 markyue/vidda-c3s-guide 的 v1.1.0 [部署手册](https://github.com/markyue/vidda-c3s-guide/blob/v1.1.0/AGENTS.md)，给我指定的一台 Vidda C3S 部署三包。先核对设备、空闲状态和安装包，保存原主屏和开机属性。授权弹窗交给我。试开验证设置、播放和返回，通过后再切换默认主屏。帮我检查天气、排序、时钟、屏保和影视直达。没有自备直播清单就留空。保留原厂影视和系统设置，暂不精简或重启。最后说明实测结果、未验证项和恢复方法。

需要自定义时可再附一句。

> 按图标指南核对我选中应用的实际包名，用我有权使用的图片逐个更换。每图保存独立记录，验证后用卡片菜单读取。按壁纸指南导入我选定的本地航拍，保留恢复记录。没有合适素材的项目沿用默认设置。

## 遥控器速查

| 想做什么 | 怎么按 |
| --- | --- |
| 排列应用 | 按下沿同一列展开更多应用。固定五个应用时，第六格可进入应用库。长按确定拿起，左右换位，确定保存或返回取消。向下看更多应用，在卡片上按菜单添加或移除入口 |
| 换图标 | 默认用已装应用的横幅或图标。[本地导入](docs/Icons.md#本机导入)后，在卡片按菜单选「读取自选图标」。选「恢复应用图标」立即切回，文件保留 |
| 选天气、调时钟 | 在首张卡片按上。确定查看预报，再按确定选城。天气聚焦时按左，预览五档字重，确定保存或返回取消 |
| 看风景 | 首排短按返回进入全屏，按一次确定只唤醒。默认闲置约 45 秒开始动态背景，约 60 秒进入屏保。可[换成本地视频](docs/Wallpaper.md) |
| 找电影、电视剧或综艺 | 在顶栏选择「影视直达」，移到「影片分类」，上下选分类，按确定打开。实际入口取决于本机客户端 |
| 看直播 | 初始无频道、线路或默认订阅。请[导入自己有权使用的 M3U、TXT 或 HTTPS 订阅](docs/Live.md) |

## 桌面与厂商组件说明

先试开轻桌面，再按需要把 `tv.c3s.guide.home` 设为默认 HOME。参考固件另有开机属性 `persist.vt.use_home_pkg`。部署工具分别记录和校验主屏与属性。开机信号源、固件启动顺序和解锁时机都可能影响最先看到的画面。[开机验收与恢复](docs/Install.md#开机直接进轻桌面)

在参考机型上，聚好看 `com.jamdeo.tv.vod` 同时提供厂商桌面和影视插件宿主。保留它和系统设置，勿拆包、重签或冻结相关入口。影视直达使用已有客户端的账号与播放权限。开屏助手须由机主在系统中开启无障碍服务，自动确认退出另有开关。关闭助手也可使用桌面、天气、壁纸和直播。

[系统精简](tools/README.md)单独预演，仅在机主要求且固件、包身份和版本匹配时逐档停用。恢复时按原记录逆序还原。不要用批量启用替代恢复。

[调试与授权](docs/Debugging.md) · [桌面与返回](docs/Launcher.md) · [系统检查](docs/Optimize.md) · [测试与限制](docs/Results.md) · [从源码构建](docs/Build.md) · [MIT 许可](LICENSE) · [第三方说明](NOTICE.md)

## English

A Chinese-language launcher for the Hisense Vidda C3S on Android 14. Pin up to six apps, choose a clock weight, open the original video client or use the included silent aurora screensaver. Home has no Internet permission. Weather uses a separate service and stays off until configured. The standalone live player supports Android 8.0 and up. **No channels, stream URLs or default subscriptions are included.**

1. Get the [offline deployment ZIP](https://github.com/markyue/vidda-c3s-guide/releases/download/v1.1.0/c3s-guide-1.1.0-offline.zip) or the [three signed APKs](https://github.com/markyue/vidda-c3s-guide/releases/tag/v1.1.0). Verify [SHA-256](release/1.1.0/SHA256SUMS) and [certificate](release/1.1.0/manifest.json). Install Weather, Live, then Home. The [agent guide](AGENTS.md) covers a single owner-authorized target, backups, upgrades and recovery. The owner handles [pairing and permission prompts](docs/Debugging.md#english-summary) on the TV.
2. Try the launcher and check Settings, playback and Back before selecting it as HOME. Check the boot input, Android HOME role and firmware boot property separately. A Direct Boot landscape with a clock may appear before unlock. Firmware determines what appears first. Keep the stock video host and Settings enabled.
3. Hold OK to move an app, use Left or Right, then OK to save or Back to cancel. Press Up from the first tile for weather, then Left for clock weight. From the main row, Back starts the screensaver. The first OK wakes Home. Home uses the banners or icons of installed apps by default. See [icon options by package name](docs/Icons.md#常用图标对照). After importing a permitted local image, select the tile and choose Menu → 读取自选图标 to refresh it. Menu → 恢复应用图标 shows the original again and keeps the file. You can also import a [local aerial video](docs/Wallpaper.md#选择航拍素材) or an [authorized playlist](docs/Live.md#选择频道来源).

Accessibility, automatic exit confirmation and [system tuning](tools/README.md#en) are optional. Preserve the original deployment journal and create a new one for each upgrade. Restore keeps pre-existing apps and does not downgrade them. See [build instructions](docs/Build.md#english-build-summary), [test scope](docs/Results.md) and [third-party notices](NOTICE.md). Independent community project, unaffiliated with manufacturers or content providers.
