package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.admin.AdminDriversFragment;
import com.tola.campuspool.admin.AdminOverviewFragment;
import com.tola.campuspool.admin.AdminTripsFragment;
import com.tola.campuspool.fare.Fareestimator;
import com.tola.campuspool.fare.FareSplitter;
import com.tola.campuspool.model.Group;

import java.util.List;
import java.util.Map;

/** Admin's home shell after login: Overview / Drivers / Trips tabs. */
public class AdminMainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_main);

        BottomNavigationView nav = findViewById(R.id.admin_bottom_nav);
        showFragment(new AdminOverviewFragment());

        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_overview) { showFragment(new AdminOverviewFragment()); return true; }
            if (id == R.id.nav_drivers) { showFragment(new AdminDriversFragment()); return true; }
            if (id == R.id.nav_trips) { showFragment(new AdminTripsFragment()); return true; }
            return false;
        });
    }

    private void showFragment(Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.admin_fragment_container, fragment)
                .commit();
    }

    /**
     * Shown right after a group locks (3/3) — one step before mates-confirmation
     * and the live map. Riders see an ESTIMATED automated split here (computed
     * from the group's real pickup->drop distance via FareEstimator, before the
     * trip has actually run) purely so nobody commits blind. The real, final
     * split — using the actual metered fare entered after the trip — is
     * computed again by FareSplitActivity at the end, which is what "show
     * later" means: this screen previews it, FareSplitActivity finalizes it.
     *
     * CHANGE — this used to show a hardcoded demo split (fixed rider names,
     * fixed leg distances, fixed ₹130 total) regardless of which group it was
     * shown for. It now loads the real Group doc and derives a distance-based
     * total fare estimate from FareEstimator, then splits that estimate across
     * the group's real riders (leg boundaries per rider aren't tracked, so the
     * total distance is divided evenly across riders as a stand-in — only the
     * TOTAL estimate is meant to be taken literally, the per-rider split here
     * is illustrative until the real metered fare is split for real).
     */
    public static class BookingActivity extends AppCompatActivity {

        private String groupId;

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_booking);

            groupId = getIntent().getStringExtra("groupId");
            if (groupId == null) {
                finish();
                return;
            }

            TextView totalFareText = findViewById(R.id.booking_total_fare_text);
            TextView estimateText = findViewById(R.id.booking_estimate_text);

            FirebaseFirestore.getInstance().collection("groups").document(groupId).get()
                    .addOnSuccessListener(doc -> {
                        Group group = doc.toObject(Group.class);
                        if (group == null) return;

                        Fareestimator.Estimate estimate = Fareestimator.estimate(
                                group.pickupLat, group.pickupLng,
                                group.dropLat, group.dropLng,
                                group.vehicleType);

                        totalFareText.setText(String.format(
                                "Estimated fare: ~₹%.0f (~%.1f km)", estimate.fare, estimate.distanceKm));

                        List<String> riderIds = group.riderIds;
                        int n = Math.max(riderIds.size(), 1);
                        // Real per-rider leg boundaries aren't tracked on Group, so the total
                        // estimated distance is split evenly across riders as a placeholder —
                        // see class-level comment above.
                        double[] legDistancesKm = new double[n];
                        for (int i = 0; i < n; i++) legDistancesKm[i] = estimate.distanceKm / n;

                        Map<String, Double> estimatedSplit =
                                FareSplitter.splitFare(riderIds, legDistancesKm, estimate.fare);

                        List<String> names = group.riderNames;
                        StringBuilder sb = new StringBuilder("Estimated split (finalized after the trip):\n");
                        int i = 0;
                        for (Map.Entry<String, Double> entry : estimatedSplit.entrySet()) {
                            String label = (names != null && i < names.size()) ? names.get(i) : entry.getKey();
                            sb.append(String.format("• %s — ~₹%.0f\n", label, entry.getValue()));
                            i++;
                        }
                        estimateText.setText(sb.toString());
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Couldn't load fare estimate: " + e.getMessage(), Toast.LENGTH_SHORT).show());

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
}