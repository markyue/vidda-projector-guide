"""Offline packaging invariants. No release downloads, credentials, target or network needed."""
from pathlib import Path
import re
import sys
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import deploy

AND = "{http://schemas.android.com/apk/res/android}"


class ReleaseTest(unittest.TestCase):
    def test_release_files_and_modules_agree(self):
        entries = deploy.manifest()
        sums = (deploy.MANIFEST.parent / "SHA256SUMS").read_text(encoding="ascii").splitlines()
        self.assertEqual(sorted(sums), sorted(e["sha256"]+"  "+e["file"] for e in entries.values()))
        readme = (ROOT / "README.md").read_text(encoding="utf-8")
        for pkg, item in entries.items():
            self.assertIn(deploy.BASE + item["file"], readme)
            if pkg == deploy.RAYN:
                # The bundled RAYN APK is built from a separate MIT upstream project (see NOTICE).
                continue
            module = "live/app" if pkg == deploy.LIVE else pkg.split(".")[-1]
            build = (ROOT / module / "build.gradle.kts").read_text(encoding="utf-8")
            self.assertIn('applicationId = "' + pkg + '"', build)
            self.assertIn('versionName = "' + deploy.VERSION + '"', build)
            self.assertIn("versionCode = " + str(deploy.VERSION_CODE), build)

    def test_player_contains_no_provider_catalog_or_network_literal(self):
        src = ROOT / "live/app/src/main"
        self.assertEqual({f.name for f in (src/"assets").rglob("*") if f.is_file()},
                         {"NOTICE.txt", "Apache-2.0.txt"})
        for f in src.rglob("*"):
            if f.suffix == ".java":
                text = f.read_text(encoding="utf-8")
                self.assertIsNone(re.search(r'(?i)(?:https?|rtsp|rtmp|udp)://[a-z0-9\[]', text), f.name)
            if f.suffix == ".xml":
                text = f.read_text(encoding="utf-8").replace("http://schemas.android.com/", "")
                self.assertNotRegex(text, r"(?i)https?://")
            self.assertNotIn(f.suffix, {".m3u", ".m3u8", ".list", ".json", ".db", ".sqlite"})

    def test_capabilities_are_separated(self):
        manifests = {}
        for mod in ("home", "weather", "live/app"):
            doc = ET.parse(ROOT / mod / "src/main/AndroidManifest.xml").getroot()
            manifests[mod] = doc
            self.assertEqual("false", doc.find("application").get(AND+"allowBackup"))
            self.assertFalse(doc.findall(".//receiver"))
        def permissions(mod):
            return {e.get(AND+"name") for e in manifests[mod].findall("uses-permission")}
        permission = deploy.WEATHER+".permission.BRIEF"
        self.assertEqual({permission, "android.permission.INTERNET",
                          "android.permission.REQUEST_INSTALL_PACKAGES", "android.permission.REQUEST_DELETE_PACKAGES",
                          "com.qhwork.rayn.permission.PLACE"},
                         permissions("home"))
        self.assertEqual("signature", manifests["weather"].find("permission").get(AND+"protectionLevel"))
        self.assertEqual(permission, manifests["weather"].find(".//service").get(AND+"permission"))
        self.assertEqual({"android.permission.INTERNET"}, permissions("weather"))
        self.assertEqual({"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"},
                         permissions("live/app"))

    def test_no_secret_or_stream_payload_in_public_modules(self):
        for mod in ("home/src", "weather/src", "live/app/src", "shared", "shared-assets", "release"):
            for f in (ROOT / mod).rglob("*"):
                self.assertNotIn(f.suffix.lower(), {".jks", ".p12", ".pem", ".key", ".env", ".keystore",
                                                    ".apk", ".aab", ".m3u", ".m3u8", ".list", ".log"})
