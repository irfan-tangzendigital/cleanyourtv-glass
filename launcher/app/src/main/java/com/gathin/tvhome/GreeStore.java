package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-unit Gree bind state on this TV only: mac → key, encryption version, last IP. A rescan
 * refreshes the IP; the key stays until the unit is bound again. Remembered units still show
 * on the Aircon list when they stay quiet (offline).
 */
final class GreeStore {

    static final String PREFS = "gree";

    private GreeStore() { }

    static void save(Context ctx, GreeClient.Device d) {
        if (d == null || d.mac == null || d.mac.isEmpty()) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(d.mac + ".key", d.key == null ? "" : d.key)
                .putInt(d.mac + ".enc", d.enc)
                .putString(d.mac + ".ip", d.ip == null ? "" : d.ip)
                .putString(d.mac + ".name", d.name == null ? "" : d.name)
                .apply();
    }

    static void applySaved(Context ctx, GreeClient.Device d) {
        if (d == null || d.mac == null) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = p.getString(d.mac + ".key", null);
        d.alias = p.getString(d.mac + ".alias", d.alias == null ? "" : d.alias);
        if (key != null && !key.isEmpty()) {
            d.key = key;
            int enc = p.getInt(d.mac + ".enc", 0);
            if (enc != 0) d.enc = enc;
        }
    }

    static void updateIp(Context ctx, GreeClient.Device d) {
        remember(ctx, d);
    }

    /** Name, IP and scan enc without dropping a stored bind key. */
    static void remember(Context ctx, GreeClient.Device d) {
        if (d == null || d.mac == null || d.mac.isEmpty()) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        if (d.ip != null) e.putString(d.mac + ".ip", d.ip);
        if (d.name != null && !d.name.isEmpty()) e.putString(d.mac + ".name", d.name);
        if (d.enc != 0 && p.getInt(d.mac + ".enc", 0) == 0) e.putInt(d.mac + ".enc", d.enc);
        e.apply();
    }

    static List<GreeClient.Device> loadAll(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> macs = new LinkedHashSet<>();
        for (String k : p.getAll().keySet()) {
            int dot = k.lastIndexOf('.');
            if (dot <= 0) continue;
            String suf = k.substring(dot + 1);
            if ("key".equals(suf) || "enc".equals(suf) || "ip".equals(suf) || "name".equals(suf)
                    || "alias".equals(suf)) {
                macs.add(k.substring(0, dot));
            }
        }
        List<GreeClient.Device> out = new ArrayList<>();
        for (String mac : macs) {
            GreeClient.Device d = new GreeClient.Device();
            d.mac = mac;
            d.cid = mac;
            d.key = p.getString(mac + ".key", "");
            d.enc = p.getInt(mac + ".enc", 0);
            d.ip = p.getString(mac + ".ip", "");
            d.name = p.getString(mac + ".name", mac);
            if (d.name == null || d.name.isEmpty()) d.name = mac;
            d.alias = p.getString(mac + ".alias", "");
            out.add(d);
        }
        return out;
    }

    static void applyAlias(Context ctx, GreeClient.Device d) {
        if (d == null || d.mac == null) return;
        d.alias = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(d.mac + ".alias", d.alias == null ? "" : d.alias);
    }

    /** Empty alias reverts the list and title to the device name or mac. */
    static void saveAlias(Context ctx, String mac, String alias) {
        if (mac == null || mac.isEmpty()) return;
        String v = alias == null ? "" : alias.trim();
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(mac + ".alias", v)
                .apply();
    }

    static String displayName(GreeClient.Device d) {
        if (d == null) return "";
        if (d.alias != null) {
            String a = d.alias.trim();
            if (!a.isEmpty()) return a;
        }
        if (d.name != null && !d.name.isEmpty()) return d.name;
        return d.mac == null ? "" : d.mac;
    }
}
