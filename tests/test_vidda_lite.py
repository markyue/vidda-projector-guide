"""Offline CLI integration tests. No real command or device is used."""
import contextlib
import io
import json
import os
from pathlib import Path
import stat
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import vidda_lite as cli  # noqa: E402

SERIAL = "simulated-transport"
HARDWARE = "SIMULATED_HARDWARE_A"
EXECUTABLE = "Fake Platform Tools/adb"
UNRELATED = "org.example.privateapplication"
AD = next(iter(cli.PROFILES["ads"]))
A, B, C, *REST = cli.PROFILES["optional"]


class FakeAdb:
    """In-memory simulation of the fixed commands supported by this workflow."""

    def __init__(self):
        self.connected = "device"
        self.props = {prop: {**cli.MODEL, **cli.BUILD}[key] for key, prop in cli.PROPS.items()}
        self.props["ro.serialno"] = HARDWARE
        self.user = "0"
        self.packages = {}
        self.calls = []
        self.writes = []
        self.before_write = None
        self.after_write = None
        self.before_call = None
        self.inventory = {}
        self.dump_override = None
        self.failure = {}
        self.add(AD)
        self.add(UNRELATED, system=False)
        for pkg in cli.OBSERVE_ONLY:
            self.add(pkg, system=False)

    def add(self, name, state=0, **changes):
        version = next((allow[name] for allow in cli.PROFILES.values() if name in allow), "100")
        self.packages[name] = {
            "version": version, "app_id": "1000", "system": True, "state": state, "installed": True,
            "hidden": False, "suspended": False, "persistent": False, "manifest_disabled": False,
            **changes,
        }

    def dump(self, name):
        row = self.packages[name]
        flags = "SYSTEM HAS_CODE UPDATED_SYSTEM_APP" if row["system"] else "HAS_CODE"
        if row["persistent"]:
            flags += " PERSISTENT"
        return (
            "Activity Resolver Table:\n  hidden-internal-output\n\nPackages:\n"
            f"  Package [{name}] (abcdef):\n"
            f"    appId={row['app_id']}\n"
            f"    versionCode={row['version']} minSdk=21 targetSdk=34\n"
            f"    flags=[ {flags} ]\n"
            "    User 10: installed=true hidden=false suspended=false enabled=2\n"
            f"    User 0: ceDataInode=123 installed={str(row['installed']).lower()} "
            f"hidden={str(row['hidden']).lower()} suspended={str(row['suspended']).lower()} "
            f"stopped=false notLaunched=false enabled={row['state']} instant=false\n"
            "\nHidden system packages:\n"
            f"  Package [{name}] (123456):\n"
            "    versionCode=1\n    appId=1000\n    flags=[ SYSTEM ]\n"
            "    User 0: installed=true hidden=false suspended=false enabled=0\n"
        )

    def listing(self, flag):
        if flag in self.inventory:
            return self.inventory[flag]
        present = ["android"] if flag in ("-e", "-s") else []
        for name, row in self.packages.items():
            disabled = row["state"] in (2, 3, 4) or row["manifest_disabled"]
            if {"-s": row["system"], "-3": not row["system"], "-d": disabled,
                    "-e": not disabled}[flag]:
                present.append(name)
        return "\n".join("package:" + name for name in present)

    def __call__(self, argv, **kwargs):
        assert argv[:3] == [EXECUTABLE, "-s", SERIAL], argv[:3]
        assert kwargs["shell"] is False and kwargs["stdin"] == subprocess.DEVNULL
        assert kwargs["timeout"] > 0
        request = tuple(argv[3:])
        self.calls.append(request)
        if self.before_call:
            self.before_call(request)
        if request in self.failure:
            return subprocess.CompletedProcess(argv, 1, b"", self.failure[request].encode())
        if request == ("get-state",):
            reply = self.connected
        else:
            assert request[0] == "shell"
            args = request[1:]
            if args == ("am", "get-current-user"):
                reply = self.user
            elif len(args) == 2 and args[0] == "getprop":
                reply = self.props[args[1]]
            elif args[:3] == ("pm", "list", "packages") and args[4:] == ("--user", "0"):
                reply = self.listing(args[3])
            elif args[:2] == ("dumpsys", "package") and len(args) == 3:
                reply = self.dump_override if self.dump_override is not None else self.dump(args[-1])
            elif args[:6] == ("cmd", "package", "query-receivers", "--components", "--user", "0"):
                reply = f"{AD}/.Receiver\n{UNRELATED}/.Other"
            elif args == ("ps", "-A", "-o", "NAME"):
                reply = f"NAME\n{AD}:service\n{UNRELATED}"
            elif len(args) == 5 and args[0] == "pm" and args[2:4] == ("--user", "0"):
                state = {"default-state": 0, "enable": 1, "disable-user": 3}[args[1]]
                name = args[4]
                row = self.packages[name]
                assert row["system"] and name not in cli.OBSERVE_ONLY
                assert any(name in allowed for allowed in cli.PROFILES.values())
                if self.before_write:
                    self.before_write(name, state)
                self.writes.append((name, state))
                row["state"] = state
                if self.after_write:
                    self.after_write(name, state)
                reply = "Package state changed"
            else:
                raise AssertionError(("Unexpected command", request))
        return subprocess.CompletedProcess(argv, 0, (reply + "\r\n").encode("utf-8"), b"")


