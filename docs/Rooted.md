# 已 root 设备的可选做法：禁用聚好看 LauncherActivity，直接调用原厂影视与播放

> **前提与范围**：本页只面向**已经自行取得 root** 的机主，是一种完全可选的自定义方式，不属于社区版默认部署流程。**本仓库不提供、也不讨论 root 获取方法**（不含提权工具、漏洞、刷机或开机脚本）。没有 root 的设备请保持默认用法，本页命令不适用于你。

在同一台参考机（Vidda C3S / Android 14 / 固件 `07.02.70.202512281739` / 聚好看 `2026.9.0.00.9050000.0`）上核对过：在已有 root 的 shell 里禁用聚好看的一个 Activity 组件后，轻桌面的「影视直达 → 影片分类（电影 / 电视剧 / 综艺）」以及原厂直启播放请求，都能**在不出现聚好看桌面启动器的情况下**调用聚好看原厂进程与播放能力。

## 做什么

在已有 root 权限的 shell 里执行一次：

```sh
pm disable com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity
```

只禁用 `com.jamdeo.tv.vod` 的 `com.ju.main.launcher.LauncherActivity` 这一个组件（`pm enable` 可恢复）。**没有改聚好看 APK、签名、系统分区、默认 HOME，也没有停用其它组件。**

## 为什么有效

聚好看 `com.ju.juui.exported.activity.base.BaseSecondPageActivityProxy.gotoTargetIfCan()` 里有：

```java
if (!isHomePageActivityCreated()) {
    gotoLauncher();
}
gotoTarget();
```

`gotoLauncher()` 用 `getLaunchIntentForPackage(getPackageName())` 取聚好看的 LAUNCHER intent，再 `startActivity`。`LauncherActivity` 组件被禁用后：

```sh
cmd package resolve-activity --brief -a android.intent.action.MAIN \
  -c android.intent.category.LAUNCHER com.jamdeo.tv.vod
# No activity found
```

`getLaunchIntentForPackage` 返回 null，`gotoLauncher()` 变成空操作，原厂页面继续执行 `gotoTarget()`。因此冷进程从分类或播放 Intent 进入时，不会再创建并显示聚好看的桌面任务。

## 真机实测（2026-12-17，同一台参考机）

- **禁用前的对照**：`am force-stop com.jamdeo.tv.vod` 后直启原厂 `ContentDetailActivity` 播放请求，前台落到 `com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity`（type=home），目标播放页被放在后面的任务里。
- **禁用后**：
  - 冷进程直启原厂播放 Intent（见下）→ 原厂 `.loader.a.ActivityN1NRNTSLS1` 加载并进入原厂播放流程，实测到免费片《战火黎明》正片；音频焦点由 `pack: com.jamdeo.tv.vod` 的原厂 `PlayerProxy` 持有；`LauncherActivity` 记录 0。
  - 轻桌面「影视直达」的影片分类（`com.jamdeo.tv.vod/.newui.CategoryActivity`，`New_Category_Id=3/1/4` 对应电影 / 电视剧 / 综艺）→ 原厂 `.loader.a.ActivityN1NRNTSLS0` 正常显示原厂分类页；三次冷启 `LauncherActivity` 记录均为 0。
- 全程没有启动器窗口，**不需要过渡遮罩、不需要预热 Launcher，也不需要为它常驻进程**。

边界：免费片正片与原厂分类页是实际核对过的；会员/付费权益、DRM、广告仍由原厂进程、原厂插件及片方服务按账号决定，本做法不解锁任何会员，也没有改官方鉴权。聚好看升级后组件名或逻辑可能变化，需要重测。

## 可选：直启原厂播放（跳过分类页与详情页）

如果希望自己做一个片单界面、点片直接开播，原厂 `ContentDetailActivity` 有内置的“跳过详情直接播放”模式：

```sh
am start -a com.ju.vod.action.ContentDetail \
  -n com.jamdeo.tv.vod/com.jamdeo.tv.vod.detail.ContentDetailActivity \
  -d 'vod://detail?programSeriesId=11056894466' \
  --es JU_ACTIVITY_STRING_PARAMETER '{"coreData":{"id":11056894466,"title":"战火黎明","productCode":"1","typeCode":"1001","videoId":0}}' \
  --ei showDetail 0 \
  --ei com.jamdeo.UiInterpreter.EXTRA_DETAIL_VIEW_TRIGGER 1 \
  -f 0x18000000
```

