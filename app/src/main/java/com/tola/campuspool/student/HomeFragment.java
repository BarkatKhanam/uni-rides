package com.tola.campuspool.student;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.AdminMainActivity.BookingActivity;
import com.tola.campuspool.GroupActivity;
import com.tola.campuspool.NewRidePostActivity;
import com.tola.campuspool.R;
import com.tola.campuspool.match.RideMatcher;
import com.tola.campuspool.model.Group;
import com.tola.campuspool.model.RideRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Home tab: greets the student and shows their currently open/active
 * ride post (if any). Creating a NEW post is handled by the FAB in
 * RiderMainActivity → NewRidePostActivity, kept separate so "post a ride"
 * is a deliberate action, not something buried in a form on this tab.
 *
 * Also has a "Simulate a ride (demo)" button — see class doc further down
 * for how that stays isolated from real matching.
 *
 * "Open posts near you" — every OTHER student's currently open rideRequest
 * is listed, each with a Join button.
 *
 * CHANGE: Join no longer requires you to have already posted your own
 * ride first. Tapping it now pulls your gender/preference straight from
 * your student profile, assumes the SAME pickup point and destination as
 * the post you're joining (since that's the whole point of joining someone
 * rather than posting separately), runs the same gender-preference
 * compatibility check RideMatcher uses elsewhere, and locks a group
 * immediately if compatible.
 */
