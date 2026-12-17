"""Local-only CLI checks. No ADB process or network connection is started."""
from contextlib import redirect_stdout, redirect_stderr
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import deploy
import vidda_lite as base
import wallpaper as w
import mac_aerial as mac


class Device(w.Target):
    """Only fixed shell commands are evaluated, under a private temp directory."""

    def __init__(self, directory):
        self.props = {k: {**base.MODEL, **base.BUILD}[i] for i, k in base.PROPS.items()}
        self.props["ro.serialno"] = "synthetic-only"
        self.user, self.media = "0", "MediaSessionService"
        self.apk = deploy.sha(b"release")
        self.folder = directory / w.DIR.lstrip("/")
        self.folder.mkdir(parents=True)
        self.root = directory
        self.interrupt = None
        self.available = 1024 * 1024
        self.metrics = "C3S-AERIAL source=1 state=saver video=3840x2160 buffer=3840x2160 scene=custom"
        self.sent = []
        self._prefix = [sys.executable, "-c",
                        "import os, sys; os.chdir(sys.argv[1]); "
                        "os.execl('/bin/sh','sh','-c',sys.argv[-1].replace('/sdcard/', './sdcard/'))",
                        str(self.root)]

    def run(self, *cmd):
        assert cmd == ("get-state",)
        return "device"

    def shell(self, *cmd):
        if cmd[0] == "getprop":
            return self.props[cmd[1]]
        if cmd == ("am", "get-current-user"):
            return self.user
        if cmd == ("dumpsys", "media_session"):
            return self.media
        if cmd[:3] == ("pm", "list", "packages"):
            return "package:android\npackage:" + w.HOME
        if cmd == ("pm", "path", "--user", "0", w.HOME):
            return "package:/data/app/~~ABC=/test/base.apk"
        if cmd == ("sha256sum", "/data/app/~~ABC=/test/base.apk"):
            return self.apk + "  base.apk"
        if cmd == (f"{w.GUARD} && df -k {w.DIR}",):
            return "Filesystem 1K-blocks Used Available Use% Mounted on\n" + \
                   f"/synthetic 2000000 500000 {self.available} 25% /storage"
        if cmd == (f"dumpsys activity {w.HOME}/.Home | grep '^C3S-AERIAL '",):
            return self.metrics
        assert len(cmd) == 1 and cmd[0].startswith(w.GUARD)
        assert not any(s in cmd[0] for s in ("mkdir", "force-stop", "am start", "reboot"))
        line = cmd[0].replace("/sdcard/", "./sdcard/")
        if not shutil.which("sha256sum"):
            line = line.replace("sha256sum ", "shasum -a 256 ")
        p = subprocess.run(["/bin/sh", "-c", line], cwd=self.root, stdout=subprocess.PIPE,
                           stderr=subprocess.DEVNULL, text=True)
        w.require(p.returncode == 0, "Synthetic shell failure.")
        return p.stdout.replace("./sdcard/", "/sdcard/")

    def send(self, local, name):
        self.sent.append(name)
        super().send(local, name)
        if self.interrupt == name:
            raise w.Refused("Interrupted.")


