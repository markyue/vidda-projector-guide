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
            file = Path(cmd[-1])
            tag = file.name.split("-")[1].lower()
            pkg = d.RAYN if tag == "rayn" else "tv.c3s.guide." + tag
            update = pkg in self.apps
            assert cmd[1:-1] == (("-r", "--user", "0") if update else ("--user", "0"))
            self.apps[pkg] = d.sha(file.read_bytes())
            self.writes.append(("update" if update else "install", pkg))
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
        if cmd[:3] == ("cmd", "role", "get-role-holders"):
            return getattr(self, "role", self.home.split("/")[0])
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
        self.files = {}
        for pkg in d.APPS:
            data = (pkg + "\n").encode()*90
            filename = "C3S-" + pkg.rsplit(".", 1)[1].title() + "-" + d.VERSION + ".apk"
            self.files[pkg] = dict(package=pkg, file=filename, sha256=d.sha(data), bytes=len(data))
            (self.dir / filename).write_bytes(data)
        for name, result in [("Adb", self.dev), ("manifest", self.files)]:
            mock = patch.object(d, name, return_value=result)
            mock.start()
            self.addCleanup(mock.stop)

    def invoke(self, cmd, *options, error=False):
        argv = ["-s", "synthetic-transport", "--cache", str(self.dir), cmd]
        if cmd in ("install", "upgrade", "preview", "home", "verify", "restore"):
            argv += ["--state", str(self.log)]
        with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
            code = d.main(argv + list(options))
        output = out.getvalue()+err.getvalue()
        self.assertEqual(code, int(error), output)
        for private in ("synthetic-transport", "synthetic-only", "example.invalid", str(self.dir)):
            self.assertNotIn(private, output)
        return output

    def prior(self, pkg, version="1.0.2"):
        return next(h for h, v in d.known_updates()[pkg].items() if v == version)

    def test_offline_bundle_fetch_and_install_use_local_files_only(self):
        root = self.dir / "unpacked"
        bundled = root / "apks"
        bundled.mkdir(parents=True)
        for e in self.files.values():
            (bundled / e["file"]).write_bytes((self.dir / e["file"]).read_bytes())
        history = d.known_updates()
        with patch.object(d, "ROOT", root), patch.object(d, "known_updates", return_value=history), \
                patch.object(d.urllib.request, "build_opener", side_effect=AssertionError("network")), \
                redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()):
            self.assertEqual(d.main(["fetch"]), 0)
            self.assertEqual(out.getvalue().count("SHA-256 OK"), 4)
            install = ["-s", "synthetic-transport", "install", "--apply", "--state", str(self.log)]
            apk = bundled / self.files[d.HOME]["file"]
            apk.unlink()
            self.assertEqual(d.main(["fetch"]), 1)
            self.assertEqual(d.main(install), 1)
            self.assertFalse(self.dev.writes)
            apk.write_bytes(b"corrupt")
            self.assertEqual(d.main(["fetch"]), 1)
            self.assertEqual(d.main(["--cache", str(root/"absent"), "fetch"]), 1)
            self.assertFalse((root/"absent").exists())
            apk.write_bytes((self.dir / apk.name).read_bytes())
            self.assertEqual(d.main(install), 0)
            self.assertEqual(self.dev.writes, [("install", p) for p in d.APPS])

    def test_source_archives_use_versioned_cache_unless_overridden(self):
        with patch.object(d, "ROOT", self.dir):
            args = d.arguments(["fetch"])
            self.assertFalse(args.offline)
            self.assertEqual(args.cache, d.CACHE)
            self.assertEqual(d.arguments(["--cache", str(self.dir), "fetch"]).cache, self.dir)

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
        self.assertEqual(len(self.dev.apps), 4)
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(list(self.dev.apps), [d.LIVE])
        self.invoke("restore", "--apply", "--remove-new")

    def test_declined_home_restore_keeps_packages(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.dev.deny_home = True
        self.invoke("restore", "--apply", "--remove-new", error=True)
        self.assertEqual(len(self.dev.apps), 4)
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
        self.assertEqual(len(self.dev.apps), 4)

    def test_stage_requires_local_file_and_explicit_write(self):
        self.invoke("install", "--apply")
        playlist = self.dir / "user.txt"
        playlist.write_bytes(b"Demo,https://example.invalid/authorized\n")
        self.invoke("stage", "--file", str(playlist))
        self.assertFalse(self.dev.inbox)
        with patch.object(self.dev, "media", "MediaSessionService\nPlaybackState {state=PLAYING(3)}"):
            self.invoke("stage", "--file", str(playlist), "--apply", error=True)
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

    def test_install_only_refuses_to_claim_an_external_home_or_property_change(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        before = self.dev.writes.copy()
        for home, boot in ((d.LAUNCHER, "org.example.stock"), (self.dev.old, d.HOME),
                           (self.dev.old, "org.example.other")):
            self.dev.home = home
            self.dev.props[d.BOOT_PROP] = boot
            self.invoke("home", "--apply", error=True)
            self.invoke("restore", "--remove-new", "--apply", error=True)
            self.assertEqual(self.dev.writes, before)

    def test_external_boot_property_change_blocks_home_and_reverse_actions(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.dev.props[d.BOOT_PROP] = "org.example.other"
        before = self.dev.writes.copy()
        self.invoke("home", "--apply", error=True)
        self.invoke("restore", "--remove-new", "--apply", error=True)
        self.assertEqual(self.dev.writes, before)
        self.assertEqual(self.dev.props[d.BOOT_PROP], "org.example.other")

    def test_lost_boot_write_response_can_be_restored_once(self):
        self.invoke("install", "--apply")
        self.invoke("preview", "--apply")
        original = self.dev.shell
        def lose_reply(*args):
            result = original(*args)
            if args[0] == "setprop":
                self.assertTrue(json.loads(self.log.read_text())["boot_attempted"])
                raise base.Refused("Connection lost.")
            return result
        with patch.object(self.dev, "shell", side_effect=lose_reply):
            self.invoke("home", "--apply", error=True)
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        self.invoke("restore", "--apply")
        self.assertEqual(self.dev.props[d.BOOT_PROP], "org.example.stock")
        self.assertFalse(json.loads(self.log.read_text())["boot_attempted"])
        self.dev.props[d.BOOT_PROP] = d.HOME
        self.invoke("restore", "--apply", error=True)
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)

    def test_update_same_launcher_does_not_transfer_ownership(self):
        self.dev.old = self.dev.home = d.LAUNCHER
        self.dev.props[d.BOOT_PROP] = ""
        original = dict(zip(d.GUIDE_APPS, ("1.0.0", "1.0.1", "1.0.2")))
        self.dev.apps = {p: self.prior(p, v) for p, v in original.items()}
        self.assertIn("Eligible updates: 3", self.invoke("inspect"))
        self.assertEqual(self.invoke("install").count("UPDATE "), 3)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())
        self.invoke("install", "--apply")
        self.assertEqual(self.dev.writes, [("update", p) for p in d.GUIDE_APPS] + [("install", d.RAYN)])
        record = json.loads(self.log.read_text())
        self.assertEqual(record["before"], {**original, d.RAYN: None})
        self.assertEqual(set(record["apps"].values()), {"updated", "installed"})
        self.invoke("preview", "--apply")
        self.invoke("home", "--apply")
        self.invoke("verify")
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(self.dev.props[d.BOOT_PROP], "")
        # RAYN was newly installed by this deployment, so --remove-new removes it again;
        # the three pre-existing guide apps stay at the target release.
        self.invoke("verify", error=True)
        self.assertEqual(self.dev.apps, {p: self.files[p]["sha256"] for p in d.GUIDE_APPS})

    def as_community(self):
        self.dev.old = self.dev.home = d.LAUNCHER
        self.dev.props[d.BOOT_PROP] = d.HOME
        self.dev.apps = {p: self.prior(p, "1.1.0") for p in d.GUIDE_APPS}

    def test_upgrade_one_command_preserves_boot_and_is_idempotent(self):
        self.as_community()
        with patch.object(d, "fetch", wraps=d.fetch) as fetch:
            self.assertIn("routing already set", self.invoke("upgrade"))
            fetch.assert_not_called()
            self.assertFalse(self.dev.writes)
            self.assertFalse(self.log.exists())
            self.assertIn("Upgrade verified", self.invoke("upgrade", "--apply", "--ensure-boot"))
            self.assertEqual(self.dev.writes, [("update", p) for p in d.GUIDE_APPS] + [("install", d.RAYN)])
            fetch.assert_called_once()
            self.assertIn("Already current", self.invoke("upgrade", "--apply"))
            fetch.assert_called_once()
            self.assertEqual(self.dev.writes, [("update", p) for p in d.GUIDE_APPS] + [("install", d.RAYN)])
        self.invoke("verify")
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)

    def test_upgrade_boot_repair_is_explicit_and_reversible(self):
        self.as_community()
        self.dev.props[d.BOOT_PROP] = ""
        self.invoke("upgrade", "--apply", "--ensure-boot")
        self.assertEqual(self.dev.writes, [("update", p) for p in d.GUIDE_APPS] + [("install", d.RAYN), ("prop", d.HOME)])
        self.invoke("verify")
        self.invoke("restore", "--apply")
        self.assertEqual(self.dev.props[d.BOOT_PROP], "")
        self.assertEqual(self.dev.home, d.LAUNCHER)

    def test_current_version_can_fill_only_an_empty_flag(self):
        self.as_community()
        self.dev.apps = {p:e["sha256"] for p,e in self.files.items()}
        self.dev.props[d.BOOT_PROP] = ""
        with patch.object(d, "fetch") as fetch:
            self.invoke("upgrade", "--apply")
            self.assertFalse(self.dev.writes)
            self.invoke("upgrade", "--apply", "--ensure-boot")
            self.assertEqual(self.dev.writes, [("prop", d.HOME)])
            fetch.assert_not_called()
        self.invoke("verify")

    def test_upgrade_will_not_take_over_another_launcher_or_boot_choice(self):
        self.as_community()
        self.dev.props[d.BOOT_PROP] = "another.launcher"
        self.invoke("upgrade", "--apply", "--ensure-boot", error=True)
        self.dev.role = "another.launcher"
        self.dev.props[d.BOOT_PROP] = ""
        self.invoke("upgrade", "--apply", "--ensure-boot", error=True)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())

    def test_upgrade_stops_before_fetch_when_busy_missing_or_unknown(self):
        self.as_community()
        with patch.object(d, "fetch") as fetch:
            self.dev.media = "MediaSessionService\nPlaybackState {state=3}"
            self.invoke("upgrade", "--apply", error=True)
            self.dev.media = "MediaSessionService"
            del self.dev.apps[d.LIVE]
            self.invoke("upgrade", "--apply", error=True)
            self.dev.apps[d.LIVE] = d.sha(b"unsigned")
            self.invoke("upgrade", "--apply", error=True)
            fetch.assert_not_called()
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())

    def test_upgrade_rechecks_configuration_after_fetch(self):
        self.as_community()
        def change(*args):
            self.dev.props[d.BOOT_PROP] = "another.launcher"
        with patch.object(d, "fetch", side_effect=change):
            self.invoke("upgrade", "--apply", error=True)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.log.exists())

    def test_upgrade_private_journal_auto_name(self):
        self.as_community()
        with patch.object(Path, "home", return_value=self.dir), redirect_stdout(io.StringIO()) as out:
            self.assertEqual(d.main(["-s", "synthetic-transport", "--cache", str(self.dir),
                                     "upgrade", "--apply"]), 0)
        self.assertIn("Private journal", out.getvalue())
        self.assertNotIn(str(self.dir), out.getvalue())
        logs = list((self.dir/".local/state/c3s-guide").glob("upgrade*.json"))
        self.assertEqual(len(logs), 1)
        self.assertEqual(json.loads(logs[0].read_text())["home"], d.LAUNCHER)

    def test_verified_110_receives_three_updates_and_keeps_home(self):
        self.dev.old = self.dev.home = d.LAUNCHER
        self.dev.props[d.BOOT_PROP] = d.HOME
        self.dev.apps = {p: self.prior(p, "1.1.0") for p in d.GUIDE_APPS}
        self.assertEqual(self.invoke("install").count("UPDATE "), 3)
        self.assertFalse(self.dev.writes)
        self.invoke("install", "--apply")
        self.assertEqual(self.dev.writes, [("update", p) for p in d.GUIDE_APPS] + [("install", d.RAYN)])
        self.invoke("verify")
        self.assertEqual(self.dev.home, d.LAUNCHER)
        self.assertEqual(self.dev.props[d.BOOT_PROP], d.HOME)
        self.assertEqual(set(json.loads(self.log.read_text())["before"].values()), {"1.1.0", None})

    def test_update_keep_install_are_separate(self):
        self.dev.apps = {d.WEATHER:self.prior(d.WEATHER), d.HOME:self.files[d.HOME]["sha256"]}
        plan = self.invoke("install")
        self.assertIn("KEEP "+d.HOME, plan)
        self.assertIn("UPDATE "+d.WEATHER, plan)
        self.assertIn("INSTALL "+d.LIVE, plan)
        self.assertIn("INSTALL "+d.RAYN, plan)
        self.invoke("install", "--apply")
        self.assertEqual(self.dev.writes, [("update", d.WEATHER), ("install", d.LIVE), ("install", d.RAYN)])
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(set(self.dev.apps), {d.WEATHER, d.HOME})
        self.assertEqual(self.dev.writes[-1], ("remove", d.LIVE))

    def test_interrupted_update_and_unattempted_update_are_preserved(self):
        self.dev.apps = {p:self.prior(p) for p in (d.LIVE, d.HOME)}
        self.dev.interrupt = d.LIVE
        self.invoke("install", "--apply", error=True)
        self.invoke("verify", error=True)
        self.invoke("preview", "--apply", error=True)
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(self.dev.apps, {d.LIVE:self.files[d.LIVE]["sha256"], d.HOME:self.prior(d.HOME)})

    def test_unconfirmed_update_left_at_old_release_is_preserved(self):
        self.dev.apps[d.LIVE] = self.prior(d.LIVE)
        self.dev.interrupt = d.LIVE
        self.invoke("install", "--apply", error=True)
        self.dev.apps[d.LIVE] = self.prior(d.LIVE)  # ADB failed before committing.
        self.invoke("restore", "--apply", "--remove-new")
        self.assertEqual(self.dev.apps, {d.LIVE:self.prior(d.LIVE)})

    def test_unknown_or_cross_package_hash_stops_before_first_write(self):
        self.dev.apps[d.WEATHER] = self.prior(d.WEATHER)
        for unknown in (self.prior(d.LIVE), d.sha(b"unknown or later release")):
            self.dev.apps[d.HOME] = unknown
            self.invoke("inspect", error=True)
            self.invoke("install", "--apply", error=True)
            self.assertFalse(self.log.exists())
            self.assertFalse(self.dev.writes)

    def test_changed_upgrade_source_never_replaced(self):
        self.dev.apps[d.WEATHER] = self.prior(d.WEATHER)
        original = self.dev.shell
        def replace_after_preview(*args):
            result = original(*args)
            if args[0] == "sha256sum":
                self.dev.apps[d.WEATHER] = self.prior(d.WEATHER, "1.0.0")
            return result
        with patch.object(self.dev, "shell", side_effect=replace_after_preview):
            self.invoke("install", "--apply", error=True)
        self.assertFalse(self.dev.writes)

    def test_upgrade_log_prohibits_removing_preexisting_package(self):
        self.dev.apps[d.LIVE] = self.prior(d.LIVE)
        self.invoke("install", "--apply")
        record = json.loads(self.log.read_text())
        record.pop("sha256")
        record["apps"][d.LIVE] = "installed"
        with self.assertRaises(base.Refused):
            d.InstallLog.validate(record)
        self.dev.apps[d.LIVE] = self.prior(d.LIVE)
        self.invoke("verify", error=True)
        self.invoke("restore", "--remove-new", "--apply", error=True)
        self.assertEqual(set(self.dev.apps), set(d.APPS))

    def test_modified_release_metadata_is_rejected(self):
        version = "1.0.0"
        code, pin = d.HISTORY[version]
        raw = (ROOT/"release"/version/"manifest.json").read_bytes().replace(b"\r\n", b"\n")
        self.assertEqual(d.sha(raw), pin)
        with patch.object(d, "ROOT", self.dir):
            folder = self.dir/"release"/version
            folder.mkdir(parents=True)
            (folder/"manifest.json").write_bytes(raw+b" ")
            with self.assertRaises(base.Refused):
                d.known_updates()
        for field, value in (("versionCode", d.VERSION_CODE), ("certificateSha256", "0"*64)):
            document = json.loads(raw)
            document[field] = value
            with self.assertRaises(base.Refused):
                d.release_entries(json.dumps(document).encode(), version, code)

    def test_previous_manifest_does_not_authorize_unverified_staging(self):
        self.dev.apps[d.LIVE] = self.prior(d.LIVE)
        playlist = self.dir/"user.txt"
        playlist.write_bytes(b"Demo,https://example.invalid/authorized\n")
        self.invoke("stage", "--file", str(playlist), "--apply", error=True)
        self.assertFalse(self.dev.inbox)
