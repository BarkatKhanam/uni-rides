package com.tola.campuspool;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Looper;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.tola.campuspool.geofence.LocationPermissionHelper;
import com.tola.campuspool.util.CancelRideHelper;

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

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.maplibre.android.style.layers.Property.LINE_CAP_ROUND;
import static org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND;

/**
 * Rider's live trip map (MapLibre, OpenFreeMap "liberty" tiles — no API key).
 *
 * CHANGE — everything that moves here is now REAL-TIME, nothing is scripted:
 *  - The orange vehicle marker follows the DRIVER's actual GPS position.
 *    DriverActiveTripActivity publishes driverLat/driverLng on the group doc
 *    whenever the driver's phone really moves; this screen listens to that
 *    doc and glides the marker to each new position. The old looping
 *    ValueAnimator (Gate 1 -> drop on a 4.2s timer, forever) is removed.
 *    No driver fix yet = marker stays hidden (never a fake position).
 *  - The blue "you" dot follows the rider's own live GPS, updating only
 *    when the device moves >= MIN_DISTANCE_METERS (was a one-time
 *    getLastLocation() snapshot).
 *  - The route's drop point now comes from this group's real dropLat/dropLng
 *    instead of a hardcoded coordinate, so it matches the driver's map.
 *
 * "I've reached — end trip" marks the group completed and shows a
 * thank-you dialog before returning the rider to Home.
 */
public class MapActivity extends AppCompatActivity {

    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private static final long LOCATION_INTERVAL_MS = 3000;
    private static final float MIN_DISTANCE_METERS = 5f;

    // Campus gates — same two used by NewRidePostActivity / DriverActiveTripActivity.
    private static final LatLng GATE_1 = new LatLng(12.993194, 77.588167);
    private static final LatLng GATE_2 = new LatLng(12.992700, 77.588700);
    private static final LatLng FALLBACK_DROP = new LatLng(12.9767, 77.6058); // only if the group has no drop saved

    private MapView mapView;
    private MapLibreMap map;
    private Style style;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback myLocationCallback;
    private boolean trackingMe = false;
    private ListenerRegistration groupListener;
    private ValueAnimator vehicleAnimator;
    private LatLng lastVehiclePos;
    private String groupId;

    private List<LatLng> routePoints = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // MapLibre must be initialized before inflating a layout that contains a MapView.
        org.maplibre.android.MapLibre.getInstance(this);
        setContentView(R.layout.activity_map);

        mapView = findViewById(R.id.map_view);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        groupId = getIntent().getStringExtra("groupId");
        if (groupId != null) loadTripOtp(groupId);

        if (!LocationPermissionHelper.hasForegroundLocation(this)) {
            LocationPermissionHelper.requestForegroundLocation(this);
        }

        Button reachedBtn = findViewById(R.id.btn_reached_destination);
        if (reachedBtn != null) {
            reachedBtn.setOnClickListener(v -> onReachedDestination());
        }

