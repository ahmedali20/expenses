package com.ahmed.masrofy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Device-only store for detected spending SMS: pending prompts and dismissed ids. */
final class SmsQueue {
    private static final String PREF = "masrofy_sms";
    private static final String PENDING = "pending";
    private static final String DISMISSED = "dismissed";
    private static final int MAX_PENDING = 40;
    private static final int MAX_DISMISSED = 400;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean("enabled", true);
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean("enabled", on).apply();
    }

    static boolean asked(Context c) {
        return prefs(c).getBoolean("asked", false);
    }

    static void markAsked(Context c) {
        prefs(c).edit().putBoolean("asked", true).apply();
    }

    static JSONArray pending(Context c) {
        try {
            return new JSONArray(prefs(c).getString(PENDING, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static int count(Context c) {
        return pending(c).length();
    }

    static boolean dismissed(Context c, String id) {
        try {
            JSONArray a = new JSONArray(prefs(c).getString(DISMISSED, "[]"));
            for (int i = 0; i < a.length(); i++) if (id.equals(a.optString(i))) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    static boolean contains(Context c, String id) {
        JSONArray a = pending(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return true;
        }
        return false;
    }

    /** Adds a draft; returns true when it was new. */
    static boolean add(Context c, SmsParser.Draft d) {
        if (d == null || dismissed(c, d.id) || contains(c, d.id)) return false;
        JSONArray a = pending(c);
        JSONArray out = new JSONArray();
        out.put(parse(d.toJson()));
        for (int i = 0; i < a.length() && out.length() < MAX_PENDING; i++) out.put(a.opt(i));
        prefs(c).edit().putString(PENDING, out.toString()).apply();
        return true;
    }

    private static JSONObject parse(String json) {
        try {
            return new JSONObject(json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void remove(Context c, String id) {
        JSONArray a = pending(c);
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) out.put(o);
        }
        prefs(c).edit().putString(PENDING, out.toString()).apply();
    }

    static void reject(Context c, String id) {
        remove(c, id);
        JSONArray a;
        try {
            a = new JSONArray(prefs(c).getString(DISMISSED, "[]"));
        } catch (Exception e) {
            a = new JSONArray();
        }
        JSONArray out = new JSONArray();
        out.put(id);
        for (int i = 0; i < a.length() && out.length() < MAX_DISMISSED; i++) {
            String v = a.optString(i);
            if (!id.equals(v)) out.put(v);
        }
        prefs(c).edit().putString(DISMISSED, out.toString()).apply();
    }

    private SmsQueue() {
    }
}
