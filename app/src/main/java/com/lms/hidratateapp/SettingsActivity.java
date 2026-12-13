package com.lms.hidratateapp;

import android.Manifest;
import android.app.AlertDialog;
import android.util.Log;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.widget.SwitchCompat;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.EditText;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import android.widget.Toast;

import androidx.annotation.NonNull;

import java.text.NumberFormat;
import java.util.Locale;

public class SettingsActivity extends AccountActivity {

    public static final String EXTRA_CURRENT_GOAL_ML = "com.lms.hidratateapp.CURRENT_GOAL_ML";
    public static final String EXTRA_TODAY_CONSUMED_ML = "com.lms.hidratateapp.TODAY_CONSUMED_ML";
    public static final String RESULT_GOAL_ML = "com.lms.hidratateapp.NEW_GOAL_ML";

    private static final int MIN_GOAL_ML = 500;
    private static final int MAX_GOAL_ML = 10000;
    private static final int STEP_ML = 250;

    private final NumberFormat formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-AR"));
    private TextView tvSettingsGoal;
    private int selectedGoalMl;
    private SwitchCompat remindersSwitch;
    private final UserProfileRepository profileRepository = new UserProfileRepository();
    private TextView tvCloudProfileName;
    private TextView tvCloudProfileEmail;
    private TextView tvCloudProfileStatus;
    private View progressCloudProfile;
    private Button btnReloadCloudProfile;
    private EditText etCloudProfileName;
    private Button btnSaveCloudProfile;
    private Button btnCreateCloudProfile;
    private View legacyRecordsCard;
    private Button btnImportLegacyWater;
    private final ExecutorService legacyExecutor = Executors.newSingleThreadExecutor();
    private WaterDatabaseHelper legacyDatabase;
    private String signedInUid;

