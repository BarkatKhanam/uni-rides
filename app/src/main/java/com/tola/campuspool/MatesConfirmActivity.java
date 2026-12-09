package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.util.CancelRideHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * "Confirm everyone's headed there" — hosts the persistent OTP badge, plus
 * two additions: a confirm-timeout reminder (if a rider hasn't confirmed
 * within REMINDER_DELAY_MS, the others see a nudge banner and can ping
 * them), and a Cancel option, since this is still a point where backing
 * out is reasonable — the trip hasn't actually started yet.
 *
 * DEMO ADDITION: when I confirm on a demoMode group (see HomeFragment's
 * "Simulate a ride" button), there are no real devices for the fabricated
 * pool-mates to tap "confirm" themselves, so this also auto-confirms them
 * a moment later on their behalf. Real groups are untouched — this branch
 * only fires when the group doc has demoMode == true.
 */
public class MatesConfirmActivity extends AppCompatActivity {

    private static final long REMINDER_DELAY_MS = 25_000; // 25s in this demo; tune for production
    private static final long DEMO_MATE_CONFIRM_DELAY_MS = 2_500;

    private String groupId;
    private FirebaseFirestore db;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<String> lastRiderIds = new ArrayList<>();
    private List<String> lastConfirmedIds = new ArrayList<>();
    private String currentGroupStatus;
    private boolean isDemoGroup = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mates_confirm);

        groupId = getIntent().getStringExtra("groupId");
        db = FirebaseFirestore.getInstance();

        findViewById(R.id.btn_confirm_mate).setOnClickListener(v -> confirmMe());
        findViewById(R.id.btn_send_reminder).setOnClickListener(v -> sendReminder());
        findViewById(R.id.btn_cancel_mates).setOnClickListener(v ->
                CancelRideHelper.showConfirm(this, groupId,
                        "You'll lose your spot in this pool and your mates will be notified you dropped out."));

        listenForGroup();
        handler.postDelayed(this::checkForStaleConfirmations, REMINDER_DELAY_MS);
    }

    private void listenForGroup() {
        TextView otpDigits = findViewById(R.id.otp_badge_digits);
        TextView statusText = findViewById(R.id.mates_status_text);
        Button cancelBtn = findViewById(R.id.btn_cancel_mates);

        db.collection("groups").document(groupId).addSnapshotListener((doc, error) -> {
            if (doc == null || !doc.exists()) return;

            currentGroupStatus = doc.getString("status");
            cancelBtn.setVisibility(CancelRideHelper.canCancel(currentGroupStatus) ? Button.VISIBLE : Button.GONE);

            Boolean demoMode = doc.getBoolean("demoMode");
            isDemoGroup = Boolean.TRUE.equals(demoMode); // DEMO ADDITION

            String otp = doc.getString("tripOtp");
            if (otp != null) otpDigits.setText(otp);

            @SuppressWarnings("unchecked")
            List<String> riderIds = (List<String>) doc.get("riderIds");
            @SuppressWarnings("unchecked")
            List<String> confirmedIds = (List<String>) doc.get("confirmedRiderIds");
            lastRiderIds = riderIds != null ? riderIds : new ArrayList<>();
            lastConfirmedIds = confirmedIds != null ? confirmedIds : new ArrayList<>();

            statusText.setText(lastConfirmedIds.size() + " of " + lastRiderIds.size() + " riders confirmed");

            if (!lastRiderIds.isEmpty() && lastConfirmedIds.containsAll(lastRiderIds)) {
                startActivity(new Intent(this, MapActivity.class));
                finish();
            }
        });
    }

    /** Shows a nudge banner if anyone still hasn't confirmed after REMINDER_DELAY_MS. */
    private void checkForStaleConfirmations() {
        if (isFinishing()) return;
        List<String> unconfirmed = new ArrayList<>(lastRiderIds);
        unconfirmed.removeAll(lastConfirmedIds);

        View reminderBanner = findViewById(R.id.reminder_banner);
        TextView reminderText = findViewById(R.id.reminder_text);

        if (!unconfirmed.isEmpty()) {
            reminderText.setText(unconfirmed.size() + " rider(s) haven't confirmed yet — send them a nudge?");
            reminderBanner.setVisibility(View.VISIBLE);
        }
    }

    private void sendReminder() {
        // Writes a timestamp the other riders' apps (or a Firestore-triggered
        // Cloud Function, for push notifications) can react to — see
        // functions/README.md "notifyRidersOnDriverAssign" for the pattern;
        // a "remindUnconfirmedRiders" function would follow the same shape.
        db.collection("groups").document(groupId)
                .update("lastReminderAtMillis", System.currentTimeMillis());
        Toast.makeText(this, "Reminder sent", Toast.LENGTH_SHORT).show();
        findViewById(R.id.reminder_banner).setVisibility(View.GONE);
    }

    private void confirmMe() {
        String uid = FirebaseAuth.getInstance().getUid();
        db.collection("groups").document(groupId)
                .update("confirmedRiderIds", FieldValue.arrayUnion(uid));

        // DEMO ADDITION — the fabricated pool-mates have no device to tap
        // "confirm" themselves, so simulate them doing it shortly after.
        if (isDemoGroup) {
            handler.postDelayed(() ->
                            db.collection("groups").document(groupId)
                                    .update("confirmedRiderIds",
                                            FieldValue.arrayUnion("demo_rider_riya", "demo_rider_karan")),
                    DEMO_MATE_CONFIRM_DELAY_MS);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}