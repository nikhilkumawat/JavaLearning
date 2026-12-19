package com.example.meetingrooms;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * Minimum Meeting Rooms solver with room-assignment, cooldown buffer, and peak-overlap variants.
 */
public final class MeetingRoomScheduler {

    public record Meeting(String id, int start, int end) {
        public Meeting {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("id must not be null or blank");
            }
            if (start < 0 || end <= start) {
                throw new IllegalArgumentException("Invalid interval: [" + start + ", " + end + ")");
            }
        }
    }

    public record RoomAssignment(String meetingId, int roomNumber, int start, int end) {
    }

    public record ScheduleSummary(
            int totalRoomsRequired,
            int peakOverlapTime,
            List<RoomAssignment> assignments,
            Map<Integer, List<RoomAssignment>> byRoom) {
    }

    private record BusyRoom(int freeAt, int roomNumber) {
    }

    private MeetingRoomScheduler() {
    }

    /**
     * Classic sweep-line solution returning the minimum number of meeting rooms required.
     * Meetings touching at boundaries ({@code end == nextStart}) share the same room.
     * Time: {@code O(n log n)}, Space: {@code O(n)}.
     */
    public static int minMeetingRooms(int[][] intervals) {
        Objects.requireNonNull(intervals, "intervals must not be null");
        if (intervals.length == 0) {
            return 0;
        }
        int n = intervals.length;
        int[] starts = new int[n];
        int[] ends = new int[n];
        for (int i = 0; i < n; i++) {
            starts[i] = intervals[i][0];
            ends[i] = intervals[i][1];
        }
        Arrays.sort(starts);
        Arrays.sort(ends);

        int rooms = 0;
        int maxRooms = 0;
        int endPtr = 0;
        for (int start : starts) {
            while (endPtr < n && ends[endPtr] <= start) {
                rooms--;
                endPtr++;
            }
            rooms++;
            maxRooms = Math.max(maxRooms, rooms);
        }
        return maxRooms;
    }

    /**
     * Assigns each meeting to a concrete 1-based room number while enforcing an optional
     * {@code cooldownMinutes} buffer between back-to-back meetings in the same room.
     */
    public static ScheduleSummary assignRooms(List<Meeting> meetings, int cooldownMinutes) {
        Objects.requireNonNull(meetings, "meetings must not be null");
        if (cooldownMinutes < 0) {
            throw new IllegalArgumentException("cooldownMinutes must be non-negative");
        }
        if (meetings.isEmpty()) {
            return new ScheduleSummary(0, -1, List.of(), Map.of());
        }

        List<Meeting> sorted = new ArrayList<>(meetings);
        sorted.sort(Comparator.comparingInt(Meeting::start)
                .thenComparingInt(Meeting::end)
                .thenComparing(Meeting::id));

        PriorityQueue<BusyRoom> busy = new PriorityQueue<>(
                Comparator.comparingInt(BusyRoom::freeAt).thenComparingInt(BusyRoom::roomNumber));
        PriorityQueue<Integer> free = new PriorityQueue<>();

        List<RoomAssignment> assignments = new ArrayList<>(sorted.size());
        Map<Integer, List<RoomAssignment>> byRoom = new TreeMap<>();
        int nextRoom = 1;
        int maxConcurrent = 0;
        int peakTime = sorted.get(0).start();

        for (Meeting m : sorted) {
            while (!busy.isEmpty() && busy.peek().freeAt <= m.start()) {
                free.offer(busy.poll().roomNumber);
            }
            int room = free.isEmpty() ? nextRoom++ : free.poll();
            busy.offer(new BusyRoom(m.end() + cooldownMinutes, room));
            if (busy.size() > maxConcurrent) {
                maxConcurrent = busy.size();
                peakTime = m.start();
            }

            RoomAssignment a = new RoomAssignment(m.id(), room, m.start(), m.end());
            assignments.add(a);
            byRoom.computeIfAbsent(room, k -> new ArrayList<>()).add(a);
        }

        return new ScheduleSummary(nextRoom - 1, peakTime, List.copyOf(assignments), Map.copyOf(byRoom));
    }
}
