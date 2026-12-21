package com.ilac.hatirlatici;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Locale;

/** İlaç ekleme / düzenleme ekranı. */
public class EditActivity extends Activity {
    private Med med;
    private Button timeBtn, startBtn, endBtn, endClear, repDaily, repWeekly, repOnce;
    private final Button[] dayBtns = new Button[7];
    private TextView timeInfo, startLabel;
    private View endBox, daysRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        EditText name = findViewById(R.id.name);
        EditText mg = findViewById(R.id.mg);
        EditText note = findViewById(R.id.note);
        timeBtn = findViewById(R.id.timeBtn);
        timeInfo = findViewById(R.id.timeInfo);
        startBtn = findViewById(R.id.startBtn);
        startLabel = findViewById(R.id.startLabel);
        endBtn = findViewById(R.id.endBtn);
        endClear = findViewById(R.id.endClear);
        endBox = findViewById(R.id.endBox);
        daysRow = findViewById(R.id.daysRow);
        repDaily = findViewById(R.id.repDaily);
        repWeekly = findViewById(R.id.repWeekly);
        repOnce = findViewById(R.id.repOnce);

        int today = Med.dateKey(Calendar.getInstance());
        int id = getIntent().getIntExtra("id", 0);
        med = id != 0 ? Med.get(this, id) : null;
        if (med != null) {
            ((TextView) findViewById(R.id.title)).setText("İlacı Düzenle");
            name.setText(med.name);
            mg.setText(med.mg);
            note.setText(med.note);
            if (med.startDate == 0) med.startDate = today;
        } else {
            med = new Med();
            Calendar c = Calendar.getInstance();
            c.add(Calendar.HOUR_OF_DAY, 1);
            med.hour = c.get(Calendar.HOUR_OF_DAY);
            med.minute = 0;
            med.startDate = today;
        }

        // Haftanın günleri butonları
        LinearLayout row = (LinearLayout) daysRow;
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 7; i++) {
            Button b = new Button(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (46 * dp), 1f);
            if (i > 0) lp.leftMargin = (int) (4 * dp);
            b.setLayoutParams(lp);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(0, 0, 0, 0);
            b.setAllCaps(false);
            b.setTextSize(14);
            b.setText(Med.DAY_SHORT[i]);
            final int bit = 1 << i;
            b.setOnClickListener(v -> {
                med.days ^= bit;
                refreshUi();
            });
            dayBtns[i] = b;
            row.addView(b);
        }

        repDaily.setOnClickListener(v -> setRepeat(Med.DAILY));
        repWeekly.setOnClickListener(v -> setRepeat(Med.WEEKLY));
        repOnce.setOnClickListener(v -> setRepeat(Med.ONCE));

        timeBtn.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            med.hour = h;
            med.minute = m;
            refreshUi();
        }, med.hour, med.minute, true).show());

        startBtn.setOnClickListener(v -> pickDate(med.startDate, key -> {
            med.startDate = key;
            if (med.endDate > 0 && med.endDate < key) med.endDate = 0;
            refreshUi();
        }));
        endBtn.setOnClickListener(v -> pickDate(med.endDate > 0 ? med.endDate : med.startDate, key -> {
            if (key < med.startDate) {
                Toast.makeText(this, "Bitiş tarihi başlangıçtan önce olamaz", Toast.LENGTH_SHORT).show();
                return;
            }
            med.endDate = key;
            refreshUi();
        }));
        endClear.setOnClickListener(v -> {
            med.endDate = 0;
            refreshUi();
        });

        refreshUi();

        findViewById(R.id.save).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("İlaç adını yaz");
                name.requestFocus();
                return;
            }
            if (Med.WEEKLY.equals(med.repeat) && med.days == 0) {
                Toast.makeText(this, "En az bir gün seç", Toast.LENGTH_SHORT).show();
                return;
            }
            long next = Scheduler.next(med, 0);
            if (next < 0) {
                Toast.makeText(this, "Seçtiğin tarih ve saat geçmişte kalıyor", Toast.LENGTH_LONG).show();
                return;
            }
            med.name = n;
            med.mg = mg.getText().toString().trim();
            med.note = note.getText().toString().trim();
            Med.save(this, med);
            Scheduler.cancel(this, med.id);
            Scheduler.schedule(this, med);
            Toast.makeText(this, "Kaydedildi. İlk alarm: " + Med.formatWhen(next), Toast.LENGTH_LONG).show();
            finish();
        });
    }

    interface DateCb {
        void onDate(int key);
    }

    private void pickDate(int key, DateCb cb) {
        Calendar c = key > 0 ? Med.fromKey(key) : Calendar.getInstance();
        DatePickerDialog d = new DatePickerDialog(this, (dp, y, m, day) -> cb.onDate(y * 10000 + (m + 1) * 100 + day),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        Calendar min = Calendar.getInstance();
        min.set(Calendar.HOUR_OF_DAY, 0);
        min.set(Calendar.MINUTE, 0);
        d.getDatePicker().setMinDate(min.getTimeInMillis() - 1000);
        d.getDatePicker().setFirstDayOfWeek(Calendar.MONDAY);
        d.show();
    }

    private void setRepeat(String r) {
        med.repeat = r;
        if (Med.WEEKLY.equals(r) && med.days == 0) med.days = 0x7F;
        refreshUi();
    }

    private void style(Button b, boolean on) {
        b.setBackgroundResource(on ? R.drawable.chip_on : R.drawable.chip_off);
        b.setTextColor(on ? 0xFFFFFFFF : getColor(R.color.text));
    }

    private void refreshUi() {
        boolean once = Med.ONCE.equals(med.repeat);
        boolean weekly = Med.WEEKLY.equals(med.repeat);
        style(repDaily, Med.DAILY.equals(med.repeat));
        style(repWeekly, weekly);
        style(repOnce, once);
        daysRow.setVisibility(weekly ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 7; i++) style(dayBtns[i], (med.days & (1 << i)) != 0);

        startLabel.setText(once ? "Tarih" : "Başlangıç tarihi");
        startBtn.setText("📅  " + Med.formatDate(med.startDate, true));
        endBox.setVisibility(once ? View.GONE : View.VISIBLE);
        endBtn.setText(med.endDate > 0 ? "📅  " + Med.formatDate(med.endDate, true) : "Yok (süresiz)");
        endClear.setVisibility(med.endDate > 0 ? View.VISIBLE : View.GONE);

        timeBtn.setText(med.timeText());
        int pre = ((med.hour * 60 + med.minute - Scheduler.PRE_MINUTES) % 1440 + 1440) % 1440;
        long next = Scheduler.next(med, 0);
        String nextText = next > 0 ? "Sıradaki alarm: " + Med.formatWhen(next)
                : "⚠️ Bu tarih/saat geçmiş, alarm çalmaz";
        timeInfo.setText(String.format(Locale.US,
                "🔔 %02d:%02d — 5 dakika önce hatırlatma\n⏰ %s — alarm çalar\n%s",
                pre / 60, pre % 60, med.timeText(), nextText));
    }
}
