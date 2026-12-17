# 找到替代图标，换到自己的轻桌面

[首页](../README.md) · [智能体部署手册](../AGENTS.md) · [常用图标对照](#常用图标对照) · [本机导入](#本机导入) · [恢复或换图](#恢复或换图)

默认显示电视上已安装应用的横幅或图标。想统一成横向卡片，可用自己的设计，或挑一张获准使用的图片。社区版只提供本地导入工具。**不打包、镜像或转发第三方图标库。** 更换只影响轻桌面里的卡片，原应用、账号、数据和签名不变。

## 常用图标对照

图源可从 [le5inioo 分享帖](https://github.com/pengchujin/aerial-tv/issues/706)、[Aerial 的图标库介绍](https://github.com/pengchujin/aerial-tv#功能)和[固定版本目录](https://github.com/le5inioo/Aerial-MiTV/tree/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons)查看。下表链接指向同一版本的图片预览页。部分包名有第二种设计，文件名带 `_2`。查看图片不需要安装其他桌面。

| 应用 | 图源文件对应的包名 | 固定版本预览 | 选择提示 |
| --- | --- | --- | --- |
| 腾讯视频 / 云视听极光 | `com.ktcp.video` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.ktcp.video.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.ktcp.video_2.png) | 另见 `com.ktcp.csvideo`，请核实对应版本 |
| 爱奇艺 / 银河奇异果 | `com.gitvdemo.video` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.gitvdemo.video.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.gitvdemo.video_2.png) | 先核对电视端的包名 |
| 芒果 TV | `com.hunantv.license` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.hunantv.license.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.hunantv.license_2.png) | 图源为电视版包名 |
| 哔哩哔哩 / 云视听小电视 | `com.xiaodianshi.tv.yst` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.xiaodianshi.tv.yst.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.xiaodianshi.tv.yst_2.png) | 其他客户端需分别确认 |
| 优酷 / 酷喵 | `com.cibn.tv` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.cibn.tv.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.cibn.tv_2.png) | 另见 `com.youku.bluray.tv`，请核实对应版本 |
| 夸克网盘 | `com.quark.yun.tv` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.quark.yun.tv.png) | 图源为电视版包名 |
| 网易云音乐 | `com.netease.cloudmusic.tv` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.netease.cloudmusic.tv.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.netease.cloudmusic.tv_2.png) | 图源为电视版包名 |
| YouTube TV 端 | `com.google.android.youtube.tv` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.google.android.youtube.tv.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/com.google.android.youtube.tv_2.png) | 与下行客户端分开 |
| SmartTube | `org.smarttube.stable` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/org.smarttube.stable.png) | 稳定版 |
| Kodi | `org.xbmc.kodi` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/org.xbmc.kodi.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/org.xbmc.kodi_2.png) | 只改展示图 |
| Emby | `tv.emby.embyatv` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/tv.emby.embyatv.png) · [图 2](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/tv.emby.embyatv_2.png) | 只改展示图 |
| LocalSend | `org.localsend.localsend_app` | [图 1](https://github.com/le5inioo/Aerial-MiTV/blob/471ec6d07b16b0c257fb312c7f380159be2ed463/docs/tile-icons/org.localsend.localsend_app.png) | 只改展示图 |

**包名决定改哪张卡片，文件名只帮助找图。** 例如图源文件叫 `com.ktcp.video_2.png`，目标包名不带 `_2`。如果设备实际装的是 `com.ktcp.csvideo`，须核实图片与这款应用匹配、机主希望使用且用途获准，再把 `--app` 设为 `com.ktcp.csvideo`。不要把同品牌不同版本当成同一个包，也不要为匹配文件名换装应用。两个版本都在时逐个核对，保留能分辨它们的图案。

仅使用自己制作或有权使用的图片。先查看作者说明和每张图的来源，特别留意其中的品牌标识。仓库代码的许可不替第三方素材授权。不能确认时保留原图，或用纯色底和自写短标题制作 16∶9 横图。不要把选中的第三方图片、转换结果、机主的应用列表或记录上传到源码库、发行包和公开讨论。

## 本机导入

**给本机智能体的示例指令**

> 按社区版 v1.3.2 的图标指南，只给我选中的应用换图。在已授权的投影仪上核对实际包名，从上表找对应设计。只使用已确认可用于本机的图片，保存到仓库外。预演通过后逐张导入，每图保留一份恢复记录，校验后在卡片菜单读取。保留其他图标和应用排列，告诉我怎样切回原图。

### 1. 确认目标和图片

按[授权调试](Debugging.md)和[安装说明](Install.md)完成社区版安装，先打开一次轻桌面，确认应用卡片可见。投影仪保持空闲，退出播放和屏保。电脑准备 Python 3.9+、adb、FFmpeg、ffprobe。在源码根目录打开同一个终端，沿用[部署手册](../AGENTS.md)中已核对的 `TARGET` 和本机私有目录 `PRIVATE`。没有保存变量时重新核对目标，先创建或指定仓库外的私有目录。以下 POSIX 命令逐行执行，失败即停。

```sh
: "${TARGET:?请先指定已授权的唯一设备}"
: "${PRIVATE:?请先指定仓库外的私有记录目录}"
python3 tools/icons.py --help
python3 tools/deploy.py -s "$TARGET" inspect
ffmpeg -version
ffprobe -version
```

例如想确认腾讯视频的版本，可仅查相关包名。结果只留本机。其他应用改用本机已确认的对应包名筛选，避免公开整个应用列表。

```sh
adb -s "$TARGET" shell pm list packages -e --user 0 com.ktcp
```

从图片预览页核对设计和使用条件，按需用 **Download raw file** 将选中的一张保存到仓库外，也可直接用自己设计的本地图片。不传网页链接、HTML、压缩包或符号链接。支持 PNG、JPEG 和 WebP 静态图，单张最多 16 MiB、宽高乘积不超过 33,554,432。建议用 16∶9 横图，重要文字与标识靠中间。工具会保持比例居中，透明部分和留白填深蓝色，输出 352×198 的 JPEG，最多 256 KiB。

### 2. 预演、导入和校验

仅当上一步实际查到并核对了 `com.ktcp.video` 时才沿用示例中的 `APP`，否则改为目标应用的准确包名。把图片绝对路径输入本机终端。每张图使用新的 `.json` 记录，不能复用安装、壁纸或其他图标记录。

```sh
umask 077
APP='com.ktcp.video'
printf '已获准使用的本地图片绝对路径 > '
read -r IMAGE
ICON_STATE="$PRIVATE/icon-01.json"
python3 tools/icons.py -s "$TARGET" install --app "$APP" --image "$IMAGE" --state "$ICON_STATE"
```

确认预演通过、包名正确且目标位置为空后，逐条执行。预演不写设备。应用时只向轻桌面自己的文件目录传送转换后的图片。记录包含应用包名、设备绑定摘要和图片摘要，保存在本机。

```sh
python3 tools/icons.py -s "$TARGET" install --app "$APP" --image "$IMAGE" --state "$ICON_STATE" --apply
python3 tools/icons.py -s "$TARGET" verify --state "$ICON_STATE"
```

### 3. 用遥控器立即显示

在首页或「更多应用」选中该卡片，按 **菜单 → 读取自选图标**。当前卡片会重新读取图片，无需重启或强停桌面。未找到有效图片时回退到应用图标。检查卡片是否正确、聚焦后文字是否清晰、应用能否正常打开。文件摘要校验成功只能说明文件匹配记录。

## 恢复或换图

- **临时切回**　选中卡片，按 **菜单 → 恢复应用图标** 立即显示默认图。这个选择会保存在本机，自选文件仍在。要再显示它，按 **菜单 → 读取自选图标**。
- **移除自选文件**　先切回应用图标。确认仍在同一设备、同版轻桌面、无播放状态，使用这张图原来的记录。先看预演列出的可移除数量，确认后才执行第二条。

```sh
python3 tools/icons.py -s "$TARGET" restore --state "$ICON_STATE"
python3 tools/icons.py -s "$TARGET" restore --state "$ICON_STATE" --apply
```

- **更换另一张**　已存在的文件不能覆盖，即使在菜单里选择了「恢复应用图标」。先按上面步骤移除，再用新的记录名从预演开始。完成后再次选择「读取自选图标」。
- **中断或记录不符**　保留原记录。缺失的文件可跳过，未知文件、残缺文件或摘要不一致时工具会停止。不要自行改记录、批量删除文件或清除桌面数据。

[时钟字号与字重与中文字体](Launcher.md#天气和时钟) · [寻找航拍视频](Wallpaper.md#选择航拍素材) · [自备直播清单](Live.md#选择频道来源)
