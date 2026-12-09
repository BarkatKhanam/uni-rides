package com.tola.campuspool.fare;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Leg-based fare splitter, capped at 3 riders so every coalition can be
 * enumerated directly instead of running a general Shapley-value solver.
 *
 * Model: the route is broken into legs between consecutive boarding points
 * and the final drop. A rider "shares" every leg from the point they board
 * onward. Each leg's cost is split evenly among whoever is on board for it —
 * which is exactly what the Shapley value reduces to when contribution is
 * purely additive along a shared path.
 *
 * riderIds must be ordered by boarding sequence (rider 0 boards first).
 * legDistancesKm.length must equal riderIds.size() (one leg per boarding
 * point, ending at the shared drop).
 */
public class FareSplitter {

    public static Map<String, Double> splitFare(List<String> riderIds, double[] legDistancesKm, double totalFare) {
        int n = riderIds.size();
        double totalDist = 0;
        for (double d : legDistancesKm) totalDist += d;
        double farePerKm = totalDist > 0 ? totalFare / totalDist : 0;

        Map<String, Double> result = new LinkedHashMap<>();
        for (String id : riderIds) result.put(id, 0.0);

        // leg i is shared by every rider who has already boarded by that point,
        // i.e. riders 0..i inclusive (rider 0 boards first, is on board for every leg)
        for (int i = 0; i < n; i++) {
            double legCost = legDistancesKm[i] * farePerKm;
            int ridersOnThisLeg = i + 1;
            double share = legCost / ridersOnThisLeg;
            for (int r = 0; r <= i; r++) {
                String riderId = riderIds.get(r);
                result.put(riderId, result.get(riderId) + share);
            }
        }
        return result;
    }

    /**
     * Recomputes the split after a no-show: drop the missing rider from
     * riderIds and legDistancesKm before calling, then re-run splitFare.
     * Kept as a separate entry point so the UI layer can log the adjustment
     * explicitly (see Group.status = "no_show_adjusted").
     */
    public static Map<String, Double> recomputeAfterNoShow(List<String> remainingRiderIds,
                                                             double[] remainingLegDistancesKm,
                                                             double totalFare) {
        return splitFare(remainingRiderIds, remainingLegDistancesKm, totalFare);
    }
}
