#!/usr/bin/env python3
"""Deploy a pinned C3S release to one already-authorized target. Python 3.9+."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
import urllib.request

from vidda_lite import Adb, Journal, Once, Refused, identify, require, stamp, unique_keys

ROOT = Path(__file__).resolve().parents[1]
VERSION = "1.0.2"
BASE = "https://github.com/markyue/vidda-c3s-guide/releases/download/v" + VERSION + "/"
CACHE = Path.home() / ".cache" / "vidda-c3s-guide" / VERSION
MANIFEST = ROOT / "release" / VERSION / "manifest.json"
CERT = "878c72e9aca3b2960f1d22564655f6fcdbd3dd532ea70d3c38da21dadeedd40b"
WEATHER, LIVE, HOME = APPS = tuple("tv.c3s.guide." + x for x in ("weather", "live", "home"))
LAUNCHER = HOME + "/.Home"
INBOX = "/sdcard/Android/data/" + LIVE + "/files"
FORMAT = "vidda-guide/install/" + VERSION
COMPONENT = re.compile(r"[A-Za-z][A-Za-z0-9_.]*/\.?[A-Za-z][A-Za-z0-9_.]*")
HEX = re.compile("[0-9a-f]{64}")
# This firmware's boot path asks persist.vt.use_home_pkg which package to show as HOME
# right after power-on. The HOME role alone is not enough: without the property the
# vendor launcher still appears first after every reboot. Record the original value
# and restore it on rollback.
BOOT_PROP = "persist.vt.use_home_pkg"
PKG_VALUE = re.compile(r"(?:[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)*)?")


def manifest():
    data = json.loads(MANIFEST.read_text(encoding="utf-8"), object_pairs_hook=unique_keys)
    require(data["version"] == VERSION and data["certificateSha256"] == CERT and
            data["versionCode"] == 10002 and len(data["apks"]) == 3, "Unexpected release.")
    entries = {e["package"]: e for e in data["apks"]}
    require(set(entries) == set(APPS), "Release app set differs.")
    for pkg, e in entries.items():
        label = pkg.rsplit(".", 1)[-1].title()
        require(e["file"] == "C3S-" + label + "-" + VERSION + ".apk" and
                1024 < e["bytes"] < 16 * 1024 * 1024 and HEX.fullmatch(e["sha256"]),
                "Invalid release manifest.")
    return entries


def sha(data):
    return hashlib.sha256(data).hexdigest()


def check_file(f, e):
    require(f.is_file() and not f.is_symlink() and f.stat().st_size == e["bytes"]
            and sha(f.read_bytes()) == e["sha256"], "Missing or changed APK: " + e["file"])


class ReleaseRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        target = urllib.parse.urlsplit(newurl)
        require(target.scheme == "https" and target.netloc in
                {"github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"},
                "Unexpected release redirect.")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def fetch(folder):
    folder.mkdir(exist_ok=True, mode=0o700, parents=True)
    client = urllib.request.build_opener(ReleaseRedirect())
    for e in manifest().values():
        dest = folder / e["file"]
        if not os.path.lexists(dest):
            with client.open(BASE + e["file"], timeout=40) as reply:
                body = reply.read(e["bytes"] + 1)
            require(len(body) == e["bytes"] and sha(body) == e["sha256"], "Download digest mismatch.")
            with tempfile.NamedTemporaryFile(dir=folder, delete=False) as tmp:
                staged = Path(tmp.name)
                tmp.write(body)
            try:
                os.link(staged, dest)  # Never replace an existing file.
            finally:
                staged.unlink(missing_ok=True)
        check_file(dest, e)
        print("SHA-256 OK", e["file"])


def component(word):
    require(type(word) is str and COMPONENT.fullmatch(word)
            and not word.startswith("android/") and "ResolverActivity" not in word,
            "Cannot identify a single usable HOME. Select the existing launcher on the TV first.")
    pkg, name = word.split("/")
    return pkg + "/" + (name[len(pkg):] if name.startswith(pkg + ".") else name)


def resolve(adb):
    answer = adb.shell("cmd", "package", "resolve-activity", "--brief", "--user", "0",
                       "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    return component(answer.strip().splitlines()[-1] if answer.strip() else "")


def idle(adb):
    text = adb.shell("dumpsys", "media_session")
    require(re.search(r"Media Session|MediaSession|Sessions Stack|active sessions", text, re.I),
            "Playback state unavailable. Leave playback and verify locally.")
    for line in text.splitlines():
        if "PlaybackState" in line and "state=" in line.split("PlaybackState", 1)[1]:
            state = re.search(r"\bstate=\s*(\w+)", line.split("PlaybackState", 1)[1])
            require(state and state[1] in {"0", "1", "2", "NONE", "STOPPED", "PAUSED"},
                    "Playback may be active. Stop playback before changing the device.")


def packages(adb):
    result = {}
    for flag in ("-u", "-e"):
        names = {l[8:].strip() for l in adb.shell("pm", "list", "packages", flag, "--user", "0").splitlines()
                 if l.startswith("package:")}
        require("android" in names, "Cannot read package inventory.")
        result[flag] = names
    require(result["-e"].issubset(result["-u"]), "Package inventory changed.")
    return result["-u"], result["-e"]


def installed(adb, pkg, e, inventory=None):
    known, enabled = inventory or packages(adb)
    if pkg not in known:
        return False
    require(pkg in enabled, "Disabled or retained package. No replacement: " + pkg)
    result = adb.shell("pm", "path", "--user", "0", pkg).strip()
    # Paths come from Android. Never pass an unvalidated device string back into a shell.
    require(re.fullmatch(r"package:/data/app/[A-Za-z0-9_~+=./-]+/base\.apk", result)
            and ".." not in result, "Unsupported split or system installation: " + pkg)
    output = adb.shell("sha256sum", result[8:]).split()
    require(output and output[0] == e["sha256"], "Different APK present. No overwrite: " + pkg)
    return True


def snapshot(adb, entries):
    current = packages(adb)
    return {pkg: installed(adb, pkg, entries[pkg], current) for pkg in APPS}


def boot_home(adb):
    value = adb.shell("getprop", BOOT_PROP).strip()
    require(len(value) <= 128 and PKG_VALUE.fullmatch(value), "Unexpected boot HOME property.")
    return value


def set_boot_home(adb, value):
    require(PKG_VALUE.fullmatch(value) and len(value) <= 128, "Invalid boot HOME value.")
    try:
        # adb shell joins words for the device shell; an empty value must be quoted.
        adb.shell("setprop", BOOT_PROP, value if value else '""')
    except Refused:
        raise Refused("Boot HOME property not accepted. HOME role is unchanged by this step; "
                      "the vendor launcher may still appear first after a reboot.") from None
    require(boot_home(adb) == value, "Boot HOME property not confirmed. Check on the TV.")


def private_file(path):
    path = path.expanduser()
    require(not path.resolve().is_relative_to(ROOT), "Keep private files outside the project.")
    return path


class InstallLog(Journal):
    @staticmethod
    def validate(d):
        require(type(d) is dict and set(d) == {"format", "created_utc", "device", "home", "boot", "switch", "apps"}
                and type(d["boot"]) is str and PKG_VALUE.fullmatch(d["boot"]) and len(d["boot"]) <= 128
                and d["format"] == FORMAT and type(d["created_utc"]) is str and type(d["device"]) is dict
                and d["switch"] in ("original", "changing", "selected", "restoring", "restored")
                and type(d["apps"]) is dict and set(d["apps"]) == set(APPS)
                and all(v in ("present", "absent", "installing", "installed", "removing", "removed")
                        for v in d["apps"].values()), "Invalid installation journal.")
        require(component(d["home"]) == d["home"], "Invalid original HOME.")

    def begin(self, device, home, boot, present):
        self.require_new()
        created = stamp()
        self.data = {"format": FORMAT, "created_utc": created, "device": device.binding(created),
                     "home": home, "boot": boot, "switch": "original",
                     "apps": {p: "present" if present[p] else "absent" for p in APPS}}
        self.save()

    def check(self, device):
        self.unchanged()
        require(device.binding(self.data["created_utc"]) == self.data["device"],
                "Target, firmware, user or journal changed. No write.")

    def phase(self, value, pkg=None):
        if pkg is None:
            self.data["switch"] = value
        else:
            self.data["apps"][pkg] = value
        self.save()


def install(adb, device, entries, args):
    for e in entries.values():
        check_file(args.cache / e["file"], e)
    old = resolve(adb)
    boot = boot_home(adb)
    present = snapshot(adb, entries)
    for p in APPS:
        print("KEEP" if present[p] else "INSTALL", p)
    if not args.apply:
        print("Preview only. Default HOME and accessibility stay unchanged.")
        return
    require(args.state is not None, "Supply --state with a new private .json path.")
    idle(adb)
    log = InstallLog(private_file(args.state))
    log.begin(device, old, boot, present)
    for pkg in APPS:
        if present[pkg]:
            continue
        log.check(identify(adb))
        require(not installed(adb, pkg, entries[pkg]), "App appeared during installation.")
        apk = args.cache / entries[pkg]["file"]
        check_file(apk, entries[pkg])
        log.phase("installing", pkg)
        result = adb.run("install", "--user", "0", str(apk.resolve()))
        require("Success" in result.splitlines() and installed(adb, pkg, entries[pkg]),
                "Installation incomplete. Check the TV and preview restore.")
        log.phase("installed", pkg)
    require(all(snapshot(adb, entries).values()) and resolve(adb) == old,
            "Recheck app and HOME state before continuing.")
    print("Three APKs verified on target. Default HOME unchanged.")


def foreground(adb):
    text = adb.shell("dumpsys", "activity", "activities")
    return any(("ResumedActivity" in l or "topResumedActivity" in l or "mFocusedApp" in l)
               and re.search(r"tv\.c3s\.guide\.home/(?:tv\.c3s\.guide\.home)?\.Home\b", l)
               for l in text.splitlines())


def await_home(adb, target):
    for _ in range(12):
        if resolve(adb) == target:
            return
        time.sleep(.3)
    raise Refused("HOME change not confirmed. Keep both launchers and inspect on the TV.")


def set_home(adb, log, target, restoring):
    log.check(identify(adb))
    require(target == (log.data["home"] if restoring else LAUNCHER), "Unexpected destination.")
    log.phase("restoring" if restoring else "changing")
    result = adb.shell("cmd", "package", "set-home-activity", "--user", "0", target)
    require("Success" in result, "HOME change rejected. Keep both launchers.")
    await_home(adb, target)
    log.phase("restored" if restoring else "selected")


def select_boot_home(adb, log):
    """Point the firmware's power-on HOME at the community launcher (idempotent)."""
    log.check(identify(adb))
    require(resolve(adb) == LAUNCHER, "Select the community HOME first.")
    if boot_home(adb) != HOME:
        set_boot_home(adb, HOME)
    print("Boot HOME confirmed: the community launcher starts first after a reboot.")


