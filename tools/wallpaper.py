#!/usr/bin/env python3
"""Convert an owned local clip and install it on a verified C3S. Preview by default."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

from deploy import HOME, HEX, idle, installed, manifest, private_file
from vidda_lite import Adb, Journal, Once, Refused, identify, require, stamp

DIR = "/sdcard/Android/data/" + HOME + "/files"
MOVIE, STILL = NAMES = ("aerial-flight.mp4", "aerial-still.jpg")
FORMAT = "vidda-guide/wallpaper/1"
# /sdcard itself is normally a link. Refuse redirected app folders below it.
GUARD = (f"test -d {DIR} && test ! -L /sdcard/Android && test ! -L /sdcard/Android/data "
         f"&& test ! -L /sdcard/Android/data/{HOME} && test ! -L {DIR}")


def run_media(*cmd):
    # Do not expose local paths, tags or contents of tool diagnostics.
    proc = subprocess.run(cmd, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL, timeout=1800, check=False)
    require(proc.returncode == 0, "无法读取或转换视频，请核对本地文件和 FFmpeg 的 libx264 支持。")
    return proc.stdout


def input_args(path):
    # No demuxer guessing, playlists, network protocols or MOV external references.
    return ["-protocol_whitelist", "file", "-f", "mov", "-enable_drefs", "0",
            "-use_absolute_path", "0", "-i", str(path)]


def streams(path, jpeg=False):
    args = ["-protocol_whitelist", "file", "-f", "mjpeg", "-i", str(path)] if jpeg else input_args(path)
    raw = run_media("ffprobe", "-v", "error", "-show_entries",
                    "stream=codec_name,codec_type,width,height,avg_frame_rate,pix_fmt:stream_disposition=attached_pic",
                    "-of", "json", *args)
    return json.loads(raw)["streams"]


def check_video(path):
    require(not re.match(r"^[a-zA-Z][a-zA-Z0-9+.-]+:", str(path))
            and not str(path).startswith(("//", "\\\\")) and path.suffix.lower() in {".mp4", ".m4v", ".mov"},
            "仅接受本地 MP4、M4V 或 MOV，不能使用链接或播放列表。")
    path = path.expanduser()
    require(not path.is_symlink() and path.is_file() and path.stat().st_size > 0, "请选择本地非空视频文件。")
    require(shutil.which("ffmpeg") and shutil.which("ffprobe"), "请先安装 ffmpeg 和 ffprobe。")
    path = path.resolve()
    require(any(s.get("codec_type") == "video" and not s.get("disposition", {}).get("attached_pic")
                and s.get("width", 0) > 0 and s.get("height", 0) > 0 for s in streams(path)),
            "没有可用的视频轨。")
    return path


def encode(src, folder):
    film, still = folder / MOVIE, folder / STILL
    def convert(source, dest, *params):
        run_media("ffmpeg", "-nostdin", "-loglevel", "error", "-n", *input_args(source),
                  "-map", "0:V:0", "-an", "-sn", "-dn", "-map_metadata", "-1",
                  "-map_metadata:s:v", "-1", "-map_chapters", "-1", "-fflags", "+bitexact",
                  "-flags:v", "+bitexact", *params, str(dest))

    convert(src, film, "-vf", "fps=24,scale=1920:1080:force_original_aspect_ratio=increase,"
            "crop=1920:1080,setsar=1", "-pix_fmt", "yuv420p", "-c:v", "libx264",
            "-preset", "veryfast", "-crf", "21", "-maxrate", "8M", "-bufsize", "16M",
            "-g", "48", "-write_tmcd", "0", "-movflags", "+faststart")
    tracks = streams(film)
    require(len(tracks) == 1 and tracks[0].get("codec_name") == "h264"
            and tracks[0].get("pix_fmt") == "yuv420p" and tracks[0].get("avg_frame_rate") == "24/1"
            and (tracks[0]["width"], tracks[0]["height"]) == (1920, 1080), "转换后的视频规格不符。")
    for quality in (2, 5, 10):
        convert(film, still, "-frames:v", "1", "-q:v", str(quality), "-pix_fmt", "yuvj420p")
        if 0 < still.stat().st_size <= 2 * 1024 * 1024:
            break
        still.unlink()
    else:
        raise Refused("无法生成大小合适的首帧。")
    image = streams(still, jpeg=True)
    require(len(image) == 1 and image[0].get("codec_name") == "mjpeg"
            and (image[0]["width"], image[0]["height"]) == (1920, 1080), "首帧规格不符。")


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as file:
        for block in iter(lambda: file.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


class WallpaperLog(Journal):
    @staticmethod
    def validate(d):
        require(type(d) is dict and set(d) == {"format", "created_utc", "device", "files", "phases"}
                and d["format"] == FORMAT and type(d["created_utc"]) is str and type(d["device"]) is dict
                and type(d["files"]) is dict and set(d["files"]) == set(NAMES)
                and all(type(h) is str and HEX.fullmatch(h) for h in d["files"].values())
                and type(d["phases"]) is dict and set(d["phases"]) == set(NAMES)
                and all(p in ("pending", "writing", "verified", "removed") for p in d["phases"].values()),
                "壁纸记录无效。")

    def begin(self, device, folder):
        self.require_new()
        created = stamp()
        self.data = {"format": FORMAT, "created_utc": created, "device": device.binding(created),
                     "files": {n: sha256(folder / n) for n in NAMES}, "phases": dict.fromkeys(NAMES, "pending")}
        self.save()

    def phase(self, name, value):
        self.data["phases"][name] = value
        self.save()


class Target(Adb):
    def send(self, local, name):
        # adb push can overwrite, or create parent directories. A non-PTY shell
        # accepts binary stdin and noclobber atomically refuses an existing file.
        require(name in NAMES, "目标文件不受支持。")
        dest = DIR + "/" + name
        cmd = f"{GUARD} && test ! -e {dest} && test ! -L {dest} && set -C && cat > {dest}"
        with local.open("rb") as src:
            result = subprocess.run(self._prefix + ["shell", "-T", cmd], stdin=src,
                                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                                    timeout=900, check=False)
        require(result.returncode == 0, "传输未确认，请保留记录并检查目标文件。")


def check_target(adb, device, log):
    if log.last is not None:
        log.unchanged()
        require(device.binding(log.data["created_utc"]) == log.data["device"], "记录与目标设备不符。")
    require(identify(adb) == device, "目标设备或用户发生变化。")
    require(installed(adb, HOME, manifest()[HOME]), "请先安装本版社区轻桌面。")
    idle(adb)


def remote_hash(adb, name):
    require(name in NAMES, "目标文件不受支持。")
    file = DIR + "/" + name
    answer = adb.shell(f"{GUARD} && test ! -L {file} && "
                       f"if test -f {file}; then sha256sum {file}; elif test ! -e {file}; then echo EMPTY; "
                       "else exit 1; fi").split()
    if answer == ["EMPTY"]:
        return None
    require(len(answer) == 2 and HEX.fullmatch(answer[0]) and answer[1] == file, "无法核验目标文件。")
    return answer[0]


def install(adb, device, log, video, apply):
    log.require_new()
    video = check_video(video)
    check_target(adb, device, log)
    require(all(remote_hash(adb, name) is None for name in NAMES), "已有自定义文件，请先用原记录恢复。")
    if not apply:
        print("预演通过。将转为 1080p24 静音视频和首帧，尚未转码或写入。")
        return
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        encode(video, folder)
        check_target(adb, device, log)
        require(all(remote_hash(adb, name) is None for name in NAMES), "目标不再为空。")
        log.begin(device, folder)
        # Write the poster last. Without it the launcher keeps using its built-in pair.
        for name in NAMES:
            check_target(adb, device, log)
            require(remote_hash(adb, name) is None, "目标不再为空。")
            log.phase(name, "writing")
            adb.send(folder / name, name)
            require(remote_hash(adb, name) == log.data["files"][name], "传输摘要不符，保留记录并停止。")
            log.phase(name, "verified")
    print("两份文件的 SHA-256 均已核对。轻桌面下次重新加载时生效。")


def inspect_or_restore(adb, device, log, verify, apply):
    log.load()
    check_target(adb, device, log)
    present = []
    # Check the whole pair before removing either member, including interrupted installs.
    for name in reversed(NAMES):
        actual = remote_hash(adb, name)
        if actual is None:
            require(not verify, "目标文件不完整。")
            continue
        require(log.data["phases"][name] in ("writing", "verified") and actual == log.data["files"][name],
                "目标已有未知或改动的文件，不会删除。")
        present.append(name)
    if verify:
        print("两份文件的 SHA-256 均与记录相符。")
        return
    if not apply:
        print("预演通过。可移除的匹配文件数为", len(present))
        return
    for name in reversed(NAMES):
        check_target(adb, device, log)
        if name in present:
            file = DIR + "/" + name
            expected = log.data["files"][name]
            adb.shell(f'{GUARD} && test ! -L {file} && test -f {file} && '
                      f'sum=$(sha256sum {file}) && test "${{sum%% *}}" = "{expected}" && rm {file}')
        require(remote_hash(adb, name) is None, "移除未确认。")
        log.phase(name, "removed")
    print("自定义文件已移除，轻桌面下次重新加载时使用内置场景。")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("-s", required=True, action=Once)
    parser.add_argument("--adb", action=Once)
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("install", "verify", "restore"):
        cmd = sub.add_parser(name, allow_abbrev=False)
        cmd.add_argument("--state", type=Path, action=Once, required=True)
        if name == "install":
            cmd.add_argument("--video", type=Path, action=Once, required=True)
        if name != "verify":
            cmd.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        log = WallpaperLog(private_file(args.state))
        adb = Target(args.s, args.adb or "adb")
        device = identify(adb)
        if args.command == "install":
            install(adb, device, log, args.video, args.apply)
        else:
            inspect_or_restore(adb, device, log, args.command == "verify", getattr(args, "apply", False))
        return 0
    except Refused as exc:
        print("STOP:", exc, file=sys.stderr)
    except (OSError, ValueError, TypeError, KeyError, IndexError, subprocess.SubprocessError):
        print("STOP: 请检查本地文件、工具版本、权限和连接，保留已有记录。", file=sys.stderr)
    except KeyboardInterrupt:
        return 130
    return 1


if __name__ == "__main__":
    sys.exit(main())
