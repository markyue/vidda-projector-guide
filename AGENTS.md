# 给智能体的 Vidda 投影仪部署手册（参考机型 C3S）

**社区版 v1.3.5 · Android 14 · 用户 0**　[项目首页](README.md) · [发行包](https://github.com/markyue/vidda-projector-guide/releases/tag/v1.3.5) · [调试与遥控](docs/Debugging.md) · [安装及恢复](docs/Install.md) · [桌面](docs/Launcher.md) · [壁纸](docs/Wallpaper.md) · [替代图标](docs/Icons.md) · [直播](docs/Live.md) · [精简](tools/README.md) · [构建](docs/Build.md)

收到仓库链接后，先通读本页，包括第 10 节恢复步骤。目标是交付一套遥控器可用、能回到同一主页、保留原有视频播放能力的轻桌面。电脑只在部署或维护时使用。日常使用无需常开电脑。

## 先判断是升级还是初装

**先看最新正式版，不要被旧文档里的数字卡住。** 用 GitHub 的 latest release 核对最新 tag（例如 `gh release view --json tagName`）；如果本页写的版本号/包数跟最新 Release 不一致，**以最新 Release 为准**，并取该 tag 的源码或离线包（里面的 AGENTS.md、manifest.json 才是配套的）。不要因为文档旧就拒绝安装最新版，也不要为了对齐旧文档去装旧版。工具输出的通过条件（包数/versionCode）与文档不一致时，先对照最新 release 的 manifest.json；仍不符再停下报告。

**收到仓库链接与升级要求后，直接按[自动升级](docs/Upgrade.md)处理。** 先查最新正式版和目标上的四个包。机主已指定且已授权的设备、已明确的升级目标、已保存的设置不用再问。只问无法从现场核实的必要信息。不要把首次安装问卷发给老用户。

- **已装四包**　按第 0 节核对空闲与授权。用最新正式版的 `tools/deploy.py -s "$TARGET" upgrade` 预演，已获升级授权则加 `--apply` 自动校验、覆盖和复核。已有最新版直接跳过。保留原记录，不卸载、不清数据。完成后进入第 7 节验收。
- **开机标记和风景时钟**　`inspect` 会检查 HOME 角色、解析组件和 `persist.vt.use_home_pkg`。角色和开机标记均指向 `tv.c3s.guide.home`、组件为 `.Home` 时直接沿用，跳过第 6 节写入。用户已要求开机进轻桌面且角色、解析都已正确，只有标记为空时，升级命令加 `--ensure-boot` 可记录原值并补齐。遇到其他已选主屏或非空冲突值，保留现状。解锁前的风景时钟和解锁后的过渡由桌面自动处理，无需另装锁屏、开启无障碍或另问是否启用。
- **初装或缺包**　按第 1 至 6 节逐项核实。若用户已要求默认开机进轻桌面，完成试开后按第 6 节同时配置主屏与开机标记。不要让用户重复确认同一目标。系统授权弹窗交给机主。
- **主动问一次壁纸**　基础部署或升级完成后，如果用户尚未明确选择并且没有自选壁纸，按第 7.2 节主动询问是否加载 Mac 同款 4K 洛杉矶夜景。拒绝或没有回答都保留当前场景，不影响基础升级。不要每次检查都问。安装包、投影仪和电脑均不需要常驻更新进程。
- **4K 图形层优先**　v1.3.5 起，4K 面板但窗口仍是 1920×1080 的机子自动启用 4K 桌面图形层。**能 4K 就用 4K**：升级后看 `dumpsys activity tv.c3s.guide.home/.Home | grep C3S-UHD`，应为 `factor=2 ready=1 window=1920x1080 buffer=3840x2160`，SurfaceFlinger 中 `is4kGraphicLayer=true`。不要手动关掉。若 `factor=1` 而 `getprop vendor.display-size` 是 `3840x2160`，执行 `am start -n tv.c3s.guide.home/.Home --ez uhd_canvas true` 后复核。仅明显卡顿或显示异常时才 `--ez uhd_canvas false`。全局 4K UI（系统设置、其它 App）不在此层，固件未开放。
- **可选播放软件（按需）**　桌面可用后主动问一次：要不要装 Happ、SmartTube 或聚合播放软件（影视TV、TVBox、影视仓等）？有需求才装；只从官方发布页或机主自备的 APK 安装，不装来源不明包。**不提供节点、订阅、接口或直播源**。详见第 7.6 节与[推荐清单](docs/Apps.md)。

**可选功能入口**

| 目标 | 素材或设置入口 | 实际配置 |
| --- | --- | --- |
| 统一图标 | [常用应用包名和固定图源](docs/Icons.md#常用图标对照)，或使用机主制作的本地图片 | [逐图导入](docs/Icons.md#本机导入)，菜单选择「读取自选图标」，见第 7.1 节 |
| 航拍屏保 | [Mac 洛杉矶夜景 4K](docs/Wallpaper.md#mac-la) 或[用户自选视频](docs/Wallpaper.md#选择航拍素材) | 第 7.2 节主动询问，选中后再导入，默认保留原创极光 |
| 时钟与中文字体 | [五档字重、字号与开源字体](docs/Launcher.md#天气和时钟) | 天气聚焦时按左键，按第 7.1 节预览保存，无需下载系统字体 |
| 直播 | [机主有权使用的清单](docs/Live.md#选择频道来源) | 第 7.5 节本地导入。没有清单时留空或保留原频道 |
| 可选播放软件 | [Happ、SmartTube、聚合播放软件](docs/Apps.md) | 第 7.6 节：部署后问一次；有需求才装；不提供节点 |

部署包不含第三方图标合集、外部航拍视频或直播源。只在机主明确要求时获取选定素材，先核对使用条件，留在仓库外供本机使用。不要向社区再分发这些素材。

## 0. 先确定任务和边界

把任务拆成表里的独立项。复用机主已经给出的授权，未要求的可选项保持原样。仅需安装时完成第 1 至 5 节、相关功能验收和第 11 节。需要完整桌面时再执行第 6 至 9 节中获授权的部分。第 10 节只在需要恢复时执行。**不要把整页命令复制到终端一次运行。**

| 先核实 | 需要什么 | 缺少时怎么处理 |
| --- | --- | --- |
| 设备和执行位置 | 机主指定的一台投影仪、可连接它的本地电脑、实体遥控器、能看到画面的人 | 云端智能体够不到机主局域网时，在机主本地继续。不要映射公网端口、扫描网段或猜地址。只有 U 盘时见[手动安装](docs/Install.md#不用电脑) |
| 范围 | 分清安装或覆盖、切换默认桌面、调整开机信号源、无障碍助手、自选内容、系统精简、重启 | 缺哪项就跳过哪项，说明影响。支付、登录、配对、调试授权、安装确认和权限提示由机主本人判断和操作 |
| 现场状态 | 有可用的原主屏和进入设置的路径。机主同意的空闲时段，无播放、系统或应用升级、安装、投屏或用户切换 | 暂缓会改动或打断前台的步骤。已有部署要保留旧记录、用户配置、频道和收藏 |
| 恢复条件 | 有只存在本机、访问受限、不同步的私有目录。保存每一轮的版本、记录路径、原开机信号源和手动改动 | 没有可靠恢复路径时只做只读检查。恢复未完成时先核对旧记录，不开新一轮覆盖 |

**执行原则**

- 每一条单独运行，检查退出码、输出和对应的通过条件。遇到非零退出、`STOP`、设备变化、授权失效、画面不明或预期不符，停止这一分支的写入。查明原因再决定恢复或继续。不要用循环重试、扩大权限或删除旧包处理失败。
- 只允许一个进程写这一台设备。不要让多个智能体同时按键、安装和改设置。只在机主确认的普通页面操作。出现任何授权或账号弹窗，立即停发遥控命令。
- 不把 IP、序列号、密钥、指纹、验证码、邮件、账号、地理位置、用户目录、直播地址、私人媒体、截图、原始日志或备份发到仓库、聊天、群聊和 Issue。手机与电脑上的订阅和凭据不属于部署内容。不要替别人生成、复制或上传调试密钥。
- 不刷机、不提权、不改 DRM、解码库、温控、频率、代理、虚拟内存、遥控按键绑定、无障碍名单或厂商自启名单。不替换或重签厂商视频 APK，不关闭系统设置、安装器、系统更新、网络、投影光机、遥控、HDMI 或原厂影视宿主。不承诺保修、会员权益、零广告或零延迟。
- 只有机主明确说明设备已自行 root，并明确要求「禁用聚好看 LauncherActivity」这个可选项时，才参考[已 root 设备的可选做法](docs/Rooted.md)：仅 `pm disable` 一个组件、可 `pm enable` 恢复。该文档还给出**可恢复地阻断系统更新（OTA）**的方法：两个海信 `settings` 开关（`ota_block`、`com.jamdeo.updateservice_block`）设为 1，并 `pm disable-user` 三个更新相关包（`com.jamdeo.updateservice`、`com.hisense.usbupgrade`、`com.hisense.playerupdate`），附核对与恢复命令；同样只在机主明确要求时参考。它不是默认部署步骤，不提供 root 获取方法，也不要主动建议或替机主提权。

## 1. 固定版本和运行环境

1. 获取 v1.3.5 的[离线部署包](https://github.com/markyue/vidda-projector-guide/releases/download/v1.3.5/c3s-guide-1.3.5-offline.zip)或[源码压缩包](https://github.com/markyue/vidda-projector-guide/archive/refs/tags/v1.3.5.zip)，解压并进入**能直接看到本文件、`tools/`、`docs/`、`release/` 的目录**。离线部署包还应有 `apks/` 和四个 APK。保留历史发行清单。不要混用主分支的脚本、旧版 APK 和新版记录。
2. 以下命令适用于同一个 POSIX shell 终端。需要 Python 3.9 或更高版本，标准库即可。Windows 可用 `py -3`，把 `read -r IP` 等输入改为 PowerShell 的 `$IP = Read-Host` 等效语法，保留引号和路径权限。命令分开发起的智能体须在本机保留变量，不能假定不同工具进程共享 shell。
3. 从 [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) 取得本机对应的 adb，将解压后的目录加入 PATH。尚未装 adb 时，下一节仍能请求打开设置页。安装预编译版无需 Java、Gradle、开发者私钥或 GitHub 登录。

```sh
python3 --version
python3 tools/remote/c3s_remote.py --help
python3 tools/deploy.py --help
python3 tools/wallpaper.py --help
python3 tools/icons.py --help
python3 tools/vidda_lite.py --help
python3 -c 'import sys; sys.path.insert(0,"tools"); import deploy as d; print(d.VERSION,d.VERSION_CODE,len(d.manifest()),sorted(d.HISTORY)); d.known_updates()'
```

**通过条件**　能看到帮助，最后一条正常结束。显示的版本号、versionCode、包数要**以 GitHub 最新正式版（latest release）的 manifest 为准**（当前最新为 v1.3.5 → `1.3.5 10305 4`，以后有新版本就按新版本，不要死套这个数字），历史列表要包含此前已发布版本。缺文件、历史清单不符或与最新运行版不一致时，重新取得最新正式版的发行包，不能编辑摘要放行。

## 2. 从未授权设备开始连接

已有授权的 USB 或网络连接，按 2.2 C 设置唯一目标后直接到 2.3。没有连接，按下面分支执行。故障对照表和公钥指纹核验命令见[调试与遥控](docs/Debugging.md)。

### 2.0 先安抚机主（开调试前必须讲）

开 USB 调试前，先用两三句话讲清楚，别让人慌：这是安卓自带的“让电脑安装应用”的开关，**不是刷机、不是 root、不开工程模式**，改不了系统安全设置；装完社区版后可以在开发者选项里把它关掉。只需要机主拿实体遥控器亲手去「设置 → 关于本机 → 版本号多按几次 → 输入 PIN → 开发者选项 → USB 调试」打开，弹「允许 USB 调试吗」时核对指纹（不认识就取消）。「允许模拟位置」「选择调试应用」保持原样，不用动。完整讲解见 [docs/Debugging.md 第 0.5 节](docs/Debugging.md)；授权弹窗只能由机主本人决定，智能体不得代点。

### 2.1 先在投影仪上开调试

1. 机主从投影仪网络详情或自家路由器核对设备的当前内网 IPv4。以下输入为纯 IP，不含端口。使用有线 USB 调试的设备可直接用实体遥控器打开设置，跳过网络请求。
2. 只在机主同意、投影仪停在普通主页且没有弹窗时，可向这一台投影仪请求一次开发者选项。此步无需 ADB。

```sh
printf '机主确认的投影仪 IPv4 > '
read -r IP
python3 tools/remote/c3s_remote.py --ip "$IP" --developer
```

3. `sent` 只表示请求得到 HTTP 成功响应，还需核对投影画面。无弹窗但没进开发者选项时，可改为 `python3 tools/remote/c3s_remote.py --ip "$IP" --settings` 请求普通设置一次。返回 `refused` 或 `unreachable` 时不要连续发送，改用实体遥控器。固件不支持局域网遥控时无需开启任何额外服务。
4. 机主在可见的系统设置里找开发者选项。若尚未开放，按[实体遥控器指引](docs/Debugging.md#12-用实体遥控器找到开发者选项)和本机屏幕提示操作。不要猜隐藏菜单、进工程模式或代输 PIN。机主亲自开启设备提供的调试方式。
5. 运行 `adb version`。只有看到本机 Platform-Tools 的版本才执行连接。单有 IP 或能打开设置页都不能安装 APK。

### 2.2 仅选一种连接方式

**A. 无线调试带配对码。** 主页面有连接端口，配对弹窗还有一个配对端口。先用弹窗端口，在 adb 交互提示中由机主本机输入配对码。配对码不写入命令或对话。已配对的电脑跳过这一组。

```sh
printf '配对弹窗端口 > '
read -r PAIR_PORT
adb pair "${IP}:${PAIR_PORT}"
```

确认配对成功后回到无线调试主页面，核对 IP，再输入**连接端口**。两处端口可能不同。

```sh
printf '无线调试主页面的连接端口 > '
read -r PORT
TARGET="${IP}:${PORT}"
adb connect "$TARGET"
```

**B. 固件明确支持固定端口的网络调试。** 仅在机主已打开调试并确认是支持 TCP 5555 的参考固件时，使用下例。若页面给出其他端口，第一行改为该端口。不可逐一尝试端口。部分设备的 USB 调试只适用于有线连接。

```sh
PORT=5555
TARGET="${IP}:${PORT}"
adb connect "$TARGET"
```

**C. USB 或已连接的设备。** 由机主在本机运行 `adb devices -l` 认准那一台。只在 `TARGET` 尚未设置或连接标识改变时执行以下输入。网络目标使用完整的 IP 和连接端口，USB 使用准确序列号。

```sh
printf '唯一目标的完整 ADB 连接标识 > '
read -r TARGET
```

### 2.3 核对授权

弹出「允许 USB 调试吗」时，机主须[核对当前电脑的公钥指纹](docs/Debugging.md#23-核对调试授权)，匹配才由本人决定是否允许长期信任。没有把握就取消。任何脚本都不能代点。下方命令必须只返回 `device`。

```sh
adb -s "$TARGET" get-state
```

`unauthorized` 先看授权，`offline` 先核对网络和设备状态。断线只重连这台设备。恢复连接后从本节重新核对，地址变化时更新 `TARGET`，保留原恢复记录。不要执行无目标的设备写命令。

## 3. 只读核对机型、主屏和播放状态

```sh
python3 tools/deploy.py -s "$TARGET" inspect
python3 tools/vidda_lite.py -s "$TARGET" inspect
adb -s "$TARGET" shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s "$TARGET" shell getprop persist.vt.use_home_pkg
adb -s "$TARGET" shell dumpsys window | grep -m1 'mCurrentFocus='
adb -s "$TARGET" shell dumpsys media_session | grep 'state=PlaybackState'
```

| 检查 | 通过条件或处理 |
| --- | --- |
| 应用安装 | `Hisense`、`VL7R-S`、`VIDAA_TV`、Android 14、SDK 34、用户 0，工具能绑定该机并解析唯一主屏。记录当前版数量和可升级数量。遇到主屏选择器，先由机主在系统里确定原主屏可用 |
| 系统精简 | 仅对固件 `V03.00.01R`、增量版本 `07.02.70.202512281739` 和固定系统包版本开放写入。出现 `READ ONLY` 时第 8 节只能预演。安装兼容性单独以部署工具为准 |
| 原状态 | 记下原主屏组件、开机属性及原始开机信号源。属性可能为空，读权限错误不能当空值。检查机主还能从实体遥控器进入设置 |
| 空闲 | 当前窗口正常，没有播放、快进、缓冲、投屏、升级或弹窗。活动的播放会话或不明状态先停。若过滤命令无匹配，单独在本机检查未过滤的输出并由机主核实，空输出本身不能证明空闲 |

每次安装、改 HOME、传文件、停用、恢复或重启前重查空闲。应用可能没有注册媒体会话，结合实际画面判断。不要把原始系统转储发出。需要对比性能时先按[复测方法](docs/Results.md#复测方法)记录原桌面同一操作的多次表现，再做变更。没有基线就不报提速百分比。

## 4. 创建私有记录，校验四包并预演

新部署或新升级才创建下面的目录。处理中断或恢复旧部署时改用原目录。示例路径应位于仓库外、不自动同步的本地磁盘。若本机的这个目录会同步，换到合适位置。目录已存在就停止并换一个新名字。

```sh
umask 077
PRIVATE="$HOME/.local/state/c3s-guide/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$(dirname "$PRIVATE")"
mkdir "$PRIVATE"
STATE="$PRIVATE/install.json"
```

把 `PRIVATE` 的实际位置和版本号仅留在本机。首次安装、每次升级和每档精简分别保存文件，不覆盖旧记录。第一条在离线部署包中只核验本地四包，在普通源码包中可下载缺失的包。第二条只预演，不安装。

```sh
python3 tools/deploy.py fetch
python3 tools/deploy.py -s "$TARGET" install
```

**通过条件**　四个文件均有 `SHA-256 OK`，再看预演的四个包。与[本版清单](release/1.3.5/manifest.json)和[校验值](release/1.3.5/SHA256SUMS)一致才继续。使用可信发行来源的清单。工具检查完整签名文件的摘要和清单内的证书标识，Android 在安装时验证签名。电脑已安装 Android Build-Tools 时，可[直接复核三个签名证书](docs/Build.md#核验-v131)。

- 离线部署包默认读根目录 `apks/`。该目录存在时不会联网补包。目录或文件缺失、文件被改动时停止，重新获取完整的可信离线包。
- 普通源码包默认用 `~/.cache/vidda-projector-guide/1.3.5/`。下载失败时可从[本版发行页](https://github.com/markyue/vidda-projector-guide/releases/tag/v1.3.5)取同名四包放入缓存，再重跑校验。不要使用来源不明的镜像或跳过核验。

| 预演标识 | 含义 |
| --- | --- |
| `INSTALL` | 为用户 0 新增。本轮恢复时可选择删除 |
| `KEEP` | 已是签名包摘要完全匹配的 v1.3.5，保留 |
| `UPDATE` | 已安装支持升级的社区版。覆盖安装，保留数据。按原有软件处理，恢复不会降级或删除 |
| `STOP` 或意外变化 | 不写入。核实缓存、设备、现有 APK、清单、播放与权限 |

**升级分支**　仅接受 v1.0.0、v1.0.1、v1.0.2、v1.1.0、v1.2.0、v1.3.0、v1.3.1、v1.3.2 的已发布原包。工具核对历史清单摘要、社区证书标识、包名和完整的已签名 APK 摘要。自编译、禁用、残留、拆分、未知或更高版本不能强行覆盖。不要擅自卸载、清数据、降级，或自行运行批量 `adb install -r`。首次安装前的原厂主屏记录要另存。如果机主原本就在用轻桌面，本轮保存的原主屏就是轻桌面。

## 5. 安装、验包和试开

检查机主已授权预演中的安装或升级，设备仍空闲。每一行成功后才能执行下一行。

```sh
python3 tools/deploy.py -s "$TARGET" install --state "$STATE" --apply
python3 tools/deploy.py -s "$TARGET" verify --state "$STATE"
python3 tools/deploy.py -s "$TARGET" preview --state "$STATE" --apply
```

1. 安装工具先保存原主屏、开机属性、设备绑定摘要、包状态及操作阶段。顺序是天气、直播、桌面。核对四包均通过设备端摘要复查，原默认主屏未变，私有记录已创建。即使全是 `KEEP`，需要后续切换时也应生成本轮新记录。
2. 预览成功只说明轻桌面在前台。用实体遥控器左右移焦，下键进入更多应用，打开系统设置再返回。打开一款机主已有授权的视频客户端，实际确认有画面、有声音、能退出。不要购买测试内容。
3. 明确区分预览与默认桌面。此时按主页可能回到原主屏。退出播放，必要时再执行一次 `preview` 让轻桌面回到前台。不能明确验证设置入口、导航和播放时，保留原主屏，记录未验证的项目。
4. 如只想试用应用，到这里就可以停在预览状态，不强改 HOME。仍可做下面已获授权的功能验收，最后执行第 11 节。安装中断进入第 10 节，不能拿相同记录反复执行安装。

## 6. 切换默认主屏，逐项核验

只有机主需要轻桌面作为默认主屏、预览已通过并且轻桌面正在前台时才执行。

1. **开机信号源**。由机主查看固件实际提供的开机行为。记住原值。若获授权且界面允许，选「主页」「Home」或等效桌面项。选择 HDMI、电视输入或记忆上次信号源可能先进入外部输入，无外设时会提示无信号。找不到入口就写「固件未提供或未找到」，不要猜属性或改工程菜单。
2. **HOME 和厂商开机属性**。第一条只预演。确认通过再执行第二条。第三条用日志核对四包、主屏和开机属性。后三条独立查询。

```sh
python3 tools/deploy.py -s "$TARGET" home --state "$STATE"
python3 tools/deploy.py -s "$TARGET" home --state "$STATE" --apply
python3 tools/deploy.py -s "$TARGET" verify --state "$STATE"
adb -s "$TARGET" shell cmd role get-role-holders --user 0 android.app.role.HOME
adb -s "$TARGET" shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s "$TARGET" shell getprop persist.vt.use_home_pkg
```

3. **通过条件**。HOME 角色持有者和开机属性均是 `tv.c3s.guide.home`。当前解析组件是 `tv.c3s.guide.home/.Home` 或等价完整类名。再从一个应用实际按主页键两次，每次都能回到轻桌面并移动焦点。若固件不支持角色查询，分别记录角色未知、解析、实体操作和属性的实况，不能把未知项算作通过。
4. **异常处理**。切换角色与设置开机属性是两个动作。后一项失败时前一项可能已改变。停止继续精简，保留两个桌面和记录，按[开机核验与手动恢复](docs/Install.md#开机直接进轻桌面)或第 10 节处理。不要靠冻结聚好看来消除跳转。

## 7. 逐项用遥控器验收

只执行机主要求的功能。测试中先记下已有布局和偏好，结束时保留机主选择。没有现场画面、看不到提示、缺少授权内容时，分别记录「未验证」「未触发」「缺少内容」，不可写成成功。

### 7.1 卡片、菜单、天气和时钟

| 从哪里开始 | 怎么按 | 应看到什么 |
| --- | --- | --- |
| 轻桌面首排 | 左右移焦，移至最右按下再按上 | 有六个可用应用且首次配置时排满六格。保留旧排序与用户保存的数量，首排不显示名称和多余卡片。上下连续滑动，回到同一列。没有剩余应用可跳过下排检查 |
| 首排至少两张卡片 | 长按确定拿起，左右换位，用返回取消。获准保存时再移动并按确定放下 | 取消后恢复原顺序。保存可跨重开保留，最后恢复机主想要的排列 |
| 首排与下排卡片 | 分别按菜单查看「从主界面移除」和「添加到主界面」，用返回取消 | 只管理入口。需要实际添加时先留空位，不能因卡片满了就卸载应用 |
| 首张卡片上方的天气 | 向上移焦到天气，按确定。已有预报时先展开，再按确定更换 | 在地区页按返回取消。测试取消时不要按确定进入单一地点分组，那会直接保存。首次由机主选择城市、按网络估算或关闭。天气无独立图标 |
| 焦点在天气上 | 按左进入字体面板，上下切换字重和字号，左右预览各五档，确定保存或返回取消 | 天气聚焦仅放大，背景透明，取消恢复两个原值，按下回首排 |

**4K 图形层**　先看 `dumpsys activity tv.c3s.guide.home/.Home | grep C3S-UHD`。C3S 的 4K 面板上应为 `factor=2 ready=1 window=1920x1080 buffer=3840x2160`，`dumpsys SurfaceFlinger` 有 `is4kGraphicLayer=true`、`geomLayerBounds ... 3840.000000 2160.000000`、Display Region 3840×2160。能 4K 就保留 4K，不要改用 `--ez uhd_canvas false`。详见[桌面文档](docs/Launcher.md#4k-桌面图形层)。

**可选的替代图标**

默认取本机已安装应用的横幅或图标。先看[图标来源、包名与版本差异](docs/Icons.md#常用图标对照)。例如 `com.ktcp.video` 与 `com.ktcp.csvideo` 须按已安装版本区分。文件名中的 `_2` 仅代表另一种设计，不要加到包名。先打开一次轻桌面并确认卡片可见。电脑须有 FFmpeg 和 ffprobe，使用本地 PNG、JPEG 或 WebP。检查空闲后操作。

每图使用一份单独的本机记录。以下以第一张为例，继续下一张时换用未占用的文件名。逐条检查预演、实际安装和校验结果。

```sh
printf '已核对的目标应用包名 > '
read -r APP
printf '本地图片绝对路径 > '
read -r IMAGE
ICON_STATE="$PRIVATE/icon-01.json"
python3 tools/icons.py -s "$TARGET" install --app "$APP" --image "$IMAGE" --state "$ICON_STATE"
python3 tools/icons.py -s "$TARGET" install --app "$APP" --image "$IMAGE" --state "$ICON_STATE" --apply
python3 tools/icons.py -s "$TARGET" verify --state "$ICON_STATE"
```

校验完成后，在首页或「更多应用」选中相应卡片，按 **菜单 → 读取自选图标** 立即刷新，无需重启。确认图标对应正确，聚焦放大时未裁掉重要信息，应用仍能正常打开。**菜单 → 恢复应用图标** 立即切回原图并保留自选文件。要更换文件或彻底移除时按第 10.2 节处理。

### 7.2 动态壁纸和屏保

默认内置**原创 1080p 极光、雪山和湖面，20 秒静音循环**。无需下载素材、安装服务或授予无障碍权限。详见[壁纸与屏保](docs/Wallpaper.md)。

1. 收起菜单、预报和编辑状态。在应用、天气或右上角工具各短按一次返回，每次都应在首帧就绪后进入全屏，无播放控件。每次测试之间先唤醒。
2. 按一次确定，仅唤醒桌面，焦点仍在原卡片。第二次确定才打开应用。若第一次就启动应用，记录异常，不要用连续按键掩盖。
3. 打开「开屏助手」页面查看「自动屏保」开关。开启时在首页空闲约 45 秒开始动态背景，累计约 60 秒后进入全屏。关闭后手动返回仍可进入屏保。检查离开桌面后，视频应用能正常出画、出声。
4. 无动态画面时检查是否停在首排、桌面有焦点、系统未休眠、没有其他媒体输出。若仍只见静态背景，记录实际现象，保留可用静态桌面。不要为屏保强改系统休眠或后台策略。

**主动询问 Mac 同款航拍。** 若已明确选择、拒绝过或已有自选场景，沿用原选择。否则在交付前问一次，等待回答期间可以继续其他验收。

> 要把内置极光换成 Mac 同款的洛杉矶 4K 夜景吗？可选保留极光、只用本机已有的同款，或本机没有时允许从 Apple 下载约 560 MB。导入后约占投影仪 500 MB，可以恢复。请只选有权在这台设备上使用的素材。

- 保留或未答复时，不查个人文件、不下载、不改壁纸。用户已明确同意使用本机同款时，按[同款原片与导入命令](docs/Wallpaper.md#mac-la)执行 `--mac-la` 预演。确认通过再加 `--apply`。
- 只有已同意联网取片才附加 `--allow-download`。优先复用匹配的本机文件。不要把原片传给云端智能体、转存镜像或提交到项目。用户另选其他片源时，按[通用兼容模式](docs/Wallpaper.md#local)操作。
- 用独立的 `WALL="$PRIVATE/wallpaper.json"` 记录核对两份文件。打开开屏助手再返回，看到夜景后按返回进入全屏。运行 `python3 tools/wallpaper.py -s "$TARGET" check-4k --state "$WALL"`，核对视频与缓冲区均为 3840×2160。只看到静帧或只核对文件时不能报告 4K 播放已通过。按确定唤醒，复核焦点和后续播放。
- 失败时先保留原记录及用户文件，按第 10.2 节恢复。不要为了刷新而强停主屏、强改分辨率或重启。

### 7.3 原生影视和返回路径

轻桌面的「影视直达」使用设备已有的官方组件。参考机的聚好看 `com.jamdeo.tv.vod` 同时提供厂商桌面和影视插件宿主。保持其启用，默认主屏由第 6 节选择。不要单独停用它的 Launcher、拆包、重签、篡改授权或定时强行结束进程。

1. 从普通视频应用按主页、正常退出、按返回，分别测试两轮。确认能回到轻桌面，没有在两套桌面之间来回切换。按返回退出应用时逐次观察，等菜单、分类和播放器各自处理返回。
2. 在「影视直达」中左右选「影片分类」，上下切换电影、电视剧、综艺，按确定打开。对可用分类分别测试「进入指定分类 → 打开已授权内容 → 返回到分类 → 退出回轻桌面」。对每个入口分别记录是否正确落页、是否闪现厂商首页、是否闪退或卡在确认框。只看进程存在或启动命令成功不足以通过。
3. 设备没提供某个可解析入口、需要账号或没有对应会员时，记录限制。不能拿进入聚好看主页冒充分类直达，不能代买、代登或替换客户端。
4. [分类返回保护](docs/Launcher.md#影视直达与聚好看)需要轻桌面持有 HOME 角色，且助手已获机主授权并在运行。关闭助手也能请求打开分类。记录实测时的助手状态，遇到停在厂商主页时用实体主页键返回。不能为了通过测试擅自开启服务。

### 7.4 开屏助手和退出确认

1. 桌面、壁纸与直播均可在助手服务关闭时运行。仅当机主需要时，从桌面打开「开屏助手」。先说明 Android 无障碍服务可能读取界面文字、访问窗口图像，自动确认退出还可能接收按键事件。机主本人决定是否在系统设置授权。
2. 回到助手页查看服务是「正在运行」「等待连接」「已暂停」还是「服务未开启」。只有正在运行才能继续验证识别。若需自动处理指定应用的退出对话框，另行开启「自动确认退出」。不能用 adb 强授或覆盖其他无障碍服务。
3. 分别检查明确的启动关闭提示、用户主动短按返回后的退出面板、正常播放、暂停助手后的行为。未知、支付、授权、登录或受保护界面不能代点。没有弹出广告就写「未触发」。不承诺覆盖片中广告或所有固件启动画面。见[识别边界](docs/Launcher.md#开屏与退出分两套规则)。
4. 如出现误触，先暂停助手再查。需要撤销时只关闭本次新增的服务或开关，不清除其他辅助功能。

### 7.5 轻直播

新安装时列表为空，出现「添加频道」即通过空配置验收。升级用户可能已有自己的频道，必须保留。不要把原有清单删掉以制造空白界面，不自行找源、不移植样机线路。没有合法清单就跳过播放测试。

机主可以按[直播导入](docs/Live.md)使用系统文件选择器。仅当没有选择器且机主提供了获准使用的本地 UTF-8 频道文件时，执行下面的预演和传输。M3U 或 TXT 最大 1 MiB，放在仓库外。输入文件路径，不输入订阅地址。

```sh
printf '机主私有频道文件的绝对路径 > '
read -r LIST
python3 tools/deploy.py -s "$TARGET" stage --file "$LIST"
python3 tools/deploy.py -s "$TARGET" stage --file "$LIST" --apply
```

- 传入仅暂存一份副本。机主在投影仪选「读取电脑传入的清单」。导入可能替换原列表，订阅另需电视端确认。导入前先确保机主有需要保留的原文件。已有待导入文件时先由机主核对，不重复发送。
- 有授权频道时按确定看列表，左右切组、上下选台，确定播放。按右回上一台，左键看播放信息，长按确定测试收藏，再恢复原收藏状态。至少选两个频道分别观察首帧、缓冲、音画同步、切换和退出。只有一个频道时如实记录无法对测。
- 轻直播的提示/列表界面也走 4K 图形层：`dumpsys activity tv.c3s.guide.live/.Main | grep QLIVE-UHD` 应显示 `factor=2 ready=1 window=1920x1080 buffer=3840x2160`。视频仍是独立 SurfaceView，不与 4K 提示层混在一张缓冲里。
- 即使频道能播也不能断言全部线路可用。只汇报匿名统计或故障类型，不发频道 URL、订阅文件、令牌或观看记录。

### 7.6 可选播放软件（按需）

基础部署或升级完成、桌面可用后，按[推荐清单](docs/Apps.md)主动问一次：要不要装 Happ（代理）、SmartTube（YouTube 电视客户端）或聚合播放软件（影视TV、TVBox、影视仓等）。拒绝或没有回答就跳过，不反复问。

- 只装机主点名要的；只从官方发布页或机主自备的 APK 安装。不要装“内置源”“破解版”等来源不明包。安装前核对包名、版本和签名，不卸载机主已有的同包名应用。
- **不提供节点、订阅、接口或直播源。** Happ 的订阅/节点、聚合播放器的接口由机主自备并确认有权访问；不要代填、不要推荐任何源。
- 取到 APK 后 `adb -s "$TARGET" install -r /absolute/path/app.apk`。装完从轻桌面应用列表打开一次、能进主界面再按返回即通过。卸载先征得机主同意：`adb -s "$TARGET" uninstall <包名>`。
- 第三方应用的行为、隐私与合规由机主自行判断；不要向社区报告账号、节点、订阅或观看内容。

## 8. 可逆精简，逐档执行

机主只要求装软件时跳过本节。先读[系统检查](docs/Optimize.md)及[固定包与风险表](tools/README.md#scope)。机型、固件、用户、系统包身份和版本均匹配，才允许应用。不开全量停用脚本，不以停包数量衡量效果。

| 档位 | 机主须了解的影响 |
| --- | --- |
| `ads` | 厂商广告服务，可能连带影响投屏。应用自己的广告和早期开机画面仍可能出现 |
| `voice` | 远场唤醒、遥控器麦克风、语音界面，可能连带影响无障碍连接 |
| `optional` | 多个酒店、演示、会议、智能家居、氛围、天气、消息和报告组件。仍需使用其中任何一项就不要整档应用 |

一次只选一个已授权的档位。下面以 `ads` 为例。要处理其他档，修改第一行并**逐档重做预演和验收**。每次使用新备份，按实际应用顺序记下文件名。相同档位的旧文件不可覆盖。

```sh
PROFILE=ads
BACKUP="$PRIVATE/$PROFILE.json"
python3 tools/vidda_lite.py -s "$TARGET" plan --profile "$PROFILE"
```

阅读每个 `PLAN`、`SKIP` 和最后的 `Eligible`。有不愿停用的项目就整档跳过。没有合格项时结束本档，不会产生备份，不运行对应的验证或恢复。已看过计划、接受全部实际功能影响且设备空闲时才执行以下两条。

```sh
python3 tools/vidda_lite.py -s "$TARGET" plan --profile "$PROFILE" --apply --backup "$BACKUP"
python3 tools/vidda_lite.py -s "$TARGET" verify --backup "$BACKUP"
```

备份必须在写入前成功建立。核对工具验证结果，再按需实测主页、返回、播放、投屏、遥控、语音、助手、待机唤醒。若有回归，停止后续操作并先恢复本档。工具 `inspect` 的 `B/W/P` 分别表示开机接收器、厂商唤醒接收器和进程快照，`?` 表示无法核对。存在接收器不能证明必定自启，单次快照也不能证明长期常驻。

## 9. 开机与最终验收

1. 仅当机主允许、当前空闲且恢复路径可用时，由机主按正常方式重启一次。没有授权时写明「未做重启验收」，不要自行重启。预览画面、按主页和待机唤醒不能代替真正的开机。
2. 从开机起让机主观察，期间不发主页键、不执行 `preview`、不手动拉起应用。记录是否先出现无信号、原厂首页、过渡画面，最后停在哪里，何时能用方向键。系统已启动轻桌面但用户存储尚未解锁时，可能显示风景加时钟的简洁过渡。**不保证第一帧来自轻桌面。**
3. 若断线，按第 2 节连接同一设备，更新 `TARGET`。检查原来的 `STATE` 已设置，不要新建记录。下面第一条应为 `1`，若还没完成开机等待后再检查，不能盲目写入。

```sh
adb -s "$TARGET" shell getprop sys.boot_completed
adb -s "$TARGET" shell dumpsys window | grep -m1 'mCurrentFocus='
python3 tools/deploy.py -s "$TARGET" verify --state "$STATE"
python3 tools/vidda_lite.py -s "$TARGET" inspect
```

4. 重做第 6 节的三条只读查询。对每份确实创建的系统备份分别运行 `python3 tools/vidda_lite.py -s "$TARGET" verify --backup "$BACKUP"`。不要只查最后一份。约三分钟后再查一轮。可能已经进入屏保，先观察后唤醒。
5. 复测主页、分类退出、应用间切换、播放、助手授权和实际连接。观察得到的第一帧、ADB 连接时的前台、三分钟后的前台分别记录。覆盖安装和重启后是否重新加载广告，只有实际触发时才下结论。

## 10. 恢复或处理中断

只使用本机同一设备、同一轮的真实记录。需要在新终端继续时，先进入匹配版本的源码目录，按第 2 节重新设置并核对 `TARGET`，再输入**已有**私有目录。不要执行第 4 节新建目录的命令。

```sh
printf '本轮原有私有目录的绝对路径 > '
read -r PRIVATE
STATE="$PRIVATE/install.json"
```

遇到断线、权限拒绝、中断或部分成功，先停止其他写操作，保留原记录和现状。核准设备身份、当前主屏、空闲状态、已有文件和工具版本。按实际改动逆序恢复，**只执行确实用过且本次要求恢复的分支**。每组先预演，读完结果再决定是否执行 `--apply`。有冲突、记录不符、固件变化或文件被外部改动时，保留原件查明差异，不篡改记录。

### 10.1 恢复已停用的系统包

从最后一份备份开始，每次只输入一份真实文件的绝对路径。验证原状态后才处理上一份。

```sh
printf '要恢复的那份精简备份绝对路径 > '
read -r BACKUP
python3 tools/vidda_lite.py -s "$TARGET" restore --backup "$BACKUP"
python3 tools/vidda_lite.py -s "$TARGET" restore --backup "$BACKUP" --apply
python3 tools/vidda_lite.py -s "$TARGET" verify --backup "$BACKUP"
```

原状态 `0` 恢复系统默认，`1` 恢复显式启用。不要把原本停用的包全部启用。恢复应用状态不会重新授予权限，机主应在系统界面核对需要的辅助服务。

### 10.2 恢复手动选择、自定义壁纸和图标

由机主恢复本轮改变的助手、频道、卡片、天气、时钟、自动屏保和开机信号源。部署记录不包括这些手动设置。原频道需机主自行保留的文件，不能从安装记录找回。使用了自定义壁纸工具时，在移除轻桌面之前执行以下命令。

```sh
WALL="$PRIVATE/wallpaper.json"
python3 tools/wallpaper.py -s "$TARGET" restore --state "$WALL"
python3 tools/wallpaper.py -s "$TARGET" restore --state "$WALL" --apply
```

仅匹配本轮记录的自定义文件才会移除。轻桌面下次重新加载时回到内置场景。未导入个人素材时不用执行。

只想切回原图时，选择卡片菜单的「恢复应用图标」即可。只有机主希望移除文件、换图或卸载轻桌面时，才在切回原图后按实际导入的逆序逐个处理。每次将 `ICON_STATE` 设为对应图标的原始记录。先核对预演，再按授权应用。没有替换过的图标无需处理。

```sh
printf '本张图标原始记录的绝对路径 > '
read -r ICON_STATE
python3 tools/icons.py -s "$TARGET" restore --state "$ICON_STATE"
python3 tools/icons.py -s "$TARGET" restore --state "$ICON_STATE" --apply
```

### 10.3 恢复主屏和开机属性

确认原主屏仍可用、原信号源已恢复、`STATE` 为本轮记录。安装中断也先预演，已安装部分可能仍在设备上。

```sh
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE"
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --apply
```

按实体主页键并用第 6 节三条只读命令复查原主屏和开机属性。若工具报告主屏或属性被外部更改，先由机主核对本轮原值、当前值和手动选择。不要自动覆盖后来设置或编辑记录。默认保留应用及覆盖升级结果。升级前已经是轻桌面时，恢复本轮不会回到更早的原厂桌面。若要回到首次部署前，先核对最初的记录和原组件，参见[手动恢复](docs/Install.md#设备原来是手动安装)。禁止强制降级或拿旧版工具覆盖新版包。

### 10.4 仅在明确要求删除本轮新增应用时

机主已验证原主屏正常，并明确接受丢失对应数据时，才预演。核对 `REMOVE` 每一项都属于本轮新增且确实希望删除。操作前保留需要的偏好、清单、收藏和壁纸。清单不符合要求时整组停止。

```sh
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --remove-new
python3 tools/deploy.py -s "$TARGET" restore --state "$STATE" --remove-new --apply
```

预先存在的应用包括升级包应全部保留。执行后再次确认主页与设置可以进入，原视频应用能正常出画和出声。

## 11. 交付结果并断开

1. 再次检查机主希望保留的前台状态。若机主原来在看直播且要求恢复，使用其已有列表恢复，核对实际画面和声音。不要发布节目或观看记录。
2. 按下表给机主简报，分开已验证、未触发、未授权、失败和待恢复事项。没有真机测试就写明，不能拿开发机跑分、离线测试或[历史样机数据](docs/Results.md)替代。记录的实际路径仅在机主本机保留。
3. 结束后网络连接执行 `adb disconnect "$TARGET"`，有线连接由机主拔线。按需关闭设备上的调试开关、撤销本机信任。断开连接本身不撤销长期授权。保留源码版本和恢复文件，不在 Git、同步网盘或公开聊天保存备份。

| 交付项 | 需要报告的内容 |
| --- | --- |
| 对象与安装 | 机型、系统版本、v1.3.5 四包各自新增、保留或升级，摘要验证结果 |
| 主页与启动 | 角色、解析、属性、信号源、实体按键、重启观察和约三分钟复查分别是否通过 |
| 实际使用 | 六格滑动、调序、图标、菜单、天气、时钟、手动和自动屏保、是否选择 4K 航拍与实际核验结果、4K 图形层（C3S-UHD/is4kGraphicLayer）、影视分类、退出、助手及直播、是否询问可选播放软件及实际安装结果（不报节点） |
| 系统和恢复 | 各档实际改动数量、功能回归、保留项、未验证项，以及对应第 10 节的恢复方法。仅报告脱敏结果 |

## English handoff

For an authorized upgrade, follow [the upgrade path](docs/Upgrade.md) first. Reuse confirmed HOME and boot routing. The startup clock is automatic. Ask once before loading the [optional Mac aerial](docs/Wallpaper.md#mac-la). Use the v1.3.5 offline ZIP or matching source and APKs. When the bundled `apks/` directory exists, `fetch` checks all three files locally without downloading anything. Follow the numbered sections with one owner-authorized local target. The optional LAN remote only requests the native settings screen. The owner handles all prompts. Verify the three signed APKs and test the preview before changing HOME. Check the actual startup input, role, resolved activity, boot property and observed restart separately. Preserve the stock video host. Accessibility, playlist import, [alternative icons](docs/Icons.md), custom media, system tuning and reboot are separate choices. Keep private journals locally. Restore in reverse order. Never delete pre-existing apps or downgrade an upgrade.
