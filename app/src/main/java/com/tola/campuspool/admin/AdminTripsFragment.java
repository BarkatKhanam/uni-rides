package com.tola.campuspool.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;

/** Trips tab: every completed trip across the platform, for moderation/oversight. */
public class AdminTripsFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_trips, container, false);

        RecyclerView list = view.findViewById(R.id.admin_trips_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        AdminTripsAdapter adapter = new AdminTripsAdapter();
        list.setAdapter(adapter);

        FirebaseFirestore.getInstance().collection("groups")
                .whereEqualTo("status", "completed")
                .addSnapshotListener((snap, err) -> {
                    if (snap != null) adapter.submitList(snap.getDocuments());
                });

        return view;
    }
}
