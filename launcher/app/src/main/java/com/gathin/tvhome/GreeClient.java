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
    static final int SCAN_MS = 3000;
    static final int TEMP_MIN = 16;
    static final int TEMP_MAX = 30;

    static final class Device {
        String ip;
        String mac;
        String cid;
        String name;
        String ver;
        String key;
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
        WifiManager wifi = ctx == null ? null
                : (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null) {
            try {
                if (!wifi.isWifiEnabled()) return new ArrayList<>();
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
            socket.setSoTimeout(250);
            byte[] payload = "{\"t\":\"scan\"}".getBytes(StandardCharsets.UTF_8);
            send(socket, payload, "255.255.255.255");
            String subnet = broadcast(wifi);
            if (subnet != null && !"255.255.255.255".equals(subnet)) {
                send(socket, payload, subnet);
            }
            long until = System.currentTimeMillis() + SCAN_MS;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < until) {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(pkt);
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (Exception e) {
                    break;
                }
                String json = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                String ip = pkt.getAddress() == null ? "" : pkt.getAddress().getHostAddress();
                Device d = parseScanReply(json, ip);
                if (d == null || d.mac == null) continue;
                Device prev = byMac.get(d.mac);
                if (prev == null) {
                    byMac.put(d.mac, d);
                    Log.i(TAG, d.ip + " " + d.mac + " " + d.name + " " + encLabel(d.enc));
                } else {
                    prev.ip = d.ip;
                }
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
        return new ArrayList<>(byMac.values());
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
        if (inner == null) return null;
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

    private static void send(DatagramSocket socket, byte[] payload, String host) throws Exception {
        InetAddress addr = InetAddress.getByName(host);
        socket.send(new DatagramPacket(payload, payload.length, addr, PORT));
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
            return (b & 0xff) + "." + ((b >> 8) & 0xff) + "." + ((b >> 16) & 0xff) + "."
                    + ((b >> 24) & 0xff);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
