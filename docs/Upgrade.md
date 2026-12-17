# 给已有社区版自动升级

[智能体手册](../AGENTS.md) · [最新正式版](https://github.com/markyue/vidda-projector-guide/releases/latest) · [安装与恢复](Install.md)

> 给本机智能体发「请查 https://github.com/markyue/vidda-projector-guide ，把我指定的投影仪升级到最新正式版，保留原配置」。已授权的目标和已确认的设置无需再问。

## 先查正式版

智能体在机主电脑上完成以下操作。先按 [AGENTS.md](../AGENTS.md) 核实已有授权、目标、空闲状态和恢复路径。不要在投影仪上安装常驻更新器。用户只要求查版本时只读检查，不执行写入。

1. 查询仓库 [latest](https://github.com/markyue/vidda-projector-guide/releases/latest) 的正式版本，忽略草稿和预发行版。已有最新正式版的目录可以直接复用。否则下载这个版本同名的离线 ZIP 和摘要，验完解压到新的私有工作目录。打开包内的 `AGENTS.md`，使用包内工具。不要长期固定旧标签，也不需要另建 Git 历史副本。
2. 有本地 GitHub CLI 时可以用下面的取包示例。没有 CLI 时直接从正式发行页取相同的两个文件，用本机工具核对 SHA-256。离线环境只能核验手头版本，不能声称已联网查到最新。
3. ZIP 内有全部三个已签名 APK，工具优先只读本地包。若从同一正式标签的源码运行，在实际升级时工具会自动补取缺少的本版 APK。

```sh
set -eu
umask 077
REPO=markyue/vidda-projector-guide
TAG="$(gh release view -R "$REPO" --json tagName,isDraft,isPrerelease --jq 'select(.isDraft == false and .isPrerelease == false) | .tagName')"
printf '%s\n' "$TAG" | grep -Eq '^v[0-9]+\.[0-9]+\.[0-9]+$'
V="${TAG#v}"
ZIP="c3s-guide-$V-offline.zip"
WORK="$(mktemp -d)"
cd "$WORK"
gh release download "$TAG" -R "$REPO" -p "$ZIP" -p "$ZIP.sha256"
python3 - "$ZIP" <<'PY'
import hashlib, pathlib, sys, zipfile
p = pathlib.Path(sys.argv[1])
expected = hashlib.sha256(p.read_bytes()).hexdigest()
if p.with_suffix(".zip.sha256").read_text().split() != [expected, p.name]:
    raise SystemExit("STOP: ZIP checksum mismatch")
with zipfile.ZipFile(p) as archive:
    archive.extractall()
PY
cd "c3s-guide-$V"
```

## 一条升级命令

使用已配对、机主指定且状态为 `device` 的准确 `TARGET`，在当前终端把它设为已确认的 ADB 序列号。可用 `adb devices -l` 复核当前连接。目标不明确时先确认，不能扫描局域网。已有同一会话中的授权时直接沿用。电脑需要 Python 3.9+ 与 Android SDK Platform-Tools。

```sh
python3 tools/deploy.py -s "$TARGET" upgrade
```

预演会核对用户、型号、默认 HOME、开机属性和本机三个安装包的完整摘要。只要机主已经要求升级、目标明确且空闲，预演通过后就继续。以下两个执行分支只选其一。

- **保持现有启动选项**　通常执行 `python3 tools/deploy.py -s "$TARGET" upgrade --apply`。已经设好的开机标记无需重设。
- **已要求开机进轻桌面且标记为空**　仅在角色与解析均为社区轻桌面时，执行 `python3 tools/deploy.py -s "$TARGET" upgrade --ensure-boot --apply`。会先记录原值，仅补空缺。遇到冲突或未知角色时保留现有值，按上一分支只升级应用并说明差异。

| 检查结果 | 自动处理 |
| --- | --- |
| `UPDATE` | 仅覆盖已核对的 v1.0.0、v1.0.1、v1.0.2、v1.1.0、v1.2.0、v1.3.0、v1.3.1 或 v1.3.2 原版。升级前再次核对设备、播放状态和摘要 |
| `KEEP` | 保持现有最新版。四包都匹配且没有待补标记时直接结束，不下载 APK 或写设备 |
| 缺包 | 不擅自补装。用户已要求完整部署时接[首次安装流程](Install.md)，保留已验证的现有应用 |
| 播放中、来源未知、包被修改、固件/设备变化 | 停止该写入分支。保护现有播放和资料，切勿用卸载、清空、强停或降级解决 |

升级会核对同一发布证书对应的历史清单、三个已签名 APK 的 SHA-256、默认桌面与启动属性。保留应用数据、排序、字号、天气、自选壁纸和直播资料。已有用户选择五个应用时保留五个，用户要求补齐才用下排应用菜单添加。新配置有足够应用时默认六格。不自动更换主屏、开启无障碍、重启或调整系统精简策略。

## 开机标记和风景时钟

智能体直接读 `inspect` 或 `upgrade` 的输出，无需向用户索要这些值。

| 核对项 | 已配置的结果 |
| --- | --- |
| Android HOME 角色 | `tv.c3s.guide.home` |
| HOME 实际解析 | `tv.c3s.guide.home/.Home` |
| 固件开机标记 `persist.vt.use_home_pkg` | `tv.c3s.guide.home` |

三项正确就沿用，跳过首次切换。若原本就用 HDMI 或其他启动选项，保留用户选择。系统启动轻桌面、用户存储尚未解锁时，内置 [LockedScreen](../home/src/main/java/tv/c3s/guide/home/LockedScreen.java) 显示风景和时钟。若固件先解锁，应用会检查系统开机计数、默认 HOME 和开机后的首次启动，在开机 90 秒内满足条件时显示过渡，桌面就绪后淡出。日常返回不会重放。它没有更改 Android 的密码锁。厂商启动画面与真实首帧须在实际开机时确认。只要求升级时不主动重启。

## 验收与恢复

- 默认记录位于 `~/.local/state/c3s-guide/upgrade-版本-时间.json`，工具会打印本轮相对文件名。也可加 `--state "$PRIVATE/upgrade.json"` 指定新的私有记录。不要覆盖首次安装记录。按安装时间区分不同轮次，原始主屏只能从首次记录确认。
- 执行成功后会复核四包摘要和启动路径。再次执行同版本升级应无写入。检查首排、天气、下滑和返回屏保，已选择自定义素材时保留现状。未选择过时主动问一次是否加载 [Mac 洛杉矶夜景](Wallpaper.md#mac-la)。拒绝或未回答不妨碍交付。
- 有中断或需要撤销标记时，用对应的 `STATE` 运行 `python3 tools/deploy.py -s "$TARGET" restore --state "$STATE"` 预演。按[恢复说明](../AGENTS.md#10-恢复或处理中断)授权后再执行。不会卸载升级前已有的软件，也不回退 APK。旧资料不会随升级记录再次备份。
