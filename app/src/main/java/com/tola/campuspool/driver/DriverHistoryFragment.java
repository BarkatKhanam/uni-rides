package com.tola.campuspool.driver;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;

/** History tab: this driver's own completed trips. */
public class DriverHistoryFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_driver_history, container, false);

        RecyclerView list = view.findViewById(R.id.driver_history_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        DriverHistoryAdapter adapter = new DriverHistoryAdapter();
        list.setAdapter(adapter);

        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore.getInstance().collection("groups")
                .whereEqualTo("driverId", uid)
                .whereEqualTo("status", "completed")
                .get()
                .addOnSuccessListener(snap -> adapter.submitList(snap.getDocuments()));

        return view;
    }
}
