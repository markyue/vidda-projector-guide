# 调试权限与遥控器操作（给智能体的逐步手册）

[首页](../README.md) · [智能体部署流程](../AGENTS.md) · [安装与恢复](Install.md) · [English summary](#english-summary)

本文把“怎么连上投影仪”和“怎么用命令代替遥控器”写成可以照抄的步骤。**每一步做完都要核对结果再做下一步。** 菜单名称以设备实际显示为准，不同固件可能略有差异；找不到某一项时停下来问机主，不要猜。

文中所有尖括号都是占位符，必须换成机主当场告诉你的值：

| 占位符 | 含义 | 从哪里来 |
| --- | --- | --- |
| `<投影仪IP>` | 投影仪在局域网里的地址 | 机主在电视上的网络设置里读出来告诉你（见 1.3） |
| `<调试端口>` | 无线调试页显示的连接端口；旧式网络调试固定是 `5555` | 电视屏幕 |
| `<配对端口>`、`<配对码>` | 无线调试“使用配对码配对”弹窗里的端口和 6 位数字 | 电视屏幕 |
| `<目标>` | 连接成功后 `adb devices` 里列出的那一项，如 `<投影仪IP>:<调试端口>` | 电脑终端 |

> 安全底线：只连机主指定、本人拥有或管理的那一台。**禁止扫描局域网、猜 IP、自动接受配对、复制别人的调试密钥。** 调试授权等于把整台设备的命令行交给这台电脑，用完按第 5 节关闭。不要把 IP、序列号、截图、`dumpsys` 原文或日志发到群聊、Issue 或仓库。

## 0. 电脑端准备

1. 安装 Google 官方 Android SDK Platform-Tools（只要 `adb`）。确认版本：

   ```sh
   adb version
   ```

2. 投影仪和电脑必须在同一个局域网（同一路由器/同一 Wi-Fi，访客网络通常互相隔离，不行）。
3. 本文命令都写成 `adb -s <目标> ...`。**始终带 `-s`**，避免电脑上同时连着手机等其他设备时发错对象。为方便可以先设变量：

   ```sh
   TARGET='<投影仪IP>:<调试端口>'
   adb -s "$TARGET" get-state      # 应输出 device
   ```

## 1. 在投影仪上打开调试（只需做一次）

以下全部用遥控器操作。遥控器：方向键移动，中间“确定/OK”选择，“返回”退回上一级。

### 1.1 打开开发者模式

1. 主页 → **设置**（齿轮）。若轻桌面已经装好，右上角工具区有“系统设置”。
2. 进入 **通用** 或 **系统** → **关于本机**（也可能叫“关于”“本机信息”）。
3. 把焦点移到 **版本号**（也可能叫“Build 号”“系统版本”“软件版本”），**连续按确定 5～7 次**。
4. 屏幕提示“您已处于开发者模式/开发者选项已开启”即成功。若提示“还需 N 步”，继续按。

找不到“关于本机”或连按无反应时：

- 有的 Vidda/海信固件把这一项藏在 **设置 → 全部设置 → 通用/系统** 里，逐个菜单找“关于”。
- 如果之前用本项目的 `vidda_lite.py` 冻结过系统“设置”，先按 [AGENTS.md 的恢复方法](../AGENTS.md#桌面与厂商组件说明) 用已有的调试连接 `pm enable` 恢复它。
- 网上有通过工厂菜单修改参数后才出现开发者选项的教程。**这会改动出厂参数，风险由机主自担，智能体不得自行进入工厂菜单或改任何参数**，只能把情况报告给机主。

### 1.2 打开 ADB 调试

1. 返回设置 → **通用/系统** → 新出现的 **开发者选项**。
2. 打开 **USB 调试**（部分固件叫“ADB 调试”）。网络连接也需要它先开着。
3. 再打开下面两种之一（看固件提供哪一种）：
   - **无线调试**（Android 11 及以上的标准做法，C3S 为 Android 14）：打开后进入该项，能看到“IP 地址和端口”，即 `<投影仪IP>:<调试端口>`，端口每次开启都会变。
   - **网络调试 / ADB 网络调试 / 通过网络调试**：打开后端口固定为 `5555`。
4. 如弹出“允许在此网络上进行无线调试？”之类的确认，由机主按 **允许**。

### 1.3 查投影仪 IP（不扫描）

- 无线调试页面直接显示 IP 和端口，最简单。
- 或者：设置 → **网络** → 当前连接的 Wi-Fi/有线 → **网络详情/网络信息** → IP 地址。
- 或者：机主登录自家路由器管理页的“已连接设备/DHCP 列表”自己查。
- 建议机主在路由器里给投影仪做 **DHCP 静态分配**，否则 IP 可能变，下次要重查。

## 2. 电脑连上投影仪并授权

### 2.1 无线调试（有配对码的方式）

1. 电视上：开发者选项 → 无线调试 → **使用配对码配对设备**。屏幕显示 `<投影仪IP>:<配对端口>` 和 6 位 `<配对码>`。**这个弹窗不要关。**
2. 电脑上（配对端口 ≠ 调试端口）：

   ```sh
   adb pair <投影仪IP>:<配对端口>
   # 提示 Enter pairing code: 时输入电视上的 6 位配对码
   # 成功输出：Successfully paired to ...
   ```

3. 再连接无线调试页主界面上的 **调试端口**：

   ```sh
   adb connect <投影仪IP>:<调试端口>
   adb devices -l
   ```

   列表里该行最后显示 `device` 即成功。配对只需一次；以后每次只需 `adb connect`，但调试端口在重新开关无线调试或重启后会变，要回电视上看新端口。

### 2.2 旧式网络调试（固定 5555）

```sh
adb connect <投影仪IP>:5555
adb devices -l
```

第一次连接时电视会弹出 **“允许 USB 调试吗？”**，显示这台电脑的 RSA 密钥指纹：

1. 由机主看一眼指纹（对得上自己的电脑即可）。
2. 用遥控器方向键把焦点移到 **“始终允许使用这台计算机进行调试”** 勾选框，按确定勾上。
3. 再移到 **允许/确定**，按确定。

不勾“始终允许”的话，每次重连都要在电视上再点一次。

### 2.3 连接状态排查

| `adb devices` 显示 | 原因 | 处理 |
| --- | --- | --- |
| `unauthorized` | 电视上的授权弹窗还没点，或被其他画面挡住 | 让机主看电视并点“允许”。弹窗没出现时：`adb disconnect <目标>`，`adb kill-server`，再 `adb connect` 一次 |
| `offline` | 连接卡住 | `adb disconnect <目标>` 后重连；还不行就在电视上把调试开关关掉再打开 |
| `failed to connect` / `Connection refused` | IP 或端口不对、调试没开、端口已变 | 回电视核对无线调试页的当前 IP 和端口；确认同一局域网 |
| `more than one device/emulator` | 电脑连了多台设备 | 所有命令加 `-s <目标>` |
| 列表为空 | 没连上 | 重新执行 `adb connect` |

连上后做一次只读自检：

```sh
adb -s "$TARGET" shell getprop ro.product.model          # 本项目样机为 VIDAA_TV
adb -s "$TARGET" shell getprop ro.build.version.sdk      # 34
adb -s "$TARGET" shell am get-current-user               # 0
```

## 3. 用命令代替遥控器

### 3.1 按键（`input keyevent`）

```sh
adb -s "$TARGET" shell input keyevent 20          # 按一次“下”
adb -s "$TARGET" shell input keyevent 22 22 23    # 右、右、确定（一次发多个，按顺序执行）
adb -s "$TARGET" shell input keyevent --longpress 23   # 长按确定
```

常用键码（数字和名字都可以用，例如 `input keyevent KEYCODE_DPAD_UP`）：

| 遥控器按键 | 键码 | 名称 |
| --- | --- | --- |
| 上 / 下 / 左 / 右 | 19 / 20 / 21 / 22 | `KEYCODE_DPAD_UP` / `DOWN` / `LEFT` / `RIGHT` |
| 确定（OK，中间键） | 23 | `KEYCODE_DPAD_CENTER` |
| 回车（部分界面与确定等效） | 66 | `KEYCODE_ENTER` |
| 返回 | 4 | `KEYCODE_BACK` |
| 主页 | 3 | `KEYCODE_HOME` |
| 菜单 | 82 | `KEYCODE_MENU` |
| 设置键 | 176 | `KEYCODE_SETTINGS` |
| 音量 + / − / 静音 | 24 / 25 / 164 | `KEYCODE_VOLUME_UP` / `DOWN` / `MUTE` |
| 播放/暂停 | 85 | `KEYCODE_MEDIA_PLAY_PAUSE` |
| 电源（会待机/关屏） | 26 | `KEYCODE_POWER` |

使用要点：

- **一步一核对**：每发几下按键后截图或查前台（3.3、3.4）确认焦点到了哪里，不要盲按一长串。
- 键与键之间界面需要时间响应，连续操作可在命令之间 `sleep 1`。
- **不要发 26（电源）**，除非机主明确要求；投影仪会待机，远程无法再唤醒时只能机主去按遥控器。
- 轻桌面上：左右移动、向下看更多应用、向上进入天气和右上角工具区；在首页按菜单键（82）且焦点在天气上时打开城市选择。
- 输入文字（搜索框等，仅 ASCII）：`adb -s "$TARGET" shell input text 'hello'`。中文请让机主用遥控器或语音输入。

### 3.2 打开本项目自己的界面（`am start`）

只启动本项目三个应用的组件；不要用 `am start` 去拉起厂商或第三方应用里的未公开页面。

```sh
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.home/.Home    # 轻桌面
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.home/.Main    # 开屏助手设置页
adb -s "$TARGET" shell am start -W -n tv.c3s.guide.live/.Main    # 轻直播
```

`-W` 会等待启动完成并输出 `Status: ok`。出现 `Error:` 说明组件不存在或未安装，先 `pm list packages tv.c3s.guide` 核对。

开机画面预览（v1.0.2 起）：在已开机的设备上可以让轻桌面临时显示开机画面 8 秒，按任意键结束：

```sh
adb -s "$TARGET" shell am start -n tv.c3s.guide.home/.Home --ez tv.c3s.guide.home.preview_locked true
```

预览只接受本应用自己或 adb shell 发起的显式启动。部分固件不向应用报告 adb 调用方，这时预览请求会被忽略、画面不变，属预期行为；要看真实开机画面只能重启（重启须机主同意）。

### 3.3 查看当前在前台的是什么（`dumpsys`，只读）

```sh
# 当前获得焦点的窗口（最常用）
adb -s "$TARGET" shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'
# 当前 resumed 的 Activity 与任务栈
adb -s "$TARGET" shell dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity'
# 轻桌面自己的状态（页码、应用数等；开机未解锁时为 C3S-HOME locked=1）
adb -s "$TARGET" shell dumpsys activity tv.c3s.guide.home/.Home | grep C3S-
# 当前默认主屏（HOME 角色）
adb -s "$TARGET" shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
# 开机时固件先拉起的主屏包名（本项目部署后应为 tv.c3s.guide.home）
adb -s "$TARGET" shell getprop persist.vt.use_home_pkg
# 当前已启用的无障碍服务（只读，开屏助手是否开着）
adb -s "$TARGET" shell settings get secure enabled_accessibility_services
```

`dumpsys` 原文可能含账号、包名列表和设备信息，**只摘你需要的那一行**，不要整段转发或提交。

### 3.4 截图（`screencap`）

```sh
adb -s "$TARGET" exec-out screencap -p > shot.png
```

- 截图保存在电脑当前目录。看完后删除或放到仓库以外的私有目录，**不要提交到仓库、不要发群**。
- 受 DRM 保护的视频画面截出来是黑的，这是正常的，不代表没出画。
- 截图前先确认画面上没有账号、二维码、手机号等隐私。

### 3.5 其他常用只读查询

```sh
adb -s "$TARGET" shell pm list packages tv.c3s.guide                     # 本项目三个包是否安装
adb -s "$TARGET" shell dumpsys package tv.c3s.guide.home | grep -E 'versionName|versionCode'
adb -s "$TARGET" shell dumpsys media_session | grep -E 'state=PlaybackState'   # 是否正在播放
```

需要看日志排错时只抓短时间、过滤后的片段，例如 `adb -s "$TARGET" logcat -d -t 200 | grep -i c3s`，同样不得提交原始日志。

## 4. 不要做的事

- 不重启（`adb reboot`）、不发电源键、不恢复出厂，除非机主当场明确同意。
- 不改系统设置、DRM、厂家自启动列表，不进工厂菜单。
- 不卸载、不 `pm disable` 聚好看（`com.jamdeo.tv.vod`），不修改或重新签名任何厂商 APK。系统包精简只走 [vidda_lite.py](../tools/README.md) 的预演/备份/恢复流程。
- 不用 `settings put` 强行开启无障碍服务，开屏助手由机主在系统设置里自己打开。
- 不在正在播放时做写操作（安装、切主屏）；先让机主退出播放。

## 5. 用完收尾

```sh
adb disconnect "$TARGET"
```

然后由机主在电视上：开发者选项 → 关闭 **无线调试/网络调试**（需要长期远程维护的除外），需要时也可以“撤销 USB 调试授权”。

## English summary

1. **Enable developer mode** with the remote: Settings → General/System → About → select *Build number* (may be labelled 版本号 / Build 号 / 系统版本) and press OK 5–7 times. Do not touch factory/service menus; report to the owner instead.
2. **Enable debugging**: Settings → Developer options → *USB debugging*, then either *Wireless debugging* (Android 11+, random port shown on screen) or legacy *network ADB* (port 5555).
3. **Connect** from a computer on the same LAN, never scanning: `adb pair <ip>:<pairing-port>` + 6-digit code, then `adb connect <ip>:<debug-port>`; or `adb connect <ip>:5555` and let the owner tick *Always allow from this computer* → *Allow*. `unauthorized` = dialog not accepted yet; `offline` = reconnect.
4. **Remote keys**: `adb -s <target> shell input keyevent <code>` — UP 19, DOWN 20, LEFT 21, RIGHT 22, OK 23, BACK 4, HOME 3, MENU 82, VOL± 24/25, MUTE 164. Avoid POWER 26.
5. **Own components only**: `am start -W -n tv.c3s.guide.home/.Home` (also `.Main`, `tv.c3s.guide.live/.Main`). **Read-only checks**: `dumpsys window | grep mCurrentFocus`, `dumpsys activity activities | grep ResumedActivity`, `getprop persist.vt.use_home_pkg`. **Screenshots**: `adb exec-out screencap -p > shot.png` (DRM video is black; never publish screenshots, dumps or logs).
6. Disconnect and switch wireless debugging off when done.
