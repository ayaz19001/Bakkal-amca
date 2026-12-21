package com.ilac.hatirlatici;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Alarm sesini çalan, titreşen ve tam ekran alarm ekranını açan ön plan servisi. */
public class AlarmService extends Service {
    public static final String ACTION_TAKEN = "com.ilac.hatirlatici.TAKEN";
    public static final String ACTION_SNOOZE = "com.ilac.hatirlatici.SNOOZE";
    public static final String BROADCAST_DONE = "com.ilac.hatirlatici.ALARM_DONE";

    private static final int NOTIF_ID = 4242;
    private static final long MAX_RING_MS = 5 * 60_000L; // 5 dk sonra kendiliğinden susar

    private MediaPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int currentId = 0;

    /** Her durumda alarmı susturur ve servisi kapatır. */
    public static void stopAlarm(Context c) {
        c.stopService(new Intent(c, AlarmService.class));
        c.getSystemService(NotificationManager.class).cancel(NOTIF_ID);
        c.sendBroadcast(new Intent(BROADCAST_DONE).setPackage(c.getPackageName()));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        int id = intent == null ? 0 : intent.getIntExtra("id", 0);

        if (ACTION_TAKEN.equals(action)) {
            finishAlarm(null);
            return START_NOT_STICKY;
        }
        if (ACTION_SNOOZE.equals(action)) {
            Scheduler.snooze(this, id != 0 ? id : currentId, 5);
            finishAlarm("5 dakika ertelendi");
            return START_NOT_STICKY;
        }

        Med m = Med.get(this, id);
        if (m == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        currentId = id;
        Scheduler.createChannels(this);
        Notification n = buildNotification(m);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
        startRinging();

        // Ekran açıksa tam ekran bildirim sadece üstte görünür; alarm ekranını da açmayı dene.
        try {
            startActivity(alarmActivityIntent(this, m.id));
        } catch (Exception ignored) {
        }

        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> missed(m), MAX_RING_MS);
        return START_NOT_STICKY;
    }

    static Intent alarmActivityIntent(Context c, int id) {
        Intent i = new Intent(c, AlarmActivity.class);
        i.putExtra("id", id);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        return i;
    }

    private Notification buildNotification(Med m) {
        PendingIntent full = PendingIntent.getActivity(this, m.id, alarmActivityIntent(this, m.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent taken = new Intent(this, AlarmReceiver.class).setAction(ACTION_TAKEN).putExtra("id", m.id);
        Intent snooze = new Intent(this, AlarmReceiver.class).setAction(ACTION_SNOOZE).putExtra("id", m.id);
        PendingIntent takenPi = PendingIntent.getBroadcast(this, 1, taken,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent snoozePi = PendingIntent.getBroadcast(this, 2, snooze,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String text = m.title() + (m.note == null || m.note.isEmpty() ? "" : "\nNot: " + m.note);
        return new Notification.Builder(this, Scheduler.CH_ALARM)
                .setSmallIcon(R.drawable.ic_pill)
                .setContentTitle("İlaç vakti! " + m.timeText())
                .setContentText(m.title())
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(getColor(R.color.primary))
                .setOngoing(true)
                .setFullScreenIntent(full, true)
                .setContentIntent(full)
                .addAction(new Notification.Action.Builder(null, "Durdur", takenPi).build())
                .addAction(new Notification.Action.Builder(null, "5 dk ertele", snoozePi).build())
                .build();
    }

    private void startRinging() {
        stopRinging();
        PowerManager pm = getSystemService(PowerManager.class);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ilac:alarm");
        wakeLock.acquire(MAX_RING_MS + 30_000L);

        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception e) {
            try {
                player = MediaPlayer.create(this, RingtoneManager.getActualDefaultRingtoneUri(this,
                        RingtoneManager.TYPE_RINGTONE));
                if (player != null) {
                    player.setLooping(true);
                    player.start();
                }
            } catch (Exception ignored) {
            }
        }

        vibrator = getSystemService(Vibrator.class);
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 800, 600, 800, 600};
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        }
    }

    private void stopRinging() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
        if (vibrator != null) vibrator.cancel();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
    }

    /** 5 dk boyunca kimse dokunmadıysa: sustur ve "kaçırıldı" bildirimi bırak. */
    private void missed(Med m) {
        stopRinging();
        PendingIntent pi = PendingIntent.getActivity(this, m.id, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, Scheduler.CH_PRE)
                .setSmallIcon(R.drawable.ic_pill)
                .setContentTitle("İlacını aldın mı?")
                .setContentText(m.timeText() + " — " + m.title())
                .setColor(getColor(R.color.primary))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        try {
            getSystemService(NotificationManager.class).notify(200000 + m.id, n);
        } catch (SecurityException ignored) {
        }
        finishAlarm(null);
    }

    private void finishAlarm(String toast) {
        handler.removeCallbacksAndMessages(null);
        stopRinging();
        Intent done = new Intent(BROADCAST_DONE).setPackage(getPackageName());
        sendBroadcast(done);
        if (toast != null) {
            android.widget.Toast.makeText(this, toast, android.widget.Toast.LENGTH_SHORT).show();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopRinging();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