@unittest.skipUnless(os.name == "posix", "POSIX synthetic Android shell")
class WallpaperTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.state = self.root / "state.json"
        self.device = Device(self.root)
        self.folder = self.device.folder

        def encode(source, folder):
            for name in w.NAMES:
                (folder / name).write_bytes(b"binary\x00\n\r\xff" + name.encode())
        for name, opts in (("Target", {"return_value": self.device}),
                           ("manifest", {"return_value": {w.HOME: {"sha256": self.device.apk}}}),
                           ("check_video", {"return_value": None}),
                           ("encode", {"side_effect": encode})):
            hook = patch.object(w, name, **opts)
            hook.start()
            self.addCleanup(hook.stop)

    def run_cli(self, cmd, apply=False, fail=False, extra=None):
        args = ["-s", "synthetic-transport", cmd, "--state", str(self.state)]
        if cmd == "install":
            args += extra if extra is not None else ["--video", str(self.root / "private.mov")]
        if apply:
            args.append("--apply")
        with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
            status = w.main(args)
        text = out.getvalue() + err.getvalue()
        self.assertEqual(int(fail), status, text)
        for hidden in (str(self.root), "synthetic-only", "synthetic-transport", "private.mov"):
            self.assertNotIn(hidden, text)

    def test_default_readonly_install_verify_restore(self):
        self.run_cli("install")
        self.assertFalse(self.state.exists())
        self.assertFalse(list(self.folder.iterdir()))
        self.run_cli("install", apply=True)
        self.assertEqual(self.device.sent, list(w.NAMES))
        self.assertEqual(set(p.name for p in self.folder.iterdir()), set(w.NAMES))
        self.assertEqual(self.state.stat().st_mode & 0o077, 0)
        data = self.state.read_text()
        for hidden in ("private.mov", str(self.root), "synthetic-only", "synthetic-transport"):
            self.assertNotIn(hidden, data)
        self.run_cli("verify")
        self.run_cli("restore")
        self.run_cli("verify")
        self.run_cli("restore", apply=True)
        self.assertFalse(list(self.folder.iterdir()))
        self.run_cli("verify", fail=True)
        self.run_cli("install", apply=True, fail=True)
        # An old completed record cannot remove a later import of the same bytes.
        (self.folder / w.MOVIE).write_bytes(b"binary\x00\n\r\xff" + w.MOVIE.encode())
        self.run_cli("restore", apply=True, fail=True)

    def test_mac_previews_never_download_even_with_permission(self):
        with patch.object(mac, "candidates", return_value=()), patch.object(mac.shutil, "which", return_value=True), \
                patch.object(mac, "fetch") as fetch, patch.object(w, "encode_mac") as encode:
            self.run_cli("install", extra=["--mac-la"], fail=True)
            self.run_cli("install", extra=["--mac-la", "--allow-download"])
            self.run_cli("install", extra=["--mac-la"], apply=True, fail=True)
            self.run_cli("install", extra=["--allow-download"], apply=True, fail=True)
            self.run_cli("install", extra=[], apply=True, fail=True)
            self.run_cli("install", extra=["--video", "bad.mov", "--mac-la", "--allow-download"], fail=True)
            fetch.assert_not_called()
            encode.assert_not_called()
        self.assertFalse(self.state.exists())
        self.assertFalse(self.device.sent)

    def test_mac_no_download_when_occupied_active_or_low_disk(self):
        with patch.object(mac, "fetch") as fetch, patch.object(mac, "locate", return_value=None):
            flags = ["--mac-la", "--allow-download"]
            self.device.available = 8
            self.run_cli("install", extra=flags, apply=True, fail=True)
            self.device.available = 1024 * 1024
            self.device.media += "\nPlaybackState {state=3}"
            self.run_cli("install", extra=flags, apply=True, fail=True)
            self.device.media = "MediaSessionService"
            (self.folder / w.STILL).write_bytes(b"owned")
            self.run_cli("install", extra=flags, apply=True, fail=True)
            self.assertEqual((self.folder / w.STILL).read_bytes(), b"owned")
            fetch.assert_not_called()
        self.assertFalse(self.state.exists())
        self.assertFalse(self.device.sent)

    def test_mac_local_verify_status_and_restore(self):
        def remux(src, file, *args):
            self.assertEqual(src, self.root / "native.mov")
            file.write_bytes(b"test-movie")

        with patch.object(mac, "preflight", return_value=self.root / "native.mov"), \
                patch.object(mac, "fetch") as fetch, patch.object(mac, "remux", side_effect=remux), \
                patch.object(w, "poster", side_effect=lambda _, f:f.write_bytes(b"test-image")):
            self.run_cli("install", extra=["--mac-la", "--allow-download"], apply=True)
            fetch.assert_not_called()
        self.assertEqual(self.device.sent, list(w.NAMES))
        self.run_cli("verify")
        self.run_cli("check-4k")
        good = self.device.metrics
        for bad in ["", good.replace("saver", "still"), good.replace("custom", "bundled"),
                    good.replace("buffer=3840x2160", "buffer=1920x1080"),
                    good.replace("video=3840x2160", "video=1920x1080"), good+"\n"+good]:
            self.device.metrics = bad
            self.run_cli("check-4k", fail=True)
        self.run_cli("restore", apply=True)
        self.assertFalse(list(self.folder.iterdir()))
        self.device.metrics = good
        self.run_cli("check-4k", fail=True)

    def test_mac_conversion_error_before_record_or_send(self):
        with patch.object(mac, "preflight", return_value=None), \
                patch.object(mac, "fetch", side_effect=w.Refused("Synthetic download failure.")) as request:
            self.run_cli("install", apply=True, fail=True, extra=["--mac-la", "--allow-download"])
            request.assert_called_once()
        self.assertFalse(self.state.exists())
        self.assertFalse(self.device.sent)

    def test_changed_video_blocks_removal_of_both_files(self):
        self.run_cli("install", apply=True)
        (self.folder / w.MOVIE).write_bytes(b"other")
        self.run_cli("verify", fail=True)
        self.run_cli("restore", apply=True, fail=True)
        self.assertTrue((self.folder / w.STILL).is_file())

    def test_unowned_preexisting_files_links_and_missing_directory(self):
        file = self.folder / w.STILL
        file.write_bytes(b"existing")
        self.run_cli("install", apply=True, fail=True)
        self.assertEqual(file.read_bytes(), b"existing")
        file.unlink()
        file.symlink_to("missing")
        self.run_cli("install", apply=True, fail=True)
        file.unlink()
        self.folder.rmdir()
        self.run_cli("install", apply=True, fail=True)
        self.assertFalse(self.folder.exists())
        self.assertFalse(self.state.exists())
        self.assertFalse(self.device.sent)

    def test_interrupted_install_and_tampered_state(self):
        self.device.interrupt = w.MOVIE
        self.run_cli("install", apply=True, fail=True)
        self.assertEqual([w.MOVIE], self.device.sent)
        self.run_cli("verify", fail=True)
        original = self.state.read_bytes()
        modified = json.loads(original)
        modified["files"][w.STILL] = "0" * 64
        self.state.write_text(json.dumps(modified))
        self.run_cli("restore", apply=True, fail=True)
        self.state.write_bytes(original)
        self.device.props["ro.serialno"] = "different-target"
        self.run_cli("restore", apply=True, fail=True)
        self.device.props["ro.serialno"] = "synthetic-only"
        self.run_cli("restore", apply=True)
        self.assertFalse(list(self.folder.iterdir()))

    def test_wrong_user_unknown_apk_and_active_playback(self):
        self.device.user = "1"
        self.run_cli("install", apply=True, fail=True)
        self.device.user = "0"
        self.device.media += "\nPlaybackState {state=3}"
        self.run_cli("install", apply=True, fail=True)
        self.device.media = "MediaSessionService"
        self.device.apk = deploy.sha(b"wrong")
        self.run_cli("install", apply=True, fail=True)
        self.assertFalse(self.device.sent)

    def test_no_overwrite_even_if_file_appears_at_send(self):
        file = self.folder / w.MOVIE
        file.write_bytes(b"original")
        with self.assertRaises(w.Refused):
            self.device.send(Path(__file__), w.MOVIE)
        self.assertEqual(file.read_bytes(), b"original")


