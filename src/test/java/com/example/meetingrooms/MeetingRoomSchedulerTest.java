package com.example.meetingrooms;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeetingRoomSchedulerTest {

    @Test
    void computesMinimumMeetingRooms() {
        assertEquals(2, MeetingRoomScheduler.minMeetingRooms(new int[][]{{0, 30}, {5, 10}, {15, 20}}));
        assertEquals(1, MeetingRoomScheduler.minMeetingRooms(new int[][]{{7, 10}, {2, 4}}));
        assertEquals(1, MeetingRoomScheduler.minMeetingRooms(new int[][]{{0, 10}, {10, 20}}));
        assertEquals(0, MeetingRoomScheduler.minMeetingRooms(new int[0][0]));
    }

    @Test
    void assignsRoomsWithCooldownBuffer() {
        List<MeetingRoomScheduler.Meeting> meetings = List.of(
                new MeetingRoomScheduler.Meeting("M1", 10, 20),
                new MeetingRoomScheduler.Meeting("M2", 25, 35),
                new MeetingRoomScheduler.Meeting("M3", 45, 55)
        );
        // 10-min cooldown makes M1 busy until 30, so M2 needs room 2; M3 reuses room 1!
        MeetingRoomScheduler.ScheduleSummary withBuffer = MeetingRoomScheduler.assignRooms(meetings, 10);
        assertEquals(2, withBuffer.totalRoomsRequired());
        assertEquals(3, withBuffer.assignments().size());
        assertEquals(25, withBuffer.peakOverlapTime());
    }
}
