package com.tola.campuspool.match;

import com.tola.campuspool.model.RideRequest;
import java.util.ArrayList;
import java.util.List;

/**
 * Matching engine — ported from the original Java prototype logic.
 * Groups riders whose pickup points sit on a similar bearing and whose
 * detour cost (extra distance vs travelling alone) stays under a threshold.
 * Caps every group at Group.MAX_RIDERS (3).
 *
 * THRESHOLD NOTE: these were originally tuned tight (25° bearing, 15%
 * detour) back when drop-offs were a small fixed preset list, all
 * clustered in similar directions from campus. Now that drop-off is a
 * real search across all of Bangalore (see NewRidePostActivity), two
 * genuinely poolable riders can easily have destinations that differ by
 * more than that — the old thresholds were rejecting most real pairs,
 * which is why matching only seemed to work for one specific case (JP
 * Nagar) that happened to land inside the tight window. Loosened below;
 * revisit these numbers with real usage data once you have some.
 */
public class RideMatcher {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double MAX_DETOUR_RATIO = 0.35;      // was 0.15 — 35% extra distance tolerated
    private static final double MAX_BEARING_DIFF_DEG = 45.0;  // was 25.0 — routes just need to broadly point the same way
    private static final double MAX_PICKUP_RADIUS_KM = 0.6;   // unchanged — pickups are always one of a couple of campus gates anyway

    /** Great-circle distance between two lat/lng points, in km. */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /** Initial compass bearing from point 1 to point 2, in degrees (0-360). */
    public static double bearingDeg(double lat1, double lng1, double lat2, double lng2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLambda = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLambda) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLambda);
        double theta = Math.atan2(y, x);
        return (Math.toDegrees(theta) + 360) % 360;
    }

    private static double angleDiff(double a, double b) {
        double diff = Math.abs(a - b) % 360;
        return diff > 180 ? 360 - diff : diff;
    }

    /**
     * Checks whether `candidate` is compatible with an already-forming group leader `base`.
     * Same idea as the desktop-prototype's "bearing match % / detour %" log lines.
     */
    public static boolean isCompatible(RideRequest base, RideRequest candidate) {
        // riders pooling into an auto shouldn't be matched with someone who requested a cab, and vice versa
        if (!base.vehicleType.equals(candidate.vehicleType)) return false;

        // domain-level gender preference check
        if ("same".equals(base.genderPref) && !base.gender.equals(candidate.gender)) return false;
        if ("same".equals(candidate.genderPref) && !candidate.gender.equals(base.gender)) return false;

        double pickupDist = haversineKm(base.pickupLat, base.pickupLng, candidate.pickupLat, candidate.pickupLng);
        if (pickupDist > MAX_PICKUP_RADIUS_KM) return false;

        double baseBearing = bearingDeg(base.pickupLat, base.pickupLng, base.dropLat, base.dropLng);
        double candBearing = bearingDeg(candidate.pickupLat, candidate.pickupLng, candidate.dropLat, candidate.dropLng);
        if (angleDiff(baseBearing, candBearing) > MAX_BEARING_DIFF_DEG) return false;

        double soloDist = haversineKm(candidate.pickupLat, candidate.pickupLng, candidate.dropLat, candidate.dropLng);
        double pooledDist = pickupDist
                + haversineKm(base.pickupLat, base.pickupLng, candidate.dropLat, candidate.dropLng);
        double detourRatio = (pooledDist - soloDist) / soloDist;

        return detourRatio <= MAX_DETOUR_RATIO;
    }

    /**
     * Greedy matcher: takes the requester + a pool of other open requests
     * (already filtered to "open" status by the Firestore query) and returns
     * up to 2 compatible riders to fill a 3-seat group.
     */
    public static List<RideRequest> findGroupFor(RideRequest requester, List<RideRequest> openPool) {
        List<RideRequest> group = new ArrayList<>();
        int maxOthers = com.tola.campuspool.model.Group.maxRidersFor(requester.vehicleType) - 1;
        for (RideRequest candidate : openPool) {
            if (group.size() >= maxOthers) break;
            if (candidate.userId.equals(requester.userId)) continue;
            if (isCompatible(requester, candidate)) group.add(candidate);
        }
        return group;
    }
}