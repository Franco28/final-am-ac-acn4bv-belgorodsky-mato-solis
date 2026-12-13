package com.lms.hidratateapp.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.lms.hidratateapp.R;
import com.lms.hidratateapp.controller.AuthController;

public final class RegisterActivity extends AppCompatActivity implements AuthController.Listener {

    private AuthController controller;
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
        nameInput = findViewById(R.id.etRegisterName);
        emailInput = findViewById(R.id.etRegisterEmail);
        passwordInput = findViewById(R.id.etRegisterPassword);
        confirmInput = findViewById(R.id.etRegisterConfirm);
        registerButton = findViewById(R.id.btnRegister);
        backButton = findViewById(R.id.btnRegisterBack);
        loadingIndicator = findViewById(R.id.progressRegister);

        registerButton.setOnClickListener(view -> register());
        backButton.setOnClickListener(view -> finish());

        AuthController retained = (AuthController) getLastCustomNonConfigurationInstance();
        controller = retained != null ? retained : new AuthController();
        controller.attach(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (controller.readyToEnter()) openMainScreen();
    }

    private void register() {
        String name = nameInput.getText().toString().trim();
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        String confirmation = confirmInput.getText().toString();

        controller.register(name, email, password, confirmation);
    }

    @Override
    public void invalid(int field, int message) {
        EditText input = findViewById(field);
        input.setError(getString(message));
        input.requestFocus();
    }

    @Override
    public void message(int message) {
        if (!isFinishing()) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        return controller;
    }

    @Override
    protected void onDestroy() {
        controller.close();
        super.onDestroy();
    }

    public void setLoading(boolean loading) {
        nameInput.setEnabled(!loading);
        emailInput.setEnabled(!loading);
        passwordInput.setEnabled(!loading);
        confirmInput.setEnabled(!loading);
        registerButton.setEnabled(!loading);
        backButton.setEnabled(!loading);
        loadingIndicator.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    public void openMainScreen() {
        if (isFinishing()) return;
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
