# 许可与数据说明 / Notices

本项目原创代码与文档采用 [MIT 许可](LICENSE)。第三方依赖、数据和在线服务保留各自的许可及条款。项目不包含厂商系统镜像、第三方视频应用、第三方影音内容或播放权利。

| 部分 | 来源与边界 |
| --- | --- |
| 桌面 | 内置极光风景及 20 秒无声动画由[本项目程序](tools/make_ambient.cpp)绘制，随项目按 MIT 发布。应用图标来自本机已安装应用或用户自行导入的图片。[图标来源](docs/Icons.md)仅供参考，发行包未收录外部图标库。文档示例使用程序绘制的测试卡片和虚构天气 |
| 中文标签 | [Noto Sans SC](https://github.com/google/fonts/tree/main/ofl/notosanssc) 的静态中文子集，固定字重 550，改名为 C3S UI Medium。该字体遵循 [SIL OFL 1.1](home/src/main/assets/OFL.txt)，保留版权声明。时钟和缺字使用系统字体 |
| 地点数据 | [Wikidata](https://www.wikidata.org/wiki/Wikidata:Licensing) 的 CC0 数据和 [GeoNames](https://www.geonames.org/export/) 的 CC BY 4.0 数据，经名称整理、筛选和坐标取整。详见[数据来源与修改说明](shared-assets/NOTICE.txt) |
| 天气 | 选择天气后优先通过彩云天气 H5 页面的公开接口获取（非官方稳定接口）；失败时回退 [Open-Meteo](https://open-meteo.com/en/terms)（预报数据按 CC BY 4.0 署名）。选择网络估算才使用 [IPWhois](https://ipwhois.io/terms)。内置的免费服务配置面向个人非商业使用，商业部署请另行核对服务许可和配额 |
| 播放器 | AndroidX、Media3、Guava、Kotlin 等组件的说明见 [NOTICE](live/app/src/main/assets/NOTICE.txt) 和 [Apache 2.0](live/app/src/main/assets/Apache-2.0.txt)。播放器仅使用导入的清单及该清单指向的服务 |
| 应用名称与商标 | 仅用于识别兼容对象，归各自权利人所有。本项目由社区独立维护 |
| 可选播放软件 | [docs/Apps.md](docs/Apps.md) 推荐的 Happ、SmartTube、影视TV/TVBox、Kodi、Jellyfin 等为第三方软件，不在本仓库内，本项目不打包、不分发、不代填节点/订阅/接口；名称与链接仅作说明，各自遵循其许可与服务条款 |

## 可选的 Mac 航拍

[导入说明](docs/Wallpaper.md#mac-la)提供公开目录中的素材编号、来源和校验值。Apple 素材不属于项目 MIT 许可。项目不托管、不镜像、不打包原片、预览图或转换结果。请自行核对适用的 [Apple 许可条款](https://www.apple.com/legal/sla/) 和目标用途。使用者只应选择有权使用的文件。

只有用户同意并且在电脑上使用 `--mac-la --allow-download --apply`、没有找到可用的本地原片时，壁纸工具才会连接 `sylvan.apple.com`。该服务可见网络请求来源。自选静帧与视频留在用户设备，临时下载文件处理完即清理。轻桌面本身仍不申请网络权限。

## 隐私边界

- 轻桌面平时不联网，仅在打开「传安装包」时于局域网监听 8898 端口（退出即关闭），不上传按键、屏幕或应用清单。可选无障碍权限具有读取窗口和截图能力。规则在本机执行，识别图像只在内存中处理。偏好、天气缓存与操作计数会保存在本机。
- 天气选择、网络条件和服务地址会影响外部请求。即使手动选城，天气服务也能看见请求的网络出口。关闭天气即可停止后续查询。
- 轻直播初始无频道、目录或订阅。用户导入后，直播服务能看到网络出口、请求路径和请求头。收藏、上次播放的频道标识和自选清单保存在设备本机，不随发布包分发。仅信任自己核验过的清单，地址可能包含敏感参数。
- 在线版 `fetch` 从 GitHub 下载发行文件，离线包在本地校验。可选遥控工具对指定的一台本地设备发送一次请求。安装、恢复、图标和壁纸工具仅使用指定 ADB 目标。备份和清单文件应放在仓库外，切勿公开。提交反馈时只写设备型号、版本、复现步骤和脱敏指标。
- 软件不含项目自建遥测、崩溃上传或广告分发服务。操作系统、设备厂商和第三方视频应用各自的联网行为不由本项目控制。

## English

Original project code and documentation are MIT licensed. Third-party licenses and network service terms still apply. See the attribution files linked above. The free weather service configuration is intended for personal, non-commercial use. The launcher stays offline except a temporary LAN upload page (传安装包) while open; weather uses its separate service. Accessibility features are optional. Weather and playback contact the providers selected by the user or described above. The bundled aurora animation is original MIT-licensed work. C3S UI Medium is a renamed subset of Noto Sans SC under the SIL OFL 1.1. No third-party clips, icon packs, channel catalogs, subscriptions, credentials or playback rights are distributed.

## RAYN 天气

`C3S-Rayn-1.3.5.apk` 是 [QHWORK RAYN](https://github.com/qh-work/RAYN) 的 Android 版改版（MIT License，Copyright (c) 2026 QHWORK）。本社区版只改了：关闭实时背景模糊、焦点几何缓存、滚动门控、Android WebView 上的 hover 阴影、以及把选中的城市坐标只读地提供给同发布证书的轻桌面。天气预报由 Open-Meteo 提供；地图、月相、雷达等数据与图片的来源和许可见压缩包内 RAYN 的 NOTICE。它不包含任何和风天气代码或凭据。
