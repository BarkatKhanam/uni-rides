package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import androidx.appcompat.app.AppCompatActivity;

/**
 * First real screen: choose which of the 3 login flows to enter.
 * Riders — campus-email gated (LoginActivity).
 * Drivers — phone-number + vehicle-registration gated (DriverLoginActivity).
 * Admins  — restricted email allowlist (AdminLoginActivity).
 *
 * These are three distinct Firebase Auth "identities" even though they share
 * one Firebase project — we tell them apart by which Firestore collection
 * their profile document lives in ("students" / "drivers" / "admins"),
 * checked server-side by Firestore security rules (see firestore.rules).
 */
public class RoleSelectActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_role_select);

        findViewById(R.id.btn_role_rider).setOnClickListener(v ->
                startActivity(new Intent(this, LoginActivity.class)));

        findViewById(R.id.btn_role_driver).setOnClickListener(v ->
                startActivity(new Intent(this, DriverLoginActivity.class)));

        findViewById(R.id.btn_role_admin).setOnClickListener(v ->
                startActivity(new Intent(this, AdminLoginActivity.class)));
    }
}
