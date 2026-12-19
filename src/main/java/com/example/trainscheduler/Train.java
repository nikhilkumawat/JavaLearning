package com.example.trainscheduler;

import java.util.Objects;

/**
 * Immutable train arrival and departure schedule (minutes from midnight).
 */
public record Train(String id, int arrivalMinute, int departureMinute) {
    public Train {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Train id must not be null or blank");
        }
        if (arrivalMinute < 0 || departureMinute <= arrivalMinute) {
            throw new IllegalArgumentException(
                    "Invalid time range for train '" + id + "': arrival=" + arrivalMinute
                            + ", departure=" + departureMinute);
        }
    }
}
