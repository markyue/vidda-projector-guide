#!/usr/bin/env python3
"""向机主指定的一台局域网投影仪发一次遥控请求。无需 ADB，不开启调试，不确认弹窗。"""
import argparse
import http.client
import ipaddress
import json
import sys
import time
import uuid


TV_SETTINGS = "com.android.tv.settings"
DEVELOPER = "android.settings.APPLICATION_DEVELOPMENT_SETTINGS"
SETTINGS = "android.settings.SETTINGS"
# Deliberately no OK, Enter, power or arbitrary key/event input.
KEYS = ("KEY_UP", "KEY_DOWN", "KEY_LEFT", "KEY_RIGHT", "KEY_HOME", "KEY_RETURNS", "KEY_MENU")


class Parser(argparse.ArgumentParser):
    def error(self, message):
        # Do not echo addresses, extra arguments or pasted private values.
        self.print_usage(sys.stderr)
        self.exit(2, "参数错误。指定一台内网 IPv4 和一个操作，运行 --help 查看用法。\n")


class SingleAddress(argparse.Action):
    def __call__(self, parser, namespace, values, option_string=None):
        if getattr(namespace, self.dest, None) is not None:
            parser.error("duplicate address")
        try:
            address = ipaddress.IPv4Address(values)
        except ValueError:
            parser.error("IPv4 required")
        a, b, _, last = address.packed
        private = a == 10 or a == 172 and 16 <= b <= 31 or a == 192 and b == 168
        if not private or str(address) != values or last in (0, 255):
            parser.error("expected a single private host")
        setattr(namespace, self.dest, str(address))


def settings_request(developer):
    # Only these two OS settings pages. No arbitrary intents or download URLs.
    options = [
        {"key": "startupType", "value": 1, "type": "int"},
        {"key": "action", "value": DEVELOPER if developer else SETTINGS, "type": "String"},
        {"key": "packageName", "value": TV_SETTINGS, "type": "String"},
    ]
    jump = {"startupType": 4, "startupUrl": options}
    nonce = uuid.uuid4().hex.upper()
    return {
        "appType": 1, "packageName": TV_SETTINGS, "venderId": "", "venderForLicense": "",
        "jumpUrl": json.dumps(jump, separators=(",", ":")), "downloadUrl": "",
        "thirdMediaId": "", "playUrl": "", "msgchannel": 1, "msgresource": 4, "msgtype": 2,
        "mdeviceid": nonce, "sessionid": nonce + "_" + str(int(time.time()*1000)), "openid": "",
    }


def report(state, message):
    data = dict(state=state, message=message)
    try:
        print(json.dumps(data, ensure_ascii=False))
    except UnicodeEncodeError:
        print(json.dumps(data))
    return 0 if state == "sent" else 1


def main(argv=None):
    p = Parser(description=__doc__, allow_abbrev=False)
    p.add_argument("--ip", action=SingleAddress, required=True, help="机主确认的单台私有 IPv4，不含端口")
    group = p.add_mutually_exclusive_group(required=True)
    group.add_argument("--developer", action="store_true", help="请求显示 Android 开发者选项")
    group.add_argument("--settings", action="store_true", help="请求显示 Android 设置")
    group.add_argument("--key", choices=KEYS, help="仅用于普通页面的单次导航。弹窗请交还机主")
    args = p.parse_args(argv)
    if args.key:
        path, payload = "/" + args.key + "..controller", {}
    else:
        path, payload = "/..pushsmartju", settings_request(args.developer)
    # Direct numeric destination, no proxy, discovery, redirects, retries or response logging.
    try:
        conn = http.client.HTTPConnection(args.ip, 7779, timeout=4)
        try:
            conn.request("POST", path, body=json.dumps(payload, separators=(",", ":")).encode("ascii"),
                         headers={"Content-Type": "application/json; charset=utf-8", "Connection": "close"})
            with conn.getresponse() as reply:
                status = reply.status
        finally:
            conn.close()
    except (OSError, http.client.HTTPException):
        return report("unreachable", "没有确认收到响应。请机主先核对画面、地址和局域网遥控设置。不要连续重试。")
    if not 200 <= status < 300:
        return report("refused", "HTTP %d。请求未被接受，请使用实体遥控器。" % status)
    return report("sent", "已发送一次请求。请机主核对实际画面，调试和授权须本人操作。")


if __name__ == "__main__":
    sys.exit(main())
