#!/usr/bin/env python3
"""Import one local app tile into the community launcher. Preview by default."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys

from deploy import HEX, HOME, idle, installed, manifest, packages, private_file, sha
from vidda_lite import Adb, Journal, Once, Refused, identify, require, stamp
from wallpaper import DIR, GUARD

FORMAT = "vidda-guide/icon/1"
APP = re.compile(r"[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+")
TYPES = {".png": "png", ".jpg": "jpeg", ".jpeg": "jpeg", ".webp": "webp"}
MAX_INPUT = 16 * 1024 * 1024
MAX_PIXELS = 32 * 1024 * 1024
MAX_OUTPUT = 256 * 1024


def destination(app):
    # This is also called for names recovered from a journal. Never trust a
    # device path or a shell fragment supplied via a CLI argument or backup.
    require(type(app) is str and len(app) <= 150 and APP.fullmatch(app), "请核对应用包名。")
    return DIR + "/tile-" + app + ".jpg"


def media(data, *cmd):
    proc = subprocess.run(cmd, input=data, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                          timeout=30, check=False)
    require(proc.returncode == 0, "无法处理图片，请核对文件和 FFmpeg 格式支持。")
    return proc.stdout


def source_args(kind):
    # Snapshot the local bytes once. Neither subprocess can follow a path,
    # open a playlist or access a network protocol on behalf of the image.
    return ["-protocol_whitelist", "pipe", "-max_pixels", str(MAX_PIXELS),
            "-f", kind + "_pipe", "-i", "pipe:0"]


def dimensions(data, kind):
    body = media(data, "ffprobe", "-v", "error", "-show_entries", "stream=codec_name,width,height",
                 "-of", "json", *source_args(kind))
    stream, = json.loads(body)["streams"]
    width, height = stream["width"], stream["height"]
    require(stream["codec_name"] == ("mjpeg" if kind == "jpeg" else kind)
            and width > 0 and height > 0 and width * height <= MAX_PIXELS, "图片格式或分辨率不支持。")
    return width, height


def check_image(path):
    require(not re.match(r"^[A-Za-z][A-Za-z0-9+.-]+:", str(path))
            and not str(path).startswith(("//", "\\\\")) and path.suffix.lower() in TYPES,
            "仅接受本机 PNG、JPEG 或 WebP 图片。")
    path = path.expanduser()
    require(not path.is_symlink() and path.is_file() and 0 < path.stat().st_size <= MAX_INPUT,
            "请选择不超过 16 MiB 的本地非空图片，不能使用链接。")
    with path.open("rb") as file:
        data = file.read(MAX_INPUT + 1)
    require(0 < len(data) <= MAX_INPUT, "读取时图片大小改变。")
    kind = TYPES[path.suffix.lower()]
    require((kind == "png" and data.startswith(b"\x89PNG\r\n\x1a\n")) or
            (kind == "jpeg" and data.startswith(b"\xff\xd8\xff")) or
            (kind == "webp" and data.startswith(b"RIFF") and data[8:12] == b"WEBP"),
            "图片内容与文件扩展名不符。")
    require(shutil.which("ffmpeg") and shutil.which("ffprobe"), "请先安装 ffmpeg 和 ffprobe。")
    dimensions(data, kind)
    return data, kind


def encode(data, kind):
    # Fit the complete image without cropping a logo. Composite transparency
    # and empty margins on the same matte before converting to opaque JPEG.
    graph = ("[0:v]format=rgba,scale=352:198:force_original_aspect_ratio=decrease:flags=lanczos,"
             "setsar=1[icon];color=c=0x1f3049:s=352x198,format=rgba[base];"
             "[base][icon]overlay=(W-w)/2:(H-h)/2:format=rgb:shortest=1,"
             "format=yuvj444p,sidedata=mode=delete[out]")
    for quality in (2, 5, 10):
        jpeg = media(data, "ffmpeg", "-nostdin", "-v", "error", "-xerror",
                     "-filter_complex_threads", "1", *source_args(kind),
                     "-filter_complex", graph, "-map", "[out]", "-frames:v", "1",
                     "-map_metadata", "-1", "-map_metadata:s:v", "-1", "-map_chapters", "-1",
                     "-fflags", "+bitexact", "-flags:v", "+bitexact", "-q:v", str(quality),
                     "-c:v", "mjpeg", "-f", "mjpeg", "pipe:1")
        if 0 < len(jpeg) <= MAX_OUTPUT:
            require(jpeg.startswith(b"\xff\xd8\xff") and jpeg.endswith(b"\xff\xd9")
                    and dimensions(jpeg, "jpeg") == (352, 198), "图标转换规格不符。")
            return jpeg
    raise Refused("转换后图标超过 256 KiB。")


class IconLog(Journal):
    @staticmethod
    def validate(d):
        require(type(d) is dict and set(d) == {"format", "created_utc", "device", "app", "image", "phase"}
                and d["format"] == FORMAT and type(d["created_utc"]) is str and type(d["device"]) is dict
                and type(d["image"]) is str and HEX.fullmatch(d["image"])
                and d["phase"] in ("pending", "writing", "verified", "removed"), "图标记录无效。")
        destination(d["app"])

    def begin(self, device, app, jpeg):
        self.require_new()
        created = stamp()
        self.data = {"format": FORMAT, "created_utc": created, "device": device.binding(created),
                     "app": app, "image": sha(jpeg), "phase": "pending"}
        self.save()


class Target(Adb):
    def send(self, app, jpeg):
        dest = destination(app)
        # Do not use adb push: it can replace files or create missing folders.
        cmd = f"{GUARD} && test ! -e {dest} && test ! -L {dest} && set -C && cat > {dest}"
        result = subprocess.run(self._prefix + ["shell", "-T", cmd], input=jpeg,
                                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                                timeout=60, check=False)
        require(result.returncode == 0, "传输未确认，保留记录并检查目标文件。")


def check_target(adb, device, log, app=None):
    if log.last is not None:
        log.unchanged()
        require(device.binding(log.data["created_utc"]) == log.data["device"], "记录与目标设备不符。")
    require(identify(adb) == device, "目标设备或用户发生变化。")
    inventory = packages(adb)
    require(installed(adb, HOME, manifest()[HOME], inventory), "请先安装本版社区轻桌面。")
    if app is not None:
        require(app in inventory[1], "目标应用未安装或未启用，请核对包名。")
    idle(adb)


def remote_hash(adb, app):
    dest = destination(app)
    result = adb.shell(f"{GUARD} && test ! -L {dest} && "
                       f"if test -f {dest}; then sha256sum {dest}; elif test ! -e {dest}; then echo EMPTY; "
                       "else exit 1; fi").split()
    if result == ["EMPTY"]:
        return None
    require(len(result) == 2 and HEX.fullmatch(result[0]) and result[1] == dest, "无法核验图标文件。")
    return result[0]


def install(adb, device, log, app, image, apply):
    log.require_new()
    destination(app)
    data, kind = check_image(image)
    check_target(adb, device, log, app)
    require(remote_hash(adb, app) is None, "已有自定义图标，请先使用原记录恢复。")
    if not apply:
        print("预演通过。将按比例居中转为 352×198 JPEG，尚未转码或写入。")
        return
    jpeg = encode(data, kind)
    log.begin(device, app, jpeg)
    check_target(adb, device, log, app)
    require(remote_hash(adb, app) is None, "目标不再为空。")
    log.mark(log.data, "writing")
    adb.send(app, jpeg)
    require(remote_hash(adb, app) == log.data["image"], "传输摘要不符，保留记录并停止。")
    log.mark(log.data, "verified")
    print("图标 SHA-256 已核对。在对应卡片按菜单，选择「读取自选图标」。")


def inspect_or_restore(adb, device, log, verify, apply):
    log.load()
    check_target(adb, device, log)
    app, expected = log.data["app"], log.data["image"]
    actual = remote_hash(adb, app)
    if actual is not None:
        require(log.data["phase"] in ("writing", "verified") and actual == expected,
                "目标图标未知或已改动，不会删除。")
    if verify:
        require(actual is not None, "图标文件缺失。")
        print("图标 SHA-256 与记录一致。")
        return
    if not apply:
        print("预演通过。可移除的匹配图标数为", int(actual is not None))
        return
    check_target(adb, device, log)
    if actual is not None:
        dest = destination(app)
        adb.shell(f'{GUARD} && test ! -L {dest} && test -f {dest} && '
                  f'sum=$(sha256sum {dest}) && test "${{sum%% *}}" = "{expected}" && rm {dest}')
    require(remote_hash(adb, app) is None, "移除未确认。")
    log.mark(log.data, "removed")
    print("自定义图标已移除。在对应卡片按菜单，选择「恢复应用图标」。")


class Parser(argparse.ArgumentParser):
    def error(self, message):
        # Unknown arguments can contain a private filename or a transport ID.
        super().error("请核对参数，使用 --help 查看用法。")


def main(argv=None):
    parser = Parser(description=__doc__, allow_abbrev=False)
    parser.add_argument("-s", required=True, action=Once)
    parser.add_argument("--adb", action=Once)
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("install", "verify", "restore"):
        cmd = sub.add_parser(name, allow_abbrev=False)
        cmd.add_argument("--state", type=Path, action=Once, required=True)
        if name == "install":
            cmd.add_argument("--app", action=Once, required=True)
            cmd.add_argument("--image", type=Path, action=Once, required=True)
        if name != "verify":
            cmd.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        if args.command == "install":
            destination(args.app)
        log = IconLog(private_file(args.state))
        adb = Target(args.s, args.adb or "adb")
        device = identify(adb)
        if args.command == "install":
            install(adb, device, log, args.app, args.image, args.apply)
        else:
            inspect_or_restore(adb, device, log, args.command == "verify", getattr(args, "apply", False))
        return 0
    except Refused as exc:
        print("STOP:", exc, file=sys.stderr)
    except (OSError, ValueError, TypeError, KeyError, IndexError, subprocess.SubprocessError):
        print("STOP: 请检查图片、工具版本、权限和连接，保留已有记录。", file=sys.stderr)
    except KeyboardInterrupt:
        return 130
    return 1


if __name__ == "__main__":
    sys.exit(main())
