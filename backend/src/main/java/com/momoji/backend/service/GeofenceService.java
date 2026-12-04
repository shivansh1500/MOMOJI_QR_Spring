package com.momoji.backend.service;

import org.springframework.stereotype.Service;

import java.time.LocalTime;

@Service
public class GeofenceService {

    private static final double EARTH_RADIUS_METERS = 6371e3;

    public double getDistanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = lat1 * Math.PI / 180.0;
        double phi2 = lat2 * Math.PI / 180.0;
        double deltaPhi = (lat2 - lat1) * Math.PI / 180.0;
        double deltaLambda = (lon2 - lon1) * Math.PI / 180.0;

        double a = Math.sin(deltaPhi / 2.0) * Math.sin(deltaPhi / 2.0)
                + Math.cos(phi1) * Math.cos(phi2)
                * Math.sin(deltaLambda / 2.0) * Math.sin(deltaLambda / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));

        return EARTH_RADIUS_METERS * c;
    }

    public boolean isWithinGeofence(double restLat, double restLng, double custLat, double custLng, double radiusMeters) {
        double dist = getDistanceMeters(restLat, restLng, custLat, custLng);
        return dist <= radiusMeters;
    }

    public boolean isWithinOperatingHours(String opening, String closing) {
        if (opening == null || opening.isBlank() || closing == null || closing.isBlank()) {
            return true;
        }
        LocalTime now = LocalTime.now();
        int currentMins = now.getHour() * 60 + now.getMinute();

        String[] opParts = opening.split(":");
        String[] clParts = closing.split(":");

        int opMins = Integer.parseInt(opParts[0]) * 60 + Integer.parseInt(opParts[1]);
        int clMins = Integer.parseInt(clParts[0]) * 60 + Integer.parseInt(clParts[1]);

        if (clMins > opMins) {
            return currentMins >= opMins && currentMins <= clMins;
        } else {
            return currentMins >= opMins || currentMins <= clMins;
        }
    }
}
