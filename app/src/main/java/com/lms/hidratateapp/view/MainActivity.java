package com.lms.hidratateapp.view;

import android.app.Activity;
import android.content.Intent;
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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.lms.hidratateapp.R;
import com.lms.hidratateapp.controller.HydrationController;
import com.lms.hidratateapp.model.HydrationRules;
import com.lms.hidratateapp.model.WaterRecord;
import com.lms.hidratateapp.service.ReminderScheduler;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AccountActivity implements HydrationController.Listener {

    private CircularProgressView circularProgress;
    private TextView tvCurrentWater;
    private TextView tvGoal;
    private TextView tvPercentage;
    private EditText etCustomAmount;
    private LinearLayout historyContainer;
    private TextView tvEmptyHistory;

    private static final int DEFAULT_GOAL_ML = 2000;
    private int dailyGoalMl = DEFAULT_GOAL_ML;
    private HydrationController controller;

    private final ActivityResultLauncher<Intent> settingsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (!hasSameAccount()) return;
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    int newGoal = result.getData().getIntExtra(SettingsActivity.RESULT_GOAL_ML, dailyGoalMl);
                    if (HydrationRules.validGoal(newGoal)) {
                        dailyGoalMl = newGoal;
                        updateUI();
                    }
                }
                // Una importación desde Configuración puede haber incorporado consumos al día.
                if (result.getResultCode() == Activity.RESULT_OK && !controller.refreshDay()) controller.loadTodayRecords();
            }
    );

    private int currentWater = 0;
    private final List<WaterRecord> recordList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        FirebaseUser signedInUser = FirebaseAuth.getInstance().getCurrentUser();
        if (signedInUser == null) return;
        // Al entrar a una cuenta, se restaura solamente su configuración de avisos.
        ReminderScheduler.schedule(this);
        controller = new HydrationController(this, signedInUser.getUid(), this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        dailyGoalMl = controller.goal();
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

        btn250.setOnClickListener(v -> controller.addWater(250));
        btn500.setOnClickListener(v -> controller.addWater(500));
        btn750.setOnClickListener(v -> controller.addWater(750));

        btnAdd.setOnClickListener(v -> {
            String text = etCustomAmount.getText().toString().trim();
            int amount = HydrationRules.parseAmount(text);
            if (amount <= 0) {
                int message = text.isEmpty() ? R.string.error_empty_amount
                        : amount == -1 ? R.string.error_amount_too_large : R.string.error_invalid_amount;
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                return;
            }

            controller.addWater(amount);
            etCustomAmount.setText("");
        });

        ScrollView mainScroll = findViewById(R.id.mainScroll);
        TextView todayNavItem = findViewById(R.id.todayNavItem);
        TextView settingsNavItem = findViewById(R.id.settingsNavItem);

        todayNavItem.setSelected(true);
        todayNavItem.setTypeface(todayNavItem.getTypeface(), android.graphics.Typeface.BOLD);
        todayNavItem.setOnClickListener(v -> mainScroll.smoothScrollTo(0, 0));
        settingsNavItem.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.putExtra(SettingsActivity.EXTRA_CURRENT_GOAL_ML, dailyGoalMl);
            intent.putExtra(SettingsActivity.EXTRA_TODAY_CONSUMED_ML, currentWater);
            settingsLauncher.launch(intent);
        });

        updateUI();
    }

    @Override
    public void records(List<WaterRecord> today, int total, HydrationController.Event event, boolean reachedGoal) {
        if (isFinishing() || !hasSameAccount()) return;
        recordList.clear();
        recordList.addAll(today);
        currentWater = total;
        updateUI();
        rebuildHistoryViews();
        if (event == HydrationController.Event.ADDED) {
            playWaterPourSound();
            if (reachedGoal)
                Toast.makeText(this, R.string.goal_reached, Toast.LENGTH_LONG).show();
        } else if (event == HydrationController.Event.DELETED) {
            playWaterEraseSound();
            Toast.makeText(this, R.string.record_deleted, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void error() {
        Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show();
    }

    @Override
    public void dayChanged(long now) {
        Locale locale = Locale.forLanguageTag("es-AR");
        android.icu.text.SimpleDateFormat dateFormat = new android.icu.text.SimpleDateFormat(getString(R.string.header_date_pattern), locale);
        dateFormat.setContext(android.icu.text.DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE);
        ((TextView) findViewById(R.id.tvDate)).setText(dateFormat.format(new Date(now)));
    }

    private final android.content.BroadcastReceiver clockReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context context, Intent intent) {
            if (hasSameAccount()) controller.refreshDay();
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
        controller.refreshDay();
    }

    @Override
    protected void onPause() {
        if (observingClock) unregisterReceiver(clockReceiver);
        observingClock = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (controller != null) controller.close();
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

        int percentage = HydrationRules.percentage(currentWater, dailyGoalMl);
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

                btnDeleteRecord.setOnClickListener(v -> controller.removeRecord(record));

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
