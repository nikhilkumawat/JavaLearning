package com.example.cheapestflight;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CheapestFlightFinderTest {

    @Test
    void findsCheapestPriceWithinStopLimit() {
        int[][] flights = {
                {0, 1, 100},
                {1, 2, 100},
                {2, 0, 100},
                {1, 3, 600},
                {2, 3, 200}
        };

        assertEquals(700, CheapestFlightFinder.findCheapestPrice(4, flights, 0, 3, 1));
        assertEquals(400, CheapestFlightFinder.findCheapestPrice(4, flights, 0, 3, 2));

        CheapestFlightFinder.FlightPath oneStop = CheapestFlightFinder.findCheapestPath(4, flights, 0, 3, 1);
        assertEquals(700, oneStop.totalCost());
        assertEquals(List.of(0, 1, 3), oneStop.route());

        CheapestFlightFinder.FlightPath twoStops = CheapestFlightFinder.findCheapestPath(4, flights, 0, 3, 2);
        assertEquals(400, twoStops.totalCost());
        assertEquals(List.of(0, 1, 2, 3), twoStops.route());
    }

    @Test
    void handlesSameNodeAndUnreachable() {
        int[][] flights = {{0, 1, 100}, {1, 2, 100}};
        assertEquals(0, CheapestFlightFinder.findCheapestPrice(3, flights, 1, 1, 0));
        assertEquals(-1, CheapestFlightFinder.findCheapestPrice(3, flights, 0, 2, 0));

        CheapestFlightFinder.FlightPath unreachable = CheapestFlightFinder.findCheapestPath(3, flights, 0, 2, 0);
        assertFalse(unreachable.isReachable());
    }

    @Test
    void validatesInvalidInputs() {
        int[][] flights = {{0, 1, 10}};
        assertThrows(IllegalArgumentException.class, () -> CheapestFlightFinder.findCheapestPrice(0, flights, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> CheapestFlightFinder.findCheapestPrice(2, flights, 0, 5, 1));
        assertThrows(IllegalArgumentException.class, () -> CheapestFlightFinder.findCheapestPrice(2, flights, 0, 1, -1));
    }
}
