package com.ilac.hatirlatici;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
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

    public static final String DAILY = "daily";
    public static final String WEEKLY = "weekly";
    public static final String ONCE = "once";
    public static final String[] DAY_SHORT = {"Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz"};
    public static final Locale TR = new Locale("tr", "TR");

    /** Tekrar türü: her gün / haftanın belirli günleri / tek sefer */
    public String repeat = DAILY;
    /** Haftanın günleri: bit0 = Pazartesi ... bit6 = Pazar */
    public int days = 0x7F;
    /** Başlangıç tarihi (yyyyMMdd), 0 = yok. Tek seferde alarmın tarihi. */
    public int startDate;
    /** Bitiş tarihi (yyyyMMdd), 0 = süresiz */
    public int endDate;

    public static int dateKey(Calendar c) {
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    public static Calendar fromKey(int key) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(key / 10000, (key / 100) % 100 - 1, key % 100);
        return c;
    }

    /** Pazartesi = 0 ... Pazar = 6 */
    public static int weekdayIndex(Calendar c) {
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    /** Bu takvim gününde alarm çalmalı mı? */
    public boolean matchesDay(Calendar day) {
        int k = dateKey(day);
        if (ONCE.equals(repeat)) return k == startDate;
        if (startDate > 0 && k < startDate) return false;
        if (endDate > 0 && k > endDate) return false;
        if (WEEKLY.equals(repeat)) return (days & (1 << weekdayIndex(day))) != 0;
        return true;
    }

    public static String formatDate(int key, boolean withWeekday) {
        return new SimpleDateFormat(withWeekday ? "d MMMM yyyy, EEEE" : "d MMM yyyy", TR)
                .format(fromKey(key).getTime());
    }

    public static String formatWhen(long millis) {
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(millis);
        Calendar today = Calendar.getInstance();
        int diff = dateKey(t) == dateKey(today) ? 0 : -1;
        today.add(Calendar.DAY_OF_YEAR, 1);
        if (dateKey(t) == dateKey(today)) diff = 1;
        String time = new SimpleDateFormat("HH:mm", TR).format(t.getTime());
        if (diff == 0) return "Bugün " + time;
        if (diff == 1) return "Yarın " + time;
        return new SimpleDateFormat("d MMMM EEEE", TR).format(t.getTime()) + " " + time;
    }

    /** "Her gün", "Pt, Ça, Cu", "21 Ara 2026 (tek sefer)" + bitiş bilgisi */
    public String scheduleText() {
        if (ONCE.equals(repeat)) return formatDate(startDate, false) + " (tek sefer)";
        String s;
        if (WEEKLY.equals(repeat) && days != 0x7F) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 7; i++) if ((days & (1 << i)) != 0) b.append(b.length() > 0 ? ", " : "").append(DAY_SHORT[i]);
            s = b.toString();
        } else {
            s = "Her gün";
        }
        int today = dateKey(Calendar.getInstance());
        if (startDate > today) s += " · " + formatDate(startDate, false) + "'dan itibaren";
        if (endDate > 0) s += " · " + formatDate(endDate, false) + " bitiş";
        return s;
    }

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
                m.repeat = o.optString("repeat", DAILY);
                m.days = o.optInt("days", 0x7F);
                m.startDate = o.optInt("startDate", 0);
                m.endDate = o.optInt("endDate", 0);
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
                o.put("repeat", m.repeat);
                o.put("days", m.days);
                o.put("startDate", m.startDate);
                o.put("endDate", m.endDate);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(KEY, arr.toString()).commit();
    }
}
