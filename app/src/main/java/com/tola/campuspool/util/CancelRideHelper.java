package com.tola.campuspool.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.RiderMainActivity;

/**
 * Shared cancel-ride flow, reused across every rider-side screen —
 * WaitingForDriverActivity, MatesConfirmActivity and MapActivity.
 * (MatchingActivity has its own separate pre-group cancelSearch(), since
 * there's no group doc yet at that point.)
 *
 * CHANGE — riders can now cancel at ANY point in the flow, including once
 * the driver has started the trip. canCancel() used to return false once
 * status was "in_progress" or "completed" (mirroring Ola/Uber, who block
 * cancelling once the driver's begun driving); that restriction is gone —
 * only a trip that has already finished or already been cancelled blocks
 * cancelling again.
 *
 * CHANGE — every cancellation now prompts for a short reason, which gets
 * written onto the group doc (cancelReason) alongside the cancelled status,
 * so drivers/admins can see why. The reason is optional — leaving it blank
 * still cancels, just recorded as "No reason given".
 */
public class CancelRideHelper {

    /** Only a trip that's already over (finished or already cancelled) blocks cancelling again. */
    public static boolean canCancel(String groupStatus) {
        return groupStatus == null
                || !(groupStatus.equals("completed") || groupStatus.equals("cancelled"));
    }

    /** Prompts for a reason, confirms, then writes the cancellation. */
    public static void showConfirm(Activity activity, String groupId, String message) {
        EditText reasonInput = new EditText(activity);
        reasonInput.setHint("Reason for cancelling (optional)");
        reasonInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);
        reasonInput.setPadding(pad, pad / 2, pad, pad / 2);

        new AlertDialog.Builder(activity)
                .setTitle("Cancel this ride?")
                .setMessage(message)
                .setView(reasonInput)
                .setPositiveButton("Yes, cancel", (dialog, which) ->
                        cancel(activity, groupId, reasonInput.getText().toString().trim()))
                .setNegativeButton("Never mind", null)
                .show();
    }

    private static void cancel(Activity activity, String groupId, String reason) {
        String uid = FirebaseAuth.getInstance().getUid();
        String finalReason = reason.isEmpty() ? "No reason given" : reason;

        FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .update("status", "cancelled",
                        "cancelReason", finalReason,
                        "cancelledByUid", uid,
                        "cancelledAtMillis", System.currentTimeMillis())
                .addOnSuccessListener(unused -> {
                    Toast.makeText(activity, "Ride cancelled", Toast.LENGTH_SHORT).show();
                    activity.startActivity(new Intent(activity, RiderMainActivity.class));
                    activity.finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(activity, "Couldn't cancel: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }
}