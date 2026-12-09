package com.tola.campuspool.fare;

import com.tola.campuspool.match.RideMatcher;

/**
 * Turns a pickup->drop pair into a rough, UPFRONT fare estimate — the number
 * shown to both the rider (AdminMainActivity.BookingActivity, right after a
 * group locks) and the driver (DriverActiveTripActivity, pre-filled into the
 * "End trip" fare field) so nobody is looking at a blank/blind fare box
 * before the trip has actually run.
 *
 * This is deliberately simple, not a real routing engine:
 *  - Distance is straight-line (haversine, reusing RideMatcher's helper),
 *    nudged up by ROAD_DISTANCE_FACTOR since real roads never run
 *    point-to-point in a straight line. There's no directions/routing API
 *    wired into this app, so this is the closest cheap approximation.
 *  - Fare is a base-fare-plus-per-km slab, roughly shaped like a typical
 *    Bangalore auto/cab tariff. Swap in real numbers if/when they're
 *    available — everything tunable lives in the constants below.
 *
 * The DRIVER still enters the actual metered fare at "End trip" — this
 * class only supplies the reference number they see before typing it,
 * and what riders see as a heads-up before booking. FareSplitter (unchanged)
 * is still what does the real per-rider split, using whatever fare the
 * driver actually confirms.
 */
public class Fareestimator {

    // Straight-line distance under-counts real road distance; this is a
    // rough correction factor, not an actual routed distance.
    private static final double ROAD_DISTANCE_FACTOR = 1.3;

    private static final double AUTO_BASE_FARE = 30.0;   // covers the first AUTO_BASE_KM
    private static final double AUTO_BASE_KM = 2.0;
    private static final double AUTO_PER_KM_RATE = 15.0; // per km beyond AUTO_BASE_KM

    private static final double CAB_BASE_FARE = 60.0;    // covers the first CAB_BASE_KM
    private static final double CAB_BASE_KM = 3.0;
    private static final double CAB_PER_KM_RATE = 18.0;  // per km beyond CAB_BASE_KM

    private static final double MIN_FARE = 25.0;

    /** Result of an estimate — both the (road-adjusted) distance and the fare it implies. */
    public static class Estimate {
        public final double distanceKm;
        public final double fare;

        public Estimate(double distanceKm, double fare) {
            this.distanceKm = distanceKm;
            this.fare = fare;
        }
    }

    /** Straight-line pickup->drop distance, corrected toward a rough road distance. */
    public static double roadDistanceKm(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        double straightLineKm = RideMatcher.haversineKm(pickupLat, pickupLng, dropLat, dropLng);
        return straightLineKm * ROAD_DISTANCE_FACTOR;
    }

    /** vehicleType: "auto" or "cab" (falls back to "auto" rates for anything else/null). */
    public static Estimate estimate(double pickupLat, double pickupLng,
                                    double dropLat, double dropLng, String vehicleType) {
        double distanceKm = roadDistanceKm(pickupLat, pickupLng, dropLat, dropLng);

        boolean isCab = "cab".equals(vehicleType);
        double baseFare = isCab ? CAB_BASE_FARE : AUTO_BASE_FARE;
        double baseKm = isCab ? CAB_BASE_KM : AUTO_BASE_KM;
        double perKmRate = isCab ? CAB_PER_KM_RATE : AUTO_PER_KM_RATE;

        double fare = baseFare;
        if (distanceKm > baseKm) {
            fare += (distanceKm - baseKm) * perKmRate;
        }
        fare = Math.max(fare, MIN_FARE);
        fare = Math.round(fare / 5.0) * 5.0; // round to nearest ₹5, like a real quote/meter reads

        return new Estimate(distanceKm, fare);
    }
}