# 动态壁纸与屏保

**装好社区版轻桌面就能用。** [Mac 同款 4K 洛杉矶夜景](#mac-la) · [恢复](#restore)

 内置原创的极光、雪山与湖面，静态背景和 20 秒静音循环视频都在 APK 里。无需登录、网络、电脑常驻或额外权限。

## 先用遥控器试一遍

1. 回到轻桌面首页，等焦点稳定在任意应用图标。若正在移动应用、打开菜单、预览字重或查看天气，先按返回收起该界面。顶栏的天气或工具也可直接按返回。
2. 短按一次返回。第一帧就绪后进入全屏屏保。刚从视频应用返回时，先松开返回键，稍停半秒再按，避免连按穿透。
3. 短按一次确定，只唤醒桌面，焦点仍在原来的图标上。再按确定才打开应用。
4. 回到首页保持空闲。默认约 45 秒开始播放背景，满 60 秒后隐藏桌面进入全屏。打开「开屏助手」可切换「自动屏保」。关闭后仍能手动按返回进入，无需为屏保开启无障碍服务。

日常操作只显示静帧。离开桌面或唤醒时释放播放器。系统锁屏、休眠、其他播放器正在输出音乐或桌面没有焦点时，可能不会启动。若视频无法解码，会保留静态背景。屏保只作用于轻桌面，不改变系统的全局休眠、亮度或电源设置。

<a id="mac-la"></a>

## Mac 同款 4K 洛杉矶夜景

**智能体先主动问一次。** 在基础安装或升级成功后，用户没有表态、此前没有选过且没有自选壁纸时，直接询问。已明确选择时沿用，不要在每次检查版本时重复打扰。

> 要把默认极光换成 Mac 同款的洛杉矶 4K 夜景吗？可以保留极光、只用本机已有的同款，或本机没有时允许从 Apple 下载约 560 MB。导入后约占投影仪 500 MB，可随时恢复。请只选择有权在投影仪上使用的素材。

用户未答复、拒绝或使用许可不明确时，保留当前场景并继续其他验收。没有同意联网就不下载。桌面不主动联网（仅「传安装包」局域网端口），以下处理只在机主电脑上完成。

### 原片在哪里

- 在 Mac 上可从系统设置的「墙纸」或「屏幕保护程序」进入「城市景观」，寻找洛杉矶市中心夜景。可参考 [Apple 的屏幕保护程序指南](https://support.apple.com/zh-cn/guide/mac-help/mchl4b68853d/mac) 和 [Apple 软件许可](https://www.apple.com/legal/sla/)。系统版本不同，名称和可用目录可能有差异。
- 对应 Apple 素材编号 `LA_A011_C003`，资源 ID 为 `F5804DD6-5963-40DA-9FA0-39C0C6E6DEF9`。[Apple 原始 MOV](https://sylvan.apple.com/itunes-assets/Aerials116/v4/cb/5b/50/cb5b5035-6701-619f-9065-3d7d0e5fbef4/comp_LA_A011_C003_DGRN_LNFIX_STAB_v57_SDR_PS_20181002_FRC_sdr_4k_qp24_240p_t2160_tsa.mov) 约 560 MB，点击可能直接下载。原片为 560,170,809 字节，SHA-256 为 `a68a54d876ee2facd49cee540bbeff557cbaef6636951ad7fb0927e51fa24ba3`。
- 工具仅在 macOS 的 `~/Library/Application Support/com.apple.wallpaper/aerials/videos/` 和 `/Library/Application Support/com.apple.idleassetsd/Customer/4KSDR240FPS/` 查找这一编号的文件。用户在其他位置或其他系统已经有这份原片时，可显式指定。不会遍历图库。
- 来源可访问不代表授予使用许可。仅在用户已确认有权用于目标设备时导入。仓库、APK、离线包均不收录 Apple 视频、预览图或提取版。原片撤下、内容变更或摘要不符时停止，不替换成来历不明的镜像。

### 选一条路径导入

需要 v1.3.4 社区完整签名包、Python 3.9+、adb、支持 HEVC 解码及 `noise`、`setts`、`hevc_metadata` 位流过滤器的 FFmpeg 和 ffprobe。先打开轻桌面一次，确认投影仪空闲、无其他播放，预留至少 620 MiB 可用空间，电脑临时空间建议 1.5 GB。无需重启或强改系统显示设置。

沿用安装时核实过的 `TARGET`，以及仓库外仅机主可访问的 `PRIVATE`。如果是自动升级且没有 `PRIVATE`，先新建私有目录。确保 `WALL` 指向新的记录，不覆盖既有记录。

```sh
umask 077
: "${TARGET:?请先指定已授权的唯一目标}"
if [ -z "${PRIVATE:-}" ]; then
    mkdir -p "$HOME/.local/state/c3s-guide"
    PRIVATE="$(mktemp -d "$HOME/.local/state/c3s-guide/wall.XXXXXXXX")"
fi
WALL="$PRIVATE/wallpaper.json"
```

下面三个分支只执行选中的一组。先执行第一行预演，通过且授权明确再执行第二行。预演不会联网取片，也不会向投影仪写入文件。

**A. 只用本机 Mac 已有的原片**

```sh
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --state "$WALL"
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --state "$WALL" --apply
```

**B. 已同意从 Apple 获取缺少的原片**

```sh
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --allow-download --state "$WALL"
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --allow-download --state "$WALL" --apply
```

工具优先复用匹配文件。仅在本机没有文件、明确允许下载并应用时，从固定 Apple HTTPS 地址读取，校验长度和摘要。临时下载文件在处理结束后删除。不接受任意网址或重定向。已有文件不符时保留原文件并停止。

**C. 已经在其他目录准备好同一原片**

```sh
VIDEO='REPLACE_WITH_ABSOLUTE_LOCAL_MOV_PATH'
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --video "$VIDEO" --state "$WALL"
python3 tools/wallpaper.py -s "$TARGET" install --mac-la --video "$VIDEO" --state "$WALL" --apply
```

**一定要保留 `--mac-la`。** 只用 `--video` 会走通用 1080p 兼容模式。专用路径从这份精确匹配的高帧率 HEVC 片源中抽取可独立解码的时间层。输出保留 3840×2160、HEVC Main 10、约 29.97 fps，时长约 8 分 37 秒，不对画面重新编码。工具会完整解码检查 15,499 帧视频，另存 1920×1080 的静态首帧。处理可能需要几分钟。

### 在投影仪上验收

1. 运行 `python3 tools/wallpaper.py -s "$TARGET" verify --state "$WALL"` 核对两份文件。保留本轮记录。
2. 打开「开屏助手」后返回轻桌面，无需开启助手服务。桌面会在重新进入前台时检查两份文件。看到夜景后在首页按一次返回，等待全屏播放。核对连续画面、无声音、无控件。
3. 全屏播放期间执行下面的只读命令，确认报告自选场景、视频和缓冲区尺寸。成功表示视频与缓冲区均为 3840×2160。静态桌面、光学投射分辨率和光路缩放另行判断。
4. 按一次确定，应只唤醒并保留焦点。在打开自动屏保时再核对约 45 秒与 60 秒两个阶段。最后验证其他应用正常播放。仅哈希一致、仅模拟或只看静帧时，请报告尚未完成真机播放验收。

```sh
python3 tools/wallpaper.py -s "$TARGET" check-4k --state "$WALL"
```

如原片不可用、硬件解码失败或机主想换回极光，按本页末尾的[恢复步骤](#restore)操作。不得覆盖已有自选文件、清除应用数据或为此修改全局分辨率。


## 选择航拍素材

- **保留默认场景**　内置原创极光可直接循环播放，无需找片。制作方法见[生成说明](Build.md#可选的画面生成)。
- **自己拍摄**　优先使用自己拍摄且有权使用的航拍。选择运动缓慢、首尾构图接近的横屏片段。预览时检查左上时钟和下方图标区域，尽量避开过亮、快速闪动的细节。
- **挑选现成素材**　可在 [Pexels 航拍视频](https://www.pexels.com/search/videos/aerial/) 中找横屏风景。先查看所选视频的作者、详情和 [Pexels 许可](https://www.pexels.com/license/)，确认本机用途符合条件再保存。选用本地文件，保留来源记录。不要把下载的原片或转换版上传到社区仓库、APK 或离线包。不要将其作为图库或壁纸平台的素材再次分发。

**给本机智能体的示例指令**

> 用我选定并有权使用的本地航拍替换轻桌面的默认场景。按下文先预演，已有自选文件时保留它并核对原记录。确认可导入后再转码、校验视频和首帧。不要改待机设置或强停桌面。实际查看屏保和唤醒，告诉我恢复步骤。

<a id="local"></a>

## 换成自己的本地视频（可选）

下列命令为通用 1080p 兼容模式。同款洛杉矶原片请使用[专用 4K 步骤](#mac-la)。

以下过程由电脑执行，只向已授权的社区版轻桌面发送转码结果。内置场景始终保留。若只需要默认动态壁纸，到此即可。

### 1. 准备设备和文件

- 先按[调试权限与遥控器](Debugging.md)完成一次授权，再按[安装和恢复](Install.md)安装与本源码版本匹配的社区发行版。打开轻桌面至少一次，等待壁纸出现，让应用自行准备文件目录。不要让脚本代建该目录。
- 让机主选择设备空闲时段，停下播放器，退出全屏屏保。若需要较长时间转码，可以先在「开屏助手」临时关闭自动屏保，完成后恢复用户原有选择。
- 电脑准备 Python 3.9+、Android SDK Platform-Tools、含 libx264 的 FFmpeg 和 ffprobe。以下为 macOS 或 Linux 终端示例，进入含 `AGENTS.md` 的源码根目录，在同一终端逐条执行。Windows 可用 `py -3` 替代 `python3` 并填入实际参数。
- 选择自己拥有或获准使用的本地 MP4、M4V 或 MOV 视频，建议选十几秒到一分钟、首帧正常、首尾衔接自然的 16∶9 横屏 SDR 片段。其他比例会居中裁剪，先确认重要内容在画面中央。不要提供网页链接、播放列表、网盘链接或符号链接。导入会去掉原片的音轨、章节和元数据标签，画面内的人脸、文字和位置标识仍会保留。

```sh
python3 --version
adb version
ffmpeg -version
ffprobe -version
ffmpeg -hide_banner -encoders | grep libx264
adb devices
```

把下面两个占位值改为本次机主指定且状态为 `device` 的精确 ADB 序列号和本机视频绝对路径。设备列表、真实路径和记录文件留在机主本机。不要粘贴到公开仓库或群聊。

```sh
umask 077
TARGET='REPLACE_WITH_ONE_AUTHORIZED_ADB_TARGET'
VIDEO='REPLACE_WITH_ABSOLUTE_LOCAL_VIDEO_PATH'
PRIVATE="$HOME/.local/state/c3s-guide/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$(dirname "$PRIVATE")"
mkdir "$PRIVATE"
WALL="$PRIVATE/wallpaper.json"
python3 tools/deploy.py -s "$TARGET" inspect
```

`PRIVATE` 应位于仓库外、不同步到云端的私有目录。目录已存在时先停止，另选新目录。保存好 `WALL` 所指记录的位置，恢复时要用同一份记录。安装应用的 `install.json` 和本次的 `wallpaper.json` 分开存放。

### 2. 只预演

```sh
python3 tools/wallpaper.py -s "$TARGET" install --video "$VIDEO" --state "$WALL"
```

预演会核对设备型号、Android 版本、当前用户、已安装轻桌面 APK 摘要、播放状态、输入视频轨和两个目标是否为空。预演不转码，不创建壁纸记录，不写设备。**出现 STOP 或命令失败时先停止。** 检查首次启动、软件版本、连接和本地文件。若已有自定义文件，先按下文用原记录恢复，不能直接覆盖。

### 3. 导入并核验

获得机主授权且预演通过后，再逐条执行。

```sh
python3 tools/wallpaper.py -s "$TARGET" install --video "$VIDEO" --state "$WALL" --apply
python3 tools/wallpaper.py -s "$TARGET" verify --state "$WALL"
```

工具在本机临时目录生成 1920×1080、24 帧每秒的 H.264、yuv420p、faststart 静音 MP4。提取该视频第一帧，生成同尺寸且不超过 2 MiB 的 JPEG。原片不改动。只往已存在的以下两个文件位置写入，先视频，后首帧。

```text
/sdcard/Android/data/tv.c3s.guide.home/files/aerial-flight.mp4
/sdcard/Android/data/tv.c3s.guide.home/files/aerial-still.jpg
```

两个文件都按 SHA-256 核验。电脑上的记录只用于当前设备和本轮导入，不包含原视频、原路径或明文序列号。工具不会强停轻桌面、改动其他应用或自动重启。打开开屏助手再返回桌面，待场景刷新。届时按开头步骤检查静帧、动态播放和唤醒。文件核对成功不能代替实际画面验收。

<a id="restore"></a>

### 4. 恢复内置场景或换片

恢复前保持相同设备、固件、用户和发行版，在升级或卸载轻桌面前处理。若另开了终端，重新设置 `TARGET` 和 `WALL`，指向已授权的这台设备和原来的 `wallpaper.json`。先预演，核对可移除数量，再按授权执行第二条。

```sh
python3 tools/wallpaper.py -s "$TARGET" restore --state "$WALL"
python3 tools/wallpaper.py -s "$TARGET" restore --state "$WALL" --apply
```

恢复会先检查两个文件，只移除本轮记录中已尝试写入且摘要完全匹配的文件。已缺失的文件可以跳过。若传输中断，保留记录，用上述恢复预演检查。记录缺失、文件残缺、摘要不匹配、遇到链接或目标变化时，不要自动删除、改写记录或清空应用数据，交给机主在本机核对。恢复后打开开屏助手再返回主页，再次检查内置场景。要换片时，重新选择本地视频并使用新的记录文件，从预演开始。
