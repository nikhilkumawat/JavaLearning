package com.example.trainscheduler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * Machine-coding Train &amp; Platform Scheduler built for a 60–75 minute interview scope.
 *
 * <p>Uses greedy interval coloring with two min-heaps:
 * <ul>
 *   <li>{@code busyPlatforms} tracks platforms sorted by earliest {@code freeAtMinute}.</li>
 *   <li>{@code freePlatforms} reuses the lowest available 1-based platform number.</li>
 * </ul>
 * Supports configurable turnaround {@code bufferMinutes} between consecutive trains on a platform.
 */
public class TrainPlatformScheduler {

    public record ScheduleResult(
            int totalPlatformsRequired,
            List<PlatformAssignment> assignments,
            Map<Integer, List<PlatformAssignment>> byPlatform) {
    }

    private record BusyPlatform(int freeAtMinute, int platformNumber) {
    }

    private final int bufferMinutes;

    public TrainPlatformScheduler() {
        this(0);
    }

    public TrainPlatformScheduler(int bufferMinutes) {
        if (bufferMinutes < 0) {
            throw new IllegalArgumentException("bufferMinutes must be non-negative, got: " + bufferMinutes);
        }
        this.bufferMinutes = bufferMinutes;
    }

    public ScheduleResult schedule(List<Train> trains) {
        Objects.requireNonNull(trains, "trains must not be null");
        if (trains.isEmpty()) {
            return new ScheduleResult(0, List.of(), Map.of());
        }

        // Validate unique train IDs and sort deterministically by arrival time.
        Map<String, Train> unique = new LinkedHashMap<>();
        for (Train train : trains) {
            Objects.requireNonNull(train, "train must not be null");
            if (unique.putIfAbsent(train.id(), train) != null) {
                throw new IllegalArgumentException("Duplicate train id: " + train.id());
            }
        }

        List<Train> sorted = new ArrayList<>(unique.values());
        sorted.sort(Comparator.comparingInt(Train::arrivalMinute)
                .thenComparingInt(Train::departureMinute)
                .thenComparing(Train::id));

        PriorityQueue<BusyPlatform> busyPlatforms = new PriorityQueue<>(
                Comparator.comparingInt(BusyPlatform::freeAtMinute)
                        .thenComparingInt(BusyPlatform::platformNumber));
        PriorityQueue<Integer> freePlatforms = new PriorityQueue<>();

        List<PlatformAssignment> assignments = new ArrayList<>(sorted.size());
        Map<Integer, List<PlatformAssignment>> byPlatform = new TreeMap<>();
        int nextPlatformNumber = 1;

        for (Train train : sorted) {
            // Release all platforms that are free at or before this train arrives.
            while (!busyPlatforms.isEmpty() && busyPlatforms.peek().freeAtMinute <= train.arrivalMinute()) {
                freePlatforms.offer(busyPlatforms.poll().platformNumber);
            }

            int platform = freePlatforms.isEmpty() ? nextPlatformNumber++ : freePlatforms.poll();
            int freeAt = train.departureMinute() + bufferMinutes;
            busyPlatforms.offer(new BusyPlatform(freeAt, platform));

            PlatformAssignment assignment = new PlatformAssignment(
                    train.id(), platform, train.arrivalMinute(), train.departureMinute());
            assignments.add(assignment);
            byPlatform.computeIfAbsent(platform, k -> new ArrayList<>()).add(assignment);
        }

        int totalPlatforms = nextPlatformNumber - 1;
        return new ScheduleResult(totalPlatforms, List.copyOf(assignments), Map.copyOf(byPlatform));
    }

    public int minPlatformsRequired(List<Train> trains) {
        return schedule(trains).totalPlatformsRequired();
    }
}
