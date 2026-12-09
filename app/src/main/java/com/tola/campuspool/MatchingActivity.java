package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.tola.campuspool.match.RideMatcher;
import com.tola.campuspool.model.Group;
import com.tola.campuspool.model.RideRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Real matching screen — queries other open rideRequests and runs them
 * through RideMatcher, same Haversine/bearing/detour + vehicle-type +
 * gender-preference logic used everywhere else in this repo. If enough
 * compatible riders are found to fill the requester's chosen vehicle type,
 * a Group doc is created and everyone's rideRequest is marked "matched".
 *
 * FIX: matching used to be a single one-shot query run once in onCreate.
 * That meant whichever device's query happened to run AFTER everyone
 * involved had already posted would successfully form the group and
 * advance — but any other device whose query had already run earlier
 * (and found nobody yet) just sat on this screen forever, since nothing
 * ever told it a group had since formed on its behalf.
 *
 * Now every device ALSO attaches a live listener on its own rideRequest
 * doc. If a different device's matching run marks this request "matched"
 * and writes matchedGroupId onto it, this device's listener picks that up
 * and navigates into the group automatically — it doesn't matter which
 * device happened to "win" the race and do the actual group-forming write.
 *
 * Known remaining edge case (not solved here, low-priority for a 2-device
 * demo): if two devices' one-shot queries run at nearly the exact same
 * instant, both could try to lockGroup() independently and create two
 * separate Group docs. Fixing that properly needs a Firestore transaction
 * around the whole match-and-lock step; out of scope for tonight.
 *
 * Includes a Cancel button — withdrawing here just marks this rider's own
 * request "cancelled" before any group has formed.
 */
public class MatchingActivity extends AppCompatActivity {

    private String requestId;
    private FirebaseFirestore db;
    private ListenerRegistration myRequestListener;
    private boolean alreadyNavigated = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_matching);

        requestId = getIntent().getStringExtra("requestId");
        db = FirebaseFirestore.getInstance();

        Button cancelBtn = findViewById(R.id.btn_cancel_search);
        cancelBtn.setOnClickListener(v -> cancelSearch());

        listenForMyOwnMatch(); // ADDITION — catches a match formed by another device
        runMatching();         // unchanged — this device's own best-effort attempt
    }

    /** ADDITION — reacts if ANY device (including this one) marks my request "matched". */
    private void listenForMyOwnMatch() {
        myRequestListener = db.collection("rideRequests").document(requestId)
                .addSnapshotListener((doc, error) -> {
                    if (doc == null || !doc.exists() || alreadyNavigated) return;
                    String status = doc.getString("status");
                    String matchedGroupId = doc.getString("matchedGroupId");
                    if ("matched".equals(status) && matchedGroupId != null) {
                        alreadyNavigated = true;
                        Intent intent = new Intent(this, GroupActivity.class);
                        intent.putExtra("groupId", matchedGroupId);
                        startActivity(intent);
                        finish();
                    }
                });
    }

    private void runMatching() {
        db.collection("rideRequests").document(requestId).get().addOnSuccessListener(myDoc -> {
            RideRequest me = myDoc.toObject(RideRequest.class);
            if (me == null) return;
            me.requestId = myDoc.getId();

            db.collection("rideRequests").whereEqualTo("status", "open").get()
                    .addOnSuccessListener(snap -> {
                        List<RideRequest> openPool = new ArrayList<>();
                        for (var doc : snap.getDocuments()) {
                            RideRequest r = doc.toObject(RideRequest.class);
                            if (r == null) continue;
                            r.requestId = doc.getId();
                            openPool.add(r);
                        }

                        List<RideRequest> matched = RideMatcher.findGroupFor(me, openPool);
                        int needed = Group.maxRidersFor(me.vehicleType) - 1;

                        if (matched.size() >= needed) {
                            lockGroup(me, matched.subList(0, needed));
                        }
                        // If not enough matches yet, this screen just stays on the
                        // searching state — listenForMyOwnMatch() above is what
                        // catches it if a LATER-arriving rider's device is the one
                        // that ends up forming the group instead.
                    });
        });
    }

    private void lockGroup(RideRequest me, List<RideRequest> others) {
        if (alreadyNavigated) return; // the listener may have already caught a match from elsewhere

        Group group = new Group();
        group.riderIds.add(me.userId);
        group.riderNames.add(me.userName);
        for (RideRequest r : others) {
            group.riderIds.add(r.userId);
            group.riderNames.add(r.userName);
        }
        group.dropName = me.dropName;
        group.dropLat = me.dropLat;
        group.dropLng = me.dropLng;
        // ADDITION — carried over so FareEstimator can compute a real
        // pickup->drop distance/fare for this group later (BookingActivity,
        // DriverActiveTripActivity), same idea as dropLat/dropLng above.
        group.pickupLat = me.pickupLat;
        group.pickupLng = me.pickupLng;
        group.vehicleType = me.vehicleType;
        group.status = "forming";
        group.tripOtp = String.format("%04d", new java.util.Random().nextInt(10000));

        db.collection("groups").add(group).addOnSuccessListener(groupRef -> {
            // ADDITION — matchedGroupId is what listenForMyOwnMatch() on every
            // OTHER rider's device reads to know which group to jump into.
            db.collection("rideRequests").document(me.requestId)
                    .update("status", "matched", "matchedGroupId", groupRef.getId());
            for (RideRequest r : others) {
                db.collection("rideRequests").document(r.requestId)
                        .update("status", "matched", "matchedGroupId", groupRef.getId());
            }

            if (alreadyNavigated) return;
            alreadyNavigated = true;
            Intent intent = new Intent(this, GroupActivity.class);
            intent.putExtra("groupId", groupRef.getId());
            startActivity(intent);
            finish();
        });
    }

    private void cancelSearch() {
        db.collection("rideRequests").document(requestId).update("status", "cancelled")
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Search cancelled", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(this, RiderMainActivity.class));
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Couldn't cancel: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (myRequestListener != null) myRequestListener.remove();
    }
}