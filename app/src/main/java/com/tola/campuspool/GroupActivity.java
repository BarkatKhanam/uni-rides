package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.model.Group;

import java.util.List;

/**
 * Group-formed screen — shown immediately after RideMatcher finds a match.
 * Displays the riders who will be sharing the ride.
 *
 * CORRECTION: an earlier change here pointed this at a different,
 * unregistered standalone BookingActivity class, which crashed real
 * (non-demo) groups on "Continue to Booking" — the crash silently
 * restarted the app, which (thanks to persistent login) landed back on
 * Home, making it look like nothing happened rather than an obvious
 * error. Reverted to AdminMainActivity.BookingActivity — the actual
 * manifest-registered class HomeFragment's demo flow already uses
 * successfully.
 */
public class GroupActivity extends AppCompatActivity {

    private String groupId;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group);

        groupId = getIntent().getStringExtra("groupId");
        db = FirebaseFirestore.getInstance();

        if (groupId == null) {
            finish();
            return;
        }

        TextView ridersText = findViewById(R.id.group_riders_text);
        Button continueBtn = findViewById(R.id.btn_continue_to_booking);

        db.collection("groups").document(groupId).get().addOnSuccessListener(doc -> {
            Group group = doc.toObject(Group.class);
            if (group != null) {
                StringBuilder sb = new StringBuilder("Group formed!\n\n");
                List<String> names = group.riderNames;
                for (int i = 0; i < names.size(); i++) {
                    sb.append(names.get(i));
                    if (i < names.size() - 1) sb.append(" + ");
                }
                ridersText.setText(sb.toString());
            }
        }).addOnFailureListener(e -> {
            Toast.makeText(this, "Error loading group: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });

        continueBtn.setOnClickListener(v -> {
            Intent intent = new Intent(this, AdminMainActivity.BookingActivity.class);
            intent.putExtra("groupId", groupId);
            startActivity(intent);
            finish();
        });
    }
}