def restore_boot_home(adb, log):
    """Put the recorded original value back if this deployment changed it."""
    original = log.data["boot"]
    if boot_home(adb) == HOME and original != HOME:
        log.check(identify(adb))
        set_boot_home(adb, original)
        print("Original boot HOME property restored.")


def configure(adb, device, entries, args):
    log = InstallLog(private_file(args.state))
    log.load()
    log.check(device)
    old, change = log.data["home"], log.data["switch"]
    current = resolve(adb)
    require(current in {old, LAUNCHER}, "Another launcher is active. Leave it unchanged.")
    present = snapshot(adb, entries)
    if args.command == "restore":
        switch = old != current
        require(not switch or change in ("changing", "selected", "restoring"),
                "HOME changed outside this deployment. Choose the original HOME on the TV first.")
        if switch:
            print("RESTORE original HOME first")
        if boot_home(adb) == HOME and log.data["boot"] != HOME:
            print("RESTORE original boot HOME property")
        owned = [p for p in reversed(APPS) if log.data["apps"][p] in ("installed", "installing", "removing")
                 and present[p]]
        for p in owned:
            print("REMOVE and delete local data" if args.remove_new else "KEEP", p)
        if not args.apply:
            print("Preview only.")
            return
        idle(adb)
        if switch:
            require(old.split("/")[0] in packages(adb)[1], "Original HOME not enabled.")
            set_home(adb, log, old, True)
        restore_boot_home(adb, log)
        if args.remove_new:
            for pkg in owned:
                log.check(identify(adb))
                require(resolve(adb) == old and not old.startswith(pkg + "/")
                        and installed(adb, pkg, entries[pkg]), "Unsafe uninstall. No change.")
                log.phase("removing", pkg)
                output = adb.shell("pm", "uninstall", "--user", "0", pkg)
                require("Success" in output.splitlines() and pkg not in packages(adb)[1],
                        "Uninstall unconfirmed. Check the target.")
                log.phase("removed", pkg)
        require(resolve(adb) == old, "Original HOME not confirmed.")
        print("Original HOME verified.")
        return
    require(all(present.values()), "All three verified apps are required.")
    if args.command == "verify":
        require(current == (LAUNCHER if change == "selected" else old)
                and change not in ("changing", "restoring"), "HOME differs from the journal.")
        if current == LAUNCHER:
            require(boot_home(adb) == HOME, "Boot HOME property differs. Run home --apply again.")
        print("All three APK digests match. HOME verified:", "community" if current == LAUNCHER else "original")
        return
    if not args.apply:
        print("Preview only.", "Open launcher for testing." if args.command == "preview" else "Select HOME.")
        return
    idle(adb)
    if args.command == "preview":
        result = adb.shell("am", "start", "-W", "--user", "0", "-n", LAUNCHER)
        require("Error:" not in result and foreground(adb) and resolve(adb) == current,
                "Preview not confirmed. Do not switch HOME.")
        print("Launcher foreground confirmed. Check remote keys before selecting HOME.")
    else:
        if current != LAUNCHER:
            require(foreground(adb), "Open and test the preview first.")
            set_home(adb, log, LAUNCHER, False)
            print("Default HOME confirmed. Test HOME and BACK on the remote.")
        select_boot_home(adb, log)


