package com.ilac.hatirlatici;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import java.util.Calendar;

/** Alarmların AlarmManager ile kurulması. Uygulama kapalı olsa bile sistem bu alarmları tetikler. */
public class Scheduler {
    public static final String TYPE_PRE = "pre";       // 5 dk önce bildirim
    public static final String TYPE_MAIN = "main";     // tam vaktinde alarm
    public static final String TYPE_SNOOZE = "snooze"; // ertelenmiş alarm

    public static final int PRE_MINUTES = 5;

    public static final String CH_PRE = "pre_reminder";
    public static final String CH_ALARM = "alarm_v1";
    public static final String CH_INFO = "info";

    public static void createChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);

        NotificationChannel pre = new NotificationChannel(CH_PRE, "İlaç vakti yaklaşıyor (5 dk önce)",
                NotificationManager.IMPORTANCE_HIGH);
        pre.setDescription("İlaç saatinden 5 dakika önce gelen hatırlatma");
        pre.enableVibration(true);
        pre.setVibrationPattern(new long[]{0, 400, 200, 400});
        pre.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        nm.createNotificationChannel(pre);

        NotificationChannel alarm = new NotificationChannel(CH_ALARM, "İlaç alarmı",
                NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription("İlaç saati geldiğinde çalan alarm");
        alarm.setSound(null, null); // Ses servis tarafından alarm sesi olarak çalınır
        alarm.enableVibration(false);
        alarm.setBypassDnd(true);
        alarm.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alarm);

        NotificationChannel info = new NotificationChannel(CH_INFO, "Bilgi",
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(info);
    }

    /** Verilen dakika (gün içi) için bir sonraki gelecek zaman. */
    static long nextOccurrence(int minuteOfDay) {
        minuteOfDay = ((minuteOfDay % 1440) + 1440) % 1440;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        cal.set(Calendar.MINUTE, minuteOfDay % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 1000) cal.add(Calendar.DAY_OF_YEAR, 1);
        return cal.getTimeInMillis();
    }

    static PendingIntent alarmIntent(Context c, int id, String type) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.ilac.hatirlatici.ALARM." + type);
        i.setData(Uri.parse("ilac://" + id + "/" + type));
        i.putExtra("id", id);
        i.putExtra("type", type);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void schedule(Context c, Med m) {
        int mod = m.hour * 60 + m.minute;
        set(c, m.id, TYPE_PRE, nextOccurrence(mod - PRE_MINUTES), false);
        set(c, m.id, TYPE_MAIN, nextOccurrence(mod), true);
    }

    public static void scheduleType(Context c, Med m, String type) {
        int mod = m.hour * 60 + m.minute;
        if (TYPE_PRE.equals(type)) set(c, m.id, TYPE_PRE, nextOccurrence(mod - PRE_MINUTES), false);
        else if (TYPE_MAIN.equals(type)) set(c, m.id, TYPE_MAIN, nextOccurrence(mod), true);
    }

    public static void snooze(Context c, int id, int minutes) {
        set(c, id, TYPE_SNOOZE, System.currentTimeMillis() + minutes * 60_000L, true);
    }

    public static void cancel(Context c, int id) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        for (String t : new String[]{TYPE_PRE, TYPE_MAIN, TYPE_SNOOZE}) {
            PendingIntent pi = alarmIntent(c, id, t);
            am.cancel(pi);
            pi.cancel();
        }
    }

    public static void scheduleAll(Context c) {
        for (Med m : Med.all(c)) schedule(c, m);
    }

    public static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        return c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    private static void set(Context c, int id, String type, long when, boolean alarmClock) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = alarmIntent(c, id, type);
        try {
            if (!canExact(c)) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else if (alarmClock) {
                Intent show = new Intent(c, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(c, 1, show,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, showPi), pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }
}
