package com.ilac.hatirlatici;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** AlarmManager tetiklendiğinde çağrılır (uygulama kapalıyken de). */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        int id = intent.getIntExtra("id", 0);
        String action = intent.getAction();
        if (AlarmService.ACTION_TAKEN.equals(action)) {
            AlarmService.stopAlarm(c);
            return;
        }
        if (AlarmService.ACTION_SNOOZE.equals(action)) {
            Scheduler.snooze(c, id, 5);
            AlarmService.stopAlarm(c);
            return;
        }
        String type = intent.getStringExtra("type");
        Med m = Med.get(c, id);
        if (m == null) return;
        Scheduler.createChannels(c);

        if (Scheduler.TYPE_PRE.equals(type)) {
            Scheduler.scheduleType(c, m, Scheduler.TYPE_PRE); // yarın için tekrar kur
            showPreNotification(c, m);
        } else {
            if (Scheduler.TYPE_MAIN.equals(type)) Scheduler.scheduleType(c, m, Scheduler.TYPE_MAIN);
            c.getSystemService(NotificationManager.class).cancel(preNotifId(id));
            Intent s = new Intent(c, AlarmService.class);
            s.putExtra("id", id);
            try {
                c.startForegroundService(s);
            } catch (Exception e) {
                // Sistem servisi engellerse yine de sesli, tam ekran bir bildirim göster.
                showFallbackAlarm(c, m);
            }
        }
    }

    static int preNotifId(int id) {
        return 100000 + id;
    }

    private void showFallbackAlarm(Context c, Med m) {
        PendingIntent full = PendingIntent.getActivity(c, m.id, AlarmService.alarmActivityIntent(c, m.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, Scheduler.CH_PRE)
                .setSmallIcon(R.drawable.ic_pill)
                .setContentTitle("İlaç vakti! " + m.timeText())
                .setContentText(m.title())
                .setCategory(Notification.CATEGORY_ALARM)
                .setColor(c.getColor(R.color.primary))
                .setFullScreenIntent(full, true)
                .setContentIntent(full)
                .setAutoCancel(true)
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(preNotifId(m.id), n);
        } catch (SecurityException ignored) {
        }
    }

    private void showPreNotification(Context c, Med m) {
        Intent open = new Intent(c, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(c, m.id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = m.timeText() + " — " + m.title();
        Notification.Builder b = new Notification.Builder(c, Scheduler.CH_PRE)
                .setSmallIcon(R.drawable.ic_pill)
                .setContentTitle("5 dakika sonra ilaç vakti")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(
                        m.note == null || m.note.isEmpty() ? text : text + "\nNot: " + m.note))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setColor(c.getColor(R.color.primary))
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000L)
                .setContentIntent(pi);
        try {
            c.getSystemService(NotificationManager.class).notify(preNotifId(m.id), b.build());
        } catch (SecurityException ignored) {
        }
    }
}
