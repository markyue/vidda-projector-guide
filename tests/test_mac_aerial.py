"""Synthetic fixtures only. No Apple media, credentials, ADB or network."""
import hashlib
import io
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch, Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import mac_aerial as m


class Reply(io.BytesIO):
    def __init__(self, content, status=200, url=m.URL, length=None):
        super().__init__(content)
        self.status = status
        self.url = url
        self.headers = {"Content-Length": str(length)} if length is not None else {}

    def geturl(self):
        return self.url


class VerifiedSource(unittest.TestCase):
    def setUp(self):
        private = tempfile.TemporaryDirectory()
        self.addCleanup(private.cleanup)
        self.dir = Path(private.name)
        self.content = b"synthetic 4K source"
        self.path = self.dir / m.ASSET
        self.client = Mock()
        for change in (patch.object(m, "BYTES", len(self.content)),
                       patch.object(m, "SHA256", hashlib.sha256(self.content).hexdigest()),
                       patch.object(m, "candidates", return_value=(self.path,)),
                       patch.object(m.urllib.request, "build_opener", return_value=self.client)):
            change.start()
            self.addCleanup(change.stop)

    def test_fixed_origin_and_cleanup(self):
        self.client.open.return_value = Reply(self.content, length=len(self.content))
        with m.original(None, True, self.dir) as source:
            self.assertEqual(source.read_bytes(), self.content)
        self.client.open.assert_called_once_with(m.URL, timeout=45)
        self.assertTrue(m.URL.startswith("https://sylvan.apple.com/"))
        self.assertFalse(source.exists())
        self.assertFalse(list(self.dir.iterdir()))

    def test_invalid_reply_never_leaves_a_file(self):
        for response in (Reply(self.content, 404), Reply(self.content, url="https://example.invalid"),
                         Reply(self.content, length=999), Reply(self.content[:-1]),
                         Reply(self.content+b"x"), Reply(b"x"*len(self.content))):
            self.client.open.return_value = response
            with self.assertRaises(m.Refused), m.original(None, True, self.dir):
                self.fail("unverified input")
            self.assertFalse(list(self.dir.iterdir()))

    def test_no_redirect(self):
        with self.assertRaises(m.Refused):
            m.NoRedirect().redirect_request(None, None, 302, "", {}, "https://example.invalid")

    def test_broken_local_copy_stops_without_online_fallback(self):
        self.path.write_bytes(b"x"*len(self.content))
        with self.assertRaises(m.Refused):
            m.locate()
        self.client.open.assert_not_called()
        self.assertEqual(self.path.read_bytes(), b"x"*len(self.content))

    def test_original_is_reused(self):
        self.path.write_bytes(self.content)
        self.assertEqual(m.locate(), self.path.resolve())
        with m.original(m.locate(self.path), True, self.dir) as found:
            self.assertEqual(found, self.path.resolve())
        self.client.open.assert_not_called()
        self.assertEqual(self.path.read_bytes(), self.content)

    def test_no_download_without_consent(self):
        with self.assertRaises(m.Refused), m.original(None, False, self.dir):
            self.fail("unauthorized download")
        self.client.open.assert_not_called()
        for name in ("https://example.invalid/shot.mov", "file:remote.mov", "//server/share/file.mov"):
            with self.assertRaises(m.Refused):
                m.locate(Path(name))

    def test_failed_output_verification_prevents_import(self):
        self.path.write_bytes(self.content)
        runner = Mock(side_effect=[b"", b'{"streams":[]}'])
        with self.assertRaises(m.Refused):
            m.remux(self.path, self.dir / "out.mp4", runner, lambda x:["-i", str(x)])
        args = runner.call_args_list[0].args
        self.assertEqual(args[args.index("-c:v")+1], "copy")
        self.assertIn("-an", args)
        self.assertIn("-xerror", args)
        self.client.open.assert_not_called()


if __name__ == "__main__":
    unittest.main()
