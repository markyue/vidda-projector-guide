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
VERSION = "1.3.5"
VERSION_CODE = 10305
# Explicitly reviewed releases only. Never infer upgrade eligibility from
# a lower version name, an arbitrary directory or a package name alone.
# SHA-256 of each original manifest.json, LF line endings.
HISTORY = {
    "1.0.0": (10000, "d0499a47f3e4ba9651489260081e77e92332e3a75b0f4b16f10b4c8bdd13c06b"),
    "1.0.1": (10001, "89ae06e5c5d7fb3fcc35bffbfa5d7a8641b1552051c584f25a9cf0ebe25b3c4b"),
    "1.0.2": (10002, "a51d2b52cfc24a5a03e4009e9cf3279a2e3c69c6c26f62faf5293b0ba2e36caa"),
    "1.1.0": (10100, "84be20338a043c86c23e6241350206a02b94ee264be786ba51d4fe730deebae6"),
    "1.2.0": (10200, "628f589f45db8d1462d559714e44ff24e33b5010704935823a8c1c1f50e0ded7"),
    "1.3.0": (10300, "9dff150b78475420c5bf5944d61cb5728dfb1cf1b36cf7372e4c21251e0347ee"),
    "1.3.1": (10301, "f9c71673ee652a174a002246fb3100baca2742915b719f05e5f0a6466eb48d3e"),
    "1.3.2": (10302, "3b0b054ae7ef78a6992fbcf60cb33f1ff745568bcd650a4cbff42a7504751edd"),
    "1.3.3": (10303, "2c62cadcdb3ee0ee3ef5c05ae836abf4222c823f6d2a91c67b91115628af57e7"),
    "1.3.4": (10304, "8d3074c7688c95d7b87811ebe39cedd538e71a53c19228896b992ffc2516ce20"),
}
BASE = "https://github.com/markyue/vidda-projector-guide/releases/download/v" + VERSION + "/"
CACHE = Path.home() / ".cache" / "vidda-projector-guide" / VERSION
MANIFEST = ROOT / "release" / VERSION / "manifest.json"
CERT = "878c72e9aca3b2960f1d22564655f6fcdbd3dd532ea70d3c38da21dadeedd40b"
WEATHER, LIVE, HOME = GUIDE_APPS = tuple("tv.c3s.guide." + x for x in ("weather", "live", "home"))
RAYN = "com.qhwork.rayn"
APPS = GUIDE_APPS + (RAYN,)
LAUNCHER = HOME + "/.Home"
INBOX = "/sdcard/Android/data/" + LIVE + "/files"
FORMAT = "vidda-guide/install/" + VERSION
COMPONENT = re.compile(r"[A-Za-z][A-Za-z0-9_.]*/\.?[A-Za-z][A-Za-z0-9_.]*")
HEX = re.compile("[0-9a-f]{64}")
# Some firmware consults this separately from Android's HOME role. Record the
# original value and track our own attempted write independently of the role.
BOOT_PROP = "persist.vt.use_home_pkg"
PKG_VALUE = re.compile(r"(?:[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)*)?")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def release_entries(raw, version, code):
    data = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_keys)
    expected = APPS if version == VERSION else GUIDE_APPS
    require(data["version"] == version and data["certificateSha256"] == CERT and
            data["versionCode"] == code and len(data["apks"]) == len(expected), "Unexpected release.")
    entries = {e["package"]: e for e in data["apks"]}
    require(set(entries) == set(expected), "Release app set differs.")
    for pkg, e in entries.items():
        label = pkg.rsplit(".", 1)[-1].title()
        require(e["file"] == "C3S-" + label + "-" + version + ".apk" and
                1024 < e["bytes"] < 16 * 1024 * 1024 and HEX.fullmatch(e["sha256"]),
                "Invalid release manifest.")
    return entries


def manifest():
    return release_entries(MANIFEST.read_bytes(), VERSION, VERSION_CODE)