        // Riders can cancel even during the live trip.
        Button cancelBtn = findViewById(R.id.btn_cancel_trip);
        if (cancelBtn != null && groupId != null) {
            cancelBtn.setOnClickListener(v -> CancelRideHelper.showConfirm(this, groupId,
                    "The driver is already on this trip — they'll be notified you cancelled."));
        }
    }

    private void loadTripOtp(String groupId) {
        FirebaseFirestore.getInstance().collection("groups").document(groupId).get()
                .addOnSuccessListener(doc -> {
                    String otp = doc.getString("tripOtp");
                    android.widget.TextView otpText = findViewById(R.id.otp_badge_digits);
                    if (otp != null && otpText != null) otpText.setText(otp);
                });
    }

    /** Closes out the trip with a thank-you message and sends the rider home. */
    private void onReachedDestination() {
        if (groupId != null) {
            FirebaseFirestore.getInstance().collection("groups").document(groupId)
                    .update("status", "completed", "completedAtMillis", System.currentTimeMillis());
        }

        new AlertDialog.Builder(this)
                .setTitle("You've arrived 🎉")
                .setMessage("Thank you for using CampusPool! Hope the ride was smooth — see you on the next pool.")
                .setCancelable(false)
                .setPositiveButton("Done", (dialog, which) -> {
                    startActivity(new Intent(this, RiderMainActivity.class));
                    finish();
                })
                .show();
    }

    private void onMapReady(MapLibreMap mapLibreMap) {
        map = mapLibreMap;
        map.setStyle(MAP_STYLE_URL, this::onStyleLoaded);
    }

    private void onStyleLoaded(Style loadedStyle) {
        style = loadedStyle;

        if (groupId == null) {
            buildMap(FALLBACK_DROP);
            return;
        }
        // Use this group's real drop so the route matches the driver's map.
        FirebaseFirestore.getInstance().collection("groups").document(groupId).get()
                .addOnSuccessListener(doc -> {
                    Double lat = doc.getDouble("dropLat");
                    Double lng = doc.getDouble("dropLng");
                    buildMap(lat != null && lng != null ? new LatLng(lat, lng) : FALLBACK_DROP);
                })
                .addOnFailureListener(e -> buildMap(FALLBACK_DROP));
    }

    private void buildMap(LatLng drop) {
        if (isFinishing() || style == null) return;

        routePoints = List.of(GATE_1, GATE_2, drop);
        drawRoute(style);
        drawBoardingPoints(style);
        drawVehicleMarker(style);
        fitCameraToRoute();
        showMyLocation(style);
        listenForDriverLocation();
    }

    private void drawRoute(Style style) {
        List<org.maplibre.geojson.Point> points = routePoints.stream()
                .map(p -> org.maplibre.geojson.Point.fromLngLat(p.getLongitude(), p.getLatitude()))
                .collect(Collectors.toList());
        style.addSource(new GeoJsonSource("route-source",
                org.maplibre.geojson.LineString.fromLngLats(points)));

        LineLayer routeLayer = new LineLayer("route-layer", "route-source");
        routeLayer.setProperties(
                PropertyFactory.lineColor("#FFB627"), // marigold, matching the app palette
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineCap(LINE_CAP_ROUND),
                PropertyFactory.lineJoin(LINE_JOIN_ROUND)
        );
        style.addLayer(routeLayer);
    }

    private void drawBoardingPoints(Style style) {
        List<org.maplibre.geojson.Feature> features = new ArrayList<>();
        for (LatLng p : routePoints) {
            features.add(org.maplibre.geojson.Feature.fromGeometry(
                    org.maplibre.geojson.Point.fromLngLat(p.getLongitude(), p.getLatitude())));
        }
        style.addSource(new GeoJsonSource("boarding-points-source",
                org.maplibre.geojson.FeatureCollection.fromFeatures(features)));

        CircleLayer pointsLayer = new CircleLayer("boarding-points-layer", "boarding-points-source");
        pointsLayer.setProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleColor("#6FE7C4"), // mint
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor("#12100E")
        );
        style.addLayer(pointsLayer);
    }

    /** The driver's vehicle. Hidden until the driver's first real GPS fix arrives. */
    private void drawVehicleMarker(Style style) {
        style.addSource(new GeoJsonSource("auto-marker-source",
                org.maplibre.geojson.Point.fromLngLat(GATE_1.getLongitude(), GATE_1.getLatitude())));

        CircleLayer autoLayer = new CircleLayer("auto-marker-layer", "auto-marker-source");
        autoLayer.setProperties(
                PropertyFactory.circleRadius(9f),
                PropertyFactory.circleColor("#FF9A3D"),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor("#12100E"),
                PropertyFactory.visibility(Property.NONE)
        );
        style.addLayer(autoLayer);
    }

    private void fitCameraToRoute() {
        LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
        for (LatLng p : routePoints) boundsBuilder.include(p);
        map.easeCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 80), 800);
    }

    // ---------------- Real-time driver location ----------------

    /** Live listener on the group doc — fires each time the driver's phone publishes a new position. */
    private void listenForDriverLocation() {
        if (groupId == null || groupListener != null) return;

        groupListener = FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .addSnapshotListener((snap, e) -> {
                    if (e != null || snap == null || !snap.exists()) return;
                    Double lat = snap.getDouble("driverLat");
                    Double lng = snap.getDouble("driverLng");
                    if (lat != null && lng != null) moveVehicleTo(new LatLng(lat, lng));
                });
    }

    /** Glides the marker from its last position to the driver's new real one (~1s), instead of teleporting. */
    private void moveVehicleTo(LatLng target) {
        if (style == null) return;
        GeoJsonSource source = style.getSourceAs("auto-marker-source");
        if (source == null) return;

        if (style.getLayer("auto-marker-layer") != null) {
            style.getLayer("auto-marker-layer").setProperties(PropertyFactory.visibility(Property.VISIBLE));
        }

        if (vehicleAnimator != null) vehicleAnimator.cancel();

        final LatLng from = lastVehiclePos != null ? lastVehiclePos : target;
        lastVehiclePos = target;

        vehicleAnimator = ValueAnimator.ofFloat(0f, 1f);
        vehicleAnimator.setDuration(1000);
        vehicleAnimator.setInterpolator(new LinearInterpolator());
        vehicleAnimator.addUpdateListener(animation -> {
            float t = (float) animation.getAnimatedValue();
            double lat = from.getLatitude() + (target.getLatitude() - from.getLatitude()) * t;
            double lng = from.getLongitude() + (target.getLongitude() - from.getLongitude()) * t;
            source.setGeoJson(org.maplibre.geojson.Point.fromLngLat(lng, lat));
        });
        vehicleAnimator.start();
    }

    // ---------------- Real-time rider location ----------------

    /** The rider's own live GPS position as a blue dot; moves only when the device moves. */
    @SuppressLint("MissingPermission") // checked explicitly before use
    private void showMyLocation(Style style) {
        if (!LocationPermissionHelper.hasForegroundLocation(this)) return;

        if (style.getSource("my-location-source") == null) {
            style.addSource(new GeoJsonSource("my-location-source"));
            CircleLayer meLayer = new CircleLayer("my-location-layer", "my-location-source");
            meLayer.setProperties(
                    PropertyFactory.circleRadius(8f),
                    PropertyFactory.circleColor("#4A90E2"), // blue, standard "you are here" convention
                    PropertyFactory.circleStrokeWidth(3f),
                    PropertyFactory.circleStrokeColor("#FFFFFF")
                );
            style.addLayer(meLayer);
        }
        startMyLocationUpdates();
    }

    @SuppressLint("MissingPermission")
    private void startMyLocationUpdates() {
        if (trackingMe || style == null || !LocationPermissionHelper.hasForegroundLocation(this)) return;

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(2000)
                .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS)
                .build();

        myLocationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location loc = result.getLastLocation();
                if (loc != null) updateMyDot(loc);
            }
        };
        fusedLocationClient.requestLocationUpdates(request, myLocationCallback, Looper.getMainLooper());
        trackingMe = true;

        fusedLocationClient.getLastLocation().addOnSuccessListener(loc -> {
            if (loc != null) updateMyDot(loc);
        });
    }

    private void stopMyLocationUpdates() {
        if (myLocationCallback != null) fusedLocationClient.removeLocationUpdates(myLocationCallback);
        trackingMe = false;
    }

    private void updateMyDot(Location loc) {
        if (style == null) return;
        GeoJsonSource meSource = style.getSourceAs("my-location-source");
        if (meSource == null) return;
        meSource.setGeoJson(org.maplibre.geojson.Point.fromLngLat(loc.getLongitude(), loc.getLatitude()));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LocationPermissionHelper.REQUEST_FOREGROUND_LOCATION
                && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                && style != null && !routePoints.isEmpty()) {
            showMyLocation(style);
        }
    }

    // MapView requires every lifecycle method forwarded manually — unlike SupportMapFragment,
    // it doesn't do this for you automatically.
    @Override protected void onStart() {
        super.onStart();
        mapView.onStart();
        if (style != null && !routePoints.isEmpty()) startMyLocationUpdates(); // resume after being backgrounded
    }
    @Override protected void onResume() { super.onResume(); mapView.onResume(); }
    @Override protected void onPause() { super.onPause(); mapView.onPause(); }
    @Override protected void onStop() { super.onStop(); mapView.onStop(); stopMyLocationUpdates(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapView.onLowMemory(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState); }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (vehicleAnimator != null) vehicleAnimator.cancel();
        if (groupListener != null) groupListener.remove();
        stopMyLocationUpdates();
        mapView.onDestroy();
    }
}
