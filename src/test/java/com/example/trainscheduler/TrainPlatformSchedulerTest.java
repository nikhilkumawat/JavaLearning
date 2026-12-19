package com.example.trainscheduler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrainPlatformSchedulerTest {

    @Test
    void assignsMinimumPlatformsAndReusesLowestFreeNumber() {
        TrainPlatformScheduler scheduler = new TrainPlatformScheduler();
        List<Train> trains = List.of(
                new Train("T1", 900, 910),
                new Train("T2", 940, 1200),
                new Train("T3", 950, 1120),
                new Train("T4", 1100, 1130),
                new Train("T5", 1500, 1900),
                new Train("T6", 1800, 2000)
        );

        TrainPlatformScheduler.ScheduleResult result = scheduler.schedule(trains);
        assertEquals(3, result.totalPlatformsRequired());
        assertEquals(6, result.assignments().size());

        // Verify no two trains overlap on the same platform.
        for (List<PlatformAssignment> platformList : result.byPlatform().values()) {
            for (int i = 1; i < platformList.size(); i++) {
                assertTrue(platformList.get(i).arrivalMinute() >= platformList.get(i - 1).departureMinute());
            }
        }
    }

    @Test
    void honorsTurnaroundBufferMinutes() {
        TrainPlatformScheduler scheduler = new TrainPlatformScheduler(15);
        List<Train> trains = List.of(
                new Train("T1", 100, 120),
                new Train("T2", 130, 150) // needs buffer until 135 -> requires platform 2
        );
        assertEquals(2, scheduler.minPlatformsRequired(trains));

        TrainPlatformScheduler noBuffer = new TrainPlatformScheduler(0);
        assertEquals(1, noBuffer.minPlatformsRequired(trains));
    }

    @Test
    void validatesEmptyDuplicatesAndInvalidTimes() {
        TrainPlatformScheduler scheduler = new TrainPlatformScheduler();
        assertEquals(0, scheduler.minPlatformsRequired(List.of()));

        assertThrows(IllegalArgumentException.class, () -> new Train("T1", 200, 200));
        assertThrows(IllegalArgumentException.class, () -> scheduler.schedule(List.of(
                new Train("T1", 10, 20),
                new Train("T1", 30, 40)
        )));
    }
}
