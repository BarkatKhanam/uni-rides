package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.tola.campuspool.geofence.LocationPermissionHelper;
import com.tola.campuspool.student.HistoryFragment;
import com.tola.campuspool.student.HomeFragment;
import com.tola.campuspool.student.ProfileFragment;

/**
 * Rider's home shell after login: Home / History / Profile tabs, plus a
 * floating "+" button to create a new ride post (open request) from
 * anywhere in the app — this is the "add post" entry point.
 */
public class RiderMainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rider_main);

        // Ask for location up front — geofencing (proximity detection once a
        // group locks) silently does nothing without this granted first.
        if (!LocationPermissionHelper.hasForegroundLocation(this)) {
            LocationPermissionHelper.requestForegroundLocation(this);
        }

        BottomNavigationView nav = findViewById(R.id.rider_bottom_nav);
        FloatingActionButton fab = findViewById(R.id.fab_new_post);

        // CHANGE — only load Home on a fresh launch. When the activity is recreated
        // (e.g. the theme toggle in Profile), savedInstanceState != null and Android
        // restores the tab you were on, so you stay on Profile instead of jumping Home.
        if (savedInstanceState == null) {
            showFragment(new HomeFragment());
        }

        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) { showFragment(new HomeFragment()); return true; }
            if (id == R.id.nav_history) { showFragment(new HistoryFragment()); return true; }
            if (id == R.id.nav_profile) { showFragment(new ProfileFragment()); return true; }
            return false;
        });

        fab.setOnClickListener(v -> startActivity(new Intent(this, NewRidePostActivity.class)));
    }

    private void showFragment(Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.rider_fragment_container, fragment)
                .commit();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LocationPermissionHelper.REQUEST_FOREGROUND_LOCATION
                && grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            // Foreground granted — now ask for background location, needed so
            // geofence triggers still fire when the app isn't in the foreground.
            LocationPermissionHelper.requestBackgroundLocation(this);
        }
    }
}