def known_updates():
    """Map whole, signed APK digests to their earlier versions, separately by package."""
    history = {pkg: {} for pkg in APPS}
    for version, (code, pin) in HISTORY.items():
        path = ROOT / "release" / version / "manifest.json"
        raw = path.read_bytes().replace(b"\r\n", b"\n")
        require(code < VERSION_CODE and sha(raw) == pin, "Untrusted upgrade manifest: " + version)
        for pkg, e in release_entries(raw, version, code).items():
            history[pkg][e["sha256"]] = version
    return history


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


def fetch(folder, offline=False):
    if offline:
        require(folder.is_dir() and not folder.is_symlink(), "Invalid offline APK directory.")
    else:
        folder.mkdir(exist_ok=True, mode=0o700, parents=True)
        client = urllib.request.build_opener(ReleaseRedirect())
    for e in manifest().values():
        dest = folder / e["file"]
        if not offline and not os.path.lexists(dest):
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


def installed_version(adb, pkg, e, inventory=None, history=None):
    known, enabled = inventory or packages(adb)
    if pkg not in known:
        return None
    require(pkg in enabled, "Disabled or retained package. No replacement: " + pkg)
    result = adb.shell("pm", "path", "--user", "0", pkg).strip()
    # Paths come from Android. Never pass an unvalidated device string back into a shell.
    require(re.fullmatch(r"package:/data/app/[A-Za-z0-9_~+=./-]+/base\.apk", result)
            and ".." not in result, "Unsupported split or system installation: " + pkg)
    output = adb.shell("sha256sum", result[8:]).split()
    require(output and HEX.fullmatch(output[0]), "Cannot verify installed APK: " + pkg)
    if output[0] == e["sha256"]:
        return VERSION
    previous = history[pkg].get(output[0]) if history is not None else None
    require(previous, "Unknown, newer or changed APK. No overwrite: " + pkg)
    return previous


def installed(adb, pkg, e, inventory=None):
    # Playback imports, preview, verification and removal only accept the target version.
    return installed_version(adb, pkg, e, inventory) == VERSION


def snapshot(adb, entries, history=None):
    current = packages(adb)
    return {pkg: installed_version(adb, pkg, entries[pkg], current, history) for pkg in APPS}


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
        fields = {"format", "created_utc", "device", "home", "boot", "boot_attempted",
                  "switch", "apps", "before"}
        require(type(d) is dict and set(d) == fields
                and type(d["boot"]) is str and PKG_VALUE.fullmatch(d["boot"]) and len(d["boot"]) <= 128
                and type(d["boot_attempted"]) is bool
                and (not d["boot_attempted"] or (d["boot"] != HOME and d["switch"] != "original"))
                and d["format"] == FORMAT and type(d["created_utc"]) is str and type(d["device"]) is dict
                and d["switch"] in ("original", "changing", "selected", "restoring", "restored")
                and type(d["apps"]) is dict and set(d["apps"]) == set(APPS)
                and type(d["before"]) is dict and set(d["before"]) == set(APPS),
                "Invalid installation journal.")
        require(component(d["home"]) == d["home"], "Invalid original HOME.")
        for pkg, old in d["before"].items():
            if old is None:
                phases = ("absent", "installing", "installed", "removing", "removed")
            elif old == VERSION:
                phases = ("present",)
            else:
                require(old in HISTORY, "Invalid original app version.")
                phases = ("present", "updating", "updated")
            require(d["apps"][pkg] in phases, "Installation phase contradicts original ownership.")

    def begin(self, device, home, boot, before):
        self.require_new()
        created = stamp()
        self.data = {"format": FORMAT, "created_utc": created, "device": device.binding(created),
                     "home": home, "boot": boot, "boot_attempted": False,
                     "switch": "original", "before": dict(before),
                     "apps": {p: "present" if before[p] else "absent" for p in APPS}}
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


