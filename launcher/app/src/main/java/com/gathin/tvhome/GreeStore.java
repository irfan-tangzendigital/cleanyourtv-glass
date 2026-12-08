package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Per-unit Gree bind state on this TV only: mac → key, encryption version, last IP. A rescan
 * refreshes the IP; the key stays until the unit is bound again.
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
        if (key != null && !key.isEmpty()) {
            d.key = key;
            int enc = p.getInt(d.mac + ".enc", 0);
            if (enc != 0) d.enc = enc;
        }
    }

    static void updateIp(Context ctx, GreeClient.Device d) {
        if (d == null || d.mac == null || d.ip == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(d.mac + ".ip", d.ip)
                .apply();
    }
}
