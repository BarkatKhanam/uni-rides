package com.tola.campuspool.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Lists drivers with verificationStatus == "pending_verification" and lets
 * an admin Approve/Reject them directly from the dashboard. Approving flips
 * the status to "verified", which is what unlocks that driver's ability to
 * accept bookings in DriverHomeActivity (enforced again by firestore.rules,
 * not just this UI check).
 */
public class PendingDriverAdapter extends RecyclerView.Adapter<PendingDriverAdapter.ViewHolder> {

    private final List<DocumentSnapshot> drivers = new ArrayList<>();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public void submitList(List<DocumentSnapshot> newDrivers) {
        drivers.clear();
        drivers.addAll(newDrivers);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_pending_driver, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentSnapshot doc = drivers.get(position);
        String name = doc.getString("name");
        String phone = doc.getString("phoneNumber");
        String autoNumber = doc.getString("autoNumber");

        holder.nameText.setText(name != null ? name : "Unnamed driver");
        holder.detailText.setText(phone + " · " + autoNumber);

        holder.approveBtn.setOnClickListener(v ->
                db.collection("drivers").document(doc.getId())
                        .update("verificationStatus", "verified"));

        holder.rejectBtn.setOnClickListener(v ->
                db.collection("drivers").document(doc.getId())
                        .update("verificationStatus", "rejected"));
    }

    @Override
    public int getItemCount() { return drivers.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView nameText, detailText;
        Button approveBtn, rejectBtn;
        ViewHolder(View itemView) {
            super(itemView);
            nameText = itemView.findViewById(R.id.pending_driver_name);
            detailText = itemView.findViewById(R.id.pending_driver_detail);
            approveBtn = itemView.findViewById(R.id.btn_approve_driver);
            rejectBtn = itemView.findViewById(R.id.btn_reject_driver);
        }
    }
}
