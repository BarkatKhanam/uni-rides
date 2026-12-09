package com.tola.campuspool.driver;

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

public class DriverHistoryAdapter extends RecyclerView.Adapter<DriverHistoryAdapter.ViewHolder> {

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
                .inflate(R.layout.item_driver_trip, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentSnapshot doc = trips.get(position);
        Double fare = doc.getDouble("totalFare");
        holder.dropText.setText("To: " + doc.getString("dropName"));
        holder.fareText.setText(fare != null ? String.format("₹%.0f earned", fare) : "Fare pending");
    }

    @Override
    public int getItemCount() { return trips.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView dropText, fareText;
        ViewHolder(View itemView) {
            super(itemView);
            dropText = itemView.findViewById(R.id.driver_trip_drop);
            fareText = itemView.findViewById(R.id.driver_trip_fare);
        }
    }
}
