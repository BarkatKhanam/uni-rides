package com.tola.campuspool;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.tola.campuspool.driver.DriverHistoryFragment;
import com.tola.campuspool.driver.DriverJobsFragment;
import com.tola.campuspool.driver.DriverProfileFragment;

/** Driver's home shell after login: Jobs / History / Profile tabs. */
public class DriverMainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_driver_main);

        BottomNavigationView nav = findViewById(R.id.driver_bottom_nav);
        // CHANGE — only load Jobs on a fresh launch; on recreate (theme toggle) the
        // current tab is restored automatically, so Profile stays on Profile.
        if (savedInstanceState == null) {
            showFragment(new DriverJobsFragment());
        }

        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_jobs) { showFragment(new DriverJobsFragment()); return true; }
            if (id == R.id.nav_driver_history) { showFragment(new DriverHistoryFragment()); return true; }
            if (id == R.id.nav_driver_profile) { showFragment(new DriverProfileFragment()); return true; }
            return false;
        });
    }

    private void showFragment(Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.driver_fragment_container, fragment)
                .commit();
    }
}