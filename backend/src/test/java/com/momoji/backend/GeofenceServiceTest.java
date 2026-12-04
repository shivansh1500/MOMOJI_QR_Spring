package com.momoji.backend;

import com.momoji.backend.service.GeofenceService;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class GeofenceServiceTest {

    private final GeofenceService geofenceService = new GeofenceService();

    @Test
    void distanceSamePointIsZero() {
        double dist = geofenceService.getDistanceMeters(28.6139, 77.2090, 28.6139, 77.2090);
        assertEquals(0.0, dist, 0.001);
        assertTrue(geofenceService.isWithinGeofence(28.6139, 77.2090, 28.6139, 77.2090, 100.0));
    }

    @Test
    void geofenceRejectsDistantCoordinates() {
        // ~11.1 km north
        boolean inside = geofenceService.isWithinGeofence(28.6139, 77.2090, 28.7139, 77.2090, 500.0);
        assertFalse(inside);
    }

    @Test
    void geofenceAcceptsNearbyCoordinates() {
        // ~111 m north
        boolean inside = geofenceService.isWithinGeofence(28.6139, 77.2090, 28.6149, 77.2090, 200.0);
        assertTrue(inside);
    }

    @Test
    void fullDayOperatingHoursAlwaysOpen() {
        assertTrue(geofenceService.isWithinOperatingHours("00:00", "23:59"));
    }

    @Test
    void narrowClosedOperatingHoursWorks() {
        LocalTime twoHoursAgo = LocalTime.now().minusHours(2);
        LocalTime oneHourAgo = LocalTime.now().minusHours(1);
        if (twoHoursAgo.isBefore(oneHourAgo)) {
            String open = String.format("%02d:%02d", twoHoursAgo.getHour(), twoHoursAgo.getMinute());
            String close = String.format("%02d:%02d", oneHourAgo.getHour(), oneHourAgo.getMinute());
            assertFalse(geofenceService.isWithinOperatingHours(open, close));
        }
    }
}
