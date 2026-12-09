package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Admin login — email + password, but ALSO checked against an "admins"
 * Firestore collection server-side (see firestore.rules). Passing
 * Firebase Auth alone is not enough to reach the dashboard: the UID must
 * have a matching /admins/{uid} document, so you can't just sign up as
 * a normal user and guess your way into admin screens.
 */
public class AdminLoginActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_login);

        EditText emailInput = findViewById(R.id.admin_email_input);
        EditText passInput = findViewById(R.id.admin_password_input);
        Button loginBtn = findViewById(R.id.btn_admin_login);

        loginBtn.setOnClickListener(v -> {
            String email = emailInput.getText().toString().trim();
            String pass = passInput.getText().toString().trim();

            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, pass)
                    .addOnSuccessListener(result -> {
                        String uid = FirebaseAuth.getInstance().getUid();
                        FirebaseFirestore.getInstance().collection("admins").document(uid).get()
                                .addOnSuccessListener(doc -> {
                                    if (doc.exists()) {
                                        startActivity(new Intent(this, AdminMainActivity.class));
                                        finish();
                                    } else {
                                        FirebaseAuth.getInstance().signOut();
                                        Toast.makeText(this, "This account isn't an admin account.", Toast.LENGTH_LONG).show();
                                    }
                                });
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Login failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
        });
    }
}
