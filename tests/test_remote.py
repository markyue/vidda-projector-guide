"""Offline tests for one-shot LAN requests. Never connect to a device."""
from contextlib import redirect_stdout, redirect_stderr
import http.client
import io
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools" / "remote"))
import c3s_remote as remote


class RemoteTests(unittest.TestCase):
    def setUp(self):
        mock = patch.object(http.client, "HTTPConnection")
        self.connect = mock.start()
        self.addCleanup(mock.stop)
        self.conn = self.connect.return_value
        self.reply = self.conn.getresponse.return_value.__enter__.return_value
        self.reply.status = 200
        self.host = ".".join(map(str, (10, 12, 34, 56)))

    def invoke(self, *args, expected=0):
        with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
            try:
                code = remote.main(list(args))
            except SystemExit as exc:
                code = exc.code
        self.assertEqual(expected, code)
        self.assertNotIn(self.host, out.getvalue() + err.getvalue())
        self.assertNotIn("private-input", out.getvalue() + err.getvalue())
        return json.loads(out.getvalue())["state"] if code != 2 else None

    def test_settings_and_developer_only(self):
        for flag, action in (("--developer", remote.DEVELOPER), ("--settings", remote.SETTINGS)):
            with self.subTest(flag=flag):
                self.connect.reset_mock()
                self.assertEqual("sent", self.invoke("--ip", self.host, flag))
                self.connect.assert_called_once_with(self.host, 7779, timeout=4)
                self.conn.request.assert_called_once()
                args, kwargs = self.conn.request.call_args
                self.assertEqual(args, ("POST", "/..pushsmartju"))
                data = json.loads(kwargs["body"])
                self.assertEqual(data["packageName"], "com.android.tv.settings")
                self.assertFalse(data["downloadUrl"] or data["playUrl"] or data["openid"])
                options = {o["key"]: o["value"] for o in json.loads(data["jumpUrl"])["startupUrl"]}
                self.assertEqual(options, {"action": action, "startupType": 1, "packageName": data["packageName"]})
                self.reply.read.assert_not_called()
                self.conn.close.assert_called_once()

    def test_one_direction_key(self):
        self.assertEqual("sent", self.invoke("--ip", self.host, "--key", "KEY_DOWN"))
        self.assertEqual(("POST", "/KEY_DOWN..controller"), self.conn.request.call_args.args)
        self.assertEqual({}, json.loads(self.conn.request.call_args.kwargs["body"]))

    def test_invalid_targets_never_reach_transport(self):
        for target in ("", "private-input", "localhost", "::1", "127.0.0.1", "203.0.113.8",
                       "224.0.0.1", "169.254.1.1", "0.0.0.0", "http://" + self.host,
                       self.host + ":7779", self.host + "/24", self.host.rsplit(".", 1)[0] + ".255"):
            self.invoke("--ip", target, "--developer", expected=2)
        self.invoke("--developer", expected=2)
        self.invoke("--ip", self.host, "--ip", self.host, "--settings", expected=2)
        self.connect.assert_not_called()

    def test_no_confirm_key_arbitrary_intent_or_multiple_actions(self):
        for words in (("--key", "KEY_OK"), ("--key", "23"), ("--key", "KEY_POWER"),
                      ("--developer", "--key", "KEY_UP"), ("--settings", "--developer"),
                      ("--developer", "--action", "private-input"), ("--dev",)):
            self.invoke("--ip", self.host, *words, expected=2)
        self.connect.assert_not_called()

    def test_no_redirect_retry_or_diagnostics_leak(self):
        for code in (301, 401, 403, 500):
            self.connect.reset_mock()
            self.reply.status = code
            self.assertEqual("refused", self.invoke("--ip", self.host, "--developer", expected=1))
            self.connect.assert_called_once()
            self.conn.request.assert_called_once()
            self.conn.close.assert_called_once()
        self.connect.reset_mock()
        self.conn.getresponse.side_effect = OSError("private-input")
        self.assertEqual("unreachable", self.invoke("--ip", self.host, "--settings", expected=1))
        self.conn.request.assert_called_once()
        self.conn.close.assert_called_once()
