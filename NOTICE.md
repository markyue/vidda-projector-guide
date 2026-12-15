# 许可与数据说明 / Notices

本项目原创代码与文档采用 [MIT 许可](LICENSE)。第三方依赖、数据和在线服务保留各自的许可及条款。项目不包含厂商系统镜像、第三方视频应用、媒体内容或播放权利。

| 部分 | 来源与边界 |
| --- | --- |
| 桌面 | 静态风景由 [Horizon.java](home/src/main/java/tv/c3s/guide/home/Horizon.java) 直接绘制。应用图标来自当前设备的已安装应用。文档示例使用程序绘制的测试卡片和虚构天气 |
| 地点数据 | [Wikidata](https://www.wikidata.org/wiki/Wikidata:Licensing) 的 CC0 数据和 [GeoNames](https://www.geonames.org/export/) 的 CC BY 4.0 数据，经名称整理、筛选和坐标取整。详见[数据来源与修改说明](shared-assets/NOTICE.txt) |
| 天气 | 选择天气后使用 [Open-Meteo](https://open-meteo.com/en/terms)，预报数据按 CC BY 4.0 署名。选择网络估算才使用 [IPWhois](https://ipwhois.io/terms)。内置的免费服务配置面向个人非商业使用。商业部署请另行核对服务许可和配额 |
| 播放器 | AndroidX、Media3、Guava、Kotlin 等组件的说明见 [NOTICE](live/app/src/main/assets/NOTICE.txt) 和 [Apache 2.0](live/app/src/main/assets/Apache-2.0.txt)。播放器仅使用导入的清单及该清单指向的服务 |
| 应用名称与商标 | 仅用于识别兼容对象，归各自权利人所有。本项目由社区独立维护 |

## 隐私边界

- 轻桌面没有联网权限，不上传按键、屏幕或应用清单。可选无障碍权限具有读取窗口和截图能力。规则在本机执行，识别图像只在内存中处理。偏好、天气缓存与操作计数会保存在本机。
- 天气选择、网络条件和服务地址会影响外部请求。即使手动选城，天气服务也能看见请求的网络出口。关闭天气即可停止后续查询。
- 轻直播初始无频道、目录或订阅。用户导入后，直播服务能看到网络出口、请求路径和请求头。收藏、上次播放的频道标识和自选清单保存在设备本机，不随发布包分发。仅信任自己核验过的清单，地址可能包含敏感参数。
- 部署工具只在 `fetch` 时下载 GitHub 发布文件。设备操作针对明确指定的 ADB 连接。备份和清单文件应放在仓库外，切勿公开。提交反馈时只写设备型号、版本、复现步骤和脱敏指标。
- 软件不含项目自建遥测、崩溃上传或广告分发服务。操作系统、设备厂商和第三方视频应用各自的联网行为不由本项目控制。

## English

Original project code and documentation are MIT licensed. Third-party licenses and network service terms still apply. See the attribution files linked above. The free weather service configuration is intended for personal, non-commercial use. The launcher has no Internet permission. Accessibility features are optional. Weather and playback contact the providers selected by the user or described above. No media content, stream URLs, subscriptions, credentials or playback rights are distributed.
