# 系统检查、逐项停用与恢复

适用参考为海信 Vidda C3S、Android 14。设备型号相同也可能有不同固件。先确认授权和当前播放。切换主屏和精简预装组件是相互独立的选择，详见[桌面与厂商组件说明](../README.md#桌面与厂商组件说明)。保留系统设置、聚好看、投影光机、遥控器、HDMI、网络、应用安装、系统更新、播放与 DRM。样机没有进行 Root、刷机、锁频、温控调整或额外虚拟内存调整。

首次操作建议使用[带变更记录的命令行工具](../tools/README.md)。已知固件为 `V03.00.01R`、增量版本 `07.02.70.202512281739`。下文提供手工核对原理和恢复示例。不要同时使用脚本和手工命令修改同一项。

## 1. 明确目标与初始状态

使用 Android SDK Platform-Tools，在设备端由本人完成调试授权。以下是分步命令示例，适用于 macOS 或 Linux 终端。可在已授权连接中使用。不要公开命令输出。引号中的占位值必须在本机替换。

```sh
adb devices
TARGET='REPLACE_WITH_AUTHORIZED_TARGET'
adb -s "$TARGET" get-state
adb -s "$TARGET" shell getprop ro.product.model
adb -s "$TARGET" shell getprop ro.build.version.release
adb -s "$TARGET" shell am get-current-user
```

核对机身或设置里的实际型号。部分系统属性只返回通用电视标识。状态应为 `device`，不能是离线或待授权。下面的变更流程只覆盖 **Android 用户 0**。其他用户、身份不明或固件版本对不上时停在只读检查。

```sh
adb -s "$TARGET" shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s "$TARGET" shell pm list packages -s --user 0
adb -s "$TARGET" shell pm list packages -d --user 0
adb -s "$TARGET" shell cmd package query-receivers --components --user 0 -a android.intent.action.BOOT_COMPLETED
adb -s "$TARGET" shell cmd package query-receivers --components --user 0 -a com.hisense.intent.FAKE_WAKEUP
adb -s "$TARGET" shell ps -A -o NAME
adb -s "$TARGET" shell dumpsys activity services
adb -s "$TARGET" shell cat /proc/meminfo
```

保存原主屏组件，确认能由系统设置重新选择。若结果是选择器，先在设备上核实实际主屏。服务转储可能含私有内容，只在本机查看。某条查询被固件拒绝时，记录“未知”，不能按“未运行”处理。

## 2. 区分声明、启动与常驻

| 证据 | 能看出什么 | 还要检查什么 |
| --- | --- | --- |
| 广播接收器 | 包声明了开机或唤醒入口 | 启动后是否真的出现进程 |
| 进程与运行服务 | 采样当时存在的进程或服务 | 唤醒、回桌面、闲置数分钟后是否还存在 |
| 单个进程 PSS | 按比例分摊共享内存后的占用 | 相同场景复测，结合卡顿、回收和重载判断 |

可把接收器的动作替换为 `android.intent.action.LOCKED_BOOT_COMPLETED` 或 `android.intent.action.HISENSE_BOOT_COMPLETED` 检查其他入口。不要只为提高空闲内存强停常用客户端，重建页面可能重新触发开屏提示。

## 3. 核对候选项

这是样机所用的版本核对示例，请勿批量停用。包名与版本相同也必须先核对功能依赖。原本已停用、由设备策略管理、涉及系统关键功能或用途未知的包保持原状。

| 类型 | 样机包名 | versionCode | 先评估的影响 |
| --- | --- | ---: | --- |
| 厂商广告服务 | `com.hisense.service.ad` | 2366 | 投屏、唤醒、厂商视频入口。应用内广告另行判断 |
| 酒店菜单 | `com.hisense.hotelmenu` | 42800000 | 有集中管理需求时保留 |
| 商场演示 | `com.hisense.demonstrate` | 478010011 | 有展示用途时保留 |
| 语音助手 | `com.aispeech.dui.dds.tvassistant` | 96550324 | 远场唤醒及语音遥控 |
| 语音核心 | `com.keylab.speech.core.vidaa` | 217910110 | 麦克风、语音服务依赖 |
| 语音界面 | `com.keylab.speech.view.vidaa` | 505040052 | 语音入口和交互界面 |

先用以下命令核对**一个**包。只读 `dumpsys` 中匹配该包的 `versionCode`、系统应用标记及 `User 0` 行里的 `installed` 和 `enabled`。不要把组件级设置当成整包设置。用 `pm list packages -e` 结果确认包当前确实启用。

```sh
PKG='REPLACE_WITH_ONE_REVIEWED_PACKAGE'
adb -s "$TARGET" shell pm path "$PKG"
adb -s "$TARGET" shell dumpsys package "$PKG"
adb -s "$TARGET" shell pm list packages -e --user 0 "$PKG"
adb -s "$TARGET" shell dumpsys meminfo "$PKG"
```

本机私有操作记录需写明目标、固件、用户、原主屏、包名、版本、原启用值、原因和恢复方式。没有进程时最后一条可能没有内存数据。**只有初始值为 0 或 1、功能可舍弃且恢复路径已确认时，才考虑下一步。**

## 4. 停用一项，复查一项

在本人同意的空闲时段，对上面已核对的同一目标和同一包执行。不要套循环。不要卸载系统包、清数据或删除系统文件。

```sh
adb -s "$TARGET" shell pm disable-user --user 0 "$PKG"
adb -s "$TARGET" shell dumpsys package "$PKG"
adb -s "$TARGET" shell pm list packages -d --user 0 "$PKG"
```

核对用户 0 的 `enabled=3` 与停用列表中完整包名。再测主页、返回、视频播放、遥控器、投屏、HDMI、待机与唤醒。一次成功回执不足以证明确实停用。断线后先重读状态，不能盲目重放。出现回归先恢复，不继续试停。

## 5. 按原值恢复

恢复前再次核对原设备、用户、版本和记录。仅恢复自己刚改成 `3` 的条目。若原始值为 `0`，恢复系统默认值。

```sh
adb -s "$TARGET" shell pm default-state --user 0 "$PKG"
```

若原始值为 `1`，改用下面这一条。**两条恢复命令不能顺次执行。**

```sh
adb -s "$TARGET" shell pm enable --user 0 "$PKG"
```

多项回退按改动的逆序进行。逐项重查初始值和实际功能。先在系统设置中恢复原主屏，验证主页与返回均可用，再考虑移除替代桌面。恢复包状态不会重新授予已撤销的无障碍权限，需本人在设置中核对。仅在机主已许可且有空闲时段时正常重启，约三分钟后重新查进程和服务。结束后按需关闭 ADB 调试。

[桌面与助手](Launcher.md) · [实测与空表](Results.md) · [返回概览](../README.md)
