package com.example.ubereats;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GeohashDemoTest {

    @Test
    void encodesKnownCoordinateAndDecodesContainingBounds() {
        // San Francisco Ferry Building approx
        double lat = 37.7955;
        double lon = -122.3937;
        String hash = GeohashDemo.encode(lat, lon, 6);
        assertEquals(6, hash.length());

        GeohashDemo.BoundingBox box = GeohashDemo.decodeBounds(hash);
        assertTrue(lat >= box.minLat() && lat <= box.maxLat());
        assertTrue(lon >= box.minLon() && lon <= box.maxLon());
    }

    @Test
    void returnsCenterPlusEightUniqueNeighborCells() {
        String center = GeohashDemo.encode(12.9716, 77.5946, 6);
        List<String> cells = GeohashDemo.centerAndNeighbors(center);
        assertEquals(9, cells.size());
        assertTrue(cells.contains(center));
    }

    @Test
    void validatesCoordinatesAndPrecision() {
        assertThrows(IllegalArgumentException.class, () -> GeohashDemo.encode(91.0, 0.0, 6));
        assertThrows(IllegalArgumentException.class, () -> GeohashDemo.encode(0.0, -181.0, 6));
        assertThrows(IllegalArgumentException.class, () -> GeohashDemo.encode(0.0, 0.0, 0));
    }
}
