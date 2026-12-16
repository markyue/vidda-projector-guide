# Vidda C3S Lite CLI

本页说明系统包工具 `vidda_lite.py`。如需部署三个应用，请先看 [AGENTS.md](../AGENTS.md) 和[安装说明](../docs/Install.md)。下文所有备份路径均为仓库外的示例。

[中文](#zh) · [English](#en) · [变更范围 / Scope](#scope)

<a id="zh"></a>

## 中文

工具默认只读，针对用户本人管理、已授权调试的 Vidda C3S。它只对 Android 用户 0 的指定系统应用执行按包停用与恢复。你需要 Python 3.9 或更高版本，以及独立安装的 Android SDK Platform-Tools。脚本仅用 Python 标准库，不会自动发现、连接或配对设备。

从仓库根目录运行。把下文中的 `DEVICE_SERIAL` 替换成 `adb devices` 列出的**一个已授权目标**。有多个设备也必须明确指定。Windows 可将 `python3` 换成 `py -3`。若 ADB 没有加入 PATH，在子命令前加 `--adb "本机 adb 可执行文件的完整路径"`。不要公开设备序列号、局域网地址、ADB 密钥、截图或备份。

### 1. 检查和预演

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" inspect
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile ads
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile optional
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile voice
```

省略子命令时默认执行 `inspect`。`B/W/P` 分别表示能否查询到开机广播接收器、海信唤醒接收器以及当前进程快照。`Y` 为查到，`-` 为本次没查到，`?` 为无法读取。接收器存在不代表一定自启，单次进程快照也不能证明长期常驻。`PLAN` 表示符合停用条件，`SKIP` 表示跳过。

### 2. 只应用一个已审阅的方案

先阅读[变更表](#scope)。每次只选一档，建议先检查广告档。暂停播放，退出正在运行的应用，不要在升级固件或切换用户时操作。将备份放在私有本地目录，运行期间只用一个进程管理设备。

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile ads --apply --backup ../c3s-private/ads.json
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" verify --backup ../c3s-private/ads.json
```

只有 `plan` 同时提供 `--apply` 和新的 `--backup` 才会停用。命令会重新检查设备并打印本次计划。没有符合条件的包时不创建备份。每次都换一个备份文件名，切勿覆盖旧文件。`optional` 和 `voice` 分别使用自己的备份，例如 `../c3s-private/optional.json` 和 `../c3s-private/voice.json`。

`verify` 检查的是包管理器状态。每应用一档都应实际测试首页与返回、视频播放、投屏、待机唤醒、遥控器和所需的语音功能。系统广告服务停用后，应用自己的广告和固件开机画面仍可能出现。脚本不自动重启。

### 3. 预演恢复，再确认执行

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" restore --backup ../c3s-private/ads.json
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" restore --backup ../c3s-private/ads.json --apply
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" verify --backup ../c3s-private/ads.json
```

第一条只显示计划。第二条才会按相反顺序恢复，初始状态 `0` 恢复为系统默认，`1` 恢复为显式启用。原来已停用、未操作、版本不符或非系统的包不会被统一启用。恢复多档时，按应用顺序倒序逐份恢复。

**语音档可能同时影响远场唤醒、遥控器麦克风和部分语音界面。** Android 或厂商固件可能在停用时断开无障碍服务或撤销授权。恢复应用状态不会重建这些授权。请在电视无障碍设置中核对，只重新授权你认识且确实需要的服务。脚本不读写无障碍服务名单。

### 4. 中断与拒绝

- 断线、权限拒绝或磁盘错误会让操作停止，已经处理的包可能保持变化。不要重新执行整档。先核对设备，再使用原备份执行 `verify` 和不带 `--apply` 的 `restore`。确认预演后再执行恢复。恢复过程本身也可以中断后重试。
- `disabling` 和 `restoring` 表示上一次操作的结果尚未确认。工具会重新读取当前状态。已恢复的条目不会再次改写。若其他人改过状态，先核对差异。相同的停用值本身无法证明后来是否有人再次手动停用。
- 不同机型、用户、Android 版本、固件、包版本或应用身份不满足条件时，不要修改脚本或备份绕过检查。固件升级前请先恢复需要恢复的项目。升级后旧备份不能自动应用。
- 备份按本次运行时间和硬件标识生成摘要，不含明文序列号或连接地址。校验和可发现意外损坏，不提供来源认证。只使用自己刚创建并妥善保存的备份，切勿提交到仓库。建议在 APFS、NTFS 或 ext4 等支持硬链接与原子替换的本地文件系统保存。Windows 应使用仅本人可读的目录。

<a id="scope"></a>

## 变更范围 / Scope

| 档 / Profile | 固定系统包 / System package | versionCode | 可能影响 / Possible impact |
|---|---|---:|---|
| ads | `com.hisense.service.ad` | 2366 | 系统广告、投屏关联功能 / Vendor ads, casting integrations |
| optional | `com.hisense.hotelmenu` | 42800000 | 酒店菜单 / Hotel menu |
| optional | `com.hisense.demonstrate` | 478010011 | 商场演示 / Retail demo |
| optional | `com.meetingroom` | 107000030 | 会议功能 / Meeting room features |
| optional | `com.speech.enchatroom` | 107830110 | 英语对话 / English conversation |
| optional | `com.hispeech.ai.area` | 207890080 | AI 专区 / AI hub |
| optional | `com.hisense.aiot` | 304031030 | 智能家居 / Smart home |
| optional | `com.vt.ambiencelife` | 106000430 | 氛围模式 / Ambient mode |
| optional | `com.hisense.tv.weather` | 217000010 | 天气 / Weather |
| optional | `com.hisense.logupload` | 3301002 | 诊断上传 / Diagnostic uploads |
| optional | `com.hisense.service.message` | 964 | 厂商通知 / Vendor messages |
| optional | `com.hisense.platformreport` | 101000140 | 平台报告 / Platform reporting |
| voice | `com.aispeech.dui.dds.tvassistant` | 96550324 | 语音助手 / Voice assistant |
| voice | `com.keylab.speech.core.vidaa` | 217910110 | 语音核心 / Speech service |
| voice | `com.keylab.speech.view.vidaa` | 505040052 | 语音界面 / Speech UI |

写入限定为 Hisense `VL7R-S`，产品 `VIDAA_TV`，Android `14`、SDK `34`、当前用户 `0`。固件属性要求 `ro.build.hisense.softversion=V03.00.01R`，`ro.build.version.incremental=07.02.70.202512281739`。同一机型其他固件只可检查、预演。应用必须同时通过系统包清单与活动版本核对。上表是可操作的上限，不保证每台设备都符合。

The hardware, OS, user and two build values above are mandatory for writes. The same hardware/OS on a different build is inspection-only. Each app must match the exact system package and active version. An updated system app can reside under `/data`, so the script checks Android's package classification.

- `com.hisense.widget.pro`、`com.ju.tv.audio`、`com.jamdeo.calendar` 在参考清单中被列为非系统，永不改动。These three were classified as non-system and are observation-only.
- `com.hisense.business.ad`、`com.hisense.service.hproxy` 不在工具操作范围内。These two are outside all profiles.
- 不卸载，不清应用数据，不改引导、自启名单、按键绑定、蓝牙、代理、DRM、显示、温控或无障碍配置。这个工具本身不切换默认主屏，默认主屏由部署工具设置。The separate deployment tool handles HOME selection. No uninstall, app-data clearing, boot changes, autostart-list edits, key mappings, Bluetooth, proxy, DRM, display, thermal or accessibility changes are performed by this tool.

<a id="en"></a>

## English

Use this only on a device you own or administer. You need Python 3.9+ and a trusted Android SDK Platform-Tools installation. The script uses only the Python standard library. It does not discover, pair with or connect to devices. Replace `DEVICE_SERIAL` with exactly one previously authorized transport from `adb devices`. Run from the repository root. On Windows use `py -3` in place of `python3`. An explicit `--adb "path/to/adb"` goes before the subcommand.

**Start read-only.** The first command is also the default when the subcommand is omitted. In the inventory, B/W/P are queryable boot receivers, vendor wake receivers and a process snapshot. `Y` indicates a match, `-` no match and `?` unavailable. These are hints, not proof of actual startup or permanent residency.

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" inspect
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile ads
```

**Apply one reviewed profile.** Read the [scope table](#scope). Use `ads`, `optional` or `voice` individually. Stop playback and avoid changing users, installing apps or upgrading firmware during the operation. Run only one writer. Both `--apply` and an unused backup path are mandatory for disabling packages. The command repeats the checks before writing. If no packages qualify, it creates no backup.

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" plan --profile ads --apply --backup ../c3s-private/ads.json
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" verify --backup ../c3s-private/ads.json
```

Use a different private file for each run. Verification checks Android package state. Test Home, Back, playback, casting, standby, wake and any voice functions you need after each profile. In-app ads or early firmware screens may still appear. There is no automatic reboot.

**Preview and restore.** The first command is read-only. The second restores the original states in reverse order. State `0` uses `pm default-state`, state `1` uses `pm enable`. Previously disabled packages are left alone. If you applied multiple profiles, restore the journals in reverse chronological order.

```sh
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" restore --backup ../c3s-private/ads.json
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" restore --backup ../c3s-private/ads.json --apply
python3 tools/vidda_lite.py -s "DEVICE_SERIAL" verify --backup ../c3s-private/ads.json
```

**Voice and accessibility.** The voice profile may affect far-field wake, the remote microphone and speech controls. Android or vendor firmware may disconnect accessibility services or revoke grants. Restoring an enabled state cannot recreate those grants. Review accessibility settings manually and authorize only trusted services you need. The tool never reads or writes the enabled accessibility list.

**Interrupted operations.** A failure stops further writes and may leave a partial change. Keep the same journal. Run `verify`, then preview `restore` before applying it. Pending entries marked `disabling` or `restoring` require reconciliation against the live state. A completed restore is safe to repeat. A subsequent manual change to the same disabled value cannot be distinguished by the value alone. Investigate drift before continuing. Restore before an OTA upgrade if needed. Do not edit the journal or weaken the guards to force a mismatched restore.

**Backup privacy.** Files contain package state and a per-run digest of the hardware identifier. Raw serials, transport addresses and raw device logs are omitted. The checksum detects accidental changes and does not authenticate the source. Use only trusted backups you created yourself. Keep them out of Git and in a private local directory with hard-link and atomic rename support, such as APFS, NTFS or ext4. Restrict access using Windows filesystem permissions where appropriate.

## 离线自测 / Offline tests

```sh
python3 -B -m unittest discover -s tests -v
```

测试使用内存模拟器代替 ADB，覆盖拒绝条件、断线、原子写失败与精确回滚。无需设备或 ADB 二进制。全套测试中的壁纸转换检查另需 FFmpeg、libx264 和 ffprobe，缺失时会跳过。Tests replace the process runner with an in-memory fake and exercise refusal conditions, interruptions, atomic-save failures and exact rollback. They require neither a device nor an ADB binary. The wallpaper conversion test needs FFmpeg, libx264 and ffprobe.

退出码 / Exit codes — `0` 成功或无符合条件的项 / success or no eligible packages · `1` 拒绝或未确认 / refused or unresolved · `2` 参数错误 / usage error · `130` 用户中断 / interrupted.
