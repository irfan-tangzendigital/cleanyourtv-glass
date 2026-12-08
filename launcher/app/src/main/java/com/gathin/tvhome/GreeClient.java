package com.gathin.tvhome;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.util.Log;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Local Gree (PRISM+ Zero) UDP 7000 client: broadcast scan, bind (v1 then v2), status and cmd.
 * Off the main thread. Timeouts; never throws out to the UI if Wi-Fi is off.
 */
final class GreeClient {

    static final String TAG = "GlassGree";
    static final int PORT = 7000;
    static final int SCAN_MS = 5000;
    static final int TEMP_MIN = 16;
    static final int TEMP_MAX = 30;

    static final class Device {
        String ip;
        String mac;
        String cid;
        String name;
        String ver;
        String key;
        /** Local label from Rename; empty means show {@link #name} or the mac. */
        String alias;
        /** 0 unknown, 1 AES-ECB, 2 AES-GCM. */
        int enc;
    }

    static final class Status {
        boolean power;
        int setTemp;
        int tempUnit;
        int mode;
        int fan;
    }

    private GreeClient() { }

    static int clampTemp(int c) {
        if (c < TEMP_MIN) return TEMP_MIN;
        if (c > TEMP_MAX) return TEMP_MAX;
        return c;
    }

    static String encLabel(int enc) {
        if (enc == 1) return "v1";
        if (enc == 2) return "v2";
        return "unknown";
    }