public class HomeFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        TextView greeting = view.findViewById(R.id.home_greeting);
        TextView activeStatus = view.findViewById(R.id.home_active_status);
        Button newPostBtn = view.findViewById(R.id.btn_home_new_post);
        Button demoBtn = view.findViewById(R.id.btn_home_demo_ride);
        LinearLayout openPostsContainer = view.findViewById(R.id.open_posts_container);
        TextView emptyText = view.findViewById(R.id.open_posts_empty_text);

        String uid = FirebaseAuth.getInstance().getUid();
        if (uid != null) {
            FirebaseFirestore.getInstance().collection("students").document(uid).get()
                    .addOnSuccessListener(doc -> {
                        String name = doc.getString("email");
                        greeting.setText("Hey, " + (name != null ? name : "there") + " 👋");
                    });

            FirebaseFirestore.getInstance().collection("rideRequests")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("status", "open")
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (!snap.isEmpty()) {
                            activeStatus.setText("You have an open ride post — looking for pool mates.");
                        } else {
                            activeStatus.setText("No active ride post right now.");
                        }
                    });

            loadOpenPosts(uid, openPostsContainer, emptyText);
        }

        newPostBtn.setOnClickListener(v ->
                startActivity(new Intent(getContext(), NewRidePostActivity.class)));

        if (demoBtn != null) {
            demoBtn.setOnClickListener(v -> {
                if (uid != null) {
                    startDemoRide(uid);
                }
            });
        }

        return view;
    }

    /** Lists every other student's open post, each with a Join button. */
    private void loadOpenPosts(String myUid, LinearLayout container, TextView emptyText) {
        FirebaseFirestore.getInstance().collection("rideRequests")
                .whereEqualTo("status", "open")
                .get()
                .addOnSuccessListener(snap -> {
                    if (getContext() == null) return;
                    container.removeAllViews();

                    List<DocumentSnapshot> others = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        String ownerId = doc.getString("userId");
                        if (ownerId != null && !ownerId.equals(myUid)) others.add(doc);
                    }

                    emptyText.setVisibility(others.isEmpty() ? View.VISIBLE : View.GONE);

                    for (DocumentSnapshot doc : others) {
                        RideRequest target = doc.toObject(RideRequest.class);
                        if (target == null) continue;
                        target.requestId = doc.getId();

                        LinearLayout row = new LinearLayout(getContext());
                        row.setOrientation(LinearLayout.VERTICAL);
                        row.setBackgroundColor(getResources().getColor(R.color.ink_2));
                        row.setPadding(24, 20, 24, 20);
                        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rowParams.bottomMargin = 12;
                        row.setLayoutParams(rowParams);

                        TextView title = new TextView(getContext());
                        title.setText((target.userName != null ? target.userName : "A student")
                                + " → " + target.dropName);
                        title.setTextColor(getResources().getColor(R.color.paper));
                        title.setTextSize(14);

                        TextView subtitle = new TextView(getContext());
                        subtitle.setText(("cab".equals(target.vehicleType) ? "🚕 Cab" : "🛺 Auto"));
                        subtitle.setTextColor(getResources().getColor(R.color.muted));
                        subtitle.setTextSize(11);

                        Button joinBtn = new Button(getContext());
                        joinBtn.setText("Join");
                        joinBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                                getResources().getColor(R.color.marigold)));
                        joinBtn.setTextColor(getResources().getColor(R.color.on_accent));
                        joinBtn.setOnClickListener(v -> {
                            joinBtn.setEnabled(false); // avoid double-tap while the join is in flight
                            joinPost(myUid, target, joinBtn);
                        });

                        row.addView(title);
                        row.addView(subtitle);
                        row.addView(joinBtn);
                        container.addView(row);
                    }
                });
    }

    /**
     * CHANGE: no longer requires the joiner to already have their own open
     * RideRequest. Builds one on the fly from their student profile
     * (gender, matchSameGenderOnly) plus the target post's own pickup and
     * destination — joining assumes the same route as the post being
     * joined, which is the point of joining rather than posting separately.
     */
    private void joinPost(String myUid, RideRequest target, Button joinBtn) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("students").document(myUid).get().addOnSuccessListener(profileDoc -> {
            if (getContext() == null) return;

            String myGender = profileDoc.getString("gender");
            Boolean matchSameGenderOnly = profileDoc.getBoolean("matchSameGenderOnly");
            String myGenderPref = (matchSameGenderOnly != null && matchSameGenderOnly) ? "same" : "any";
            String myEmail = profileDoc.getString("email");

            // Same gender-preference rule RideMatcher.isCompatible uses —
            // pickup/bearing checks are skipped since joining intentionally
            // takes on the SAME route as the post being joined.
            if ("same".equals(target.genderPref) && myGender != null && !target.gender.equals(myGender)) {
                Toast.makeText(getContext(), "This post is restricted to matching genders.", Toast.LENGTH_LONG).show();
                if (joinBtn != null) joinBtn.setEnabled(true);
                return;
            }
            if ("same".equals(myGenderPref) && myGender != null && !myGender.equals(target.gender)) {
                Toast.makeText(getContext(), "Your same-gender-only setting doesn't match this post.", Toast.LENGTH_LONG).show();
                if (joinBtn != null) joinBtn.setEnabled(true);
                return;
            }

            RideRequest me = new RideRequest(
                    myUid, myEmail != null ? myEmail : "Student",
                    target.pickupName, target.pickupLat, target.pickupLng,
                    target.dropName, target.dropLat, target.dropLng,
                    myGenderPref, myGender != null ? myGender : "unspecified",
                    target.vehicleType
            );

            db.collection("rideRequests").whereEqualTo("status", "open").get()
                    .addOnSuccessListener(poolSnap -> {
                        List<RideRequest> finalRiders = new ArrayList<>();
                        finalRiders.add(target);
                        finalRiders.add(me);

                        int totalNeeded = Group.maxRidersFor(target.vehicleType);
                        for (DocumentSnapshot doc : poolSnap.getDocuments()) {
                            if (finalRiders.size() >= totalNeeded) break;
                            RideRequest candidate = doc.toObject(RideRequest.class);
                            if (candidate == null) continue;
                            candidate.requestId = doc.getId();
                            if (candidate.userId.equals(target.userId) || candidate.userId.equals(myUid)) continue;
                            if (RideMatcher.isCompatible(target, candidate)) finalRiders.add(candidate);
                        }

                        lockJoinedGroup(target, me, finalRiders);
                    });
        }).addOnFailureListener(e -> {
            Toast.makeText(getContext(), "Couldn't load your profile: " + e.getMessage(), Toast.LENGTH_LONG).show();
            if (joinBtn != null) joinBtn.setEnabled(true);
        });
    }

    private void lockJoinedGroup(RideRequest target, RideRequest me, List<RideRequest> finalRiders) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        Group group = new Group();
        for (RideRequest r : finalRiders) {
            group.riderIds.add(r.userId);
            group.riderNames.add(r.userName);
        }
        group.dropName = target.dropName;
        group.dropLat = target.dropLat;
        group.dropLng = target.dropLng;
        group.vehicleType = target.vehicleType;
        group.status = "forming";
        group.tripOtp = String.format(java.util.Locale.US, "%04d", new java.util.Random().nextInt(10000));

        db.collection("groups").add(group).addOnSuccessListener(groupRef -> {
            // Mark the target's (and any pulled-in extra riders') own
            // existing rideRequest docs as matched.
            for (RideRequest r : finalRiders) {
                if (r == me) continue; // me isn't in Firestore yet — added separately below
                db.collection("rideRequests").document(r.requestId)
                        .update("status", "matched", "matchedGroupId", groupRef.getId());
            }
            // Record my own join as a rideRequest too — already matched,
            // never sits in "open" — so History and future features see a
            // consistent record for every rider, not just ones who posted.
            db.collection("rideRequests").add(me).addOnSuccessListener(myRef ->
                    myRef.update("status", "matched", "matchedGroupId", groupRef.getId()));

            Intent intent = new Intent(getContext(), GroupActivity.class);
            intent.putExtra("groupId", groupRef.getId());
            startActivity(intent);
        }).addOnFailureListener(e ->
                Toast.makeText(getContext(), "Couldn't join: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void startDemoRide(String uid) {
        Group group = new Group();
        group.riderIds.add(uid);
        group.riderIds.add("demo_rider_riya");
        group.riderIds.add("demo_rider_karan");
        group.riderNames.add("You");
        group.riderNames.add("Riya");
        group.riderNames.add("Karan");
        group.dropName = "Brigade Metro Station";
        group.dropLat = 12.9767;
        group.dropLng = 77.6058;
        group.vehicleType = "auto";
        group.status = "forming";
        group.tripOtp = String.format(java.util.Locale.US, "%04d", new java.util.Random().nextInt(10000));
        group.demoMode = true;

        FirebaseFirestore.getInstance().collection("groups").add(group)
                .addOnSuccessListener(ref -> {
                    Intent intent = new Intent(getContext(), BookingActivity.class);
                    intent.putExtra("groupId", ref.getId());
                    startActivity(intent);
                });
    }
}