class ConversionTests(unittest.TestCase):
    def test_no_remote_or_playlist_inputs(self):
        with patch.object(w, "run_media") as call:
            for name in ("https://example.invalid/test.mp4", "file:clip.mov", "local.m3u8", "//server/video.mov"):
                with self.assertRaises(w.Refused):
                    w.check_video(Path(name))
            call.assert_not_called()

    @unittest.skipUnless(shutil.which("ffmpeg") and shutil.which("ffprobe"), "FFmpeg required")
    def test_real_conversion_and_metadata_removal(self):
        if b"libx264" not in w.run_media("ffmpeg", "-hide_banner", "-encoders"):
            self.skipTest("libx264 unavailable")
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            clip = folder / "user clip.mov"
            clip.write_bytes(b"#EXTM3U\n#EXTINF:5,playlist\nmissing.ts\n")
            with self.assertRaises(w.Refused):
                w.check_video(clip)
            clip.unlink()
            w.run_media("ffmpeg", "-nostdin", "-loglevel", "error", "-f", "lavfi", "-i",
                        "color=c=blue:s=120x80:r=30", "-f", "lavfi", "-i", "anullsrc",
                        "-t", "0.5", "-metadata", "title=private-sentinel", "-metadata:s:v",
                        "handler_name=private-sentinel", "-c:v", "libx264", "-c:a", "aac", str(clip))
            self.assertIn(b"private-sentinel", clip.read_bytes())
            w.encode(w.check_video(clip), folder)
            for name in w.NAMES:
                self.assertNotIn(b"private-sentinel", (folder / name).read_bytes())
            video = (folder / w.MOVIE).read_bytes()
            self.assertLess(video.index(b"moov"), video.index(b"mdat"))
            self.assertLessEqual((folder / w.STILL).stat().st_size, 2 * 1024 * 1024)
            stream, = w.streams(folder / w.MOVIE)
            self.assertEqual((stream["codec_name"], stream["pix_fmt"], stream["avg_frame_rate"],
                              stream["width"], stream["height"]), ("h264", "yuv420p", "24/1", 1920, 1080))


if __name__ == "__main__":
    unittest.main()
