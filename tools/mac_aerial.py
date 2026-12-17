"""Optional Los Angeles shot for wallpaper.py. No device access and no automatic downloads."""
from __future__ import annotations

from contextlib import contextmanager
import hashlib
import http.client
import json
from pathlib import Path
import shutil
import sys
import tempfile
import time
import urllib.request

from vidda_lite import Refused, require

# Public metadata for one exact Apple catalog entry. No movie, preview or Apple
# client software is part of this package. A URL is not a grant of media rights.
SHOT = "LA_A011_C003"
ASSET = "F5804DD6-5963-40DA-9FA0-39C0C6E6DEF9.mov"
URL = ("https://sylvan.apple.com/itunes-assets/Aerials116/v4/cb/5b/50/"
       "cb5b5035-6701-619f-9065-3d7d0e5fbef4/"
       "comp_LA_A011_C003_DGRN_LNFIX_STAB_v57_SDR_PS_20181002_FRC_sdr_4k_qp24_240p_t2160_tsa.mov")
BYTES = 560170809
SHA256 = "a68a54d876ee2facd49cee540bbeff557cbaef6636951ad7fb0927e51fa24ba3"
FRAMES = 15499
MIB = 1024 * 1024


def candidates():
    """Two fixed locations only. Do not inventory the user's other wallpapers."""
    if sys.platform != "darwin":
        return ()
    return (Path.home() / "Library/Application Support/com.apple.wallpaper/aerials/videos" / ASSET,
            Path("/Library/Application Support/com.apple.idleassetsd/Customer/4KSDR240FPS") / ASSET)


def verify_source(path):
    require(not path.is_symlink() and path.is_file() and path.stat().st_size == BYTES,
            "原片大小不符或文件未就绪。请核对洛杉矶夜景的 4K 原版。")
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(MIB), b""):
            digest.update(block)
    require(digest.hexdigest() == SHA256, "与已核验的 Apple 原片不同，已停止。请勿跳过核验。")


def locate(selected=None):
    # An explicit file takes precedence. A damaged local copy must not trigger
    # a network request or get overwritten.
    if selected is not None:
        require(":" not in str(selected).replace(selected.drive, "", 1)
                and not str(selected).startswith(("//", "\\\\")), "请指定本地原片文件。")
        path = selected.expanduser()
        verify_source(path)
        return path.resolve()
    for path in candidates():
        if path.is_symlink() or path.exists():
            verify_source(path)
            return path.resolve()
    return None


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise Refused("Apple 下载地址发生重定向，已停止。")


def fetch(dest):
    """Only called after install --mac-la --allow-download --apply."""
    client = urllib.request.build_opener(NoRedirect())
    try:
        with client.open(URL, timeout=45) as reply:
            require(reply.status == 200 and reply.geturl() == URL, "Apple 未返回指定原片。")
            size = reply.headers.get("Content-Length")
            require(size is None or size == str(BYTES), "Apple 资源长度已变化。")
            deadline = time.monotonic() + 1200
            left = BYTES
            with dest.open("xb") as out:
                while left:
                    require(time.monotonic() <= deadline, "下载超时。")
                    block = reply.read(min(MIB, left))
                    require(0 < len(block) <= left, "下载中断或长度异常。")
                    out.write(block)
                    left -= len(block)
                require(not reply.read(1), "原片超出核验长度。")
        verify_source(dest)
    except (OSError, http.client.HTTPException):
        raise Refused("无法从 Apple 取得原片。保留原场景，检查网络或改用有权使用的本地原片。") from None


def preflight(selected, allow_download, directory):
    require(shutil.which("ffmpeg") and shutil.which("ffprobe"), "请先安装 ffmpeg 和 ffprobe。")
    require(not (selected and allow_download), "已指定原片时不需要联网选项。")
    src = locate(selected)
    require(src is not None or allow_download,
            "未找到本地同款。请先询问机主是否允许从 Apple 下载约 560 MB，未同意则保留原场景。")
    needed = 620 * MIB + (0 if src else BYTES)
    require(shutil.disk_usage(directory).free >= needed, "电脑临时磁盘空间不足。")
    return src


@contextmanager
def original(local, allow_download, folder):
    if local is not None:
        yield local
        return
    require(allow_download, "未允许联网。")
    with tempfile.TemporaryDirectory(dir=str(folder)) as tmp:
        source = Path(tmp) / ASSET
        fetch(source)
        yield source


def remux(src, film, run_media, input_args):
    """Preserve the 4K Main 10 base motion of this one 239.76 fps temporal-layer asset."""
    verify_source(src)
    # This exact master has 239760 ticks/s, 1000 ticks per source picture
    # and a complete decodable layer every 8000 ticks. Do not apply to other files.
    bsf = (r"noise=drop=mod(pts\,8000),setts=pts=PTS:dts=(N-1)*8000:duration=8000,"
           "hevc_metadata=level=5.1")
    run_media("ffmpeg", "-nostdin", "-v", "error", "-xerror", "-n", *input_args(src),
              "-map", "0:V:0", "-an", "-sn", "-dn", "-map_metadata", "-1",
              "-map_metadata:s:v", "-1", "-map_chapters", "-1", "-c:v", "copy",
              "-tag:v", "hvc1", "-bsf:v", bsf, "-video_track_timescale", "239760",
              "-write_tmcd", "0", "-movflags", "+faststart", str(film))
    info = json.loads(run_media("ffprobe", "-v", "error", "-show_entries",
                               "stream=codec_name,codec_type,width,height,profile,level,pix_fmt,"
                               "avg_frame_rate,nb_frames,codec_tag_string,duration",
                               "-of", "json", *input_args(film)))["streams"]
    require(len(info) == 1, "导出文件含额外轨道。")
    track = info[0]
    require(track["codec_type"] == "video" and track["codec_name"] == "hevc"
            and track["codec_tag_string"] == "hvc1" and track["profile"] == "Main 10"
            and track["pix_fmt"] == "yuv420p10le" and track["level"] == 153
            and (track["width"], track["height"]) == (3840, 2160)
            and int(track["nb_frames"]) == FRAMES and 517 < float(track["duration"]) < 518
            and track["avg_frame_rate"] == "2997/100" and film.stat().st_size < 520 * MIB,
            "4K 视频规格不符，保留现状。")
    # Decode the whole output, catching broken references before writing to the TV.
    run_media("ffmpeg", "-nostdin", "-v", "error", "-xerror", "-threads", "4",
              *input_args(film), "-map", "0:V:0", "-f", "null", "-")
    print("洛杉矶夜景已核验，3840×2160 HEVC Main 10，29.97 fps，15,499 帧，静音。")
