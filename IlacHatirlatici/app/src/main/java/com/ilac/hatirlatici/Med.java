package com.ilac.hatirlatici;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Bir ilaç kaydı ve basit kalıcı depolama (SharedPreferences + JSON). */
public class Med {
    public int id;
    public String name = "";
    public String mg = "";
    public String note = "";
    public int hour;
    public int minute;

    public String timeText() {
        return String.format(Locale.US, "%02d:%02d", hour, minute);
    }

    public String mgText() {
        return mg == null || mg.isEmpty() ? "" : mg + " mg";
    }

    /** "Parol 500 mg" */
    public String title() {
        String m = mgText();
        return m.isEmpty() ? name : name + " " + m;
    }

    // ---------- Depolama ----------

    private static final String PREFS = "ilac_data";
    private static final String KEY = "meds";
    private static final String KEY_NEXT_ID = "next_id";

    private static SharedPreferences prefs(Context c) {
        // Cihaz açılırken (kilit açılmadan) de okunabilsin diye cihaz korumalı depolama kullanılır.
        Context dc = c.createDeviceProtectedStorageContext();
        try { dc.moveSharedPreferencesFrom(c, PREFS); } catch (Exception ignored) { }
        return dc.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<Med> all(Context c) {
        List<Med> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Med m = new Med();
                m.id = o.getInt("id");
                m.name = o.optString("name");
                m.mg = o.optString("mg");
                m.note = o.optString("note");
                m.hour = o.optInt("hour");
                m.minute = o.optInt("minute");
                list.add(m);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> (a.hour * 60 + a.minute) - (b.hour * 60 + b.minute));
        return list;
    }

    public static Med get(Context c, int id) {
        for (Med m : all(c)) if (m.id == id) return m;
        return null;
    }

    public static synchronized void save(Context c, Med med) {
        List<Med> list = all(c);
        if (med.id == 0) {
            SharedPreferences p = prefs(c);
            med.id = p.getInt(KEY_NEXT_ID, 1);
            p.edit().putInt(KEY_NEXT_ID, med.id + 1).apply();
            list.add(med);
        } else {
            for (int i = 0; i < list.size(); i++) if (list.get(i).id == med.id) list.set(i, med);
        }
        write(c, list);
    }

    public static synchronized void delete(Context c, int id) {
        List<Med> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        write(c, list);
    }

    private static void write(Context c, List<Med> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Med m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("name", m.name);
                o.put("mg", m.mg);
                o.put("note", m.note);
                o.put("hour", m.hour);
                o.put("minute", m.minute);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(KEY, arr.toString()).commit();
    }
}