def install(adb, device, entries, args, expected=None):
    if args.offline:
        require(args.cache.is_dir() and not args.cache.is_symlink(), "Invalid offline APK directory.")
    for e in entries.values():
        check_file(args.cache / e["file"], e)
    old = resolve(adb)
    boot = boot_home(adb)
    history = known_updates()
    before = snapshot(adb, entries, history)
    if expected is not None:
        require(identify(adb) == device and (before, old, boot) == expected,
                "Target, packages or launcher changed during preflight. Inspect again.")
    for p in APPS:
        if before[p] is None:
            print("INSTALL", p)
        elif before[p] == VERSION:
            print("KEEP", p)
        else:
            print("UPDATE", p, before[p], "->", VERSION)
    if any(v in HISTORY for v in before.values()):
        print("Updates preserve app data. Restore keeps updated packages and cannot downgrade them.")
    if not args.apply:
        print("Preview only. Default HOME and accessibility stay unchanged.")
        return
    require(args.state is not None, "Supply --state with a new private .json path.")
    idle(adb)
    log = InstallLog(private_file(args.state))
    log.begin(device, old, boot, before)
    for pkg in APPS:
        if before[pkg] == VERSION:
            continue
        log.check(identify(adb))
        idle(adb)
        require(installed_version(adb, pkg, entries[pkg], history=history) == before[pkg],
                "App changed during installation. Inspect the target and journal.")
        apk = args.cache / entries[pkg]["file"]
        check_file(apk, entries[pkg])
        update = before[pkg] is not None
        log.phase("updating" if update else "installing", pkg)
        # Only a pinned, older signed APK is eligible for -r. Never pass -d.
        flags = ("-r",) if update else ()
        result = adb.run("install", *flags, "--user", "0", str(apk.resolve()))
        require("Success" in result.splitlines() and installed(adb, pkg, entries[pkg]),
                "Installation incomplete. Check the TV and preview restore.")
        log.phase("updated" if update else "installed", pkg)
    require(all(snapshot(adb, entries).values()) and resolve(adb) == old,
            "Recheck app and HOME state before continuing.")
    print("Four APKs verified on target. Default HOME unchanged.")


def report_boot(adb, current, boot):
    """The direct-boot clock is built in. The firmware routing flag is separate."""
    try:
        role = adb.shell("cmd", "role", "get-role-holders", "--user", "0", "android.app.role.HOME").strip()
    except Refused:
        role = ""
    known = role and PKG_VALUE.fullmatch(role)
    print("HOME role:", ("community" if role == HOME else "other") if known else "unknown",
          "| HOME resolves:", "community" if current == LAUNCHER else "other",
          "|", BOOT_PROP + ":", "community" if boot == HOME else "other" if boot else "unset")
    if current == LAUNCHER and boot == HOME:
        print("Startup routing already set. Direct Boot clock included. No reboot requested.")
    return role if known else None