def stage(adb, entries, args):
    require(installed(adb, LIVE, entries[LIVE]), "Install the verified player first.")
    source = private_file(args.file)
    require(source.is_file() and not source.is_symlink() and 0 < source.stat().st_size <= 1048576,
            "Supply a local playlist up to 1 MiB.")
    raw = source.read_bytes()
    text = raw.decode("utf-8-sig")
    require(len(raw) <= 1048576 and "#EXT-X-" not in text and
            re.search(r"(?im)(?:^|,)[ \t]*https?://", text), "Expected a UTF-8 M3U or TXT channel list.")
    if not args.apply:
        print("Preview only. Will send a local copy to the verified app, with no URL output.")
        return
    dest = INBOX + "/incoming.m3u"
    part = INBOX + "/incoming.part"
    adb.shell("mkdir", "-p", INBOX)
    files = adb.shell("ls", "-A", INBOX).splitlines()
    require(not {"incoming.part", "incoming.m3u"}.intersection(files), "A transfer is pending. Inspect it locally.")
    try:
        adb.run("push", str(source.resolve()), part)
        result = adb.shell("sha256sum", part).split()
        require(result and result[0] == sha(raw), "Transfer mismatch.")
        adb.shell("mv", "-n", part, dest)
        result = adb.shell("sha256sum", dest).split()
        require(result and result[0] == sha(raw), "Staging unconfirmed.")
    finally:
        adb.shell("rm", "-f", part)
    print("Staged only. Select 读取电脑传入的清单 in the player. No playback was started.")


