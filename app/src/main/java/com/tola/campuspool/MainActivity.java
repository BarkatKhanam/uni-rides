package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Splash/router. If there's no signed-in Firebase Auth user (anonymous or
 * otherwise), send the person to RoleSelectActivity to pick a login flow —
 * same as before.
 *
 * If a session already exists (the person closed and reopened the app
 * without logging out), we DON'T show login again. Instead we check which
 * Firestore collection this uid's profile lives in — "students",
 * "drivers", or "admins" — and route straight to that role's home screen.
 * The only way back to RoleSelectActivity is an explicit logout (see
 * ProfileFragment / DriverProfileFragment "Log out" button).
 */
public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            goToRoleSelect();
            return;
        }

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("students").document(uid).get().addOnSuccessListener(studentDoc -> {
            if (studentDoc.exists()) {
                startActivity(new Intent(this, RiderMainActivity.class));
                finish();
                return;
            }
            db.collection("drivers").document(uid).get().addOnSuccessListener(driverDoc -> {
                if (driverDoc.exists()) {
                    startActivity(new Intent(this, DriverMainActivity.class));
                    finish();
                    return;
                }
                db.collection("admins").document(uid).get().addOnSuccessListener(adminDoc -> {
                    if (adminDoc.exists()) {
                        startActivity(new Intent(this, AdminMainActivity.class));
                    } else {
                        goToRoleSelect();
                    }
                    finish();
                }).addOnFailureListener(e -> goToRoleSelect());
            }).addOnFailureListener(e -> goToRoleSelect());
        }).addOnFailureListener(e -> goToRoleSelect());
    }

    private void goToRoleSelect() {
        startActivity(new Intent(this, RoleSelectActivity.class));
        finish();
    }
}