package com.lms.hidratateapp;

import android.content.Intent;
import android.app.Activity;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class MainActivity extends AccountActivity {

    private CircularProgressView circularProgress;
    private TextView tvCurrentWater;
    private TextView tvGoal;
    private TextView tvPercentage;
    private EditText etCustomAmount;
    private LinearLayout historyContainer;
    private TextView tvEmptyHistory;

    private static final int DEFAULT_GOAL_ML = 2000;
    private int dailyGoalMl = DEFAULT_GOAL_ML;
    private WaterDatabaseHelper waterDatabase;

    private final ActivityResultLauncher<Intent> settingsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (!hasSameAccount()) return;
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    int newGoal = result.getData().getIntExtra(SettingsActivity.RESULT_GOAL_ML, dailyGoalMl);
                    if (newGoal >= 500 && newGoal <= 10000 && newGoal % 250 == 0) {
                        dailyGoalMl = newGoal;
                        updateUI();
                    }
                }
                // Una importación desde Configuración puede haber incorporado consumos al día.
                if (result.getResultCode() == Activity.RESULT_OK && !refreshDay()) loadTodayRecords();
            }
    );

    private int currentWater = 0;
    private final List<WaterRecord> recordList = new ArrayList<>();
    private final ExecutorService databaseExecutor = Executors.newSingleThreadExecutor();
    private String activeDayKey;
    private String activeUid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        FirebaseUser signedInUser = FirebaseAuth.getInstance().getCurrentUser();
        if (signedInUser == null) return;
        activeUid = signedInUser.getUid();
        // Al entrar a una cuenta, se restaura solamente su configuración de avisos.
        ReminderScheduler.schedule(this);
        waterDatabase = new WaterDatabaseHelper(this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        dailyGoalMl = HydrationPreferences.getDailyGoal(this);
        circularProgress = findViewById(R.id.circularProgress);
        tvCurrentWater = findViewById(R.id.tvCurrentWater);
        tvGoal = findViewById(R.id.tvGoal);
        tvPercentage = findViewById(R.id.tvPercentage);
        etCustomAmount = findViewById(R.id.etCustomAmount);
        historyContainer = findViewById(R.id.historyContainer);
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory);

        Button btn250 = findViewById(R.id.btn250);
        Button btn500 = findViewById(R.id.btn500);
        Button btn750 = findViewById(R.id.btn750);
        Button btnAdd = findViewById(R.id.btnAdd);

        btn250.setOnClickListener(v -> addWater(250));
        btn500.setOnClickListener(v -> addWater(500));
        btn750.setOnClickListener(v -> addWater(750));

        btnAdd.setOnClickListener(v -> {
            String text = etCustomAmount.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, R.string.error_empty_amount, Toast.LENGTH_SHORT).show();
                return;
            }
            int amount;
            try {
                amount = Integer.parseInt(text);
            } catch (NumberFormatException e) {
                Toast.makeText(this, R.string.error_invalid_amount, Toast.LENGTH_SHORT).show();
                return;
            }

            if (amount <= 0) {
                Toast.makeText(this, R.string.error_invalid_amount, Toast.LENGTH_SHORT).show();
                return;
            }

            if (amount > 5000) {
                Toast.makeText(this, R.string.error_amount_too_large, Toast.LENGTH_SHORT).show();
                return;
            }

            addWater(amount);
            etCustomAmount.setText("");
        });

        ScrollView mainScroll = findViewById(R.id.mainScroll);
        TextView todayNavItem = findViewById(R.id.todayNavItem);
        TextView settingsNavItem = findViewById(R.id.settingsNavItem);

        todayNavItem.setOnClickListener(v -> mainScroll.smoothScrollTo(0, 0));
        settingsNavItem.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.putExtra(SettingsActivity.EXTRA_CURRENT_GOAL_ML, dailyGoalMl);
            intent.putExtra(SettingsActivity.EXTRA_TODAY_CONSUMED_ML, currentWater);
            settingsLauncher.launch(intent);
        });

        updateUI();
    }

    private void addWater(int amount) {
        if (!hasSameAccount()) return;
        refreshDay();
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        databaseExecutor.execute(() -> {
            try {
                if (!hasSameAccount()) return;
                waterDatabase.insertRecord(activeUid, amount, timestamp);
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !canDisplay(requestedDay)) return;
                    int previous = currentWater;
                    displayRecords(today);
                    playWaterPourSound();
                    if (previous < dailyGoalMl && currentWater >= dailyGoalMl) {
                        Toast.makeText(this, R.string.goal_reached, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    private void removeRecord(WaterRecord record) {
        if (!hasSameAccount() || refreshDay() || !recordList.contains(record)) return;
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        databaseExecutor.execute(() -> {
            try {
                if (!hasSameAccount() || !requestedDay.equals(dayKey(System.currentTimeMillis()))
                        || !requestedDay.equals(dayKey(record.timestamp))) return;
                boolean deleted = waterDatabase.deleteRecord(activeUid, record.id);
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !canDisplay(requestedDay)) return;
                    displayRecords(today);
                    if (deleted) {
                        playWaterEraseSound();
                        Toast.makeText(this, R.string.record_deleted, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    private void loadTodayRecords() {
        final long timestamp = System.currentTimeMillis();
        final String requestedDay = dayKey(timestamp);
        if (!hasSameAccount()) return;
        databaseExecutor.execute(() -> {
            try {
                if (!hasSameAccount()) return;
                List<WaterRecord> today = waterDatabase.findRecordsForDay(activeUid, timestamp);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && canDisplay(requestedDay)) displayRecords(today);
                });
            } catch (RuntimeException exception) {
                handleDatabaseError(exception);
            }
        });
    }

    private void displayRecords(List<WaterRecord> today) {
        recordList.clear();
        recordList.addAll(today);
        long sum = 0L;
        for (WaterRecord record : today) sum += record.amount;
        currentWater = (int) Math.min(sum, Integer.MAX_VALUE);
        updateUI();
        rebuildHistoryViews();
    }

    private void handleDatabaseError(RuntimeException exception) {
        Log.e("HidratateApp", "Error de almacenamiento local", exception);
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed() && hasSameAccount()) {
                Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private boolean canDisplay(String requestedDay) {
        return hasSameAccount() && !refreshDay() && activeDayKey.equals(requestedDay);
    }

    private static String dayKey(long timestamp) {
        return new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(timestamp))
                + java.util.TimeZone.getDefault().getID();
    }

    private boolean refreshDay() {
        long now = System.currentTimeMillis();
        String day = dayKey(now);
        if (day.equals(activeDayKey)) return false;
        activeDayKey = day;
        Locale locale = Locale.forLanguageTag("es-AR");
        android.icu.text.SimpleDateFormat dateFormat = new android.icu.text.SimpleDateFormat(getString(R.string.header_date_pattern), locale);
        dateFormat.setContext(android.icu.text.DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE);
        ((TextView) findViewById(R.id.tvDate)).setText(dateFormat.format(new Date(now)));
        displayRecords(java.util.Collections.emptyList());
        loadTodayRecords();
        return true;
    }

    private final android.content.BroadcastReceiver clockReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context context, Intent intent) {
            if (hasSameAccount()) refreshDay();
        }
    };
    private boolean observingClock;

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clockReceiver, filter);
        observingClock = true;
        refreshDay();
    }

    @Override
    protected void onPause() {
        if (observingClock) unregisterReceiver(clockReceiver);
        observingClock = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (waterDatabase != null) {
            databaseExecutor.execute(() -> waterDatabase.close());
        }
        databaseExecutor.shutdown();
        super.onDestroy();
    }

    private void playWaterPourSound() {
        try {
            MediaPlayer mediaPlayer = MediaPlayer.create(this, R.raw.water_pour);
            if (mediaPlayer != null) {
                mediaPlayer.setOnCompletionListener(MediaPlayer::release);
                mediaPlayer.start();
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Error al reproducir el sonido water_pour", e);
        }
    }

    private void playWaterEraseSound() {
        try {
            MediaPlayer mediaPlayer = MediaPlayer.create(this, R.raw.water_erase);
            if (mediaPlayer != null) {
                mediaPlayer.setOnCompletionListener(MediaPlayer::release);
                mediaPlayer.start();
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Error al reproducir el sonido water_erase", e);
        }
    }

    private void updateUI() {
        tvCurrentWater.setText(getString(R.string.water_amount, String.valueOf(currentWater)));
        tvGoal.setText(getString(R.string.goal_amount, String.valueOf(dailyGoalMl)));

        int percentage = (int) Math.min(Integer.MAX_VALUE,
                Math.round(((double) currentWater / dailyGoalMl) * 100));
        tvPercentage.setText(getString(R.string.percentage, percentage));

        circularProgress.setProgress(percentage);
    }

    private void rebuildHistoryViews() {
        historyContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        if (recordList.isEmpty()) {
            tvEmptyHistory.setVisibility(View.VISIBLE);
        } else {
            tvEmptyHistory.setVisibility(View.GONE);
            SimpleDateFormat timeFormat = new SimpleDateFormat(getString(R.string.record_time_pattern), Locale.forLanguageTag("es-AR"));
            for (WaterRecord record : recordList) {
                View rowView = inflater.inflate(R.layout.item_history, historyContainer, false);
                TextView tvRecordAmount = rowView.findViewById(R.id.tvRecordAmount);
                TextView tvRecordTime = rowView.findViewById(R.id.tvRecordTime);
                ImageView btnDeleteRecord = rowView.findViewById(R.id.btnDeleteRecord);

                tvRecordAmount.setText(getString(R.string.water_amount, String.valueOf(record.amount)));
                tvRecordTime.setText(timeFormat.format(new Date(record.timestamp)));

                btnDeleteRecord.setOnClickListener(v -> removeRecord(record));

                historyContainer.addView(rowView);
            }
            TextView countView = new TextView(this);
            countView.setText(getResources().getQuantityString(
                    R.plurals.history_records_count, recordList.size(), recordList.size()));
            countView.setTextColor(getColor(R.color.text_secondary));
            countView.setTextSize(12);
            countView.setPadding(12, 8, 12, 8);
            historyContainer.addView(countView);
        }
    }
}
