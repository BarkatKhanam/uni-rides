package com.tola.campuspool;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import androidx.annotation.NonNull;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.fare.Fareestimator;
import com.tola.campuspool.geofence.LocationPermissionHelper;

import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonSource;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.maplibre.android.style.layers.Property.LINE_CAP_ROUND;
import static org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND;

/**
 * Driver's view of a trip they've accepted. Starting the trip requires
 * entering the group's shared tripOtp — read out by whichever rider the
 * driver reaches first — matching Ola/Uber's PIN-to-start pattern, except
 * one code covers the whole pool instead of one per rider.
 *
 * "End trip" now closes the fare out automatically using FareEstimator's
 * distance-based estimate — the driver no longer types a fare in by hand.
 * That's the number FareSplitter uses to compute everyone's final
 * leg-based share.
 *
 * Map: MapLibre route from the two campus gates to this group's real drop
 * location (dropLat/dropLng), same style/library as the rider's MapActivity.
 * Works identically for a real booked pool and a demo job.
 *
 * CHANGE — the vehicle marker is now REAL-TIME. The old scripted
 * ValueAnimator (Gate 1 -> drop over 6 seconds, regardless of where the
 * phone actually was) is gone. The driver's real GPS position is tracked
 * via FusedLocationProviderClient, drawn on this map, and written to the
 * group doc (driverLat / driverLng / driverLocUpdatedAt) so the rider's
 * MapActivity can follow it live. Updates fire only when the device has
 * actually moved (MIN_DISTANCE_METERS), so a parked driver = a still marker.
 *
 * "End trip" navigates back to DriverMainActivity (clearing this trip off
 * the back stack) and stops location tracking.
 * NOTE: tracking runs while this screen is open — keep the app in the
 * foreground during the trip.
 */
public class DriverActiveTripActivity extends AppCompatActivity {

    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";

    // Same two campus gates used elsewhere (NewRidePostActivity, rider MapActivity) —
    // Group doesn't store pickup coordinates itself, only the drop location.
    private static final LatLng GATE_1 = new LatLng(12.993194, 77.588167);
    private static final LatLng GATE_2 = new LatLng(12.992700, 77.588700);

    private String groupId;
    private String correctOtp;
    private LatLng dropLatLng;
    // ADDITION — the auto-computed fare, filled in once the group doc loads.
    // "End trip" now closes the fare out with this number directly instead
    // of a manual EditText the driver had to type into.
    private double estimatedFare = 0;

    // Real-time location tracking. Only fires when the device moves >= MIN_DISTANCE_METERS.
    private static final long LOCATION_INTERVAL_MS = 3000;
    private static final float MIN_DISTANCE_METERS = 5f;

    private MapView mapView;
    private MapLibreMap map;
    private FusedLocationProviderClient fusedClient;
    private LocationCallback locationCallback;
    private boolean tracking = false;
    private LatLng lastDriverPos; // latest real fix, applied to the map once the vehicle layer exists
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // MapLibre must be initialized before inflating a layout that contains a MapView.
        org.maplibre.android.MapLibre.getInstance(this);
        setContentView(R.layout.activity_driver_active_trip);

