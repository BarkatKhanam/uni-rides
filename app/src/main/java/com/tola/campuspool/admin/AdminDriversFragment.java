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

/** Drivers tab: live list of pending driver verifications, Approve/Reject inline (see PendingDriverAdapter). */
public class AdminDriversFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_drivers, container, false);

        RecyclerView list = view.findViewById(R.id.admin_drivers_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        PendingDriverAdapter adapter = new PendingDriverAdapter();
        list.setAdapter(adapter);

        FirebaseFirestore.getInstance().collection("drivers")
                .whereEqualTo("verificationStatus", "pending_verification")
                .addSnapshotListener((snap, err) -> {
                    if (snap != null) adapter.submitList(snap.getDocuments());
                });

        return view;
    }
}