- `programSeriesId` 和 `coreData.id` 填影片的 mediaId，`title` 填片名；`NEW_TASK | MULTIPLE_TASK`（`0x18000000`）让返回落在调用者自己的页面。
- 原厂 `VideoDetailDataManager.needShowDetail()` 在 `showDetail == 0` 或 `EXTRA_DETAIL_VIEW_TRIGGER == 1` 时返回 false，跳过详情直接走原厂播放流程。未禁用 `LauncherActivity` 前，冷进程直启仍可能先显示原厂桌面（所以社区版有 [影视直达的分类保护](Launcher.md#影视直达与聚好看)）；禁用后可以直接进入。
- 广告、试看、付费页、登录/会员提示仍是原厂行为，由原厂播放器决定。

## 恢复与注意事项

```sh
pm enable com.jamdeo.tv.vod/com.ju.main.launcher.LauncherActivity
```

- 这只改变一个 Activity 组件的 enabled 状态（Android 包管理器记录，重启后保持）；未改 APK、签名、默认 HOME。
- **副作用**：聚好看作为独立 App 的桌面入口被禁用（`resolve-activity … LAUNCHER com.jamdeo.tv.vod` 返回 `No activity found`），不能从它的官方桌面进入；需要时用上面的 `pm enable` 恢复。
- 这是面向已 root 机主的可选自定义玩法，不是社区版的默认配置；不同固件请自行核对与承担风险。再次说明：**本仓库不提供 root 获取方法。**

## 可恢复地阻断系统更新（OTA）

同样面向已经自行取得 root 的设备（下面的 `settings` 与 `pm` 命令在已有 root 的 shell 里执行）。参考机实测（2026-12-17）：把两个海信更新开关设为 1，并从用户 0 停用三个更新相关包，重启后保持；恢复只需反向设置。

### 先记录原值

```sh
settings get global ota_block
settings get global com.jamdeo.updateservice_block
pm list packages -d | grep -E 'updateservice|usbupgrade|playerupdate'
```

参考机原值：`ota_block=0`、`com.jamdeo.updateservice_block=0`，三个包原本都未停用。

### 阻断

```sh
settings put global ota_block 1
settings put global com.jamdeo.updateservice_block 1
pm disable-user --user 0 com.jamdeo.updateservice
pm disable-user --user 0 com.hisense.usbupgrade
pm disable-user --user 0 com.hisense.playerupdate
```

| 对象 | 作用 | 停用后的影响 |
| --- | --- | --- |
| `ota_block`、`com.jamdeo.updateservice_block` | 海信更新服务读取的全局阻断开关（`settings` 值设为 1） | 更新服务不再自动检查/提示更新 |
| `com.jamdeo.updateservice` | 海信系统升级 / 固件升级服务（含 `SysUpgradeActivity`、`FirmUpgradeActivity` 等） | 系统「升级」入口与自动 OTA 不可用 |
| `com.hisense.usbupgrade` | USB 固件升级与日志工具（开机常驻 system 进程） | U 盘插入时不会自动提示 USB 升级，进程退出；确认还有其它恢复手段再停用 |
| `com.hisense.playerupdate` | 播放器组件更新（常驻 system 进程） | 播放器组件不再自动更新 |

### 核对

```sh
settings get global ota_block
# 1
settings get global com.jamdeo.updateservice_block
# 1
pm list packages -d | grep -E 'updateservice|usbupgrade|playerupdate'
# package:com.jamdeo.updateservice
# package:com.hisense.usbupgrade
# package:com.hisense.playerupdate
dumpsys package com.jamdeo.updateservice | grep -m1 'User 0:'
# … enabled=3（disabled-user），另外两个包同为 3
ps -A -o PID,USER,NAME | grep -E 'updateservice|usbupgrade|playerupdate'
# 无输出（三个更新相关进程已退出）
```

在已 root 的参考机上另核对：

- `/data/ota_package` 与 `/data/ota` 为空（没有已下载、等待安装的 OTA 包）；`/data/misc/update_engine/prefs` 只有系统自带的历史记录（2026-03-17），不是待装更新。
- `update_engine`（Android A/B 更新引擎）是系统常驻 daemon，仍在进程表里；没有触发与待安装包时不会自行升级。本页没有杀它，也没有改分区或 A/B 槽位（`ro.boot.slot_suffix=_b`）。
- 这台参考机只做了上述 `settings`/`pm` 变更；第三方 App 的应用内更新、机主主动手动刷机不在本页范围内。

### 恢复

```sh
settings put global ota_block 0
settings put global com.jamdeo.updateservice_block 0
pm enable com.jamdeo.updateservice
pm enable com.hisense.usbupgrade
pm enable com.hisense.playerupdate
```

若原值不是 0（或原来未设置），用 `settings delete global ota_block` 等方式恢复原状。`pm enable` 后系统包与更新入口恢复；`update_engine` 从未停过，无需单独处理。

**提醒**：三个包被停用后，系统升级入口（以及 USB 升级、播放器更新）均不可用；请不要在无法恢复的设备上照抄。本页步骤只在已自行 root 的参考机上核对过；**本仓库不提供 root 获取方法**，也不提供刷机包或降级方法。
