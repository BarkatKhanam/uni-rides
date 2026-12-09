package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.fare.FareSplitter;
import com.tola.campuspool.model.Group;

import java.util.List;
import java.util.Map;

/**
 * Final fare split screen for riders.
 * Shows the actual amounts each rider needs to pay based on the real metered fare
 * entered by the driver and the leg-based splitting logic.
 */
public class FareSplitActivity extends AppCompatActivity {

    private String groupId;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fare_split);

        groupId = getIntent().getStringExtra("groupId");
        db = FirebaseFirestore.getInstance();

        if (groupId == null) {
            finish();
            return;
        }

        TextView splitText = findViewById(R.id.fare_split_details);
        Button homeBtn = findViewById(R.id.btn_back_to_home);

        loadFinalSplit(splitText);

        homeBtn.setOnClickListener(v -> {
            Intent intent = new Intent(this, RiderMainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    private void loadFinalSplit(TextView splitText) {
        db.collection("groups").document(groupId).get().addOnSuccessListener(doc -> {
            Group group = doc.toObject(Group.class);
            if (group != null && "completed".equals(group.status)) {
                // In a real scenario, legDistances would be stored in the Group object
                // or calculated from rider pickup locations. Here we use demo proportions.
                List<String> riderIds = group.riderIds;
                double totalFare = group.totalFare;
                
                // Demo proportions for splitting (similar to BookingActivity)
                double[] legDistancesKm = new double[riderIds.size()];
                if (riderIds.size() == 3) {
                    legDistancesKm[0] = 2.1; legDistancesKm[1] = 1.4; legDistancesKm[2] = 0.7;
                } else if (riderIds.size() == 2) {
                    legDistancesKm[0] = 2.1; legDistancesKm[1] = 1.4;
                } else {
                    legDistancesKm[0] = 2.1;
                }

                Map<String, Double> split = FareSplitter.splitFare(riderIds, legDistancesKm, totalFare);

                StringBuilder sb = new StringBuilder("Total Fare: ₹" + (int)totalFare + "\n\n");
                for (int i = 0; i < riderIds.size(); i++) {
                    String uid = riderIds.get(i);
                    String name = group.riderNames.get(i);
                    Double amount = split.get(uid);
                    sb.append(String.format("• %s: ₹%.0f\n", name, amount));
                }
                splitText.setText(sb.toString());
            } else {
                splitText.setText("Trip data not available yet.");
            }
        }).addOnFailureListener(e -> {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }
}
