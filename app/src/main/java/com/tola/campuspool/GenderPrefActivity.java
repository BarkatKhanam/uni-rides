package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.model.StudentProfile;

/**
 * One-time profile completion screen shown right after a student's first
 * sign-in. Collects gender and the "match with same gender only" toggle
 * that RideMatcher.isCompatible() reads when filtering candidates.
 */
public class GenderPrefActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gender_pref);

        String email = getIntent().getStringExtra("email");
        String phoneNumber = getIntent().getStringExtra("phoneNumber");

        RadioGroup genderGroup = findViewById(R.id.gender_radio_group);
        Switch sameGenderSwitch = findViewById(R.id.switch_same_gender_only);
        Button continueBtn = findViewById(R.id.btn_save_profile);

        continueBtn.setOnClickListener(v -> {
            int checkedId = genderGroup.getCheckedRadioButtonId();
            if (checkedId == -1) {
                Toast.makeText(this, "Select a gender to continue", Toast.LENGTH_SHORT).show();
                return;
            }
            String gender = checkedId == R.id.radio_male ? "male"
                    : checkedId == R.id.radio_female ? "female" : "other";
            boolean matchSameGenderOnly = sameGenderSwitch.isChecked();

            String uid = FirebaseAuth.getInstance().getUid();
            StudentProfile profile = new StudentProfile(uid, email, phoneNumber, gender, matchSameGenderOnly);

            FirebaseFirestore.getInstance().collection("students").document(uid).set(profile)
                    .addOnSuccessListener(unused -> {
                        startActivity(new Intent(this, RiderMainActivity.class));
                        finish();
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Couldn't save profile: " + e.getMessage(), Toast.LENGTH_LONG).show());
        });
    }
}