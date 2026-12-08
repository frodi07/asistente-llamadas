package es.yer.llamadas;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Ajustes y registro de llamadas filtradas (SharedPreferences). */
final class Store {
    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("asistente", Context.MODE_PRIVATE);
    }

    static synchronized JSONArray log(Context c) {
        try {
            return new JSONArray(prefs(c).getString("log", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static synchronized void add(Context c, String number, String action) {
        try {
            JSONArray old = log(c);
            JSONArray out = new JSONArray();
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("n", number);
            o.put("a", action);
            out.put(o);
            for (int i = 0; i < old.length() && i < 199; i++) out.put(old.get(i));
            prefs(c).edit().putString("log", out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static synchronized void clear(Context c) {
        prefs(c).edit().putString("log", "[]").apply();
    }

    /** ¿Rechazamos este número hace menos de windowMs? (para dejar pasar a quien insiste) */
    static synchronized boolean rejectedWithin(Context c, String number, long windowMs) {
        JSONArray a = log(c);
        long now = System.currentTimeMillis();
        String key = digits(number);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (now - o.optLong("t") > windowMs) break;
            if ("rejected".equals(o.optString("a")) && !key.isEmpty() && key.equals(digits(o.optString("n")))) return true;
        }
        return false;
    }

    static String digits(String s) {
        if (s == null) return "";
        String d = s.replaceAll("[^0-9]", "");
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }
}
