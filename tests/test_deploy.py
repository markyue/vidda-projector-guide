"""End-to-end CLI with a synthetic, local ADB target. Never opens a socket."""
from contextlib import redirect_stderr, redirect_stdout
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import deploy as d
import vidda_lite as base


class Device:
    def __init__(self):
        self.props = {k: {**base.MODEL, **base.BUILD}[i] for i, k in base.PROPS.items()}
        self.props["ro.serialno"] = "synthetic-only"
        self.props[d.BOOT_PROP] = "org.example.stock"
        self.deny_prop = False
        self.old = self.home = "org.example.stock/.Start"
        self.media = "MediaSessionService\nstate=PlaybackState {state=2, position=5}"
        self.apps = {}
        self.inbox = {}
        self.writes = []
        self.focus = False
        self.interrupt = None
        self.deny_home = False

    def run(self, *cmd):
        if cmd == ("get-state",):
            return "device"
        if cmd[0] == "install":
            assert cmd[1:3] == ("--user", "0")
            file = Path(cmd[3])
            pkg = "tv.c3s.guide." + file.name.split("-")[1].lower()
            assert pkg not in self.apps
            self.apps[pkg] = d.sha(file.read_bytes())
            self.writes.append(("install", pkg))
            if self.interrupt == pkg:
                raise base.Refused("Simulated interruption.")
            return "Performing Streamed Install\nSuccess"
        if cmd[0] == "push":
            self.inbox[cmd[2]] = Path(cmd[1]).read_bytes()
            return ""
        raise AssertionError(cmd)

    def shell(self, *cmd):
        if cmd[0] == "getprop":
            return self.props[cmd[1]]
        if cmd[0] == "setprop":
            assert cmd[1] == d.BOOT_PROP and len(cmd) == 3
            if self.deny_prop:
                raise base.Refused("Simulated denial.")
            value = "" if cmd[2] == '""' else cmd[2]
            self.writes.append(("prop", value))
            self.props[d.BOOT_PROP] = value
            return ""
        if cmd == ("am", "get-current-user"):
            return "0"
        if cmd[:3] == ("pm", "list", "packages"):
            return "\n".join("package:" + n for n in ["android", self.old.split("/")[0], *self.apps])
        if cmd[:2] == ("pm", "path"):
            assert cmd[2:4] == ("--user", "0")
            return "package:/data/app/~~ABC=/"+cmd[4]+"-xy==/base.apk"
        if cmd[0] == "sha256sum":
            f = cmd[1]
            h = d.sha(self.inbox[f]) if f in self.inbox else self.apps[f.split("/")[-2].split("-")[0]]
            return h + "  " + f
        if cmd[:3] == ("cmd", "package", "resolve-activity"):
            return "priority=0\n" + self.home
        if cmd == ("dumpsys", "media_session"):
            return self.media
        if cmd == ("dumpsys", "activity", "activities"):
            return ("topResumedActivity=ActivityRecord{abc u0 " + d.LAUNCHER + " t3}") if self.focus else ""
        if cmd[:2] == ("am", "start"):
            assert cmd[-1] == d.LAUNCHER
            self.writes.append(("start", d.HOME))
            self.focus = True
            return "Status: ok"
        if cmd[:3] == ("cmd", "package", "set-home-activity"):
            if self.deny_home:
                return "Failed"
            self.writes.append(("home", cmd[-1]))
            self.home = cmd[-1]
            return "Success"
        if cmd[:2] == ("pm", "uninstall"):
            assert cmd[2:4] == ("--user", "0")
            assert self.home == self.old
            del self.apps[cmd[-1]]
            self.writes.append(("remove", cmd[-1]))
            return "Success"
        if cmd[0] == "ls":
            return "\n".join(Path(k).name for k in self.inbox)
        if cmd[0] == "mkdir":
            return ""
        if cmd[:2] == ("mv", "-n"):
            self.inbox[cmd[-1]] = self.inbox.pop(cmd[-2])
            return ""
        if cmd[:2] == ("rm", "-f"):
            assert cmd[-1] == d.INBOX + "/incoming.part"
            self.inbox.pop(cmd[-1], None)
            return ""
        raise AssertionError(cmd)


class InstallTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.dir = Path(tmp.name)
        self.log = self.dir / "state.json"
        self.dev = Device()
        self.files = d.manifest()
        for pkg, item in self.files.items():
            data = (pkg + "\n").encode()*90
            item.update(sha256=d.sha(data), bytes=len(data))
            (self.dir / item["file"]).write_bytes(data)
        for name, result in [("Adb", self.dev), ("manifest", self.files)]:
            mock = patch.object(d, name, return_value=result)
            mock.start()
            self.addCleanup(mock.stop)

    def invoke(self, cmd, *options, error=False):
        argv = ["-s", "synthetic-transport", "--cache", str(self.dir), cmd]
        if cmd in ("install", "preview", "home", "verify", "restore"):
            argv += ["--state", str(self.log)]
        with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
            code = d.main(argv + list(options))
        output = out.getvalue()+err.getvalue()
        self.assertEqual(code, int(error), output)
        for private in ("synthetic-transport", "synthetic-only", "example.invalid", str(self.dir)):
            self.assertNotIn(private, output)

    def test_sequence_and_preserve_preexisting(self):
        self.dev.apps[d.LIVE] = self.files[d.LIVE]["sha256"]
        self.invoke("fetch")
        self.invoke("inspect")
        self.invoke("install")
        self.assertFalse(self.log.exists())
        self.assertEqual(self.dev.writes, [])
        self.invoke("install", "--apply")
        self.assertNotIn("synthetic", self.log.read_text())
        self.assertEqual(self.dev.home, self.dev.old)
        self.invoke("home", "--apply", error=True)
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.invoke("verify")
        self.assertEqual(self.dev.home, d.LAUNCHER)
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        self.invoke("restore", "--remove-new")
        self.assertEqual(self.dev.home, d.LAUNCHER)
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        self.invoke("restore", "--apply")
        self.assertEqual(self.dev.home, self.dev.old)
        self.assertEqual(self.dev.props[d.BOOT_PROP], "org.example.stock")
        self.assertEqual(len(self.dev.apps), 3)
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(list(self.dev.apps), [d.LIVE])
        self.invoke("restore", "--apply", "--remove-new")

    def test_declined_home_restore_keeps_packages(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.dev.deny_home = True
        self.invoke("restore", "--apply", "--remove-new", error=True)
        self.assertEqual(len(self.dev.apps), 3)
        self.dev.deny_home = False
        self.invoke("restore", "--apply", "--remove-new")
        self.assertFalse(self.dev.apps)

    def test_changed_or_incomplete_apk_is_never_installed(self):
        self.dev.apps[d.HOME] = "a" * 64
        self.invoke("install", "--apply", error=True)
        self.dev.apps.clear()
        (self.dir / self.files[d.LIVE]["file"]).write_bytes(b"tampered")
        self.invoke("install", "--apply", error=True)
        self.assertFalse(self.dev.writes)

    def test_unsupported_and_playback_stop_before_any_write(self):
        for session in ("MediaSessionService\nstate=PlaybackState {state=3, position=0}",
                        "Media Session\nPlaybackState {state=PLAYING(3)}", "Permission Denial"):
            self.dev.media = session
            self.invoke("install", "--apply", error=True)
        self.dev.props["ro.build.version.sdk"] = "33"
        self.invoke("inspect", error=True)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())

    def test_interrupted_install_rollback(self):
        self.dev.interrupt = d.LIVE
        self.invoke("install", "--apply", error=True)
        self.assertEqual(len(self.dev.apps), 2)
        self.invoke("restore", "--remove-new", "--apply")
        self.assertFalse(self.dev.apps)

    def test_restore_fails_closed_on_state_or_device_drift(self):
        self.invoke("install", "--apply")
        self.dev.props["ro.serialno"] = "unrelated-device"
        self.invoke("restore", "--apply", "--remove-new", error=True)
        self.dev.props["ro.serialno"] = "synthetic-only"
        self.dev.apps[d.HOME] = "e"*64
        self.invoke("restore", "--apply", "--remove-new", error=True)
        self.dev.apps[d.HOME] = self.files[d.HOME]["sha256"]
        obj = json.loads(self.log.read_text())
        obj["home"] = "other/.Changed"
        self.log.write_text(json.dumps(obj))
        self.invoke("restore", "--apply", "--remove-new", error=True)
        self.assertEqual(len(self.dev.apps), 3)

    def test_stage_requires_local_file_and_explicit_write(self):
        self.invoke("install", "--apply")
        playlist = self.dir / "user.txt"
        playlist.write_bytes(b"Demo,https://example.invalid/authorized\n")
        self.invoke("stage", "--file", str(playlist))
        self.assertFalse(self.dev.inbox)
        self.invoke("stage", "--file", str(playlist), "--apply")
        self.assertEqual(self.dev.inbox, {d.INBOX+"/incoming.m3u": playlist.read_bytes()})
        self.invoke("stage", "--file", str(playlist), "--apply", error=True)
        self.assertFalse(self.dev.focus)

    def test_resolver_cannot_be_saved_as_original_launcher(self):
        for bad in ("android/com.android.internal.app.ResolverActivity", "org.example.x/.Start;exit", ""):
            self.dev.home = bad
            self.invoke("install", "--apply", error=True)
        self.assertFalse(self.dev.writes)

    def test_boot_home_property_follows_home_and_restores_empty_original(self):
        self.dev.props[d.BOOT_PROP] = ""
        self.invoke("install", "--apply")
        self.assertEqual(json.loads(self.log.read_text())["boot"], "")
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        # Re-running home repairs a property reset by something else, without touching HOME.
        self.dev.props[d.BOOT_PROP] = ""
        self.invoke("verify", error=True)
        writes = len(self.dev.writes)
        self.invoke("home", "--apply")
        self.assertEqual(self.dev.writes[writes:], [("prop", d.HOME)])
        self.invoke("verify")
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(self.dev.props[d.BOOT_PROP], "")
        self.assertEqual(self.dev.home, self.dev.old)
        self.assertFalse(self.dev.apps)

    def test_boot_property_restored_even_when_home_already_original(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.dev.home = self.dev.old  # HOME switched back on the TV by hand
        self.invoke("restore", "--apply")
        self.assertEqual(self.dev.props[d.BOOT_PROP], "org.example.stock")

    def test_denied_boot_property_stops_with_clear_message(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        self.dev.deny_prop = True
        self.invoke("home", "--apply", error=True)
        self.assertEqual(self.dev.home, d.LAUNCHER)
        self.dev.deny_prop = False
        self.invoke("home", "--apply")
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)

    def test_unexpected_boot_property_value_stops_before_writes(self):
        self.dev.props[d.BOOT_PROP] = "bad value;reboot"
        self.invoke("install", "--apply", error=True)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())
