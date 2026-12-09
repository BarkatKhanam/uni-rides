package com.tola.campuspool.driver;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;
import com.tola.campuspool.model.Group;

/**
 * Jobs tab: live feed of booked-but-unassigned groups (status == "booked").
 * A job naturally drops off this list the moment it's accepted (status
 * becomes "driver_assigned") or otherwise leaves "booked" — no separate
 * cleanup needed for that.
 *
 * DEMO ADDITION: a "Simulate a job (demo)" button that writes a fabricated
 * Group doc with status = "booked" and demoMode = true — it shows up in
 * the SAME live list below exactly like a real booked pool, so accepting/
 * starting/ending it runs through the real BookedGroupAdapter/
 * DriverActiveTripActivity code, unchanged.
 *
 * Capped at 3 simultaneously-open demo jobs (still "booked", not yet
 * accepted) so repeated taps during testing don't pile up an unbounded
 * list — accept or let existing ones finish before adding more.
 */
public class DriverJobsFragment extends Fragment {

    private static final int MAX_OPEN_DEMO_JOBS = 3;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_driver_jobs, container, false);

        RecyclerView list = view.findViewById(R.id.driver_jobs_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        BookedGroupAdapter adapter = new BookedGroupAdapter();
        list.setAdapter(adapter);

        FirebaseFirestore.getInstance().collection("groups")
                .whereEqualTo("status", "booked")
                .addSnapshotListener((snap, err) -> {
                    if (snap != null) adapter.submitList(snap.getDocuments());
                });

        Button demoBtn = view.findViewById(R.id.btn_driver_demo_job);
        if (demoBtn != null) {
            demoBtn.setOnClickListener(v -> checkLimitThenCreateDemoJob());
        }

        return view;
    }

    /** ADDITION — counts currently-open (still "booked") demo jobs before allowing another one. */
    private void checkLimitThenCreateDemoJob() {
        FirebaseFirestore.getInstance().collection("groups")
                .whereEqualTo("status", "booked")
                .whereEqualTo("demoMode", true)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap.size() >= MAX_OPEN_DEMO_JOBS) {
                        Toast.makeText(getContext(),
                                "You already have " + MAX_OPEN_DEMO_JOBS + " demo jobs waiting — accept or finish one before adding more.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    createDemoJob();
                });
    }

    private void createDemoJob() {
        Group group = new Group();
        group.riderIds.add("demo_rider_ravi");
        group.riderIds.add("demo_rider_meera");
        group.riderIds.add("demo_rider_sanjay");
        group.riderNames.add("Ravi");
        group.riderNames.add("Meera");
        group.riderNames.add("Sanjay");
        group.dropName = "Brigade Metro Station";
        group.dropLat = 12.9767;
        group.dropLng = 77.6058;
        group.vehicleType = "auto";
        group.status = "booked";
        group.tripOtp = String.format(java.util.Locale.US, "%04d", new java.util.Random().nextInt(10000));
        group.demoMode = true;

        FirebaseFirestore.getInstance().collection("groups").add(group)
                .addOnSuccessListener(ref -> {
                    if (getContext() == null) return;
                    new AlertDialog.Builder(requireContext())
                            .setTitle("Demo job created")
                            .setMessage("It'll appear below like a real booked pool. Trip code to start it: "
                                    + group.tripOtp + "\n\nAccept it, enter this code to start the trip, then enter any fare to end it.")
                            .setPositiveButton("Got it", null)
                            .show();
                });
    }
}