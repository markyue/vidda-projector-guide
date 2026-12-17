package tv.c3s.guide.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import tv.c3s.guide.display.UhdStage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * 传安装包：在局域网临时开一个 HTTP 上传页。手机浏览器打开页面，选 APK
 * 上传后调用系统安装界面。没有外部依赖、不联网取任何数据、不提供节点。
 * 只在本页面前台时监听 8898 端口，退出即关闭。
 */
public final class Transfer extends Activity {
    static final int PORT = 8898;
    private static final int MAX = 300 * 1024 * 1024;
    private ServerSocket server;
    private volatile boolean running = true;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView url, status;
    private QrView qr;
    private File inbox;
    private String pendingName;
    private boolean installing;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xff112d3b, 0xff111e31, 0xff0c1423}));
        content.setPadding(dp(48), dp(28), dp(48), dp(28));
        UhdStage stage = new UhdStage(this);
        stage.addView(content, new LinearLayout.LayoutParams(-1, -1));
        setContentView(stage);
        if (stage.active()) getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(left, new LinearLayout.LayoutParams(0, -1, 1f));
        left.addView(label("轻桌面   /   传安装包", 22, 0xff97b9c7, true));
        left.addView(label("传安装包", 54, 0xfff4f8fb, true));
        TextView lead = label("让手机或电脑连接同一个 Wi-Fi，在浏览器里打开下面的地址，选择 APK 文件上传：", 24, 0xffc1d5e3, false);
        lead.setLineSpacing(0, 1.15f);
        left.addView(lead);
        url = label("正在启动上传服务…", 34, 0xff7be2bf, true);
        url.setPadding(0, dp(10), 0, dp(6));
        left.addView(url);
        status = label("", 26, 0xffcbdEEA, false);
        left.addView(status);
        TextView note = label("只接受 .apk，最大 300 MB。文件暂存在本机缓存，安装后不再使用。本页不联网上传任何内容，退出即关闭上传端口。", 22, 0xffa5bdcc, false);
        note.setLineSpacing(0, 1.15f);
        left.addView(note);
        Button back = new Button(this);
        back.setText("返回桌面");
        back.setTextSize(22);
        back.setFocusable(true);
        back.setFocusableInTouchMode(true);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(240), dp(60));
        bp.topMargin = dp(18);
        left.addView(back, bp);
        back.requestFocus();

        // The QR code is the same LAN URL as the large text on the left. It sits
        // in its own column so it stays big enough for a phone camera to read.
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        qr = new QrView(this);
        right.addView(qr, new LinearLayout.LayoutParams(dp(330), dp(330)));
        TextView scan = label("手机扫码直接打开上传页", 26, 0xffe7f2fa, true);
        scan.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(14);
        right.addView(scan, sp);
        content.addView(right, new LinearLayout.LayoutParams(dp(330), -1));

        inbox = new File(getCacheDir(), "transfer.apk");
        startServer();
    }

    private TextView label(String s, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return v;
    }
    private int dp(int v) { return Math.round(getResources().getDisplayMetrics().density * v); }

    private void startServer() {
        Thread t = new Thread(() -> {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress(PORT));
                final String address = "http://" + localIp() + ":" + PORT;
                ui.post(() -> {
                    if (isDestroyed()) return;
                    url.setText(address);
                    qr.setAddress(address);
                });
                while (running) {
                    final Socket s = server.accept();
                    new Thread(() -> handle(s), "transfer-http").start();
                }
            } catch (IOException e) {
                ui.post(() -> {
                    if (isDestroyed()) return;
                    url.setText("上传服务未启动：" + e.getMessage());
                    qr.setAddress(null);
                });
            }
        }, "transfer-server");
        t.setDaemon(true);
        t.start();
    }

    private static String localIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
            }
        } catch (Exception ignored) {}
        return "投影仪IP";
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private static void reply(OutputStream out, String status, String type, byte[] body) throws IOException {
        String head = "HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
            + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    private static final String PAGE = "<!doctype html><html lang='zh-CN'><head><meta charset='utf-8'>"
        + "<meta name='viewport' content='width=device-width,initial-scale=1'><title>传安装包</title>"
        + "<style>body{font-family:sans-serif;background:#101b2a;color:#eef4fb;margin:0;padding:28px}"
        + "h1{font-size:26px}form{border:1px dashed #5a7890;border-radius:14px;padding:22px;margin-top:18px}"
        + "input,button{font-size:18px;padding:10px 14px;margin-top:12px}button{background:#47c5a2;border:0;border-radius:10px;color:#082018;font-weight:700}"
        + "p{color:#a8bccd;line-height:1.6}</style></head><body><h1>传安装包到投影仪</h1>"
        + "<p>选择手机上的 APK 文件，点上传；投影仪会接着弹出系统安装界面。</p>"
        + "<form method='post' action='/upload' enctype='multipart/form-data'>"
        + "<input type='file' name='apk' accept='.apk,application/vnd.android.package-archive' required><br>"
        + "<button type='submit'>上传 APK</button></form>"
        + "<p>只接受 .apk（最大 300 MB）。文件只保存在投影仪本地缓存。</p></body></html>";

    private void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(120000);
            InputStream in = sock.getInputStream();
            OutputStream out = sock.getOutputStream();
            String request = readLine(in);
            if (request == null) return;
            int length = -1;
            String contentType = "";
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int k = line.indexOf(':');
                if (k < 0) continue;
                String name = line.substring(0, k).trim().toLowerCase();
                String val = line.substring(k + 1).trim();
                if (name.equals("content-length")) { try { length = Integer.parseInt(val); } catch (NumberFormatException ignored) {} }
                else if (name.equals("content-type")) contentType = val;
            }
            boolean get = request.startsWith("GET ");
            if (get) {
                reply(out, "200 OK", "text/html; charset=utf-8", PAGE.getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (!request.startsWith("POST ") || length <= 0 || length > MAX) {
                reply(out, "400 Bad Request", "text/plain; charset=utf-8", "bad request".getBytes(StandardCharsets.UTF_8));
                return;
            }
            byte[] body = new byte[length];
            int done = 0;
            while (done < length) {
                int n = in.read(body, done, length - done);
                if (n < 0) break;
                done += n;
            }
            int dash = contentType.toLowerCase().indexOf("boundary=");
            if (done != length || dash < 0) {
                reply(out, "400 Bad Request", "text/plain; charset=utf-8", "bad upload".getBytes(StandardCharsets.UTF_8));
                return;
            }
            String boundary = contentType.substring(dash + 9).trim();
            if (boundary.startsWith("\"")) boundary = boundary.substring(1, boundary.length() - 1);
            int sep = boundary.indexOf(';');
            if (sep >= 0) boundary = boundary.substring(0, sep);
            String name = null;
            byte[] apk = null;
            byte[] marker = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
            byte[] headerEnd = "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
            int at = indexOf(body, headerEnd, 0);
            if (at >= 0) {
                String headers = new String(body, 0, at, StandardCharsets.UTF_8);
                int f = headers.indexOf("filename=\"");
                if (f >= 0) {
                    int e = headers.indexOf('"', f + 10);
                    if (e > f) name = headers.substring(f + 10, e);
                }
                int data = at + 4;
                int end = indexOf(body, marker, data);
                if (end > data) {
                    int stop = end;
                    if (stop >= 2 && body[stop - 2] == '\r' && body[stop - 1] == '\n') stop -= 2;
                    apk = java.util.Arrays.copyOfRange(body, data, stop);
                }
            }
            if (name == null || apk == null || !name.toLowerCase().endsWith(".apk") || apk.length < 1000) {
                reply(out, "400 Bad Request", "text/plain; charset=utf-8", "请选择 .apk 文件".getBytes(StandardCharsets.UTF_8));
                return;
            }
            try (FileOutputStream f = new FileOutputStream(inbox)) { f.write(apk); }
            String ok = "<!doctype html><meta charset='utf-8'><body style='font-family:sans-serif;background:#101b2a;color:#eef4fb;padding:28px'><h1>已收到</h1><p>投影仪正在打开系统安装界面。</p></body>";
            reply(out, "200 OK", "text/html; charset=utf-8", ok.getBytes(StandardCharsets.UTF_8));
            final String fileName = name;
            final int size = apk.length;
            ui.post(() -> onReceived(fileName, size));
        } catch (Exception ignored) {}
    }

    private static int indexOf(byte[] data, byte[] pat, int from) {
        outer:
        for (int i = Math.max(0, from); i <= data.length - pat.length; i++) {
            for (int j = 0; j < pat.length; j++) if (data[i + j] != pat[j]) continue outer;
            return i;
        }
        return -1;
    }

    private void onReceived(String name, int bytes) {
        pendingName = name;
        status.setText("已收到 " + name + "（" + (bytes / 1048576) + " MB），正在打开系统安装界面…");
        install();
    }

    private void install() {
        if (installing || pendingName == null) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            status.setText("请先允许「轻桌面」安装未知应用；设置页打开后允许，再按返回键。");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException ignored) {}
            return;
        }
        installing = true;
        try {
            Uri uri = Uri.parse("content://tv.c3s.guide.home.files/transfer.apk");
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            status.setText("已打开系统安装界面：用遥控器确认安装。装完可回此页继续传下一个。");
        } catch (RuntimeException e) {
            status.setText("无法打开安装界面：" + e.getMessage());
        } finally { installing = false; }
    }

    @Override protected void onResume() {
        super.onResume();
        if (pendingName != null && getPackageManager().canRequestPackageInstalls()) install();
    }

    @Override protected void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        super.onDestroy();
    }
}
