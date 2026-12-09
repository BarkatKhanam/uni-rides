package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.fare.FareSplitter;

import java.util.List;
import java.util.Map;

/**
 * Shown right after a group locks (3/3) — one step before mates-confirmation
 * and the live map. Riders see an ESTIMATED automated split here (computed
 * from expected leg distances, before the trip has actually run) purely so
 * nobody commits blind. The real, final split — using the actual metered
 * fare entered after the trip — is computed again by FareSplitActivity at
 * the end, which is what "show later" means: this screen previews it,
 * FareSplitActivity finalizes it.
 */
public class BookingActivity extends AppCompatActivity {

    private String groupId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking);

        groupId = getIntent().getStringExtra("groupId");

        // Demo values — in production these come from the actual matched
        // Group + RideMatcher leg distances rather than being hardcoded.
        List<String> riderIds = List.of("uid_you", "uid_riya", "uid_karan");
        double[] legDistancesKm = {2.1, 1.4, 0.7};
        double estimatedTotalFare = 130.0;

        Map<String, Double> estimatedSplit = FareSplitter.splitFare(riderIds, legDistancesKm, estimatedTotalFare);

        TextView estimateText = findViewById(R.id.booking_estimate_text);
        StringBuilder sb = new StringBuilder("Estimated split (finalized after the trip):\n");
        for (Map.Entry<String, Double> entry : estimatedSplit.entrySet()) {
            sb.append(String.format("• %s — ~₹%.0f\n", entry.getKey(), entry.getValue()));
        }
        estimateText.setText(sb.toString());

        Button confirmBtn = findViewById(R.id.btn_confirm_booking);
        confirmBtn.setOnClickListener(v -> confirmBooking());
    }

    private void confirmBooking() {
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .update("status", "booked")
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Booked — waiting for a nearby driver to accept", Toast.LENGTH_LONG).show();
                    Intent intent = new Intent(this, WaitingForDriverActivity.class);
                    intent.putExtra("groupId", groupId);
                    startActivity(intent);
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Couldn't book: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }
}
