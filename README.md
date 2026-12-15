# Vidda C3S · 桌面提速与直播换台实测

在一台运行 Android 14 的海信 Vidda C3S 上，按主页键后曾经要等五秒才能看到桌面。最有效的改动之一，是让辅助服务停止刷新已经消失的窗口节点。直播则从选台、取流、解码到出画分别计时，找出等待发生在哪一步。

**本仓库公开操作流程、实现思路和脱敏实测结果。** 不含 APK、应用源码、频道表、播放地址或一键安装器。可以用它检查同款设备、复测已有方案或指导独立实现。无法仅凭仓库安装文中提到的桌面与播放器。

| 要解决的问题 | 建议先看 | 样机观察 |
| --- | --- | --- |
| 按主页键偶发卡顿 | [桌面与助手](docs/Launcher.md) | 早期两次超过 5 秒，针对性修改后连续五次在 479–603 ms 之间 |
| 开机后服务又出现 | [检查、精简与恢复](docs/Optimize.md) | 重启三分钟时，31 个已停用包未观察到运行。这个数量只描述样机 |
| 切台黑屏、反复缓冲 | [播放器设计与复测](docs/Live.md) | 68 次应用内换台，首帧中位数 518.5 ms，P95 为 1,262 ms |
| 想知道哪些结论能复现 | [结果与测量口径](docs/Results.md) | 70 个频道均有音视频输出。一个 4K 频道累计丢了 29 帧 |

结果来自不同版本和不同测试阶段。桌面响应、直播首帧、节目距实时的时差是三种独立指标。不同固件、网络、应用版本和源端分片都会影响结果。

## 交给智能体

将以下要求连同本仓库交给能在本机使用 Android 调试工具的助手。

> 请先读 [AGENTS.md](AGENTS.md)，只对本人授权的目标做只读检查。核对型号、系统版本、当前用户、桌面、可回退路径和播放状态。先测一次主页返回、两应用热切换及首帧，再按证据给出逐项变更与恢复计划。不要照抄样机停用数量。没有安装包时，明确区分可直接做的系统检查与需要另行开发的应用功能。所有原始记录只留本机，报告只给汇总数字。

## English

A field guide to reversible Android TV tuning and live channel switching on the Hisense Vidda C3S running Android 14. It covers launcher latency, playback design, rollback and measurements from one device. This documentation-only repository contains no app binaries, app source code or channel feeds.
