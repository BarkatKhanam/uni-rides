package com.tola.campuspool.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.tola.campuspool.R;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Overview tab: live stat counters (unchanged) PLUS a real bar chart —
 * trips completed per day over the last 7 days, built from actual
 * "completedAtMillis" timestamps on completed groups. This is genuine
 * data pulled from Firestore, not a placeholder image.
 */
public class AdminOverviewFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_overview, container, false);

        TextView pendingCount = view.findViewById(R.id.overview_pending_drivers);
        TextView tripsCount = view.findViewById(R.id.overview_completed_trips);
        TextView activeCount = view.findViewById(R.id.overview_active_groups);
        BarChart tripsChart = view.findViewById(R.id.overview_trips_chart);
        PieChart driversChart = view.findViewById(R.id.overview_drivers_chart);

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("drivers").whereEqualTo("verificationStatus", "pending_verification")
                .addSnapshotListener((snap, err) -> { if (snap != null) pendingCount.setText(String.valueOf(snap.size())); });

        db.collection("groups").whereEqualTo("status", "completed")
                .addSnapshotListener((snap, err) -> {
                    if (snap == null) return;
                    tripsCount.setText(String.valueOf(snap.size()));
                    bindTripsChart(tripsChart, snap.getDocuments());
                });

        db.collection("groups").whereIn("status", List.of("forming", "booked", "driver_assigned", "in_progress"))
                .addSnapshotListener((snap, err) -> { if (snap != null) activeCount.setText(String.valueOf(snap.size())); });

        db.collection("drivers").addSnapshotListener((snap, err) -> {
            if (snap == null) return;
            bindDriversChart(driversChart, snap.getDocuments());
        });

        return view;
    }

    /** Pie chart of every driver bucketed by verificationStatus — verified / pending / rejected. */
    private void bindDriversChart(PieChart chart, List<com.google.firebase.firestore.DocumentSnapshot> allDrivers) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("Verified", 0);
        counts.put("Pending", 0);
        counts.put("Rejected", 0);

        for (var doc : allDrivers) {
            String status = doc.getString("verificationStatus");
            if ("verified".equals(status)) counts.merge("Verified", 1, Integer::sum);
            else if ("rejected".equals(status)) counts.merge("Rejected", 1, Integer::sum);
            else counts.merge("Pending", 1, Integer::sum);
        }

        List<PieEntry> entries = new ArrayList<>();
        for (var entry : counts.entrySet()) {
            if (entry.getValue() > 0) entries.add(new PieEntry(entry.getValue(), entry.getKey()));
        }

        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(
                Color.parseColor("#6FE7C4"), // mint — verified
                Color.parseColor("#FFB627"), // marigold — pending
                Color.parseColor("#FF5D5D")  // coral — rejected
        );
        dataSet.setValueTextColor(Color.parseColor("#12100E"));
        dataSet.setValueTextSize(12f);

        chart.setData(new PieData(dataSet));
        chart.getDescription().setEnabled(false);
        chart.getLegend().setTextColor(Color.parseColor("#8A8477"));
        chart.setHoleColor(Color.parseColor("#12100E"));
        chart.setEntryLabelColor(Color.parseColor("#F5F0E6"));
        chart.invalidate();
    }

    /** Buckets completed trips into the last 7 calendar days and renders them as a bar chart. */
    private void bindTripsChart(BarChart chart, List<com.google.firebase.firestore.DocumentSnapshot> completedTrips) {
        SimpleDateFormat dayLabelFormat = new SimpleDateFormat("EEE", Locale.getDefault());
        Map<String, Integer> countsByDay = new LinkedHashMap<>();

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -6);
        for (int i = 0; i < 7; i++) {
            countsByDay.put(dayLabelFormat.format(cal.getTime()), 0);
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        for (var doc : completedTrips) {
            Long completedAtMillis = doc.getLong("completedAtMillis");
            if (completedAtMillis == null) continue; // older docs without this field are skipped
            String label = dayLabelFormat.format(new Date(completedAtMillis));
            if (countsByDay.containsKey(label)) {
                countsByDay.put(label, countsByDay.get(label) + 1);
            }
        }

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>(countsByDay.keySet());
        int i = 0;
        for (int count : countsByDay.values()) {
            entries.add(new BarEntry(i++, count));
        }

        BarDataSet dataSet = new BarDataSet(entries, "Trips completed");
        dataSet.setColor(Color.parseColor("#FFB627")); // marigold, matching the app palette
        dataSet.setValueTextColor(Color.parseColor("#F5F0E6"));

        chart.setData(new BarData(dataSet));
        chart.getDescription().setEnabled(false);
        chart.getLegend().setTextColor(Color.parseColor("#8A8477"));
        chart.getAxisLeft().setTextColor(Color.parseColor("#8A8477"));
        chart.getAxisRight().setEnabled(false);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setTextColor(Color.parseColor("#8A8477"));
        xAxis.setGranularity(1f);

        chart.setFitBars(true);
        chart.invalidate();
    }
}
