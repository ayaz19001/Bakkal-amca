package com.ilac.hatirlatici;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Locale;

/** İlaç ekleme / düzenleme ekranı. */
public class EditActivity extends Activity {
    private Med med;
    private Button timeBtn;
    private TextView timeInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        EditText name = findViewById(R.id.name);
        EditText mg = findViewById(R.id.mg);
        EditText note = findViewById(R.id.note);
        timeBtn = findViewById(R.id.timeBtn);
        timeInfo = findViewById(R.id.timeInfo);

        int id = getIntent().getIntExtra("id", 0);
        med = id != 0 ? Med.get(this, id) : null;
        if (med != null) {
            ((TextView) findViewById(R.id.title)).setText("İlacı Düzenle");
            name.setText(med.name);
            mg.setText(med.mg);
            note.setText(med.note);
        } else {
            med = new Med();
            Calendar c = Calendar.getInstance();
            c.add(Calendar.HOUR_OF_DAY, 1);
            med.hour = c.get(Calendar.HOUR_OF_DAY);
            med.minute = 0;
        }
        updateTime();

        timeBtn.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            med.hour = h;
            med.minute = m;
            updateTime();
        }, med.hour, med.minute, true).show());

        findViewById(R.id.save).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("İlaç adını yaz");
                name.requestFocus();
                return;
            }
            med.name = n;
            med.mg = mg.getText().toString().trim();
            med.note = note.getText().toString().trim();
            Med.save(this, med);
            Scheduler.cancel(this, med.id);
            Scheduler.schedule(this, med);
            Toast.makeText(this, "Kaydedildi. Her gün " + med.timeText() + " alarmı kuruldu.",
                    Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private void updateTime() {
        timeBtn.setText(med.timeText());
        int pre = ((med.hour * 60 + med.minute - Scheduler.PRE_MINUTES) % 1440 + 1440) % 1440;
        timeInfo.setText(String.format(Locale.US,
                "🔔 %02d:%02d — 5 dakika önce hatırlatma bildirimi\n⏰ %s — alarm çalar\nHer gün tekrarlanır.",
                pre / 60, pre % 60, med.timeText()));
    }
}