        mapView = findViewById(R.id.driver_trip_map_view);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);

        groupId = getIntent().getStringExtra("groupId");

        EditText otpInput = findViewById(R.id.driver_otp_input);
        Button startBtn = findViewById(R.id.btn_start_trip);
        Button endBtn = findViewById(R.id.btn_end_trip);
        TextView dropText = findViewById(R.id.driver_trip_drop_text);
        TextView estimatedFareText = findViewById(R.id.driver_estimated_fare_text);

        db = FirebaseFirestore.getInstance();
        fusedClient = LocationServices.getFusedLocationProviderClient(this);

        if (LocationPermissionHelper.hasForegroundLocation(this)) {
            startLocationTracking();
        } else {
            LocationPermissionHelper.requestForegroundLocation(this);
        }

        db.collection("groups").document(groupId).get().addOnSuccessListener(doc -> {
            correctOtp = doc.getString("tripOtp");

            String dropName = doc.getString("dropName");
            Double dropLat = doc.getDouble("dropLat");
            Double dropLng = doc.getDouble("dropLng");
            if (dropName != null) dropText.setText("Drop: " + dropName);
            if (dropLat != null && dropLng != null) {
                dropLatLng = new LatLng(dropLat, dropLng);
                drawRouteOnMap(dropLatLng);

                // CHANGE — this used to be a reference number pre-filled into an
                // editable fare box; the driver no longer enters a fare at all,
                // this distance-based estimate IS the fare "End trip" closes with.
                // Falls back to Gate 1 if this group predates
                // Group.pickupLat/pickupLng being stored.
                Double pickupLat = doc.getDouble("pickupLat");
                Double pickupLng = doc.getDouble("pickupLng");
                double fromLat = (pickupLat != null && pickupLat != 0) ? pickupLat : GATE_1.getLatitude();
                double fromLng = (pickupLng != null && pickupLng != 0) ? pickupLng : GATE_1.getLongitude();
                String vehicleType = doc.getString("vehicleType");

                Fareestimator.Estimate estimate = Fareestimator.estimate(fromLat, fromLng, dropLat, dropLng, vehicleType);
                estimatedFare = estimate.fare;
                estimatedFareText.setText(String.format(Locale.US,
                        "Fare: ~₹%.0f (~%.1f km)", estimate.fare, estimate.distanceKm));
            }
        });

        startBtn.setOnClickListener(v -> {
            String entered = otpInput.getText().toString().trim();
            if (correctOtp == null) {
                Toast.makeText(this, "Still loading trip info, try again in a second", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!entered.equals(correctOtp)) {
                Toast.makeText(this, "Wrong code — ask the rider to read it out again", Toast.LENGTH_SHORT).show();
                return;
            }
            db.collection("groups").document(groupId).update("status", "in_progress")
                    .addOnSuccessListener(unused -> {
                        Toast.makeText(this, "Trip started", Toast.LENGTH_SHORT).show();
                        otpInput.setEnabled(false);
                        startBtn.setEnabled(false);
                        startLocationTracking(); // no-op if already running
                    });
        });

        endBtn.setOnClickListener(v -> {
            if (estimatedFare <= 0) {
                Toast.makeText(this, "Still loading fare info, try again in a second", Toast.LENGTH_SHORT).show();
                return;
            }
            db.collection("groups").document(groupId).update(
                    "status", "completed",
                    "totalFare", estimatedFare,
                    "completedAtMillis", System.currentTimeMillis()
            ).addOnSuccessListener(unused -> {
                // ADDITION — nothing previously incremented the driver's own
                // trip count; the group getting marked "completed" said
                // nothing about this driver's record. FieldValue.increment
                // is atomic, so this is safe even with concurrent trips.
                String driverUid = FirebaseAuth.getInstance().getUid();
                if (driverUid != null) {
                    db.collection("drivers").document(driverUid)
                            .update("totalTrips", FieldValue.increment(1));
                }
                onTripEnded();
            });
        });
    }

    /** ADDITION — stops the animation, confirms with a dialog, then returns to Jobs/Home. */
    private void onTripEnded() {
        stopLocationTracking();

        new AlertDialog.Builder(this)
                .setTitle("Trip closed ✅")
                .setMessage("Fare recorded — riders will see their final split.")
                .setCancelable(false)
                .setPositiveButton("Done", (dialog, which) -> {
                    Intent intent = new Intent(this, DriverMainActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .show();
    }

    private void onMapReady(MapLibreMap mapLibreMap) {
        map = mapLibreMap;
        map.setStyle(MAP_STYLE_URL);
    }

    /** Draws the two pickup gates + this trip's real drop point once both the map style and the group doc have loaded. */
    private void drawRouteOnMap(LatLng drop) {
        if (map == null) {
            mapView.postDelayed(() -> drawRouteOnMap(drop), 300);
            return;
        }
        Style style = map.getStyle();
        if (style == null) {
            mapView.postDelayed(() -> drawRouteOnMap(drop), 300);
            return;
        }

        List<LatLng> routePoints = List.of(GATE_1, GATE_2, drop);

        List<org.maplibre.geojson.Point> points = routePoints.stream()
                .map(p -> org.maplibre.geojson.Point.fromLngLat(p.getLongitude(), p.getLatitude()))
                .collect(Collectors.toList());
        GeoJsonSource routeSource = new GeoJsonSource("driver-route-source",
                org.maplibre.geojson.LineString.fromLngLats(points));
        style.addSource(routeSource);

        LineLayer routeLayer = new LineLayer("driver-route-layer", "driver-route-source");
        routeLayer.setProperties(
                PropertyFactory.lineColor("#FFB627"),
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineCap(LINE_CAP_ROUND),
                PropertyFactory.lineJoin(LINE_JOIN_ROUND)
        );
        style.addLayer(routeLayer);

        List<org.maplibre.geojson.Feature> features = new java.util.ArrayList<>();
        for (LatLng p : routePoints) {
            features.add(org.maplibre.geojson.Feature.fromGeometry(
                    org.maplibre.geojson.Point.fromLngLat(p.getLongitude(), p.getLatitude())));
        }
        GeoJsonSource pointsSource = new GeoJsonSource("driver-points-source",
                org.maplibre.geojson.FeatureCollection.fromFeatures(features));
        style.addSource(pointsSource);

        CircleLayer pointsLayer = new CircleLayer("driver-points-layer", "driver-points-source");
        pointsLayer.setProperties(
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleColor("#6FE7C4"),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor("#12100E")
        );
        style.addLayer(pointsLayer);

        // The vehicle marker sits at the driver's REAL position. Hidden until the
        // first GPS fix arrives, so it never shows a made-up starting point.
        GeoJsonSource vehicleSource = new GeoJsonSource("driver-vehicle-source",
                org.maplibre.geojson.Point.fromLngLat(GATE_1.getLongitude(), GATE_1.getLatitude()));
        style.addSource(vehicleSource);

        CircleLayer vehicleLayer = new CircleLayer("driver-vehicle-layer", "driver-vehicle-source");
        vehicleLayer.setProperties(
                PropertyFactory.circleRadius(9f),
                PropertyFactory.circleColor("#FF9A3D"),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor("#12100E"),
                PropertyFactory.visibility(Property.NONE)
        );
        style.addLayer(vehicleLayer);
        if (lastDriverPos != null) updateVehicleMarker(lastDriverPos); // fix arrived before the map was ready

        LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
        for (LatLng p : routePoints) boundsBuilder.include(p);
        map.easeCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 120), 800);
    }

    // ---------------- Real-time location ----------------

    @SuppressLint("MissingPermission") // permission checked right above
    private void startLocationTracking() {
        if (tracking || !LocationPermissionHelper.hasForegroundLocation(this)) return;

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(2000)
                .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS) // only report when the driver has really moved
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location loc = result.getLastLocation();
                if (loc != null) onDriverLocation(loc);
            }
        };
        fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        tracking = true;

        // Draw an immediate dot from the last known fix instead of waiting for the first update.
        fusedClient.getLastLocation().addOnSuccessListener(loc -> {
            if (loc != null && lastDriverPos == null) onDriverLocation(loc);
        });
    }

    private void stopLocationTracking() {
        if (fusedClient != null && locationCallback != null) {
            fusedClient.removeLocationUpdates(locationCallback);
        }
        tracking = false;
    }

    /** A real GPS fix: draw it here and publish it so the riders' map follows. */
    private void onDriverLocation(Location loc) {
        LatLng pos = new LatLng(loc.getLatitude(), loc.getLongitude());
        lastDriverPos = pos;
        updateVehicleMarker(pos);

        if (groupId != null) {
            db.collection("groups").document(groupId).update(
                    "driverLat", pos.getLatitude(),
                    "driverLng", pos.getLongitude(),
                    "driverLocUpdatedAt", System.currentTimeMillis());
        }
    }

    private void updateVehicleMarker(LatLng pos) {
        if (map == null || map.getStyle() == null) return; // applied later in drawRouteOnMap
        Style style = map.getStyle();
        GeoJsonSource vehicleSource = style.getSourceAs("driver-vehicle-source");
        if (vehicleSource == null) return;
        vehicleSource.setGeoJson(org.maplibre.geojson.Point.fromLngLat(pos.getLongitude(), pos.getLatitude()));
        
        org.maplibre.android.style.layers.Layer layer = style.getLayer("driver-vehicle-layer");
        if (layer != null) {
            layer.setProperties(PropertyFactory.visibility(Property.VISIBLE));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LocationPermissionHelper.REQUEST_FOREGROUND_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationTracking();
            } else {
                Toast.makeText(this, "Location permission is needed so riders can see your vehicle live", Toast.LENGTH_LONG).show();
            }
        }
    }

    // MapView requires every lifecycle method forwarded manually.
    @Override protected void onStart() { super.onStart(); mapView.onStart(); }
    @Override protected void onResume() { super.onResume(); mapView.onResume(); }
    @Override protected void onPause() { super.onPause(); mapView.onPause(); }
    @Override protected void onStop() { super.onStop(); mapView.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapView.onLowMemory(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState); }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLocationTracking();
        mapView.onDestroy();
    }
}
