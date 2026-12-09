package com.tola.campuspool.driver;

import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.DriverActiveTripActivity;
import com.tola.campuspool.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Lists locked-but-unassigned groups (status == "booked", driverId == null).
 * Accepting one writes this driver's id + auto number onto the group and
 * opens DriverActiveTripActivity to manage the rest of the trip.
 *
 * DEMO ADDITION: demo jobs (demoMode == true, created via DriverJobsFragment's
 * "Simulate a job" button) show their trip code right on the card. Real
 * jobs never show this — a real driver never knows the code ahead of time,
 * it only shows here so multiple demo cards (which otherwise look
 * identical) can be told apart during testing.
 */
public class BookedGroupAdapter extends RecyclerView.Adapter<BookedGroupAdapter.ViewHolder> {

    private final List<DocumentSnapshot> groups = new ArrayList<>();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public void submitList(List<DocumentSnapshot> newGroups) {
        groups.clear();
        groups.addAll(newGroups);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_booked_group, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentSnapshot doc = groups.get(position);
        List<String> riderNames = (List<String>) doc.get("riderNames");
        String dropName = doc.getString("dropName");

        int riderCount = riderNames != null ? riderNames.size() : 0;
        holder.riderCountText.setText(riderCount + " riders pooled");

        Boolean demoMode = doc.getBoolean("demoMode");
        if (Boolean.TRUE.equals(demoMode)) {
            String otp = doc.getString("tripOtp");
            holder.dropText.setText("Drop: " + dropName + "   [DEMO — code: " + otp + "]");
        } else {
            holder.dropText.setText("Drop: " + dropName);
        }

        holder.acceptBtn.setOnClickListener(v -> acceptGroup(doc, holder));
    }

    private void acceptGroup(DocumentSnapshot groupDoc, ViewHolder holder) {
        String driverUid = FirebaseAuth.getInstance().getUid();
        db.collection("drivers").document(driverUid).get().addOnSuccessListener(driverDoc -> {
            if (!"verified".equals(driverDoc.getString("verificationStatus"))) {
                // Blocked client-side for UX; firestore.rules blocks it server-side too.
                Toast.makeText(holder.itemView.getContext(),
                        "Your driver account isn't verified yet — an admin needs to approve it first.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            String autoNumber = driverDoc.getString("autoNumber");
            db.collection("groups").document(groupDoc.getId()).update(
                    "driverId", driverUid,
                    "autoNumber", autoNumber,
                    "status", "driver_assigned"
            ).addOnSuccessListener(unused -> {
                Intent intent = new Intent(holder.itemView.getContext(), DriverActiveTripActivity.class);
                intent.putExtra("groupId", groupDoc.getId());
                holder.itemView.getContext().startActivity(intent);
            }).addOnFailureListener(e ->
                    Toast.makeText(holder.itemView.getContext(), "Couldn't accept: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }).addOnFailureListener(e ->
                Toast.makeText(holder.itemView.getContext(), "Couldn't check driver status: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    @Override
    public int getItemCount() { return groups.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView riderCountText, dropText;
        Button acceptBtn;
        ViewHolder(View itemView) {
            super(itemView);
            riderCountText = itemView.findViewById(R.id.booked_group_riders);
            dropText = itemView.findViewById(R.id.booked_group_drop);
            acceptBtn = itemView.findViewById(R.id.btn_accept_group);
        }
    }
}