class ToolTest(unittest.TestCase):
    def setUp(self):
        # Even scratch files stay under tests/, and are removed on test exit.
        folder = tempfile.TemporaryDirectory(dir=ROOT / "tests")
        self.addCleanup(folder.cleanup)
        self.path = Path(folder.name) / "private" / "state.json"
        self.dev = FakeAdb()
        fake = mock.patch.object(cli.subprocess, "run", side_effect=self.dev)
        self.invoke = fake.start()
        self.addCleanup(fake.stop)

    def run_cli(self, *args, status=0, prefix=True):
        argv = (["-s", SERIAL, "--adb", EXECUTABLE] if prefix else []) + list(args)
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            try:
                result = cli.main(argv)
            except SystemExit as error:
                result = error.code
        self.assertEqual(status, result, output.getvalue())
        return output.getvalue()

    def apply(self, profile="ads", status=0):
        return self.run_cli("plan", "--profile", profile, "--apply", "--backup", str(self.path), status=status)

    def verify(self, status=0):
        return self.run_cli("verify", "--backup", str(self.path), status=status)

    def restore(self, apply=True, status=0):
        return self.run_cli("restore", "--backup", str(self.path), *(["--apply"] if apply else []),
                            status=status)

    def read(self):
        return json.loads(self.path.read_text(encoding="utf-8"))

    def test_explicit_transport_and_complete_flags(self):
        for argv in ([], ["inspect"], ["-s", SERIAL, "-s", "second", "inspect"],
                     ["-s", SERIAL, "verify", "--apply", "--backup", "a.json"],
                     ["-s", SERIAL, "restore", "--apply"],
                     ["-s", SERIAL, "plan", "--profile", "ads", "--apply"],
                     ["-s", SERIAL, "plan", "--profile", "ads", "--backup", "a.json"],
                     ["-s", SERIAL, "plan", "--profile", "voice", "--app", "--backup", "a.json"],
                     ["-s", SERIAL, "plan", "--profile", "unknown"],
                     ["-s", SERIAL, "plan", "--profile", "ads", "--profile", "voice"]):
            with self.subTest(argv=argv):
                self.run_cli(*argv, status=2, prefix=False)
        self.run_cli("-s", "two words", "inspect", status=1, prefix=False)
        self.run_cli("-s", "bad;word", "inspect", status=1, prefix=False)
        self.assertFalse(self.invoke.called)

    def test_inspect_and_default_never_disclose_transport_raw_logs_or_user_apps(self):
        for args in ((), ("inspect",)):
            report = self.run_cli(*args)
            self.assertIn("READ ONLY", report)
            self.assertIn("Y/Y/Y", report)
            for private in (HARDWARE, SERIAL, UNRELATED, "hidden-internal-output"):
                self.assertNotIn(private, report)
        self.assertEqual([], self.dev.writes)
        self.assertFalse(self.path.parent.exists())

    def test_each_plan_defaults_to_dry_run(self):
        for name in cli.PROFILES:
            result = self.run_cli("plan", "--profile", name)
            self.assertIn("DRY RUN", result)
            if name == "voice":
                self.assertIn("accessibility", result)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.path.exists())

    def test_missing_optional_diagnostics_do_not_affect_inspection(self):
        self.dev.failure[("shell", "ps", "-A", "-o", "NAME")] = "not supported"
        self.dev.failure[("shell", "cmd", "package", "query-receivers", "--components",
                          "--user", "0", "-a", "android.intent.action.BOOT_COMPLETED")] = "unsupported"
        report = self.run_cli("inspect")
        self.assertIn("?/Y/?", report)
        self.assertNotIn("unsupported", report)
        self.assertFalse(self.dev.writes)

    def test_documented_packages_match_active_allowlist(self):
        docs = (ROOT / "tools" / "README.md").read_text(encoding="utf-8").splitlines()
        published = [line.split("|")[1:4] for line in docs
                     if any(line.startswith("| " + name + " |") for name in cli.PROFILES)]
        self.assertEqual([[name, "`" + pkg + "`", version] for name, group in cli.PROFILES.items()
                          for pkg, version in group.items()],
                         [[value.strip() for value in row] for row in published])

    def test_all_platform_fields_are_required(self):
        for field in ("manufacturer", "model", "android", "sdk", "product"):
            with self.subTest(field=field), mock.patch.dict(self.dev.props, {cli.PROPS[field]: "other"}):
                self.apply(status=1)
        self.dev.user = "10"
        self.apply(status=1)
        self.dev.user = "0"
        for serial in ("", "000000000", "unknown", "0123456789abcdef", "x\nyz"):
            with self.subTest(serial=serial), mock.patch.dict(self.dev.props, {"ro.serialno": serial}):
                self.apply(status=1)
        self.dev.connected = "unauthorized"
        self.apply(status=1)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.path.exists())

    def test_unvalidated_build_is_read_only(self):
        for key in ("software", "incremental"):
            with self.subTest(key=key), mock.patch.dict(self.dev.props, {cli.PROPS[key]: "different"}):
                self.assertIn("READ ONLY", self.run_cli("inspect"))
                self.assertIn("Eligible: 0", self.run_cli("plan", "--profile", "ads"))
                self.apply(status=1)
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.path.exists())

    def test_profile_boundaries_and_voice_isolation(self):
        allowed = [name for group in cli.PROFILES.values() for name in group]
        self.assertEqual(15, len(set(allowed)))
        self.assertEqual(15, len(allowed))
        self.assertEqual([AD], list(cli.PROFILES["ads"]))
        self.assertEqual(3, len(cli.PROFILES["voice"]))
        for name in cli.OBSERVE_ONLY + ("com.hisense.business.ad", "com.hisense.service.hproxy",
                                        "com.jamdeo.tv.vod", "com.dangbei.tvlauncher", "android"):
            self.assertNotIn(name, allowed)
        for name in allowed:
            self.dev.add(name)
        report = self.apply("voice")
        self.assertIn("accessibility", report)
        self.assertEqual([(p, 3) for p in cli.PROFILES["voice"]], self.dev.writes)

    def test_existing_disabled_states_and_unverified_apps_are_never_changed(self):
        for changes in ({"state": 2}, {"state": 3}, {"state": 4}, {"version": "123"},
                        {"persistent": True}, {"system": False}, {"hidden": True},
                        {"installed": False}, {"suspended": True}, {"manifest_disabled": True}):
            with self.subTest(changes=changes):
                self.dev.add(AD, **changes)
                self.assertIn("SKIP", self.apply())
        del self.dev.packages[AD]
        self.assertIn("SKIP", self.apply())
        self.assertFalse(self.dev.writes)
        self.assertFalse(self.path.exists())

    def test_active_pkg_record_excludes_hidden_factory_copy_and_other_users(self):
        data = self.dev.dump(AD)
        row = cli.parse_package(AD, data)
        self.assertEqual("2366", row.version)
        self.assertEqual(0, row.enabled)
        for malformed in (data.replace("User 0:", "User 1:"), data.replace("hidden=false", ""),
                          data.replace("enabled=0", "enabled=7"), data.replace("enabled=0", "enabled=0 enabled=1"),
                          data.replace("versionCode=2366", "versionCode=2\n    versionCode=1"),
                          data.replace(f"Package [{AD}]", "Package [another]"), "SecurityException"):
            with self.assertRaises(cli.Refused):
                cli.parse_package(AD, malformed)

    def test_malformed_output_or_changing_inventory_stops_before_backup(self):
        self.dev.dump_override = "permission denied"
        self.apply(status=1)
        self.dev.dump_override = None
        for flag, value in (("-s", ""), ("-3", "package:" + AD), ("-e", "ambiguous"),
                            ("-d", "package:android"), ("-3", ""), ("-e", "package:android")):
            with self.subTest(flag=flag), mock.patch.dict(self.dev.inventory, {flag: value}):
                self.apply(status=1)
        self.assertFalse(self.path.exists())
        self.assertFalse(self.dev.writes)

    def test_journal_is_private_and_committed_before_every_write(self):
        checked = []

        def inspect(name, state):
            record = self.read()
            self.assertEqual(1, len(record["packages"]))
            entry = record["packages"][0]
            self.assertEqual(name, entry["package"])
            self.assertEqual(0, entry["before"])
            self.assertEqual("disabling" if state == 3 else "restoring", entry["phase"])
            self.assertEqual(record.pop("sha256"), cli.digest(record))
            checked.append(state)

        self.dev.before_write = inspect
        self.apply()
        self.verify()
        self.restore()
        self.verify()
        self.assertEqual([3, 0], checked)
        text = self.path.read_text(encoding="utf-8")
        for private in (SERIAL, HARDWARE, UNRELATED, "hidden-internal-output"):
            self.assertNotIn(private, text)
        if os.name == "posix":
            self.assertEqual(0, stat.S_IMODE(self.path.stat().st_mode) & 0o077)
        self.assertFalse(list(self.path.parent.glob(".vidda-*.tmp")))

    def test_exact_reverse_rollback_and_idempotence(self):
        for p, state in zip((A, B, C, REST[0], REST[1]), (0, 1, 3, 2, 4)):
            self.dev.add(p, state)
        self.apply("optional")
        self.assertEqual([(A, 3), (B, 3)], self.dev.writes)
        self.assertEqual([0, 1], [r["before"] for r in self.read()["packages"]])
        raw = self.path.read_bytes()
        self.assertIn("DRY RUN", self.restore(apply=False))
        self.assertEqual(raw, self.path.read_bytes())
        self.assertEqual(2, len(self.dev.writes))
        self.restore()
        self.verify()
        self.restore()
        self.assertEqual([(A, 3), (B, 3), (B, 1), (A, 0)], self.dev.writes)
        self.assertEqual([3, 2, 4], [self.dev.packages[p]["state"] for p in (C, REST[0], REST[1])])

    def test_duplicate_backup_is_never_overwritten(self):
        self.apply()
        original = self.path.read_bytes()
        self.apply(status=1)
        self.assertEqual(original, self.path.read_bytes())
        self.assertEqual([(AD, 3)], self.dev.writes)

    def test_restore_preflights_all_entries_and_refuses_unrelated_state_changes(self):
        self.dev.add(A)
        self.dev.add(B, 1)
        self.apply("optional")
        for changes in ({"version": "99"}, {"app_id": "10001"}, {"system": False}, {"state": 1},
                        {"state": 2}, {"state": 4}, {"persistent": True}, {"hidden": True}):
            with self.subTest(changes=changes), mock.patch.dict(self.dev.packages[A], changes):
                self.verify(status=1)
                self.restore(status=1)
        with mock.patch.dict(self.dev.props, {"ro.serialno": "SIMULATED_HARDWARE_B"}):
            self.verify(status=1)
            self.restore(status=1)
        with mock.patch.dict(self.dev.props, {cli.PROPS["incremental"]: "newer"}):
            self.restore(status=1)
        self.dev.user = "11"
        self.restore(status=1)
        self.assertEqual([(A, 3), (B, 3)], self.dev.writes)

    def test_acknowledgement_is_not_enough_when_device_does_not_change(self):
        def ignored(pkg, state):
            self.dev.packages[pkg]["state"] = 0

        self.dev.after_write = ignored
        self.apply(status=1)
        self.assertEqual("disabling", self.read()["packages"][0]["phase"])
        self.verify(status=1)
        self.restore()
        self.assertEqual("untouched", self.read()["packages"][0]["phase"])
        self.assertEqual([(AD, 3)], self.dev.writes)

    def test_unknown_outcome_after_disconnect_is_reconciled_and_unattempted_left_alone(self):
        for name in (A, B, C):
            self.dev.add(name)

        def disconnect(name, state):
            if name == B:
                raise subprocess.TimeoutExpired("no raw diagnostic", 1)

        self.dev.after_write = disconnect
        self.apply("optional", status=1)
        self.assertEqual(["disabled", "disabling", "planned"],
                         [r["phase"] for r in self.read()["packages"]])
        self.dev.after_write = None
        self.verify(status=1)
        with mock.patch.dict(self.dev.packages[C], {"state": 3}):
            self.restore(status=1)
        self.restore()
        self.verify()
        self.assertEqual([(A, 3), (B, 3), (B, 0), (A, 0)], self.dev.writes)
        self.assertEqual(["restored", "restored", "untouched"],
                         [r["phase"] for r in self.read()["packages"]])

    def test_interrupted_restore_is_safe_to_repeat(self):
        self.apply()

        def lose_result(name, state):
            raise subprocess.TimeoutExpired("redacted", 1)

        self.dev.after_write = lose_result
        self.restore(status=1)
        self.assertEqual("restoring", self.read()["packages"][0]["phase"])
        self.dev.after_write = None
        self.restore()
        self.assertEqual([(AD, 3), (AD, 0)], self.dev.writes)
        self.verify()

    def test_restored_journal_cannot_reactivate_a_later_user_disable(self):
        self.apply()
        self.restore()
        self.dev.packages[AD]["state"] = 3
        self.restore(status=1)
        self.assertEqual([(AD, 3), (AD, 0)], self.dev.writes)

    def test_identity_is_checked_again_before_write(self):
        count = 0

        def swap(request):
            nonlocal count
            if request == ("shell", "getprop", "ro.serialno"):
                count += 1
                if count == 3:
                    self.dev.props["ro.serialno"] = "SIMULATED_HARDWARE_B"

        self.dev.before_call = swap
        self.apply(status=1)
        self.assertFalse(self.dev.writes)
        self.assertEqual("planned", self.read()["packages"][0]["phase"])

    def test_enabled_state_drift_after_initial_plan_prevents_first_write(self):
        def drift(request):
            if self.path.exists():
                self.dev.packages[AD]["state"] = 1

        self.dev.before_call = drift
        self.apply(status=1)
        self.assertFalse(self.dev.writes)
        self.assertEqual("planned", self.read()["packages"][0]["phase"])
        self.restore(status=1)
        self.assertFalse(self.dev.writes)

    def test_changed_backup_is_not_silently_replaced_during_a_run(self):
        def concurrent_edit(request):
            if self.path.exists():
                self.path.write_bytes(b"external change")

        self.dev.before_call = concurrent_edit
        self.apply(status=1)
        self.assertEqual(b"external change", self.path.read_bytes())
        self.assertFalse(self.dev.writes)

    def test_ota_or_foreign_package_change_between_entries_stops_the_next_write(self):
        self.dev.add(A)
        self.dev.add(B)

        def update_after_first(name, state):
            self.dev.packages[B]["version"] = "100"

        self.dev.after_write = update_after_first
        self.apply("optional", status=1)
        self.assertEqual([(A, 3)], self.dev.writes)
        self.assertEqual(["disabled", "planned"], [r["phase"] for r in self.read()["packages"]])

    def test_failed_local_commit_never_leaves_unjournaled_writes(self):
        with mock.patch.object(cli.os, "link", side_effect=OSError("simulated disk error")):
            self.apply(status=1)
        self.assertFalse(self.path.exists())
        with mock.patch.object(cli.os, "replace", side_effect=OSError("simulated disk error")):
            self.apply(status=1)
        self.assertFalse(self.dev.writes)
        self.assertEqual("planned", self.read()["packages"][0]["phase"])
        self.assertFalse(list(self.path.parent.glob(".vidda-*.tmp")))

    def test_failed_post_write_commit_leaves_an_actionable_journal(self):
        replace = os.replace
        count = 0

        def lose_final_commit(source, destination):
            nonlocal count
            count += 1
            if count == 2:
                raise OSError("simulated disk error")
            return replace(source, destination)

        with mock.patch.object(cli.os, "replace", side_effect=lose_final_commit):
            self.apply(status=1)
        self.assertEqual("disabling", self.read()["packages"][0]["phase"])
        self.restore()
        self.assertEqual([(AD, 3), (AD, 0)], self.dev.writes)

    def test_corrupt_duplicate_and_rehashed_out_of_scope_journals_fail_before_adb(self):
        self.apply()
        data = self.read()
        self.invoke.reset_mock()
        for text in ("", "{", "[]", '{"format":"x","format":"y"}',
                     self.path.read_text(encoding="utf-8").replace("disabled", "restored"),
                     "x" * (cli.MAX_JOURNAL + 1)):
            self.path.write_text(text, encoding="utf-8")
            self.restore(status=1)
        for changes in ({"package": "android"}, {"package": "com.hisense.service.ad; bad"},
                        {"before": True}, {"before": 3}, {"after": 1}, {"phase": "other"},
                        {"version": "123"}, {"extra": "untrusted"}, {"app_id": "bad"}):
            modified = json.loads(json.dumps(data))
            modified.pop("sha256")
            modified["packages"][0].update(changes)
            modified["sha256"] = cli.digest(modified)
            self.path.write_text(json.dumps(modified), encoding="utf-8")
            self.restore(status=1)
        self.assertFalse(self.invoke.called)

    def test_symlinks_are_not_read_or_replaced(self):
        self.path.parent.mkdir()
        target = self.path.parent / "other.json"
        target.write_text("unchanged", encoding="utf-8")
        try:
            self.path.symlink_to(target)
        except (OSError, NotImplementedError):
            self.skipTest("Symlink creation not permitted on this host")
        self.restore(status=1)
        self.apply(status=1)
        self.assertFalse(self.invoke.called)
        self.assertEqual("unchanged", target.read_text(encoding="utf-8"))

    def test_runtime_errors_do_not_echo_adb_stderr(self):
        self.dev.failure[("get-state",)] = "private-value " + HARDWARE
        report = self.apply(status=1)
        self.assertNotIn("private-value", report)
        self.assertNotIn(HARDWARE, report)
        self.assertNotIn(SERIAL, report)
        self.assertFalse(self.path.exists())


if __name__ == "__main__":
    unittest.main()

