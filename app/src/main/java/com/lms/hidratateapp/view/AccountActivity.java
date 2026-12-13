package com.lms.hidratateapp.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

abstract class AccountActivity extends AppCompatActivity {
    private String screenUid;
    private final FirebaseAuth.AuthStateListener listener = auth -> verifyAccount();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        screenUid = state == null ? (user == null ? null : user.getUid()) : state.getString("screenUid");
        verifyAccount();
    }

    protected final boolean hasSameAccount() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && user.getUid().equals(screenUid);
    }

    private void verifyAccount() {
        if (isFinishing() || hasSameAccount()) return;
        getWindow().getDecorView().setVisibility(View.INVISIBLE);
        Intent login = new Intent(this, LoginActivity.class);
        startActivity(login.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    @Override
    protected void onStart() {
        super.onStart();
        verifyAccount();
        FirebaseAuth.getInstance().addAuthStateListener(listener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        verifyAccount();
    }

    @Override
    protected void onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(listener);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("screenUid", screenUid);
    }
}
