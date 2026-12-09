package com.tola.campuspool.geofence;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * Runtime permission requests for location/geofencing. Declaring
 * ACCESS_FINE_LOCATION in the manifest is NOT enough on its own — Android
 * requires the user to grant it at runtime, and background location (needed
 * so geofence triggers fire while the app isn't open) needs a SEPARATE
 * runtime request on Android 10+, often as a second prompt after the first
 * is granted. Skipping this is the #1 reason "the geofence never fires" in
 * testing — it looks like a code bug but is actually a missing permission.
 */
public class LocationPermissionHelper {

    public static final int REQUEST_FOREGROUND_LOCATION = 1001;
    public static final int REQUEST_BACKGROUND_LOCATION = 1002;

    public static boolean hasForegroundLocation(Activity activity) {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasBackgroundLocation(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true; // not needed pre-Android 10
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Call this first. Only request background location AFTER foreground is granted (see onRequestPermissionsResult). */
    public static void requestForegroundLocation(Activity activity) {
        ActivityCompat.requestPermissions(activity,
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                REQUEST_FOREGROUND_LOCATION);
    }

    public static void requestBackgroundLocation(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},
                    REQUEST_BACKGROUND_LOCATION);
        }
    }
}
