#!/usr/bin/env python3
"""Vidda C3S Lite: read-only by default, narrowly scoped system-package changes.

The caller supplies the exact ADB transport. No discovery, pairing, root,
remote files, background jobs, APK installation or network requests.
Requires Python 3.9+ and a separately installed, trusted Android platform-tools.
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import hmac
import json
import os
from pathlib import Path
import re
import stat
import subprocess
import sys
import tempfile
from dataclasses import dataclass, field
from typing import Optional

FORMAT = "vidda-c3s-lite/v1"
MODEL = {
    "manufacturer": "Hisense", "model": "VL7R-S", "product": "VIDAA_TV",
    "android": "14", "sdk": "34", "user": "0",
}
BUILD = {"software": "V03.00.01R", "incremental": "07.02.70.202512281739"}
PROPS = {
    "manufacturer": "ro.product.manufacturer", "model": "ro.product.hisense.model",
    "product": "ro.product.model", "android": "ro.build.version.release",
    "sdk": "ro.build.version.sdk", "software": "ro.build.hisense.softversion",
    "incremental": "ro.build.version.incremental",
}

# Package name and Android versionCode, from a single validated firmware.
# The order is also the apply order. Restore goes in reverse. The three
# non-system observations are deliberately NOT in this write allowlist.
PROFILES = {
    "ads": {
        "com.hisense.service.ad": "2366",
    },
    "optional": {
        "com.hisense.hotelmenu": "42800000",
        "com.hisense.demonstrate": "478010011",
        "com.meetingroom": "107000030",
        "com.speech.enchatroom": "107830110",
        "com.hispeech.ai.area": "207890080",
        "com.hisense.aiot": "304031030",
        "com.vt.ambiencelife": "106000430",
        "com.hisense.tv.weather": "217000010",
        "com.hisense.logupload": "3301002",
        "com.hisense.service.message": "964",
        "com.hisense.platformreport": "101000140",
    },
    "voice": {
        "com.aispeech.dui.dds.tvassistant": "96550324",
        "com.keylab.speech.core.vidaa": "217910110",
        "com.keylab.speech.view.vidaa": "505040052",
    },
}
OBSERVE_ONLY = ("com.hisense.widget.pro", "com.ju.tv.audio", "com.jamdeo.calendar")
NOTES = {
    "ads": "Vendor ads only. Test casting, wake and playback. In-app ads may remain.",
    "optional": "Turns off optional vendor features. Check the package table before applying.",
    "voice": ("Disables the vendor speech stack, including remote voice functions. Android "
              "may revoke accessibility grants or disconnect services. Restore only resets "
              "package states. Check accessibility in Settings yourself."),
}
STATE = {0: "default", 1: "enabled", 2: "disabled", 3: "disabled-user", 4: "disabled-until-used"}
PHASES = ("planned", "disabling", "disabled", "restoring", "restored", "untouched")
MAX_JOURNAL = 64 * 1024


class Refused(Exception):
    """Safe, user-facing error. Never attach raw command output."""


def require(ok, message):
    if not ok:
        raise Refused(message)


class Adb:
    """No host shell. All remote commands use fixed words and known package IDs."""

    timeout_seconds = 25

    def __init__(self, serial: str, executable: str):
        require(re.fullmatch(r"[A-Za-z0-9\[][A-Za-z0-9.:_%+\[\]-]{0,253}", serial),
                "Invalid -s transport. Use one exact authorized ADB serial.")
        require(executable and not executable.lower().endswith((".cmd", ".bat")),
                "Supply the native adb executable.")
        self._prefix = [executable, "-s", serial]

    def run(self, *args: str) -> str:
        try:
            result = subprocess.run(
                self._prefix + list(args), stdin=subprocess.DEVNULL,
                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=self.timeout_seconds,
                shell=False, check=False,
            )
        except subprocess.TimeoutExpired:
            raise Refused("ADB timed out. A pending change may have completed. Check the journal.") from None
        except OSError:
            raise Refused("Cannot start ADB. Check --adb and the platform-tools installation.") from None
        require(result.returncode == 0,
                "ADB failed. Check the target, authorization and connection. No raw logs printed.")
        return result.stdout.decode("utf-8", errors="replace").replace("\r", "").strip("\n")

    def shell(self, *args: str) -> str:
        return self.run("shell", *args)


@dataclass(frozen=True)
class Device:
    public: dict
    hardware_id: str = field(repr=False)

    @property
    def known_build(self) -> bool:
        return all(self.public[k] == v for k, v in BUILD.items())

    def binding(self, created: str) -> dict:
        # The time makes the digest specific to one backup, not a stable public ID.
        scoped = (FORMAT + "\0" + created + "\0" + self.hardware_id).encode()
        return {**self.public, "binding": hashlib.sha256(scoped).hexdigest()}


def identify(adb: Adb) -> Device:
    require(adb.run("get-state").strip() == "device", "Target is not an authorized online device.")
    fields = {key: adb.shell("getprop", prop).strip() for key, prop in PROPS.items()}
    fields["user"] = adb.shell("am", "get-current-user").strip()
    for key, expected in MODEL.items():
        require(fields[key] == expected, "Unsupported target: expected " + key + "=" + expected + ".")
    raw = adb.shell("getprop", "ro.serialno").strip()
    require(re.fullmatch(r"[A-Za-z0-9._:-]{4,128}", raw)
            and raw.lower() not in ("unknown", "none", "null", "0123456789abcdef", "undefined")
            and len(set(raw)) > 1, "Missing or placeholder hardware serial. Stop.")
    return Device(fields, raw)


def check_binding(adb: Adb, data: dict):
    device = identify(adb)
    require(device.known_build, "Unvalidated firmware. Writes and journal operations are blocked.")
    require(device.binding(data["created_utc"]) == data["device"],
            "Device identity, build or current user differs from the backup.")


@dataclass(frozen=True)
class Inventory:
    system: set
    third_party: set
    enabled: set
    disabled: set

    @classmethod
    def read(cls, adb: Adb) -> "Inventory":
        def packages(flag):
            lines = adb.shell("pm", "list", "packages", flag, "--user", "0").splitlines()
            names = set()
            for line in lines:
                parsed = re.fullmatch(r"package:([A-Za-z0-9_.]+)\s*", line)
                require(parsed, "Unrecognized package-manager listing. Stop.")
                names.add(parsed[1])
            return names

        result = cls(*(packages(flag) for flag in ("-s", "-3", "-e", "-d")))
        require("android" in result.system and "android" in result.enabled,
                "Incomplete Android package inventory.")
        require(not result.system & result.third_party and not result.enabled & result.disabled
                and (result.system | result.third_party) == (result.enabled | result.disabled),
                "Incomplete or changing package inventory. Wait for updates to finish.")
        return result


@dataclass(frozen=True)
class Package:
    version: str
    enabled: int
    app_id: str
    blocked: str = ""


def parse_package(pkg: str, text: str) -> Package:
    # Updated system APKs may also have an older factory copy under Hidden
    # system packages. Only the active block and user 0 are authoritative.
    parts = re.split(r"(?m)^Packages:\s*$", text, maxsplit=1)
    require(len(parts) == 2, "No active Packages section for " + pkg)
    active = re.split(r"(?m)^\S[^\n]*:\s*$", parts[1], maxsplit=1)[0]
    blocks = re.split(r"(?m)^[ \t]{2}Package \[([\w.]+)\][^\n]*$", active)
    records = [body for name, body in zip(blocks[1::2], blocks[2::2]) if name == pkg]
    require(len(records) == 1, "No unique active record for " + pkg)
    body = records[0]

    def one(pattern: str, label: str) -> str:
        values = re.findall(pattern, body, re.MULTILINE)
        require(len(values) == 1, "Missing or ambiguous " + label + " for " + pkg)
        return values[0]

    version = one(r"^    versionCode=(\d+)\b", "versionCode")
    app_id = one(r"^    appId=(\d+)\b", "appId")
    flags = one(r"^    flags=\[([^\]\n]*)\]", "flags").split()
    user = one(r"^    User 0:[ \t]+([^\n]+)$", "user 0")
    keys = {}
    for key in ("installed", "hidden", "suspended", "enabled"):
        matches = re.findall(r"(?:^|\s)" + key + r"=(\S+)", user)
        require(len(matches) == 1, "Missing or ambiguous " + key + " for " + pkg)
        keys[key] = matches[0]
    require(keys["enabled"] in ("0", "1", "2", "3", "4"), "Unknown enabled state for " + pkg)
    reason = ""
    if "SYSTEM" not in flags or "PERSISTENT" in flags:
        reason = "not a regular system package"
    elif keys["installed"] != "true" or keys["hidden"] != "false" or keys["suspended"] != "false":
        reason = "not installed, hidden or suspended"
    return Package(version, int(keys["enabled"]), app_id, reason)


def inspect_package(adb: Adb, inventory: Inventory, profile: str, pkg: str):
    allow = PROFILES[profile]
    require(pkg in allow, "Package is outside the selected profile.")
    if pkg in inventory.third_party:
        return None, "non-system"
    if pkg not in inventory.system:
        return None, "absent from system list"
    info = parse_package(pkg, adb.shell("dumpsys", "package", pkg))
    if info.blocked:
        return info, info.blocked
    if info.version != allow[pkg]:
        return info, "untested versionCode"
    if info.enabled in (2, 3, 4):
        require(pkg in inventory.disabled, "Disabled-state mismatch for " + pkg)
    elif pkg not in inventory.enabled:
        return info, "not currently enabled by Android"
    return info, ""


def context_sets(adb: Adb):
    # Advisory only. These diagnostics never decide eligibility.
    def receivers(actions):
        result = set()
        try:
            for action in actions:
                raw = adb.shell("cmd", "package", "query-receivers", "--components",
                                "--user", "0", "-a", action)
                if not raw.strip() or raw.strip() == "No receivers found":
                    continue
                found = re.findall(r"(?m)(?:^|\s)([\w.]+)/[\w.$]+", raw)
                if not found:
                    return None
                result.update(found)
        except Refused:
            return None
        return result

    try:
        lines = adb.shell("ps", "-A", "-o", "NAME").splitlines()
        processes = ({s.strip().split(":", 1)[0] for s in lines[1:]}
                     if lines and lines[0].strip() == "NAME" else None)
    except Refused:
        processes = None
    return (
        receivers(("android.intent.action.BOOT_COMPLETED", "android.intent.action.LOCKED_BOOT_COMPLETED",
                   "android.intent.action.HISENSE_BOOT_COMPLETED")),
        receivers(("com.hisense.intent.FAKE_WAKEUP",)),
        processes,
    )


def scan(adb: Adb, device: Device, profile: Optional[str]) -> list:
    inventory = Inventory.read(adb)
    print("Hisense VL7R-S / VIDAA_TV / Android 14 SDK 34 / user 0")
    if device.known_build:
        print("Known build:", BUILD["software"], BUILD["incremental"])
    else:
        print("READ ONLY: firmware differs from the validated build.")
    print("Installed inventory: system=%d third_party=%d disabled=%d" %
          (len(inventory.system), len(inventory.third_party), len(inventory.disabled)))
    context = context_sets(adb) if profile is None else None
    if context:
        print("B/W/P = boot receiver / vendor wake receiver / process snapshot. ? = unavailable.")
    plan = []
    for name in ([profile] if profile else PROFILES):
        print("\n[" + name + "]", NOTES[name])
        for pkg in PROFILES[name]:
            info, reason = inspect_package(adb, inventory, name, pkg)
            desc = ""
            if info is not None:
                desc = " v" + info.version + " state=" + STATE[info.enabled]
                if not reason and info.enabled not in (0, 1):
                    reason = "already disabled; leave unchanged"
            if not reason and not device.known_build:
                reason = "firmware not validated"
            hints = ""
            if context:
                hints = " " + "/".join("?" if s is None else ("Y" if pkg in s else "-") for s in context)
            print(("SKIP" if reason else "PLAN") + hints, pkg + desc, reason)
            if not reason:
                plan.append({"package": pkg, "version": info.version, "app_id": info.app_id,
                             "before": info.enabled, "after": 3, "phase": "planned"})
    if profile is None:
        print("\nObservation only. These were not classified as system apps in the reference inventory:")
        for pkg in OBSERVE_ONLY:
            print("EXCLUDED", pkg, "present" if pkg in inventory.system | inventory.third_party else "absent")
    print("Eligible:", len(plan))
    return plan


def stamp() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%fZ")


def digest(data: dict) -> str:
    raw = json.dumps(data, separators=(",", ":"), sort_keys=True, ensure_ascii=True, allow_nan=False)
    return hashlib.sha256(raw.encode("ascii")).hexdigest()


def unique_keys(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, "Duplicate journal field.")
        result[key] = value
    return result


def validate(data: dict) -> None:
    require(type(data) is dict and set(data) == {"format", "created_utc", "profile", "device", "packages"}
            and data["format"] == FORMAT, "Unsupported journal format.")
    profile = data["profile"]
    require(type(profile) is str and profile in PROFILES, "Unknown journal profile.")
    require(type(data["created_utc"]) is str
            and re.fullmatch(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{6}Z", data["created_utc"]),
            "Invalid journal timestamp.")
    device = data["device"]
    require(type(device) is dict and isinstance(device.get("binding"), str)
            and re.fullmatch("[0-9a-f]{64}", device["binding"])
            and device == {**MODEL, **BUILD, "binding": device["binding"]},
            "Unrecognized hardware or firmware in journal.")
    allowed = list(PROFILES[profile])
    records = data["packages"]
    require(type(records) is list and 1 <= len(records) <= len(allowed), "Invalid journal entry count.")
    previous = -1
    for entry in records:
        require(type(entry) is dict and set(entry) == {"package", "version", "app_id", "before", "after", "phase"},
                "Invalid journal entry.")
        pkg = entry["package"]
        require(type(pkg) is str and pkg in allowed and allowed.index(pkg) > previous,
                "Unlisted, repeated or reordered package in journal.")
        previous = allowed.index(pkg)
        require(entry["version"] == PROFILES[profile][pkg]
                and type(entry["app_id"]) is str and re.fullmatch("[0-9]{1,9}", entry["app_id"]),
                "Unrecognized package version or app ID.")
        require(type(entry["before"]) is int and entry["before"] in (0, 1)
                and type(entry["after"]) is int and entry["after"] == 3 and entry["phase"] in PHASES,
                "Invalid package state or journal phase.")


class Journal:
    """Private, checksummed write-ahead journal. The checksum is not a signature."""

    validate = staticmethod(validate)

    def __init__(self, path: Path):
        require(path.suffix.lower() == ".json", "Use a local .json backup path.")
        self.path = path
        self.last = None
        self.data = {}

    def require_new(self):
        require(not os.path.lexists(self.path), "Backup already exists. Use a new file per run.")

    def _read_bytes(self) -> bytes:
        meta = self.path.lstat()
        require(stat.S_ISREG(meta.st_mode) and 0 < meta.st_size <= MAX_JOURNAL,
                "Backup must be a small, regular JSON file, not a link.")
        with self.path.open("rb") as file:
            raw = file.read(MAX_JOURNAL + 1)
        require(len(raw) == meta.st_size, "Backup size changed while reading.")
        return raw

    def load(self):
        raw = self._read_bytes()
        try:
            data = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_keys)
            require(type(data) is dict, "Invalid journal.")
            check = data.pop("sha256", None)
            require(type(check) is str and re.fullmatch("[0-9a-f]{64}", check)
                    and hmac.compare_digest(check, digest(data)), "Journal checksum mismatch.")
        except (ValueError, RecursionError, TypeError):
            raise Refused("Invalid backup JSON. Do not edit the backup.") from None
        self.validate(data)
        self.data = data
        self.last = hashlib.sha256(raw).digest()

    def create(self, device: Device, profile: str, records: list):
        self.require_new()
        created = stamp()
        self.data = {"format": FORMAT, "created_utc": created, "device": device.binding(created),
                     "profile": profile, "packages": records}
        self.save()

    def unchanged(self):
        require(self.last is not None and hashlib.sha256(self._read_bytes()).digest() == self.last,
                "Backup changed elsewhere. Stop and inspect it before continuing.")

    def save(self):
        self.validate(self.data)
        block = {**self.data, "sha256": digest(self.data)}
        raw = (json.dumps(block, indent=2, ensure_ascii=True, sort_keys=True) + "\n").encode("ascii")
        parent = self.path.parent
        parent.mkdir(parents=True, mode=0o700, exist_ok=True)
        fd, temp = tempfile.mkstemp(prefix=".vidda-", suffix=".tmp", dir=parent)
        try:
            with os.fdopen(fd, "wb") as file:
                file.write(raw)
                file.flush()
                os.fsync(file.fileno())
            if self.last is None:
                # Atomic publication with no overwrite, even if another process
                # creates a same-name file after the initial existence check.
                os.link(temp, self.path)
            else:
                self.unchanged()
                os.replace(temp, self.path)
            self.last = hashlib.sha256(raw).digest()
            if os.name == "posix":
                dfd = os.open(parent, os.O_RDONLY)
                try:
                    os.fsync(dfd)
                finally:
                    os.close(dfd)
        finally:
            Path(temp).unlink(missing_ok=True)

    def mark(self, entry: dict, phase: str):
        entry["phase"] = phase
        self.save()


def current(adb: Adb, journal: Journal, entry: dict, inventory=None) -> int:
    pkg = entry["package"]
    inv = inventory or Inventory.read(adb)
    info, reason = inspect_package(adb, inv, journal.data["profile"], pkg)
    require(not reason, "Blocked: " + pkg + " (" + reason + ").")
    require(info.version == entry["version"] and info.app_id == entry["app_id"],
            "Package identity or version changed: " + pkg)
    return info.enabled


def checkpoint(adb: Adb, journal: Journal, entry: dict, expected: int):
    journal.unchanged()
    actual = current(adb, journal, entry)
    require(actual == expected, "Unexpected enabled state for " + entry["package"] +
            ": expected " + STATE[expected] + ", got " + STATE[actual] + ". Stop.")
    check_binding(adb, journal.data)


def mutate(adb: Adb, journal: Journal, entry: dict, restore: bool):
    """The only location that writes device state. No arbitrary shell commands."""
    pkg = entry["package"]
    before, after = entry["before"], entry["after"]
    src, dst = (after, before) if restore else (before, after)
    command = {0: "default-state", 1: "enable", 3: "disable-user"}[dst]
    checkpoint(adb, journal, entry, src)
    journal.mark(entry, "restoring" if restore else "disabling")
    adb.shell("pm", command, "--user", "0", pkg)
    # ADB can report success while a vendor policy rejected the operation.
    checkpoint(adb, journal, entry, dst)
    journal.mark(entry, "restored" if restore else "disabled")
    print("CONFIRMED", pkg, STATE[src], "->", STATE[dst])


def verify(adb: Adb, journal: Journal):
    check_binding(adb, journal.data)
    inv = Inventory.read(adb)
    clean = True
    for entry in journal.data["packages"]:
        phase = entry["phase"]
        actual = current(adb, journal, entry, inv)
        expected = entry["after"] if phase == "disabled" else entry["before"]
        ok = phase in ("disabled", "restored", "untouched") and actual == expected
        clean = clean and ok
        print("OK" if ok else "CHECK", entry["package"], phase, "actual=" + STATE[actual])
    check_binding(adb, journal.data)
    journal.unchanged()
    require(clean, "Pending or different state. Preview restore using the same backup.")


def restore(adb: Adb, journal: Journal, apply: bool):
    check_binding(adb, journal.data)
    print(NOTES[journal.data["profile"]])
    inv = Inventory.read(adb)
    prepared = []
    for entry in reversed(journal.data["packages"]):
        pkg, phase = entry["package"], entry["phase"]
        actual = current(adb, journal, entry, inv)
        if actual == entry["before"]:
            print("NO CHANGE", pkg, STATE[actual])
        else:
            require(actual == entry["after"] and phase in ("disabled", "disabling", "restoring"),
                    "Cannot safely restore " + pkg + ". Current state or journal phase conflicts.")
            print("RESTORE", pkg, STATE[actual], "->", STATE[entry["before"]], "(" + phase + ")")
        prepared.append((entry, actual))

    # Do not restore any package if another entry failed the full preflight.
    check_binding(adb, journal.data)
    journal.unchanged()
    if not apply:
        print("DRY RUN. No changes. Add --apply to perform the listed restore.")
        return
    for entry, actual in prepared:
        if actual == entry["after"]:
            mutate(adb, journal, entry, restore=True)
        elif entry["phase"] not in ("restored", "untouched"):
            checkpoint(adb, journal, entry, actual)
            phase = "untouched" if entry["phase"] in ("planned", "disabling") else "restored"
            journal.mark(entry, phase)
    verify(adb, journal)


class Once(argparse.Action):
    def __call__(self, parser, namespace, values, option_string=None):
        if getattr(namespace, self.dest, None) is not None:
            parser.error("Specify " + self.dest + " only once.")
        setattr(namespace, self.dest, values)


def arguments(argv):
    parser = argparse.ArgumentParser(
        description="Vidda C3S Lite | user 0 only | read-only unless --apply is explicit",
        allow_abbrev=False,
    )
    parser.add_argument("-s", required=True, metavar="SERIAL", dest="serial", action=Once,
                        help="Exact authorized ADB transport from adb devices (required).")
    parser.add_argument("--adb", metavar="PATH", action=Once, help="Path to the native adb executable.")
    subs = parser.add_subparsers(dest="command")
    subs.add_parser("inspect", help="Read-only inspection (default).", allow_abbrev=False)
    plan = subs.add_parser("plan", help="Preview one profile or explicitly apply it.", allow_abbrev=False)
    plan.add_argument("--profile", required=True, choices=tuple(PROFILES), action=Once)
    plan.add_argument("--apply", action="store_true", help="Disable eligible packages. Requires --backup.")
    plan.add_argument("--backup", type=Path, action=Once, metavar="NEW.json", help="New private journal.")
    for command in ("verify", "restore"):
        sub = subs.add_parser(command, allow_abbrev=False,
                              help="Check a journal." if command == "verify" else "Preview or perform a restore.")
        sub.add_argument("--backup", type=Path, action=Once, required=True, metavar="FILE.json")
        if command == "restore":
            sub.add_argument("--apply", action="store_true", help="Restore only changes tracked by this journal.")
    args = parser.parse_args(argv)
    if args.command == "plan" and args.apply != (args.backup is not None):
        parser.error("For plan, use --apply and --backup NEW.json together, or omit both.")
    return args


def execute(args):
    adb = Adb(args.serial, args.adb or "adb")
    if args.command in ("restore", "verify"):
        journal = Journal(args.backup)
        journal.load()
        if args.command == "verify":
            verify(adb, journal)
        else:
            restore(adb, journal, args.apply)
        return
    if args.command != "plan":
        scan(adb, identify(adb), None)
        print("READ ONLY. No changes.")
        return
    journal = Journal(args.backup) if args.apply else None
    if journal:
        journal.require_new()
    device = identify(adb)
    if args.apply:
        require(device.known_build, "Unvalidated firmware. Only inspect and dry-run are available.")
    records = scan(adb, device, args.profile)
    if not args.apply:
        print("DRY RUN. No changes. Add --apply --backup NEW.json to apply this profile.")
        return
    if not records:
        print("Nothing eligible. No backup created or device setting changed.")
        return
    require(identify(adb) == device, "Device changed during inspection.")
    journal.create(device, args.profile, records)
    print("Private journal committed before the first change. Retain this file for restore.")
    for entry in records:
        mutate(adb, journal, entry, restore=False)
    verify(adb, journal)


def main(argv=None):
    args = arguments(argv)
    try:
        execute(args)
        return 0
    except Refused as error:
        print("STOP:", error, file=sys.stderr)
    except OSError:
        print("STOP: Cannot read or atomically save the journal. Use a private, local filesystem "
              "with hard-link and rename support. Check space, permissions and file existence.", file=sys.stderr)
    except KeyboardInterrupt:
        print("Stopped. Treat any in-flight change as unresolved.", file=sys.stderr)
        return 130
    if getattr(args, "apply", False):
        print("If this run created or used a journal, keep it and preview restore before retrying.",
              file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())

