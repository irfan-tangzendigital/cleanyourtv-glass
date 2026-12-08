package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;

/**
 * Small JSON field walks for Gree UDP packs. JVM tests must not hit android.jar JSON stubs.
 */
final class GreeJson {

    private GreeJson() { }

    static String string(String json, String key) {
        if (json == null || key == null) return null;
        int at = indexOfKey(json, key);
        if (at < 0) return null;
        int colon = json.indexOf(':', at + key.length() + 2);
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length() && json.charAt(i) <= ' ') i++;
        if (i >= json.length()) return null;
        if (json.charAt(i) == '"') {
            int end = json.indexOf('"', i + 1);
            if (end < 0) return null;
            return json.substring(i + 1, end);
        }
        int end = i;
        while (end < json.length()) {
            char c = json.charAt(end);
            if (c == ',' || c == '}' || c == ']' || c <= ' ') break;
            end++;
        }
        if (end == i) return null;
        String v = json.substring(i, end);
        return "null".equals(v) ? null : v;
    }

    static int integer(String json, String key, int fallback) {
        String v = string(json, key);
        if (v == null) return fallback;
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    static String[] strings(String json, String key) {
        String body = arrayBody(json, key);
        if (body == null) return new String[0];
        List<String> values = new ArrayList<>();
        int i = 0;
        while (i < body.length()) {
            int q = body.indexOf('"', i);
            if (q < 0) break;
            int end = body.indexOf('"', q + 1);
            if (end < 0) break;
            values.add(body.substring(q + 1, end));
            i = end + 1;
        }
        return values.toArray(new String[0]);
    }

    static int[] ints(String json, String key) {
        String body = arrayBody(json, key);
        if (body == null) return new int[0];
        List<Integer> values = new ArrayList<>();
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (c == '-' || (c >= '0' && c <= '9')) {
                int end = i + 1;
                while (end < body.length()) {
                    char d = body.charAt(end);
                    if (d >= '0' && d <= '9') end++;
                    else break;
                }
                try {
                    values.add(Integer.parseInt(body.substring(i, end)));
                } catch (NumberFormatException ignored) {
                }
                i = end;
            } else {
                i++;
            }
        }
        int[] out = new int[values.size()];
        for (int n = 0; n < values.size(); n++) out[n] = values.get(n);
        return out;
    }

    static String quote(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** The quoted key followed by a colon, not a matching value such as {@code "t":"pack"}. */
    private static int indexOfKey(String json, String key) {
        String needle = "\"" + key + "\"";
        int from = 0;
        while (from < json.length()) {
            int at = json.indexOf(needle, from);
            if (at < 0) return -1;
            int i = at + needle.length();
            while (i < json.length() && json.charAt(i) <= ' ') i++;
            if (i < json.length() && json.charAt(i) == ':') return at;
            from = at + 1;
        }
        return -1;
    }

    private static String arrayBody(String json, String key) {
        if (json == null || key == null) return null;
        int at = indexOfKey(json, key);
        if (at < 0) return null;
        int colon = json.indexOf(':', at + key.length() + 2);
        if (colon < 0) return null;
        int open = json.indexOf('[', colon);
        if (open < 0) return null;
        int depth = 0;
        for (int i = open; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '[') depth++;
            else if (c == ']') {
                depth--;
                if (depth == 0) return json.substring(open + 1, i);
            }
        }
        return null;
    }
}
