"""Local conversion and a simulated Android shell. No ADB or network access."""
import base64
from contextlib import redirect_stderr, redirect_stdout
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
sys.path.insert(0, str(ROOT / "tests"))
import icons as i
from icons import Target
import vidda_lite as base
from test_wallpaper import Device as Shell

APP = "demo.sample.Player_2"
JPEG = b"synthetic\x00\n\r\xff"


class Device(Shell):
    enabled = True

    def shell(self, *cmd):
        text = super().shell(*cmd)
        if cmd[:3] == ("pm", "list", "packages") and (self.enabled or cmd[3] == "-u"):
            return text + "\npackage:" + APP
        return text

    def send(self, app, jpeg):
        self.sent.append(app)
        Target.send(self, app, jpeg)
        if self.interrupt:
            raise i.Refused("Interrupted.")


@unittest.skipUnless(os.name == "posix", "POSIX synthetic Android shell")
class IconTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.state = self.root / "record.json"
        self.device = Device(self.root)
        self.icon = self.device.folder / ("tile-" + APP + ".jpg")
        for name, value in (("Target", self.device), ("manifest", {i.HOME: {"sha256": self.device.apk}}),
                            ("check_image", (b"input", "png")), ("encode", JPEG)):
            hook = patch.object(i, name, return_value=value)
            hook.start()
            self.addCleanup(hook.stop)

    def cli(self, command, apply=False, fail=False, app=APP):
        args = ["-s", "synthetic-transport", command, "--state", str(self.state)]
        if command == "install":
            args += ["--app", app, "--image", str(self.root / "owner.png")]
        if apply:
            args.append("--apply")
        with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
            result = i.main(args)
        text = out.getvalue() + err.getvalue()
        self.assertEqual(int(fail), result, text)
        for value in (APP, "owner.png", "synthetic-transport", "synthetic-only", str(self.root)):
            self.assertNotIn(value, text)

    def test_preview_verify_restore_one_app_only(self):
        other = self.icon.with_name("tile-demo.other.jpg")
        other.write_bytes(b"existing")
        self.cli("install")
        i.encode.assert_not_called()
        self.assertFalse(self.state.exists())
        self.assertFalse(self.icon.exists())
        self.cli("install", apply=True)
        self.assertEqual([APP], self.device.sent)
        self.assertEqual(JPEG, self.icon.read_bytes())
        self.assertEqual(0, self.state.stat().st_mode & 0o077)
        record = self.state.read_text()
        for value in (str(self.root), "owner.png", "synthetic-transport", "synthetic-only"):
            self.assertNotIn(value, record)
        self.cli("verify")
        self.cli("restore")
        self.assertEqual(JPEG, self.icon.read_bytes())
        self.device.enabled = False
        self.cli("restore", apply=True)
        self.assertFalse(self.icon.exists())
        self.assertEqual(b"existing", other.read_bytes())
        self.cli("verify", fail=True)
        self.cli("install", apply=True, fail=True)
        self.icon.write_bytes(JPEG)
        self.cli("restore", apply=True, fail=True)
        self.assertEqual(JPEG, self.icon.read_bytes())

    def test_bad_package_cannot_select_a_path(self):
        for app in ("a", "x..y", ".x.y", "x.y.", "x.0", "_x.y", "x.中文", "x.y/../z", "x.y ",
                    "x.y;echo", "x.y\n", "x.y$(id)", "a." + "b"*149):
            self.cli("install", apply=True, fail=True, app=app)
        self.assertTrue(i.destination("a." + "b"*148).endswith(".jpg"))
        i.check_image.assert_not_called()
        self.assertFalse(self.device.sent)
        self.assertFalse(self.state.exists())

    def test_ambiguous_target_apply_on_verify_and_unrecognized_values_refused(self):
        args = ["-s", "synthetic-transport", "verify", "--state", str(self.state)]
        for invalid in (["-s", "other-device"] + args, args + ["--apply"], args + ["owner.png"]):
            with redirect_stderr(io.StringIO()) as err, self.assertRaises(SystemExit) as exc:
                i.main(invalid)
            self.assertNotEqual(0, exc.exception.code)
            for hidden in ("synthetic-transport", "other-device", "owner.png", str(self.root)):
                self.assertNotIn(hidden, err.getvalue())
        i.Target.assert_not_called()

    def test_recheck_after_conversion_stops_if_playback_started(self):
        def start_playback(*args):
            self.device.media += "\nPlaybackState {state=3}"
            return JPEG

        i.encode.side_effect = start_playback
        self.cli("install", apply=True, fail=True)
        self.assertEqual("pending", json.loads(self.state.read_bytes())["phase"])
        self.assertFalse(self.device.sent)
        self.assertFalse(self.icon.exists())
        # A pending journal does not own a later file, even with equal bytes.
        self.device.media = "MediaSessionService"
        self.icon.write_bytes(JPEG)
        self.cli("restore", apply=True, fail=True)
        self.assertTrue(self.icon.exists())

    def test_existing_missing_folder_and_symlink_refused_even_at_send(self):
        self.icon.write_bytes(b"original")
        self.cli("install", apply=True, fail=True)
        with self.assertRaises(i.Refused):
            self.device.send(APP, JPEG)
        self.assertEqual(b"original", self.icon.read_bytes())
        self.icon.unlink()
        self.icon.symlink_to("missing")
        self.cli("install", apply=True, fail=True)
        self.icon.unlink()
        self.icon.parent.rmdir()
        self.cli("install", apply=True, fail=True)
        self.assertFalse(self.icon.parent.exists())
        self.assertFalse(self.state.exists())

    def test_wrong_user_playback_disabled_app_or_wrong_apk(self):
        self.device.user = "1"
        self.cli("install", apply=True, fail=True)
        self.device.user = "0"
        self.device.media += "\nPlaybackState {state=3}"
        self.cli("install", apply=True, fail=True)
        self.device.media = "MediaSessionService"
        self.device.enabled = False
        self.cli("install", apply=True, fail=True)
        self.device.enabled = True
        self.device.apk = i.sha(b"wrong")
        self.cli("install", apply=True, fail=True)
        self.assertFalse(self.device.sent)
        self.assertFalse(self.state.exists())

    def test_interruption_wrong_target_invalid_journal_and_recovery(self):
        self.device.interrupt = True
        self.cli("install", apply=True, fail=True)
        self.assertEqual("writing", json.loads(self.state.read_bytes())["phase"])
        original = self.state.read_bytes()
        changed = json.loads(original)
        changed["image"] = "0"*64
        self.state.write_text(json.dumps(changed))
        self.cli("restore", apply=True, fail=True)
        invalid = json.loads(original)
        del invalid["sha256"]
        invalid["app"] = "../other"
        invalid["sha256"] = base.digest(invalid)
        self.state.write_text(json.dumps(invalid))
        self.cli("restore", apply=True, fail=True)
        self.state.write_bytes(original)
        self.device.props["ro.serialno"] = "other-device"
        self.cli("restore", apply=True, fail=True)
        self.device.props["ro.serialno"] = "synthetic-only"
        self.assertEqual(JPEG, self.icon.read_bytes())
        self.cli("restore", apply=True)
        self.assertFalse(self.icon.exists())

    def test_changed_image_and_symlink_block_removal(self):
        self.cli("install", apply=True)
        self.icon.write_bytes(b"edited")
        self.cli("verify", fail=True)
        self.cli("restore", apply=True, fail=True)
        self.assertEqual(b"edited", self.icon.read_bytes())
        self.icon.unlink()
        other = self.root / "other.jpg"
        other.write_bytes(JPEG)
        self.icon.symlink_to(other)
        self.cli("restore", apply=True, fail=True)
        self.assertTrue(self.icon.is_symlink())
        self.assertEqual(JPEG, other.read_bytes())


