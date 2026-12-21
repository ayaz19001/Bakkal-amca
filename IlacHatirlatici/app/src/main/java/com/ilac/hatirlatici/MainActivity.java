package com.ilac.hatirlatici;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private final List<Med> meds = new ArrayList<>();
    private Adapter adapter;
    private TextView empty, subtitle, warnText;
    private View warn;
    private Button warnBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Scheduler.createChannels(this);

        ListView list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        subtitle = findViewById(R.id.subtitle);
        warn = findViewById(R.id.warn);
        warnText = findViewById(R.id.warnText);
        warnBtn = findViewById(R.id.warnBtn);

        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, idd) -> openEdit(meds.get(pos).id));

        findViewById(R.id.addBtn).setOnClickListener(v -> openEdit(0));

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        Scheduler.scheduleAll(this);
        updateWarning();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateWarning();
    }

    private void openEdit(int id) {
        Intent i = new Intent(this, EditActivity.class);
        i.putExtra("id", id);
        startActivity(i);
    }

    private void refresh() {
        meds.clear();
        meds.addAll(Med.all(this));
        adapter.notifyDataSetChanged();
        empty.setVisibility(meds.isEmpty() ? View.VISIBLE : View.GONE);
        subtitle.setText(meds.isEmpty() ? "Hatırlatma kurmak için ilaç ekle"
                : meds.size() + " ilaç kayıtlı");
    }

    /** Arka planda güvenilir çalışma için gereken izinleri sırayla kontrol eder. */
    private void updateWarning() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        PowerManager pm = getSystemService(PowerManager.class);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                || !nm.areNotificationsEnabled()) {
            showWarn("Bildirimler kapalı. Hatırlatma gelmesi için bildirimlere izin ver.", "Bildirimleri aç", () -> {
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                safeStart(i);
            });
        } else if (!Scheduler.canExact(this)) {
            showWarn("Alarmların tam saatinde çalması için \"Alarm ve hatırlatıcı\" iznini ver.", "İzin ver", () ->
                    safeStart(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        } else if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
            showWarn("Alarm ekranının kilit ekranında açılması için tam ekran bildirim iznini ver.", "İzin ver", () ->
                    safeStart(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:" + getPackageName()))));
        } else if (!Settings.canDrawOverlays(this)) {
            showWarn("Alarm çalınca uygulamanın otomatik açılması için \"Diğer uygulamaların üzerinde göster\" iznini ver.",
                    "İzin ver", () -> safeStart(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()))));
        } else if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            showWarn("Uygulama kapalıyken de alarmın kesin çalması için pil kısıtlamasını kaldır.", "Kısıtlamayı kaldır", () ->
                    safeStart(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()))));
        } else {
            warn.setVisibility(View.GONE);
        }
    }

    private void showWarn(String text, String btn, Runnable r) {
        warn.setVisibility(View.VISIBLE);
        warnText.setText("⚠️  " + text);
        warnBtn.setText(btn);
        warnBtn.setOnClickListener(v -> r.run());
    }

    private void safeStart(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
            }
        }
    }

    private void confirmDelete(Med m) {
        new AlertDialog.Builder(this)
                .setTitle("Silinsin mi?")
                .setMessage(m.title() + " (" + m.timeText() + ") silinecek ve alarmı kapanacak.")
                .setPositiveButton("Sil", (d, w) -> {
                    Scheduler.cancel(this, m.id);
                    Med.delete(this, m.id);
                    refresh();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return meds.size();
        }

        @Override
        public Object getItem(int position) {
            return meds.get(position);
        }

        @Override
        public long getItemId(int position) {
            return meds.get(position).id;
        }

        @Override
        public View getView(int position, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_med, parent, false);
            Med m = meds.get(position);
            ((TextView) v.findViewById(R.id.time)).setText(m.timeText());
            ((TextView) v.findViewById(R.id.name)).setText(m.name);
            TextView mg = v.findViewById(R.id.mg);
            mg.setText(m.mgText());
            mg.setVisibility(m.mgText().isEmpty() ? View.GONE : View.VISIBLE);
            TextView sched = v.findViewById(R.id.sched);
            long next = Scheduler.next(m, 0);
            sched.setText(m.scheduleText() + "\n" + (next > 0 ? "Sıradaki: " + Med.formatWhen(next) : "✓ Süresi doldu"));
            sched.setTextColor(getColor(next > 0 ? R.color.primary_dark : R.color.text_soft));
            TextView note = v.findViewById(R.id.note);
            note.setText(m.note);
            note.setVisibility(m.note == null || m.note.isEmpty() ? View.GONE : View.VISIBLE);
            Button del = v.findViewById(R.id.del);
            del.setFocusable(false);
            del.setOnClickListener(b -> confirmDelete(m));
            return v;
        }
    }
}
