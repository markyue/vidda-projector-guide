package tv.c3s.guide.live;
import java.io.BufferedReader;import java.io.StringReader;import java.net.*; import java.util.*;
final class Playlist {
    static final String DEFAULT_GROUP = "导入";
    static final int MAX_INPUT = 1 << 20, MAX_ITEMS = 500, MAX_URL = 2048, MAX_GROUP = 24, MAX_NAME = 48;
    static final class Item {
        final String group, name, url;
        Item(String g, String n, String u) { group = g; name = n; url = u; }
    }
    static List<Item> parse(String input) {
        List<Item> out = new ArrayList<>();
        if (input == null || input.length() > MAX_INPUT) return out;
        String text = input.startsWith("\uFEFF") ? input.substring(1) : input;
        // Reject segment/variant manifests before parsing any entries. Avoid a million
        // short-lived strings if a file is mostly newlines.
        if (text.contains("#EXT-X-") && new BufferedReader(new StringReader(text)).lines().anyMatch(l -> l.trim().startsWith("#EXT-X-"))) return out;
        Iterator<String> lines = new BufferedReader(new StringReader(text)).lines().iterator();
        String group = DEFAULT_GROUP, pn = null, pg = null;
        Set<String> seen = new HashSet<>();
        while (lines.hasNext()) {
            String raw = lines.next();
            if (raw.length()>4096) { pn=pg=null; continue; }
            if (out.size() >= MAX_ITEMS) break;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.charAt(0) == '#') {
                if (line.startsWith("#EXTGRP:")) {
                    group = norm(line.substring(8), MAX_GROUP, DEFAULT_GROUP);
                    if (pn != null) pg = group;
                } else if (line.startsWith("#EXTINF:")) {
                    pn = pg = null;
                    int end = line.startsWith("#EXTINF:-1") ? 10 : line.startsWith("#EXTINF:0") ? 9 : -1;
                    if (end>0 && line.length()>end && (Character.isWhitespace(line.charAt(end)) || line.charAt(end)==',')) {
                        int c = comma(line);
                        if (c > 0) {
                            String attrs = line.substring(8, c), g = attr(attrs, "group-title");
                            String n = line.substring(c + 1).trim();
                            if (n.isEmpty()) { String tv = attr(attrs, "tvg-name"); n = tv == null ? "" : tv.trim(); }
                            n = norm(n, MAX_NAME, null);
                            if (n != null) { pn = n; pg = (g == null || g.trim().isEmpty()) ? group : norm(g, MAX_GROUP, DEFAULT_GROUP); }
                        }
                    }
                }
                continue;
            }
            if (pn != null) { add(out, seen, pg, pn, line); pn = pg = null; continue; }
            if (line.endsWith(",#genre#")) { group = norm(line.substring(0, line.length() - 8), MAX_GROUP, DEFAULT_GROUP); continue; }
            int c = line.indexOf(',');
            if (c > 0) { String n = norm(line.substring(0, c), MAX_NAME, null); if (n != null) add(out, seen, group, n, line.substring(c + 1).trim()); }
        }
        return out;
    }
    static void add(List<Item> out, Set<String> seen, String group, String name, String url) {
        if (!validUrl(url) || !seen.add(group + "\n" + name + "\n" + url)) return;
        out.add(new Item(group == null ? DEFAULT_GROUP : group, name, url));
    }
    static String norm(String s, int max, String fallback) {
        if (s == null) return fallback;
        s = s.trim();
        if (s.isEmpty()) return fallback;
        for (int i = 0; i < s.length(); i++) if (Character.isISOControl(s.charAt(i)) || Character.getType(s.charAt(i))==Character.FORMAT) return fallback;
        if (s.codePointCount(0, s.length()) > max) s = s.substring(0, s.offsetByCodePoints(0, max)).trim();
        return s.isEmpty() ? fallback : s;
    }
    static int comma(String line) {
        boolean q = false;
        for (int i = 8; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') q = !q; else if (c == ',' && !q) return i;
        }
        return -1;
    }
    static String attr(String s, String key) {
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            int start = i;
            while (i < n && s.charAt(i) != '=' && !Character.isWhitespace(s.charAt(i))) i++;
            String k = s.substring(start, i);
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            String v = null;
            if (i < n && s.charAt(i) == '=') {
                i++; while (i < n && Character.isWhitespace(s.charAt(i))) i++;
                if (i < n && s.charAt(i) == '"') {
                    int vs = ++i; while (i < n && s.charAt(i) != '"') i++;
                    v = s.substring(vs, i); if (i < n) i++;
                } else { int vs = i; while (i < n && !Character.isWhitespace(s.charAt(i))) i++; v = s.substring(vs, i); }
            }
            if (key.equals(k)) return v;
            if (i == start) i++;
        }
        return null;
    }
    static boolean validUrl(String u) {
        if (u == null || u.isEmpty() || u.length() > MAX_URL) return false;
        for (int i = 0; i < u.length(); i++) { char c = u.charAt(i); if (c <= 0x20 || Character.isWhitespace(c) || Character.isISOControl(c) || "|#\"<>\\^`{}".indexOf(c) >= 0) return false; }
        int sep = u.indexOf("://"); if (sep <= 0) return false;
        String sc = u.substring(0, sep); if (!sc.equalsIgnoreCase("http") && !sc.equalsIgnoreCase("https")) return false;
        try {
            URI uri = new URI(u);
            if (uri.isOpaque() || uri.getRawAuthority() == null || uri.getRawAuthority().isEmpty()) return false;
            if (uri.getRawUserInfo() != null || uri.getUserInfo() != null || uri.getRawFragment() != null || uri.getFragment() != null) return false;
            String auth = uri.getRawAuthority();
            if (auth.indexOf('@') >= 0) return false;
            String host = uri.getHost(); if (host == null || host.isEmpty()) return false;
            String pt = null;
            if (auth.startsWith("[")) {
                int rb = auth.indexOf(']'); if (rb < 0) return false;
                if (rb + 1 < auth.length()) { if (auth.charAt(rb + 1) != ':') return false; pt = auth.substring(rb + 2); }
            } else { int c = auth.lastIndexOf(':'); if (c >= 0) { if (auth.indexOf(':') != c) return false; pt = auth.substring(c + 1); } }
            if (pt == null) return uri.getPort() == -1;
            if (pt.isEmpty() || pt.length() > 5) return false;
            for (int i = 0; i < pt.length(); i++) if (!Character.isDigit(pt.charAt(i))) return false;
            int port = Integer.parseInt(pt);
            return port >= 1 && port <= 65535 && uri.getPort() == port;
        } catch (URISyntaxException | RuntimeException e) { return false; }
    }
}