    static List<Device> scan(Context ctx) {
        Map<String, Device> byMac = new LinkedHashMap<>();
        int sent = 0;
        WifiManager wifi = ctx == null ? null
                : (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null) {
            try {
                if (!wifi.isWifiEnabled()) {
                    logLine("scan done n=0 sent=0");
                    return new ArrayList<>();
                }
            } catch (RuntimeException ignored) {
            }
        }
        WifiManager.MulticastLock lock = null;
        DatagramSocket socket = null;
        try {
            if (wifi != null) {
                lock = wifi.createMulticastLock(TAG);
                lock.setReferenceCounted(false);
                lock.acquire();
            }
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(80);
            byte[] payload = "{\"t\":\"scan\"}".getBytes(StandardCharsets.UTF_8);
            String subnet = broadcast(wifi);
            String self = selfIp(wifi);
            List<String> unicasts = sweepTargets(self);
            int burstSize = Math.max(1, (unicasts.size() + 2) / 3);
            long start = System.currentTimeMillis();
            long until = start + SCAN_MS;
            byte[] buf = new byte[2048];
            int burst = 0;
            int uni = 0;
            while (System.currentTimeMillis() < until) {
                long elapsed = System.currentTimeMillis() - start;
                if (burst < 3 && elapsed >= burst * 1000L) {
                    sent += sendQuiet(socket, payload, "255.255.255.255");
                    if (subnet != null && !"255.255.255.255".equals(subnet)) {
                        sent += sendQuiet(socket, payload, subnet);
                    }
                    int end = Math.min(uni + burstSize, unicasts.size());
                    for (; uni < end; uni++) {
                        sent += sendQuiet(socket, payload, unicasts.get(uni));
                        if ((uni & 15) == 15) drain(socket, byMac, buf, 1);
                    }
                    burst++;
                }
                drain(socket, byMac, buf, 1);
            }
        } catch (Exception ignored) {
        } finally {
            if (socket != null) socket.close();
            if (lock != null) {
                try {
                    if (lock.isHeld()) lock.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
        logLine("scan done n=" + byMac.size() + " sent=" + sent);
        return new ArrayList<>(byMac.values());
    }

    /**
     * Hosts in the TV's /24, excluding itself, the network address (.0) and the broadcast (.255).
     */
    static List<String> sweepTargets(String selfIp) {
        int[] o = octets(selfIp);
        if (o == null) return Collections.emptyList();
        String prefix = o[0] + "." + o[1] + "." + o[2] + ".";
        List<String> out = new ArrayList<>(253);
        for (int h = 1; h <= 254; h++) {
            String ip = prefix + h;
            if (ip.equals(selfIp)) continue;
            out.add(ip);
        }
        return out;
    }

    interface ScanParse {
        Device parse(String json, String ip);
    }

    static void foldReplies(Map<String, Device> byMac, String[] jsons, String[] ips, ScanParse parse) {
        int n = Math.min(jsons.length, ips.length);
        for (int i = 0; i < n; i++) foldReply(byMac, jsons[i], ips[i], parse);
    }

    static void foldReply(Map<String, Device> byMac, String json, String ip, ScanParse parse) {
        try {
            Device d = parse.parse(json, ip);
            if (d == null || d.mac == null || d.mac.isEmpty()) {
                logDrop(ip, "undecodable", json);
                return;
            }
            Device prev = byMac.get(d.mac);
            if (prev == null) {
                byMac.put(d.mac, d);
                logLine(d.ip + " " + d.mac + " " + d.name + " " + encLabel(d.enc));
            } else {
                if (d.ip != null && !d.ip.isEmpty()) prev.ip = d.ip;
                if (d.enc != 0) prev.enc = d.enc;
                if (d.name != null && !d.name.isEmpty()) prev.name = d.name;
                if (d.key != null && !d.key.isEmpty()) prev.key = d.key;
            }
        } catch (RuntimeException e) {
            logDrop(ip, e.getClass().getSimpleName(), json);
        }
    }

    static Device parseScanReply(String json, String ip) {
        if (json == null || json.isEmpty()) return null;
        String pack = GreeJson.string(json, "pack");
        if (pack == null) return null;
        String tag = GreeJson.string(json, "tag");
        String inner = null;
        int enc = 0;
        if (tag != null && !tag.isEmpty()) {
            inner = GreeCrypto.decryptV2(pack, tag, GreeCrypto.V2_KEY);
            if (inner != null) enc = 2;
        }
        if (inner == null) {
            inner = GreeCrypto.decryptV1(pack, GreeCrypto.V1_KEY);
            if (inner != null) enc = 1;
        }
        if (inner == null) {
            String cid = GreeJson.string(json, "cid");
            if (cid == null || cid.isEmpty()) return null;
            Device unknown = new Device();
            unknown.ip = ip == null ? "" : ip;
            unknown.mac = cid;
            unknown.cid = cid;
            unknown.name = cid;
            unknown.enc = 0;
            return unknown;
        }
        String mac = GreeJson.string(inner, "mac");
        if (mac == null || mac.isEmpty()) mac = GreeJson.string(inner, "cid");
        if (mac == null || mac.isEmpty()) mac = GreeJson.string(json, "cid");
        if (mac == null || mac.isEmpty()) return null;
        Device d = new Device();
        d.ip = ip == null ? "" : ip;
        d.mac = mac;
        d.cid = GreeJson.string(inner, "cid");
        if (d.cid == null || d.cid.isEmpty()) d.cid = mac;
        d.name = GreeJson.string(inner, "name");
        if (d.name == null || d.name.isEmpty()) d.name = mac;
        d.ver = GreeJson.string(inner, "ver");
        d.enc = enc;
        return d;
    }

    /** Bind trying v1 then v2. A stored key skips the network bind. */
    static boolean bind(Device d) {
        if (d == null || d.ip == null || d.mac == null) return false;
        if (d.key != null && !d.key.isEmpty() && d.enc != 0) return true;
        String inner = "{\"mac\":\"" + GreeJson.quote(d.mac) + "\",\"t\":\"bind\",\"uid\":0}";
        return tryBind(d, inner, 1) || tryBind(d, inner, 2);
    }

    static Status status(Device d) {
        if (d == null || d.key == null) return null;
        String inner = "{\"cols\":[\"Pow\",\"SetTem\",\"TemUn\",\"Mod\",\"WdSpd\"],\"mac\":\""
                + GreeJson.quote(d.mac) + "\",\"t\":\"status\"}";
        String reply = transact(d, inner);
        if (reply == null) return null;
        String[] cols = GreeJson.strings(reply, "cols");
        int[] dat = GreeJson.ints(reply, "dat");
        Status s = new Status();
        s.setTemp = 24;
        for (int i = 0; i < cols.length && i < dat.length; i++) {
            switch (cols[i]) {
                case "Pow":
                    s.power = dat[i] != 0;
                    break;
                case "SetTem":
                    s.setTemp = dat[i];
                    break;
                case "TemUn":
                    s.tempUnit = dat[i];
                    break;
                case "Mod":
                    s.mode = dat[i];
                    break;
                case "WdSpd":
                    s.fan = dat[i];
                    break;
                default:
                    break;
            }
        }
        return s;
    }

    static boolean cmdPower(Device d, boolean on) {
        return cmd(d, "[\"Pow\"]", "[" + (on ? 1 : 0) + "]");
    }

    static boolean cmdTemp(Device d, int c) {
        c = clampTemp(c);
        return cmd(d, "[\"TemUn\",\"SetTem\"]", "[0," + c + "]");
    }

    private static boolean cmd(Device d, String opt, String p) {
        if (d == null || d.key == null) return false;
        String inner = "{\"opt\":" + opt + ",\"p\":" + p + ",\"t\":\"cmd\",\"mac\":\""
                + GreeJson.quote(d.mac) + "\"}";
        return transact(d, inner) != null;
    }

    private static boolean tryBind(Device d, String inner, int enc) {
        String pack;
        String tag = null;
        if (enc == 1) {
            pack = GreeCrypto.encryptV1(inner, GreeCrypto.V1_KEY);
            if (pack == null) return false;
        } else {
            GreeCrypto.Pack p = GreeCrypto.encryptV2(inner, GreeCrypto.V2_KEY);
            if (p == null) return false;
            pack = p.pack;
            tag = p.tag;
        }
        String reply = request(d.ip, envelope("app", 1, d.mac, pack, tag), 2000);
        if (reply == null) return false;
        String rpack = GreeJson.string(reply, "pack");
        String rtag = GreeJson.string(reply, "tag");
        String decrypted = enc == 1
                ? GreeCrypto.decryptV1(rpack, GreeCrypto.V1_KEY)
                : GreeCrypto.decryptV2(rpack, rtag, GreeCrypto.V2_KEY);
        if (decrypted == null) {
            decrypted = enc == 1
                    ? GreeCrypto.decryptV2(rpack, rtag, GreeCrypto.V2_KEY)
                    : GreeCrypto.decryptV1(rpack, GreeCrypto.V1_KEY);
        }
        if (decrypted == null) return false;
        String key = GreeJson.string(decrypted, "key");
        if (key == null || key.isEmpty()) return false;
        d.key = key;
        d.enc = enc;
        return true;
    }

    private static String transact(Device d, String inner) {
        String pack;
        String tag = null;
        if (d.enc == 2) {
            GreeCrypto.Pack p = GreeCrypto.encryptV2(inner, d.key);
            if (p == null) return null;
            pack = p.pack;
            tag = p.tag;
        } else {
            pack = GreeCrypto.encryptV1(inner, d.key);
            if (pack == null) return null;
        }
        String reply = request(d.ip, envelope("app", 0, d.mac, pack, tag), 1500);
        if (reply == null) return null;
        String rpack = GreeJson.string(reply, "pack");
        String rtag = GreeJson.string(reply, "tag");
        if (d.enc == 2) return GreeCrypto.decryptV2(rpack, rtag, d.key);
        return GreeCrypto.decryptV1(rpack, d.key);
    }

    static String envelope(String cid, int i, String tcid, String pack, String tag) {
        StringBuilder sb = new StringBuilder(160);
        sb.append("{\"cid\":\"").append(GreeJson.quote(cid))
                .append("\",\"i\":").append(i)
                .append(",\"t\":\"pack\",\"uid\":0,\"tcid\":\"")
                .append(GreeJson.quote(tcid))
                .append("\",\"pack\":\"").append(pack).append('"');
        if (tag != null && !tag.isEmpty()) {
            sb.append(",\"tag\":\"").append(tag).append('"');
        }
        sb.append('}');
        return sb.toString();
    }

    private static void drain(DatagramSocket socket, Map<String, Device> byMac, byte[] buf, int max) {
        for (int n = 0; n < max; n++) {
            DatagramPacket pkt = new DatagramPacket(buf, buf.length);
            try {
                socket.receive(pkt);
            } catch (SocketTimeoutException e) {
                return;
            } catch (Exception e) {
                return;
            }
            String json;
            String ip;
            try {
                json = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                ip = pkt.getAddress() == null ? "" : pkt.getAddress().getHostAddress();
            } catch (RuntimeException e) {
                logDrop("?", e.getClass().getSimpleName(), "");
                continue;
            }
            foldReply(byMac, json, ip, GreeClient::parseScanReply);
        }
    }

    /** 1 if the datagram left the socket, 0 if send failed. */
    private static int sendQuiet(DatagramSocket socket, byte[] payload, String host) {
        try {
            send(socket, payload, host);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    private static void send(DatagramSocket socket, byte[] payload, String host) throws Exception {
        InetAddress addr = InetAddress.getByName(host);
        socket.send(new DatagramPacket(payload, payload.length, addr, PORT));
    }

    static void logDrop(String ip, String reason, String json) {
        String snippet = json == null ? "" : json.substring(0, Math.min(120, json.length()));
        logLine("drop " + (ip == null ? "" : ip) + " " + reason + " " + snippet);
    }

    static void logLine(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (RuntimeException ignored) {
        }
    }

    private static String request(String ip, String body, int timeoutMs) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(Math.max(200, timeoutMs));
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            InetAddress addr = InetAddress.getByName(ip);
            socket.send(new DatagramPacket(payload, payload.length, addr, PORT));
            byte[] buf = new byte[2048];
            DatagramPacket pkt = new DatagramPacket(buf, buf.length);
            socket.receive(pkt);
            return new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        } finally {
            if (socket != null) socket.close();
        }
    }

    /** Android DhcpInfo address fields are little-endian ints. */
    static String broadcast(WifiManager wifi) {
        if (wifi == null) return null;
        try {
            DhcpInfo dhcp = wifi.getDhcpInfo();
            if (dhcp == null || dhcp.ipAddress == 0 || dhcp.netmask == 0) return null;
            int b = (dhcp.ipAddress & dhcp.netmask) | ~dhcp.netmask;
            return dotted(b);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String selfIp(WifiManager wifi) {
        if (wifi == null) return null;
        try {
            DhcpInfo dhcp = wifi.getDhcpInfo();
            if (dhcp != null && dhcp.ipAddress != 0) return dotted(dhcp.ipAddress);
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    static String dotted(int littleEndian) {
        return (littleEndian & 0xff) + "." + ((littleEndian >> 8) & 0xff) + "."
                + ((littleEndian >> 16) & 0xff) + "." + ((littleEndian >> 24) & 0xff);
    }

    static int[] octets(String ip) {
        if (ip == null) return null;
        int cut = ip.indexOf('%');
        if (cut >= 0) ip = ip.substring(0, cut);
        String[] p = ip.split("\\.");
        if (p.length != 4) return null;
        int[] o = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                o[i] = Integer.parseInt(p[i]);
                if (o[i] < 0 || o[i] > 255) return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return o;
    }
}
