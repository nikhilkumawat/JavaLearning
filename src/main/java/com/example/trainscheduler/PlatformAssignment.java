package com.example.trainscheduler;

/**
 * Result of assigning a {@link Train} to a concrete station platform number (1-based).
 */
public record PlatformAssignment(String trainId, int platformNumber, int arrivalMinute, int departureMinute) {
}