class ConversionTests(unittest.TestCase):
    def test_remote_disguised_or_oversize_images_never_reach_ffmpeg(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(i, "media") as media:
            path = Path(tmp) / "misleading.jpg"
            path.write_bytes(b"#EXTM3U\n#EXTINF:5,playlist\nmissing.ts")
            for name in ("https://example.invalid/test.png", "file:owner.jpg", "//server/app.webp",
                         "concat:local.png", "sample.mp4", str(path)):
                with self.assertRaises(i.Refused):
                    i.check_image(Path(name))
            with path.open("wb") as f:
                f.write(b"\xff\xd8\xff")
                f.truncate(i.MAX_INPUT + 1)
            with self.assertRaises(i.Refused):
                i.check_image(path)
            media.assert_not_called()

    @unittest.skipUnless(shutil.which("ffmpeg") and shutil.which("ffprobe"), "FFmpeg required")
    def test_png_jpeg_webp_real_conversion_and_metadata_removal(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "owner image.PNG"
            src.write_bytes(subprocess.check_output([
                "ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i",
                "color=red:s=120x120,format=rgba,drawbox=x=0:y=0:w=120:h=16:color=blue:t=fill",
                "-frames:v", "1", "-c:v", "png", "-f", "image2pipe", "pipe:1"]))
            jpeg = i.encode(*i.check_image(src))
            self.assertEqual((352, 198), i.dimensions(jpeg, "jpeg"))
            self.assertLessEqual(len(jpeg), i.MAX_OUTPUT)
            rgb = i.media(jpeg, "ffmpeg", "-v", "error", *i.source_args("jpeg"), "-frames:v", "1",
                          "-pix_fmt", "rgb24", "-f", "rawvideo", "pipe:1")

            def pixel(x, y):
                offset = (352*y + x)*3
                return rgb[offset:offset+3]

            # Square is centered, both side margins remain, top stripe is not cropped.
            self.assertGreater(pixel(176, 8)[2], 200)
            self.assertGreater(pixel(176, 99)[0], 200)
            self.assertLess(pixel(64, 99)[0], 80)
            self.assertLess(pixel(288, 99)[0], 80)
            self.assertGreater(pixel(86, 99)[0], 200)
            self.assertGreater(pixel(265, 99)[0], 200)
            tagged = Path(tmp) / "comment.jpeg"
            note = b"private-sentinel"
            tagged.write_bytes(jpeg[:2] + b"\xff\xfe" + (len(note)+2).to_bytes(2, "big") + note + jpeg[2:])
            self.assertNotIn(note, i.encode(*i.check_image(tagged)))
            # One transparent VP8L pixel. This fixture needs no WebP encoder.
            webp = Path(tmp) / "empty.webp"
            webp.write_bytes(base64.b64decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA=="))
            matte = i.encode(*i.check_image(webp))
            self.assertEqual((352, 198), i.dimensions(matte, "jpeg"))
            raw = i.media(matte, "ffmpeg", "-v", "error", *i.source_args("jpeg"), "-frames:v", "1",
                          "-pix_fmt", "rgb24", "-f", "rawvideo", "pipe:1")
            self.assertTrue(all(abs(got-want) < 5 for got, want in zip(raw[len(raw)//2:][:3], (31, 48, 73))))


if __name__ == "__main__":
    unittest.main()
