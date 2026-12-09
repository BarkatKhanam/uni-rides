package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.tola.campuspool.util.CancelRideHelper;

/**
 * Shown right after BookingActivity's "Confirm booking". Holds a live
 * Firestore listener on the group doc and reacts the instant driverId gets
 * set — no polling, no manual refresh. A Cloud Function
 * (notifyRidersOnDriverAssign, see functions/README.md) mirrors this via
 * FCM push for riders whose app is backgrounded.
 *
 * Once a driver accepts, this screen reveals the group's shared tripOtp —
 * same idea as Ola/Uber's start-trip PIN, except ONE code covers the whole
 * pool instead of one per rider, since everyone's boarding the same
 * vehicle. Any single rider reading it out to the driver is enough; see
 * DriverActiveTripActivity for where the driver enters it back.
 *
 * DEMO ADDITION: if this group has demoMode == true (see HomeFragment's
 * "Simulate a ride" button and model/Group.demoMode), there's no real
 * driver device around to accept it, so after a short delay this screen
 * writes a fabricated driverId/autoNumber onto the SAME group doc itself.
 * The listener below picks that up exactly like a real driver acceptance
 * — nothing about the real driverId flow changes for genuine groups.
 */
public class WaitingForDriverActivity extends AppCompatActivity {

    private ListenerRegistration listener;
    private String groupId;
    private final Handler demoHandler = new Handler(Looper.getMainLooper());
    private boolean demoAcceptScheduled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_waiting_for_driver);
        groupId = getIntent().getStringExtra("groupId");
        listenForDriver();

        findViewById(R.id.btn_cancel_waiting).setOnClickListener(v ->
                CancelRideHelper.showConfirm(this, groupId,
                        "You'll lose your spot in this pool and your mates will be notified."));
    }

    private void listenForDriver() {
        TextView statusText = findViewById(R.id.waiting_status_text);
        TextView driverText = findViewById(R.id.waiting_driver_text);
        TextView otpText = findViewById(R.id.waiting_otp_text);

        listener = FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .addSnapshotListener((doc, error) -> {
                    if (doc == null || !doc.exists()) return;

                    String driverId = doc.getString("driverId");
                    String autoNumber = doc.getString("autoNumber");
                    String tripOtp = doc.getString("tripOtp");
                    Boolean demoMode = doc.getBoolean("demoMode");

                    // DEMO ADDITION — no other lines in this method changed.
                    if (driverId == null && Boolean.TRUE.equals(demoMode) && !demoAcceptScheduled) {
                        demoAcceptScheduled = true;
                        demoHandler.postDelayed(this::simulateDriverAccept, 3500);
                    }

                    if (driverId != null) {
                        statusText.setText("Driver accepted ✅");
                        driverText.setText("Auto " + autoNumber + " is on the way to your boarding point.");
                        driverText.setVisibility(TextView.VISIBLE);
                        otpText.setText("Share this code with your driver: " + tripOtp);
                        otpText.setVisibility(TextView.VISIBLE);
                        // CHANGE — cancel used to be hidden here once a driver accepted;
                        // riders can now cancel at any point, so the button stays up.

                        // Give the UI a beat to show the confirmation before moving on.
                        driverText.postDelayed(() -> {
                            Intent intent = new Intent(this, MatesConfirmActivity.class);
                            intent.putExtra("groupId", groupId);
                            startActivity(intent);
                            finish();
                        }, 2200);
                    } else {
                        statusText.setText("Looking for a nearby driver…");
                        driverText.setVisibility(TextView.GONE);
                        otpText.setVisibility(TextView.GONE);
                    }
                });
    }

    /** DEMO ONLY — writes a fabricated driver acceptance onto this demo group. */
    private void simulateDriverAccept() {
        if (isFinishing()) return;
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .update("driverId", "demo_driver_1", "autoNumber", "KA 03 AB 1234");
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (listener != null) listener.remove(); // avoid leaking the listener past this screen
        demoHandler.removeCallbacksAndMessages(null);
    }
}