    private final ActivityResultLauncher<String> permissionRequest = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!hasSameAccount()) return;
                if (granted) {
                    activateReminders();
                } else {
                    remindersSwitch.setChecked(false);
                    HydrationPreferences.saveRemindersEnabled(this, false);
                    ReminderScheduler.cancel(this);
                    Toast.makeText(this, R.string.reminder_permission_denied, Toast.LENGTH_LONG).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_settings);
        FirebaseUser signedInUser = FirebaseAuth.getInstance().getCurrentUser();
        if (signedInUser == null) return;
        signedInUid = signedInUser.getUid();
        legacyDatabase = new WaterDatabaseHelper(this);
        legacyRecordsCard = findViewById(R.id.legacyRecordsCard);
        btnImportLegacyWater = findViewById(R.id.btnImportLegacyWater);
        btnImportLegacyWater.setOnClickListener(v -> confirmLegacyImport());

        selectedGoalMl = getIntent().getIntExtra(EXTRA_CURRENT_GOAL_ML, 2000);
        if (selectedGoalMl < MIN_GOAL_ML || selectedGoalMl > MAX_GOAL_ML) {
            selectedGoalMl = 2000;
        }

        tvSettingsGoal = findViewById(R.id.tvSettingsGoal);
        TextView tvSettingsToday = findViewById(R.id.tvSettingsToday);
        int consumedMl = Math.max(0, getIntent().getIntExtra(EXTRA_TODAY_CONSUMED_ML, 0));
        tvSettingsToday.setText(getString(R.string.settings_today_consumption, formatter.format(consumedMl)));

        Button btnMinus = findViewById(R.id.btnGoalMinus);
        Button btnPlus = findViewById(R.id.btnGoalPlus);
        Button btnSave = findViewById(R.id.btnSaveGoal);
        Button btnBack = findViewById(R.id.btnSettingsBack);
        Button btnOpenTips = findViewById(R.id.btnOpenTips);
        Button btnLogout = findViewById(R.id.btnLogout);
        TextView tvSessionEmail = findViewById(R.id.tvSessionEmail);
        String currentEmail = signedInUser.getEmail();
        tvSessionEmail.setText(getString(R.string.auth_session_email,
                java.util.Objects.toString(currentEmail, "")));
        btnLogout.setOnClickListener(v -> signOut());

        tvCloudProfileName = findViewById(R.id.tvCloudProfileName);
        tvCloudProfileEmail = findViewById(R.id.tvCloudProfileEmail);
        tvCloudProfileStatus = findViewById(R.id.tvCloudProfileStatus);
        progressCloudProfile = findViewById(R.id.progressCloudProfile);
        btnReloadCloudProfile = findViewById(R.id.btnReloadCloudProfile);
        btnReloadCloudProfile.setOnClickListener(v -> loadProfileFromFirestore());
        etCloudProfileName = findViewById(R.id.etCloudProfileName);
        btnSaveCloudProfile = findViewById(R.id.btnSaveCloudProfile);
        btnCreateCloudProfile = findViewById(R.id.btnCreateCloudProfile);
        btnSaveCloudProfile.setOnClickListener(v -> saveProfileName());
        btnCreateCloudProfile.setOnClickListener(v -> recoverMissingProfile());

        btnMinus.setOnClickListener(v -> changeGoal(-STEP_ML));
        btnPlus.setOnClickListener(v -> changeGoal(STEP_ML));
        btnSave.setOnClickListener(v -> saveGoal());
        btnBack.setOnClickListener(v -> finish());
        btnOpenTips.setOnClickListener(v ->
                startActivity(new Intent(this, TipsActivity.class)));
        updateGoalText();
        configureReminders();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!isFinishing() && hasSameAccount()) {
            loadProfileFromFirestore();
            refreshLegacyImportState();
        }
    }

    private void loadProfileFromFirestore() {
        btnReloadCloudProfile.setEnabled(false);
        btnSaveCloudProfile.setVisibility(View.GONE);
        btnCreateCloudProfile.setVisibility(View.GONE);
        etCloudProfileName.setVisibility(View.GONE);
        progressCloudProfile.setVisibility(View.VISIBLE);
        tvCloudProfileStatus.setText(R.string.profile_loading);
        profileRepository.loadCurrentProfile(this, new UserProfileRepository.LoadCallback() {
            @Override
            public void onLoaded(@NonNull UserProfileRepository.Profile profile) {
                finishProfileLoading();
                tvCloudProfileName.setText(profile.displayName.isEmpty()
                        ? getString(R.string.profile_name_empty) : profile.displayName);
                tvCloudProfileEmail.setText(profile.email.isEmpty()
                        ? getString(R.string.profile_email_empty) : profile.email);
                tvCloudProfileStatus.setText(R.string.profile_loaded);
                etCloudProfileName.setText(profile.displayName);
                etCloudProfileName.setVisibility(View.VISIBLE);
                btnSaveCloudProfile.setVisibility(View.VISIBLE);
            }

            @Override
            public void onMissing() {
                finishProfileLoading();
                tvCloudProfileName.setText(R.string.profile_name_empty);
                tvCloudProfileEmail.setText(R.string.profile_email_empty);
                tvCloudProfileStatus.setText(R.string.profile_missing);
                btnCreateCloudProfile.setVisibility(View.VISIBLE);
            }

            @Override
            public void onError(@NonNull Exception error) {
                finishProfileLoading();
                tvCloudProfileStatus.setText(R.string.profile_error);
            }
        });
    }

    private void finishProfileLoading() {
        btnCreateCloudProfile.setEnabled(true);
        btnSaveCloudProfile.setEnabled(true);
        progressCloudProfile.setVisibility(View.GONE);
        btnReloadCloudProfile.setEnabled(true);
    }

    private void saveProfileName() {
        String name = etCloudProfileName.getText().toString().trim();
        if (!UserProfileRepository.validDisplayName(name)) {
            etCloudProfileName.setError(getString(R.string.profile_name_rules));
            etCloudProfileName.requestFocus();
            return;
        }
        btnReloadCloudProfile.setEnabled(false);
        btnSaveCloudProfile.setEnabled(false);
        profileRepository.updateCurrentDisplayName(this, name,
                new UserProfileRepository.UpdateCallback() {
                    @Override
                    public void onSaved() {
                        btnSaveCloudProfile.setEnabled(true);
                        Toast.makeText(SettingsActivity.this,
                                R.string.profile_saved, Toast.LENGTH_SHORT).show();
                        loadProfileFromFirestore();
                    }

                    @Override
                    public void onSavedWithAuthWarning() {
                        btnSaveCloudProfile.setEnabled(true);
                        Toast.makeText(SettingsActivity.this,
                                R.string.profile_save_warning, Toast.LENGTH_LONG).show();
                        loadProfileFromFirestore();
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        btnReloadCloudProfile.setEnabled(true);
                        btnSaveCloudProfile.setEnabled(true);
                        Toast.makeText(SettingsActivity.this,
                                R.string.profile_save_error, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Recuperación de cuentas de Auth creadas antes de agregar Firestore. */
    private void recoverMissingProfile() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            AuthSessionGuard.requireAuthenticated(this);
            return;
        }
        String displayName = user.getDisplayName();
        String name = UserProfileRepository.validDisplayName(displayName)
                ? displayName : getString(R.string.profile_default_name);
        btnReloadCloudProfile.setEnabled(false);
        btnCreateCloudProfile.setEnabled(false);
        profileRepository.createCurrentProfile(this, name,
                new UserProfileRepository.SaveCallback() {
                    @Override
                    public void onSaved() {
                        btnCreateCloudProfile.setEnabled(true);
                        Toast.makeText(SettingsActivity.this,
                                R.string.profile_recovered, Toast.LENGTH_SHORT).show();
                        loadProfileFromFirestore();
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        btnReloadCloudProfile.setEnabled(true);
                        btnCreateCloudProfile.setEnabled(true);
                        Toast.makeText(SettingsActivity.this,
                                R.string.profile_creation_error, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void refreshLegacyImportState() {
        if (legacyDatabase == null || !hasSameAccount()) return;
        legacyExecutor.execute(() -> {
            try {
                int legacyCount = legacyDatabase.countLegacyRecords();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && hasSameAccount()) {
                        legacyRecordsCard.setVisibility(legacyCount > 0 ? View.VISIBLE : View.GONE);
                    }
                });
            } catch (RuntimeException error) {
                Log.e("HidrateAPP", "No se pudo consultar el historial antiguo", error);
            }
        });
    }

    private void confirmLegacyImport() {
        if (!hasSameAccount()) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.legacy_import_title)
                .setMessage(R.string.legacy_import_warning)
                .setNegativeButton(R.string.legacy_import_cancel, (dialog, which) -> dialog.dismiss())
                .setPositiveButton(R.string.legacy_import_confirm, (dialog, which) -> importLegacyRecords())
                .show();
    }

    private void importLegacyRecords() {
        if (!hasSameAccount() || legacyDatabase == null) return;
        btnImportLegacyWater.setEnabled(false);
        final String ownerUid = signedInUid;
        legacyExecutor.execute(() -> {
            try {
                if (!hasSameAccount()) return;
                int count = legacyDatabase.claimLegacyRecords(ownerUid);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !hasSameAccount()) return;
                    Toast.makeText(this,
                            getResources().getQuantityString(R.plurals.legacy_import_result, count, count),
                            Toast.LENGTH_LONG).show();
                    // Al volver a Inicio se consulta SQLite otra vez y se refleja el historial.
                    // No modificamos la meta desde este flujo: los cambios sin guardar se descartan.
                    setResult(Activity.RESULT_OK);
                    finish();
                });
            } catch (RuntimeException error) {
                Log.e("HidrateAPP", "Error al importar registros antiguos", error);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !hasSameAccount()) return;
                    btnImportLegacyWater.setEnabled(true);
                    Toast.makeText(this, R.string.legacy_import_error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (legacyDatabase != null) legacyExecutor.execute(legacyDatabase::close);
        legacyExecutor.shutdown();
        super.onDestroy();
    }

    private void signOut() {
        // Cancelamos alarmas, pero conservamos la preferencia de esta cuenta.
        ReminderScheduler.cancel(this);
        androidx.core.app.NotificationManagerCompat.from(this).cancelAll();
        com.google.firebase.auth.FirebaseAuth.getInstance().signOut();

        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void configureReminders() {
        remindersSwitch = findViewById(R.id.switchReminders);
        Spinner spinner = findViewById(R.id.spinnerReminderInterval);
        Button testButton = findViewById(R.id.btnTestReminder);
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, R.array.reminder_intervals, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(HydrationPreferences.getReminderInterval(this) == 30 ? 0 : 1);
        remindersSwitch.setChecked(HydrationPreferences.remindersEnabled(this) && ReminderScheduler.canNotify(this));

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!hasSameAccount()) return;
                int minutes = position == 0 ? 30 : 60;
                if (minutes == HydrationPreferences.getReminderInterval(SettingsActivity.this, signedInUid)) return;
                HydrationPreferences.saveReminderInterval(SettingsActivity.this, minutes);
                if (HydrationPreferences.remindersEnabled(SettingsActivity.this)) {
                    ReminderScheduler.schedule(SettingsActivity.this);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        remindersSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!hasSameAccount()) return;
            if (!checked) {
                HydrationPreferences.saveRemindersEnabled(this, false);
                ReminderScheduler.cancel(this);
                return;
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else {
                activateReminders();
            }
        });

        testButton.setOnClickListener(v -> {
            if (ReminderNotifier.show(this)) {
                Toast.makeText(this, R.string.reminder_test_sent, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.reminder_permission_denied, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void activateReminders() {
        HydrationPreferences.saveRemindersEnabled(this, true);
        remindersSwitch.setChecked(true);
        ReminderScheduler.schedule(this);
    }

    private void changeGoal(int increment) {
        int updated = selectedGoalMl + increment;
        if (updated < MIN_GOAL_ML || updated > MAX_GOAL_ML) {
            Toast.makeText(this, R.string.settings_goal_limits, Toast.LENGTH_SHORT).show();
            return;
        }
        selectedGoalMl = updated;
        updateGoalText();
    }

    private void updateGoalText() {
        tvSettingsGoal.setText(getString(R.string.settings_goal_label, formatter.format(selectedGoalMl)));
    }

    private void saveGoal() {
        Intent data = new Intent();
        data.putExtra(RESULT_GOAL_ML, selectedGoalMl);
        if (!hasSameAccount()) return;
        HydrationPreferences.saveDailyGoal(this, signedInUid, selectedGoalMl);
        setResult(Activity.RESULT_OK, data);
        Toast.makeText(this, R.string.settings_goal_saved, Toast.LENGTH_SHORT).show();
        finish();
    }
}
