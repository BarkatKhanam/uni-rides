package com.tola.campuspool.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.tola.campuspool.R;

import java.util.ArrayList;
import java.util.List;

public class AdminTripsAdapter extends RecyclerView.Adapter<AdminTripsAdapter.ViewHolder> {

    private final List<DocumentSnapshot> trips = new ArrayList<>();

    public void submitList(List<DocumentSnapshot> newTrips) {
        trips.clear();
        trips.addAll(newTrips);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_trip, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentSnapshot doc = trips.get(position);
        List<String> riderNames = (List<String>) doc.get("riderNames");
        int riderCount = riderNames != null ? riderNames.size() : 0;
        Double fare = doc.getDouble("totalFare");
        String vehicleType = doc.getString("vehicleType");

        holder.dropText.setText("To: " + doc.getString("dropName") + " · " + (vehicleType != null ? vehicleType : "auto"));
        holder.detailText.setText(riderCount + " riders · " + (fare != null ? String.format("₹%.0f", fare) : "fare pending"));
    }

    @Override
    public int getItemCount() { return trips.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView dropText, detailText;
        ViewHolder(View itemView) {
            super(itemView);
            dropText = itemView.findViewById(R.id.admin_trip_drop);
            detailText = itemView.findViewById(R.id.admin_trip_detail);
        }
    }
}