def arguments(argv):
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("-s", dest="serial", action=Once, help="One authorized ADB target")
    parser.add_argument("--adb", action=Once, help="Native ADB executable")
    parser.add_argument("--cache", type=Path, action=Once, help="Directory containing the three release APKs")
    sub = parser.add_subparsers(dest="command", required=True)
    for cmd in ("fetch", "inspect", "install", "preview", "home", "verify", "stage", "restore"):
        p = sub.add_parser(cmd, allow_abbrev=False)
        if cmd in ("install", "preview", "home", "verify", "restore"):
            p.add_argument("--state", type=Path, action=Once, required=cmd != "install")
        if cmd in ("install", "preview", "home", "stage", "restore"):
            p.add_argument("--apply", action="store_true", help="Perform the reviewed change")
        if cmd == "stage":
            p.add_argument("--file", type=Path, action=Once, required=True)
        if cmd == "restore":
            p.add_argument("--remove-new", action="store_true", help="Delete newly installed apps and their data")
    args = parser.parse_args(argv)
    if not args.serial and args.command != "fetch":
        parser.error("Specify a single authorized target with -s before the command.")
    args.cache = (args.cache or CACHE).expanduser()
    return args


def main(argv=None):
    args = arguments(argv)
    try:
        entries = manifest()
        if args.command == "fetch":
            fetch(args.cache)
            return 0
        adb = Adb(args.serial, args.adb or "adb")
        device = identify(adb)
        if args.command == "inspect":
            resolve(adb)
            present = snapshot(adb, entries)
            print("C3S / SDK 34 / user 0. HOME resolved. Matching apps:", sum(present.values()))
            print("Firmware eligible for separate tuning checks:", device.known_build)
        elif args.command == "install":
            install(adb, device, entries, args)
        elif args.command == "stage":
            stage(adb, entries, args)
        else:
            configure(adb, device, entries, args)
        return 0
    except Refused as exc:
        print("STOP:", exc, file=sys.stderr)
    except (OSError, ValueError, KeyError, IndexError, TypeError, subprocess.SubprocessError):
        print("STOP: Check release files, network, permissions and local paths. No raw output shown.", file=sys.stderr)
    except KeyboardInterrupt:
        return 130
    return 1


if __name__ == "__main__":
    sys.exit(main())
