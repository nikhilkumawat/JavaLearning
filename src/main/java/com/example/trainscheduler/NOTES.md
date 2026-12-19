# Train and Platform Scheduler Notes

![Train and Platform Scheduler — Greedy Interval Coloring](./train-scheduler-infographic.svg)

**Package:** `com.example.trainscheduler`  
**Code:** `TrainPlatformScheduler.java`, `Train.java`, `PlatformAssignment.java`  
**Tests:** `src/test/java/com/example/trainscheduler/TrainPlatformSchedulerTest.java`

## Problem
Given train arrival and departure times, compute the minimum number of platforms needed and assign each train to a non-overlapping platform number. Support an optional turnaround `bufferMinutes` between trains.

## How to solve it
1. **Validate and sort trains.**
   - Reject duplicate train IDs and invalid times (`departure <= arrival`).
   - Sort by `(arrivalMinute ASC, departureMinute ASC, id ASC)`.
2. **Use two min-heaps.**
   - `busyPlatforms`: sorted by earliest `freeAtMinute` (`departure + bufferMinutes`).
   - `freePlatforms`: sorted by lowest 1-based platform number.
3. **Assign each train greedily.**
   - Release every busy platform where `freeAtMinute <= train.arrivalMinute()` into `freePlatforms`.
   - Reuse the lowest free platform number, or open a new platform if none is free.
   - Push `(departure + bufferMinutes, platform)` back into `busyPlatforms`.
4. **Return `ScheduleResult`** with total platforms required, flat assignments, and a per-platform schedule map.

## 60–75 minute machine-coding plan
- **0–10 min:** clarify overlaps, boundary equality (`departure == nextArrival`), turnaround buffer, and output format.
- **10–25 min:** define records (`Train`, `PlatformAssignment`, `ScheduleResult`) and validation.
- **25–45 min:** implement two-heap greedy scheduler.
- **45–60 min:** write tests for minimum count, overlap checks, buffer minutes, and invalid input.
- **60–75 min:** review edge cases, explain **O(n log n)** complexity, and discuss live updates.

## Complexity
- Time: **O(n log n)**. Space: **O(n)**.
