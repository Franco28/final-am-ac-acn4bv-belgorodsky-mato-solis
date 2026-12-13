package com.lms.hidratateapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

public final class RegisterActivity extends AppCompatActivity {

    private FirebaseAuth firebaseAuth;
    private EditText nameInput;
    private EditText emailInput;
    private EditText passwordInput;
    private EditText confirmInput;
    private Button registerButton;
    private Button backButton;
    private ProgressBar loadingIndicator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        firebaseAuth = FirebaseAuth.getInstance();
        nameInput = findViewById(R.id.etRegisterName);
        emailInput = findViewById(R.id.etRegisterEmail);
        passwordInput = findViewById(R.id.etRegisterPassword);
        confirmInput = findViewById(R.id.etRegisterConfirm);
        registerButton = findViewById(R.id.btnRegister);
        backButton = findViewById(R.id.btnRegisterBack);
        loadingIndicator = findViewById(R.id.progressRegister);

        registerButton.setOnClickListener(view -> register());
        backButton.setOnClickListener(view -> finish());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (firebaseAuth.getCurrentUser() != null && registerButton.isEnabled()) openMainScreen();
    }

    private void register() {
        String name = nameInput.getText().toString().trim();
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        String confirmation = confirmInput.getText().toString();

        if (!UserProfileRepository.validDisplayName(name)) {
            nameInput.setError(getString(R.string.profile_name_rules));
            nameInput.requestFocus();
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.setError(getString(R.string.auth_error_email));
            emailInput.requestFocus();
            return;
        }
        if (password.length() < 6) {
            passwordInput.setError(getString(R.string.auth_error_password_length));
            passwordInput.requestFocus();
            return;
        }
        if (!password.equals(confirmation)) {
            confirmInput.setError(getString(R.string.auth_error_password_mismatch));
            confirmInput.requestFocus();
            return;
        }

        setLoading(true);
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (!task.isSuccessful()) {
                        setLoading(false);
                        Exception error = task.getException();
                        Toast.makeText(this, registrationErrorMessage(error),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    FirebaseUser user = task.getResult().getUser();
                    if (user == null || !user.getUid().equals(firebaseAuth.getUid())) {
                        setLoading(false);
                        Toast.makeText(this, R.string.auth_error_register,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                            .setDisplayName(name)
                            .build();
                    user.updateProfile(profile).addOnCompleteListener(updateTask -> {
                        if (isDestroyed() || isFinishing()) return;
                        if (!user.getUid().equals(firebaseAuth.getUid())) {
                            finish();
                            return;
                        }
                        if (!updateTask.isSuccessful()) {
                            Toast.makeText(this, R.string.auth_register_profile_warning,
                                    Toast.LENGTH_LONG).show();
                        }
                        createFirestoreProfileAndOpen(name);
                    });
                });
    }

    /** El usuario ya existe en Auth; un error de Firestore no deshace esa cuenta. */
    private void createFirestoreProfileAndOpen(String name) {
        new UserProfileRepository().createCurrentProfile(this, name,
                new UserProfileRepository.SaveCallback() {
                    @Override
                    public void onSaved() {
                        setLoading(false);
                        openMainScreen();
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        setLoading(false);
                        Toast.makeText(RegisterActivity.this,
                                R.string.profile_creation_error, Toast.LENGTH_LONG).show();
                        openMainScreen();
                    }
                });
    }

    private int registrationErrorMessage(Exception error) {
        if (error instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) error).getErrorCode();
            switch (code) {
                case "ERROR_OPERATION_NOT_ALLOWED":
                case "CONFIGURATION_NOT_FOUND":
                    return R.string.auth_error_register_provider_disabled;
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return R.string.auth_error_register_email_in_use;
                case "ERROR_INVALID_EMAIL":
                    return R.string.auth_error_email;
                case "ERROR_WEAK_PASSWORD":
                    return R.string.auth_error_password_length;
                case "ERROR_TOO_MANY_REQUESTS":
                    return R.string.auth_error_register_rate_limited;
                default:
                    return R.string.auth_error_register;
            }
        }
        if (error instanceof FirebaseNetworkException) {
            return R.string.auth_error_register_network;
        }
        return R.string.auth_error_register;
    }

    private void setLoading(boolean loading) {
        nameInput.setEnabled(!loading);
        emailInput.setEnabled(!loading);
        passwordInput.setEnabled(!loading);
        confirmInput.setEnabled(!loading);
        registerButton.setEnabled(!loading);
        backButton.setEnabled(!loading);
        loadingIndicator.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void openMainScreen() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
