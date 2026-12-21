package com.ilac.hatirlatici;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/** Kilit ekranının üstünde açılan tam ekran alarm. */
public class AlarmActivity extends Activity {
    private int id;

    private final BroadcastReceiver doneReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_alarm);

        IntentFilter f = new IntentFilter(AlarmService.BROADCAST_DONE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(doneReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(doneReceiver, f);

        bind(getIntent());

        findViewById(R.id.taken).setOnClickListener(v -> send(AlarmService.ACTION_TAKEN));
        findViewById(R.id.snooze).setOnClickListener(v -> send(AlarmService.ACTION_SNOOZE));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        bind(intent);
    }

    private void bind(Intent intent) {
        id = intent.getIntExtra("id", 0);
        Med m = Med.get(this, id);
        if (m == null) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.time)).setText(m.timeText());
        ((TextView) findViewById(R.id.name)).setText(m.name);
        TextView mg = findViewById(R.id.mg);
        mg.setText(m.mgText());
        mg.setVisibility(m.mgText().isEmpty() ? View.GONE : View.VISIBLE);
        TextView note = findViewById(R.id.note);
        note.setText(m.note);
        note.setVisibility(m.note == null || m.note.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Alarmı doğrudan durdurur (servisi kapatır: ses + titreşim + bildirim gider). */
    private void send(String action) {
        if (AlarmService.ACTION_SNOOZE.equals(action)) {
            Scheduler.snooze(this, id, 5);
            android.widget.Toast.makeText(this, "5 dakika ertelendi", android.widget.Toast.LENGTH_SHORT).show();
        }
        AlarmService.stopAlarm(this);
        finish();
    }

    @Override
    public void onBackPressed() {
        // Geri tuşu alarmı kapatmasın; kullanıcı "Aldım" veya "Ertele" seçmeli.
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(doneReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