def upgrade(adb, device, entries, args):
    """Reconcile only verified prior releases. No installation of unrelated or absent apps."""
    old, boot = resolve(adb), boot_home(adb)
    role = report_boot(adb, old, boot)
    before = snapshot(adb, entries, known_updates())
    require(all(before[pkg] for pkg in GUIDE_APPS),
            "Missing community app. Use the first-install flow for absent packages.")
    changed = [pkg for pkg in APPS if before[pkg] != VERSION]
    for pkg in APPS:
        state = "KEEP" if pkg not in changed else "INSTALL" if before[pkg] is None else "UPDATE"
        print(state, pkg, before[pkg], "->", VERSION)
    repair = args.ensure_boot and not boot
    if args.ensure_boot:
        require(old == LAUNCHER and role == HOME and boot in ("", HOME),
                "Preserving existing startup choice. Use upgrade without --ensure-boot.")
    if repair:
        print("SET missing boot HOME flag for the existing community launcher.")
    if not changed and not repair:
        print("Already current. No download, install or settings write.")
        return
    idle(adb)
    if not args.apply:
        print("Preview only. No APK download or device writes.")
        return
    if args.state is None:
        root = Path.home() / ".local" / "state" / "c3s-guide"
        args.state = root / ("upgrade-" + VERSION + "-" + stamp().replace(":", "") + ".json")
        private_file(args.state)
        root.mkdir(mode=0o700, parents=True, exist_ok=True)
        print("Private journal: ~/.local/state/c3s-guide/" + args.state.name)
    log = InstallLog(private_file(args.state))
    log.require_new()
    if changed:
        fetch(args.cache, args.offline)
        install(adb, device, entries, args, expected=(before, old, boot))
        log.load()
    else:
        require(identify(adb) == device and resolve(adb) == old and boot_home(adb) == boot,
                "Target or launcher changed. Inspect again.")
        log.begin(device, old, boot, before)
    log.check(identify(adb))
    require(resolve(adb) == old and boot_home(adb) == boot, "Startup routing changed. Keep the journal.")
    if repair:
        idle(adb)
        require(report_boot(adb, old, boot) == HOME, "HOME role changed. No boot flag written.")
        log.phase("selected")
        select_boot_home(adb, log)
    configure(adb, device, entries, argparse.Namespace(command="verify", state=args.state))
    now = report_boot(adb, resolve(adb), boot_home(adb))
    require(role is None or now == role, "Check HOME role after upgrade. No further changes.")
    print("Upgrade verified. Preferences and custom media were not reset.")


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


def checked_boot(adb, log):
    """Refuse third-party changes, including manual selection after install-only."""
    current = boot_home(adb)
    require(current == log.data["boot"] or (log.data["boot_attempted"] and current == HOME),
            "Boot HOME changed outside this deployment. Check the original value on the TV.")
    return current


def select_boot_home(adb, log):
    """Point the firmware's power-on HOME at the community launcher (idempotent)."""
    log.check(identify(adb))
    require(resolve(adb) == LAUNCHER, "Select the community HOME first.")
    if checked_boot(adb, log) != HOME:
        # Even if ADB loses the reply, recovery can check which value took effect.
        log.data["boot_attempted"] = True
        log.save()
        set_boot_home(adb, HOME)
    print("Boot HOME property verified. Check the startup input and observe a real reboot separately.")


def restore_boot_home(adb, log):
    """Put the recorded original value back if this deployment changed it."""
    original = log.data["boot"]
    log.check(identify(adb))
    if checked_boot(adb, log) != original:
        set_boot_home(adb, original)
        print("Original boot HOME property restored.")
    if log.data["boot_attempted"]:
        log.data["boot_attempted"] = False
        log.save()


