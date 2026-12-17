# 从实体遥控器到授权调试

[首页](../README.md) · [智能体操作顺序](../AGENTS.md) · [安装与恢复](Install.md) · [English summary](#english-summary)

本页适用于机主本人或受其委托、能在同一可信局域网操作的智能体。局域网遥控可以请求显示设置页。要安装软件和更换主屏，机主还需在投影端打开调试并完成 Android 授权。**有 IP 不代表有调试权限。**

## 0. 准备工作

1. 先确认机主指定的是哪一台设备、本次要做什么。让机主结束播放、避开系统升级，保留实体遥控器。拒绝扫描网段、猜测地址、使用他人调试密钥或开放公网端口。
2. 命令在能访问投影仪的电脑运行。只能用云端沙箱时，请机主在同一局域网的电脑打开项目，或者自己操作实体遥控器。不要把调试端口映射到公网。
3. 下载并解压[离线部署包](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/c3s-guide-1.3.5-offline.zip)或[社区版 v1.3.5 源码](https://github.com/markyue/vidda-projector-guide/archive/refs/tags/v1.3.5.zip)。在能看见 `AGENTS.md`、`release` 和 `tools` 的目录打开终端。下面按 POSIX shell 写，Windows 可使用 Python 3.9 以上的 `py -3`，在 PowerShell 中用 `$IP = Read-Host '投影仪 IPv4'` 读值，用 `"${IP}:${PORT}"` 拼接地址。
4. 机主从投影仪的网络连接详情或自家路由器已连接设备列表核对当前 IPv4。不要用电脑地址、网关地址或公网出口地址。同一路由器的有线与 Wi-Fi 可能被访客网络或客户端隔离。丢失连接时先复核地址。
5. 在本机逐条执行。两条 Python 命令只检查环境，不访问投影仪。最后一行等机主输入**纯 IPv4**，回车结束。

```sh
python3 --version
python3 tools/remote/c3s_remote.py --help
printf '投影仪的局域网 IPv4 > '
read -r IP
```

开启调试后需要 [Google Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) 中的 `adb`。将解压得到的 `platform-tools` 目录加入当前终端的 PATH，执行 `adb version` 看到版本后再进行连接。以下第 1 节可在安装 adb 之前操作。若已有该设备的授权连接，直接到第 2.4 节核对目标，别重复配对。

## 0.5 先跟机主说清楚：开 USB 调试不用慌（给智能体的提示话术）

**开调试前，先主动把下面几条讲给机主听，别直接甩命令让人点。** 很多人一听“USB 调试”就以为要刷机。

- 这是什么：安卓自带的一个“允许电脑安装应用”的开关。**不是刷机、不是 root、不会改坏系统**；只给这一台已经授权的电脑装软件的权限（社区版四个 APK 和切默认主屏都要走这个官方通道）。
- 安全边界：只对“你授权的这台电脑”开放。同一局域网的人也可能弹授权框，所以看到「允许 USB 调试吗」时，先核对电脑公钥指纹（见 2.3 节）；不认识就点**取消**。装完包、把默认桌面切好之后，可以让机主在开发者选项里把 USB 调试**关掉**（社区版开屏助手是无障碍服务，不依赖 adb）。
- 你不用动的：**「允许模拟位置」保持关闭，「选择调试应用」保持“无”**；不需要开别的调试项，也不要进工程模式、不要 Root。
- 怎么开（由机主本人拿实体遥控器操作）：设置 → 关于本机/设备信息 → 找到“版本号”/“构建号”连按若干次（屏幕会提示还剩几次）→ 输入机主自己的 PIN → 返回设置找**开发者选项** → 打开 **USB 调试**（或按第 2 节用无线调试 + 配对码）→ 弹出「允许 USB 调试吗」→ 核对指纹 → 点允许。
- 如果中途不放心：随时可以停下。不点「允许」就什么也不会发生；已经开了也可以回开发者选项关掉。智能体**不要替机主点任何授权弹窗**，只做讲解和指路。

## 1. 在投影仪上打开调试

### 1.1 无需 ADB 请求显示设置

**可选步骤。** 只在机主允许、投影仪处于普通主页且没有弹窗时执行一次。固件需支持海信局域网遥控，投影端有遥控开关或配对提示时由机主自行决定和操作。没有该功能时走第 1.2 节。

```sh
python3 tools/remote/c3s_remote.py --ip "$IP" --developer
```

智能体要读取退出码和 JSON 中的 `state`，然后等机主核对投影画面。一次请求不能证明页面已经显示。

| 状态 | 下一步 |
| --- | --- |
| `sent`，退出码 0 | 投影端返回 HTTP 成功。机主看到开发者选项时进入第 1.3 节。若页面没变化，先确认是否已有弹窗。无弹窗时可改用下面的普通设置入口或实体遥控器 |
| `refused`，退出码 1 | 设备拒绝或该功能不可用。停止发送请求，改用实体遥控器 |
| `unreachable`，退出码 1 | 响应未确认，原请求也可能已经生效。查看屏幕、遥控开关、网络隔离和目标地址，不要自动重试 |
| 参数错误，退出码 2 | 未向设备发送请求。只允许一个标准私有 IPv4，不能带端口或网段。末段为 0 或 255 的地址不接受，请用实体遥控器 |

普通设置入口与单个导航键分别使用以下命令。**按需二选一，不要顺次执行。** 如果机主仅要求打开开发者选项，无需发按键。

```sh
python3 tools/remote/c3s_remote.py --ip "$IP" --settings
```

```sh
python3 tools/remote/c3s_remote.py --ip "$IP" --key KEY_DOWN
```

[辅助脚本](../tools/remote/c3s_remote.py) 只向指定地址的局域网遥控服务发一次 HTTP 请求，使用端口 7779。它不通过系统代理，不跟随重定向，不保存地址或读取屏幕。地址限定在 RFC 1918 私有网段。支持的导航键为 `KEY_UP`、`KEY_DOWN`、`KEY_LEFT`、`KEY_RIGHT`、`KEY_HOME`、`KEY_RETURNS`、`KEY_MENU`。有任何授权、登录、支付或权限确认提示时，停止所有脚本输入并交还机主。该脚本没有确定键、任意 Intent、调试开关或凭据功能。

### 1.2 用实体遥控器找到开发者选项

- 从本机设置查找「开发者选项」。若已经可见，直接进去。固件会调整菜单和名字，不能根据固定坐标或按键次数操作。
- 若隐藏，查看系统或设备信息中的「关于本机」「版本号」等项目。仅在设备说明或界面提供 Android 开发者模式入口时，在对应版本项目上按确定，并按屏幕提示完成剩余次数。由机主输入本机 PIN。出现已开启提示后返回设置，重新查找开发者选项。
- 没有入口、受管理员限制、设置已停用或系统不响应时，停止并查阅机型说明或联系设备管理员。若是此前部署导致设置停用，优先使用那次[精简记录](../tools/README.md)在已授权的连接上恢复。不要进入工厂菜单、修改工程参数或关闭系统安全保护。

### 1.3 根据实际界面选一个连接分支

机主本人选择并开启允许的调试项。无线调试的网络信任提示也由机主处理。只选择设备实际提供的一条路径。

- **无线调试页提供配对码**，按第 2.1 节。先记下主页面显示的连接端口，再打开配对码弹窗。
- **网络调试或样机固件的 USB 调试**，按第 2.2 节。在国行 C3S 参考固件 `V03.00.01R` 上，开启 USB 调试后曾可通过局域网的 TCP 5555 连接。其他固件可能只允许 USB，或使用不同端口。不要推断每台机器都开放 5555。
- **只有有线调试**，按机型说明使用支持数据调试的接口和线缆。由机主在本机 `adb devices -l` 中认准该设备，并将第 2.4 节中的 `TARGET` 设为它的精确序列号。若无可用连接路径，请用[手动安装](Install.md#不用电脑)。

## 2. 连接并由机主授权

### 2.1 无线配对

保留投影仪的「使用配对码配对」弹窗。下方输入**弹窗上的端口号**。随后由机主在本机 adb 交互提示处输入屏幕上的配对码，不把配对码放进命令、聊天或日志。

```sh
printf '配对端口 > '
read -r PAIR_PORT
adb pair "${IP}:${PAIR_PORT}"
```

看到配对成功后回到无线调试主页面，重新核对 IP。再输入**主页面显示的连接端口**。已配对过的同一台电脑可从这里继续。

```sh
printf '连接端口 > '
read -r PORT
TARGET="${IP}:${PORT}"
adb connect "$TARGET"
```

若主页面与弹窗显示的端口不同，以各自用途为准。重开调试或重启后连接端口可能改变。连接后看第 2.3、2.4 节，不再执行第 2.2 节。

### 2.2 已知的网络调试端口

只在机主已开启相应调试且界面或本机固件说明支持该端口时使用。下方以参考固件为例，若设备明确显示其他端口，请将第一行改为实际连接端口。

```sh
PORT=5555
TARGET="${IP}:${PORT}"
adb connect "$TARGET"
```

### 2.3 核对调试授权

若弹出「允许 USB 调试吗」，先确认请求确实来自机主正在使用的电脑。传统 ADB 弹窗可能显示 16 组十六进制数。使用 adb 默认密钥的电脑可以在该电脑本地对**公钥**计算这一格式的指纹，逐组核对。下方命令只读公钥，不显示密钥内容。

```sh
python3 -c 'import base64,hashlib,pathlib; p=pathlib.Path.home()/".android"/"adbkey.pub"; raw=base64.b64decode(p.read_bytes().split()[0],validate=True); print(hashlib.md5(raw,usedforsecurity=False).digest().hex(":").upper())'
```

如果密钥路径、使用的账户或设备显示格式不同，请先按本机工具说明核实。未能匹配就取消，绝不通过重复连接碰运气。**只有机主亲自决定是否允许、是否长期信任。** 不必勾选「始终允许」，共享电脑尤其不宜长期信任。不复制别人的调试密钥，不发送私钥、指纹、序列号或授权截图。

### 2.4 确认唯一目标与版本

在执行过相应分支的同一终端继续。新终端请先将 `TARGET` 重新设为机主确认的完整连接标识。先核对这一条。

```sh
adb -s "$TARGET" get-state
```

只有输出 **`device`** 才继续只读自检。以下命令依次应匹配 `Hisense`、`VL7R-S`、`VIDAA_TV`、`14`、`34` 和 `0`。

```sh
adb -s "$TARGET" shell getprop ro.product.manufacturer
adb -s "$TARGET" shell getprop ro.product.hisense.model
adb -s "$TARGET" shell getprop ro.product.model
adb -s "$TARGET" shell getprop ro.build.version.release
adb -s "$TARGET" shell getprop ro.build.version.sdk
adb -s "$TARGET" shell am get-current-user
python3 tools/deploy.py -s "$TARGET" inspect
```

| 现象 | 处理 |
| --- | --- |
| `unauthorized` | 机主核对授权弹窗并操作后，只复查 `get-state`。看不到弹窗先确认设备亮屏和请求来源，不盲点 |
| `offline` | 检查休眠和网络。确认端口后，只断开该目标 `adb disconnect "$TARGET"` 再连接一次 |
| 连接拒绝或超时 | 回投影端核对开关、网络、连接地址与端口。只有 USB 调试的设备未必提供网络连接 |
| 多设备冲突 | 机主仅在本地查看 `adb devices -l`，核对目标后每条设备命令带 `-s "$TARGET"` |
| 机型、用户、系统版本不符，或 inspect 非零退出 | 停止写入，保留可用主屏，按实际报错排查，不修改脚本来放宽匹配 |

连接任务到此已经完成。获得安装授权后才进入[安装、验收与恢复](Install.md)。

## 3. 调试连接后的遥控与核验

### 3.1 单次按键

只在机主要求时对已授权、已确认的普通界面发送单次操作。每次看结果再决定下一步。不要把确定键或方向键发给任何授权提示。不要循环按键、自动重启或发送电源键。

```sh
adb -s "$TARGET" shell input keyevent 20
```

| 按键 | 编号 |
| --- | --- |
| 上、下、左、右 | 19、20、21、22 |
| 确定、返回、主页、菜单 | 23、4、3、82 |
| 设置、播放暂停 | 176、85 |

主屏的返回键能进入屏保，唤醒时首个按键只退出屏保。先让机主核对所在页面，避免把唤醒误判为遥控无效。

### 3.2 打开本项目的应用

以下命令各自独立，只执行当前需要的一条。

```sh
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.home/.Home
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.home/.Main
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.live/.Main
```

依次是轻桌面、开屏助手、轻直播。天气在桌面内选择。返回错误时先查安装状态，不要另找第三方应用的隐藏入口。开机过渡预览只在支持确认调用方的固件上生效，按键可退出。它不会重启设备，不能替代重启验收。

```sh
adb -s "$TARGET" shell am start -n tv.c3s.guide.home/.Home --ez tv.c3s.guide.home.preview_locked true
```

### 3.3 只读核验

前三条依次检查当前焦点、轻桌面状态和安装包。最后两条查看无障碍服务与播放会话，仅在本机按需检查。命令中的 `grep` 在电脑端执行，Windows 可换成 `Select-String`。

```sh
adb -s "$TARGET" shell dumpsys window | grep -m1 'mCurrentFocus='
adb -s "$TARGET" shell dumpsys activity tv.c3s.guide.home/.Home | grep -E '^[[:space:]]*C3S-'
adb -s "$TARGET" shell pm list packages --user 0 tv.c3s.guide
adb -s "$TARGET" shell settings get secure enabled_accessibility_services
adb -s "$TARGET" shell dumpsys media_session | grep 'state=PlaybackState'
```

命令成功时，可按下表在本机解读轻桌面诊断。只记录判断结果，保留原始输出在本机。

| 行首 | 可核对的状态 |
| --- | --- |
| `C3S-HOME` | `locked=1` 表示用户尚未解锁。正常桌面显示页码与焦点，`page=0` 为首页 |
| `C3S-LOCKEDUI` | `preview=1` 表示过渡预览，不能当作真实开机 |
| `C3S-PANEL` | `clock=1` 正在预览字重，`forecast=1` 天气详情展开 |
| `C3S-PINS` | `first` 为当前首排数量，`menu=1` 表示应用菜单展开 |
| `C3S-AERIAL` | `still` 静帧，`loading` 加载，`motion` 动态背景，`saver` 全屏屏保。状态和首帧回调不能代替实际画面检查 |

默认主屏、HOME 角色和开机属性要[分别核对](Install.md#开机直接进轻桌面)。命令无返回、状态不明或仅能看到应用包名时，不能断言能播放、焦点正确或已跳过广告。

### 3.4 画面隐私

默认由机主当场观察。确实需要截图时，先征得机主同意，在普通无隐私页面操作。确认 `PRIVATE` 已是仓库外的本机私有目录，再按需执行 `adb -s "$TARGET" exec-out screencap -p > "$PRIVATE/shot.png"`。受保护画面可能是黑色，不能据此判断 DRM 或实际播放。不要读取登录、配对、二维码或私人视频画面。不要提交或转发真实截图、原始日志和系统转储。

## 4. 结束连接

网络调试完成后只断开这台设备。

```sh
adb disconnect "$TARGET"
```

请机主按需关闭无线、网络或 USB 调试，必要时从设置里移除对这台电脑的信任。断开连接不会自动关闭投影端调试服务，也不会撤销长期授权。请保留本轮私有恢复记录。

## English summary

Use a local computer and a single owner-specified LAN target. The optional `tools/remote/c3s_remote.py --ip "$IP" --developer` only requests a settings page. It works without ADB on supported firmware. The owner enables debugging and approves any prompts. Pair with the displayed pairing port, then connect with the connection port. Check `adb -s "$TARGET" get-state`, confirm the model and owner profile, and run read-only inspection before installation. Never publish identifiers, keys, screenshots or logs.