def configure(adb, device, entries, args):
    log = InstallLog(private_file(args.state))
    log.load()
    log.check(device)
    old, change = log.data["home"], log.data["switch"]
    current = resolve(adb)
    require(current in {old, LAUNCHER}, "Another launcher is active. Leave it unchanged.")
    if args.command in ("home", "restore"):
        checked_boot(adb, log)
        require(current == old or change in ("changing", "selected", "restoring"),
                "HOME changed outside this deployment. Choose the original HOME on the TV first.")
    if args.command == "restore":
        present = snapshot(adb, entries, known_updates())
        for pkg, version in present.items():
            original = log.data["before"][pkg]
            if original is not None:
                # A lost ADB response can leave an update at either its original
                # or target release. Both are owned by the user, never by restore.
                require(version == VERSION or (
                    version == original and log.data["apps"][pkg] in ("present", "updating")
                ), "Pre-existing app missing or changed. Check the target: " + pkg)
                print("KEEP pre-existing", pkg, version)
            else:
                require(version in (None, VERSION), "Different release present. No removal: " + pkg)
        switch = old != current
        if switch:
            print("RESTORE original HOME first")
        if checked_boot(adb, log) != log.data["boot"]:
            print("RESTORE original boot HOME property")
        owned = [p for p in reversed(APPS) if log.data["before"][p] is None
                 and log.data["apps"][p] in ("installed", "installing", "removing")
                 and present[p] == VERSION]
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
        if log.data["switch"] != "restored":
            log.phase("restored")
        if args.remove_new:
            for pkg in owned:
                log.check(identify(adb))
                idle(adb)
                require(resolve(adb) == old and not old.startswith(pkg + "/")
                        and checked_boot(adb, log) == log.data["boot"]
                        and not (pkg == HOME and boot_home(adb) == HOME)
                        and installed(adb, pkg, entries[pkg]), "Unsafe uninstall. No change.")
                log.phase("removing", pkg)
                output = adb.shell("pm", "uninstall", "--user", "0", pkg)
                require("Success" in output.splitlines() and pkg not in packages(adb)[1],
                        "Uninstall unconfirmed. Check the target.")
                log.phase("removed", pkg)
        require(resolve(adb) == old and checked_boot(adb, log) == log.data["boot"],
                "Original HOME or boot property not confirmed.")
        print("Original HOME and boot property verified.")
        return
    require(all(snapshot(adb, entries).values()), "All four verified apps are required.")
    if args.command == "verify":
        require(current == (LAUNCHER if change == "selected" else old)
                and change not in ("changing", "restoring"), "HOME differs from the journal.")
        expected_boot = HOME if change == "selected" else log.data["boot"]
        require(boot_home(adb) == expected_boot, "Boot HOME property differs. Check the journal.")
        print("All four APK digests match. HOME verified:", "community" if current == LAUNCHER else "original")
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
        elif change != "selected":
            log.phase("selected")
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
    idle(adb)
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
    for cmd in ("fetch", "inspect", "install", "upgrade", "preview", "home", "verify", "stage", "restore"):
        p = sub.add_parser(cmd, allow_abbrev=False)
        if cmd in ("install", "upgrade", "preview", "home", "verify", "restore"):
            p.add_argument("--state", type=Path, action=Once, required=cmd not in ("install", "upgrade"))
        if cmd in ("install", "upgrade", "preview", "home", "stage", "restore"):
            p.add_argument("--apply", action="store_true", help="Perform the reviewed change")
        if cmd == "upgrade":
            p.add_argument("--ensure-boot", action="store_true",
                           help="Only for the already-selected community HOME, fill an empty firmware boot flag")
        if cmd == "stage":
            p.add_argument("--file", type=Path, action=Once, required=True)
        if cmd == "restore":
            p.add_argument("--remove-new", action="store_true", help="Delete newly installed apps and their data")
    args = parser.parse_args(argv)
    if not args.serial and args.command != "fetch":
        parser.error("Specify a single authorized target with -s before the command.")
    # A bundled apks/ directory selects local-only verification, even if it is
    # incomplete. An explicit --cache can change the source but never opts in to
    # network access when running an offline bundle.
    bundle = ROOT / "apks"
    args.offline = os.path.lexists(bundle)
    args.cache = (args.cache or (bundle if args.offline else CACHE)).expanduser()
    return args


def main(argv=None):
    args = arguments(argv)
    try:
        entries = manifest()
        if args.command == "fetch":
            fetch(args.cache, args.offline)
            return 0
        adb = Adb(args.serial, args.adb or "adb")
        device = identify(adb)
        if args.command == "inspect":
            report_boot(adb, resolve(adb), boot_home(adb))
            present = snapshot(adb, entries, known_updates())
            print("C3S / SDK 34 / user 0. HOME resolved. Matching apps:",
                  sum(v == VERSION for v in present.values()), "Eligible updates:",
                  sum(v in HISTORY for v in present.values()))
            print("Firmware eligible for separate tuning checks:", device.known_build)
        elif args.command == "upgrade":
            upgrade(adb, device, entries, args)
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
